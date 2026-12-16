@file:Suppress("NAME_SHADOWING", "NOTHING_TO_INLINE")
@file:MustUseReturnValues
package klite.jdbc

import klite.Decimal
import klite.error
import klite.logger
import org.intellij.lang.annotations.Language
import java.io.InputStream
import java.sql.*
import java.sql.Statement.NO_GENERATED_KEYS
import java.sql.Statement.RETURN_GENERATED_KEYS
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1
import kotlin.reflect.full.findAnnotation

val namesToQuote = mutableSetOf("limit", "offset", "check", "table", "column", "constraint", "default", "desc", "distinct", "end", "foreign", "from", "grant", "group", "primary", "user")

internal const val selectFrom = "select * from "
internal const val selectFromTable = "$selectFrom table "
internal const val selectWhere = "$selectFromTable where "

typealias Mapper<R> = ResultSet.() -> R
typealias ColName = Any // String | KProperty1
typealias ColValue = Pair<ColName, Any?>

typealias Where = Collection<ColValue>
typealias ValueMap = Map<out ColName, *>

@Deprecated(replaceWith = ReplaceWith("ValueMap"), message = "Use ValueMap instead")
typealias Values = ValueMap

fun <R, ID> DB.select(@Language("SQL", prefix = selectFrom) table: String, id: ID, column: String = "id", @Language("SQL", prefix = selectFromTable) suffix: String = "", mapper: Mapper<R>): R =
  select(table, listOf(column to id), suffix, ArrayList(1), mapper).firstOrNull() ?: throw NoSuchElementException("${table.substringBefore(" ")}:$id not found")

fun <R, C: MutableCollection<R>> DB.select(@Language("SQL", prefix = selectFrom) table: String, where: Where = emptyList(), @Language("SQL", prefix = selectFromTable) suffix: String = "", into: C, mapper: Mapper<R>): C =
  query(selectFrom + q(table), where, suffix, into, mapper)

inline fun <R> DB.select(@Language("SQL", prefix = selectFrom) table: String, vararg where: ColValue?, @Language("SQL", prefix = selectFromTable) suffix: String = "", noinline mapper: Mapper<R>): List<R> =
  select(table, where.filterNotNull(), suffix, mapper = mapper)

fun <R> DB.select(@Language("SQL", prefix = selectFrom) table: String, where: Where, @Language("SQL", prefix = selectFromTable) suffix: String = "", mapper: Mapper<R>) =
  select(table, where, suffix, mutableListOf(), mapper) as List<R>

inline fun <reified R> DB.select(@Language("SQL", prefix = selectFrom) table: String, where: Where, @Language("SQL", prefix = selectFromTable) suffix: String = ""): List<R> =
  select(table, where, suffix = suffix) { create() }

inline fun <reified R> DB.select(@Language("SQL", prefix = selectFrom) table: String, vararg where: ColValue?, @Language("SQL", prefix = selectFromTable) suffix: String = ""): List<R> =
  select(table, *where, suffix = suffix) { create() }

fun <R, C: MutableCollection<R>> DB.query(@Language("SQL") select: String, where: Where = emptyList(), @Language("SQL", prefix = selectFromTable) suffix: String = "", into: C, mapper: Mapper<R>): C {
  val (namedParams, conditions) = where.splitNamedParams()
  val converted = whereConvert(conditions)
  var sql = "$select${whereExpr(converted)} $suffix"
  var values = whereValues(converted)
  if (namedParams.isNotEmpty()) {
    val resolved = resolveNamedParams(sql, namedParams, values)
    sql = resolved.first
    values = resolved.second
  }
  return withStatement(sql) {
    setAll(values)
    executeQuery().withJoinPrefixes(select).run {
      into.also { process(it::add, mapper) }
    }
  }
}

inline fun <R> DB.query(@Language("SQL") select: String, vararg where: ColValue?, @Language("SQL", prefix = selectFromTable) suffix: String = "", noinline mapper: Mapper<R>): List<R> =
  query(select, where.filterNotNull(), suffix, mapper = mapper)

fun <R> DB.query(@Language("SQL") select: String, where: Where, @Language("SQL", prefix = selectFromTable) suffix: String = "", mapper: Mapper<R>) =
  query(select, where, suffix, mutableListOf(), mapper) as List<R>

inline fun <reified R> DB.query(@Language("SQL") select: String, where: Where, @Language("SQL", prefix = selectFromTable) suffix: String = ""): List<R> =
  query(select, where, suffix = suffix) { create() }

inline fun <reified R> DB.query(@Language("SQL") select: String, vararg where: ColValue?, @Language("SQL", prefix = selectFromTable) suffix: String = ""): List<R> =
  query(select, *where, suffix = suffix) { create() }

fun DB.count(@Language("SQL", prefix = selectFrom) table: String, where: Where = emptyList()) = query("select count(*) from ${q(table)}", where) { getLong(1) }.first()

internal inline fun <R> ResultSet.process(consumer: (R) -> Unit = {}, mapper: Mapper<R>) {
  while (next()) consumer(mapper())
}

@IgnorableReturnValue
fun DB.exec(@Language("SQL") expr: String, vararg values: Any?): Int = exec(expr, values.asList())

@IgnorableReturnValue
fun DB.exec(@Language("SQL") expr: String, values: Iterable<Any?> = emptyList(), keys: Int = NO_GENERATED_KEYS, callback: (Statement.() -> Unit)? = null): Int =
  execBatch(expr, listOf(values), keys, callback).first()

@IgnorableReturnValue
fun DB.execBatch(@Language("SQL") expr: String, values: Iterable<Iterable<Any?>>, keys: Int = NO_GENERATED_KEYS, callback: (Statement.() -> Unit)? = null): IntArray {
  val i = values.iterator()
  if (!i.hasNext()) return intArrayOf()
  return withStatement(expr, keys) {
    var count = 0
    while (i.hasNext()) {
      setAll(i.next())
      if (count > 0 || i.hasNext()) addBatch()
      count++
    }
    (if (count == 1) intArrayOf(executeUpdate()) else executeBatch()).also {
      if (callback != null) callback()
    }
  }
}

fun <R> DB.withStatement(@Language("SQL") sql: String, keys: Int = NO_GENERATED_KEYS, block: PreparedStatement.() -> R): R = withConnection {
  try {
    prepareStatement(sql, keys).use { it.block() }
  } catch (e: SQLException) {
    var message = e.message
    if (message?.contains("No hstore extension") == true) message += "\n  Probably you need to wrap some complex field into jsonb()/@JsonColumn or do other type conversion"
    throw if (message?.contains("unique constraint") == true) AlreadyExistsException(e)
          else SQLException("$message\n  SQL: $sql", e.sqlState, e.errorCode, e)
  }
}

fun <R> DB.withCall(callable: String, parameters: Iterable<Any?>, returnSqlType: Int? = null, block: CallableStatement.() -> R): R = withConnection {
  val values = parameters.toList()
  prepareCall(callExpr(callable, values, returnSqlType)).use { c ->
    var i = 1
    returnSqlType?.let { c.registerOutParameter(i++, it) }
    c.setAll(values, i)
    c.execute()
    c.block()
  }
}

@IgnorableReturnValue
fun DB.call(callable: String, vararg parameters: Any?, returnSqlType: Int?): Any? =
  withCall(callable, parameters.asList(), returnSqlType) { returnSqlType?.let { getObject(1) } }

@IgnorableReturnValue
fun DB.call(callable: String, vararg parameters: Any?) = call(callable, *parameters, returnSqlType = null)

/** Calls a function returning a table or a refcursor, mapping its [ResultSet] with [mapper]. Note that refcursors require an active transaction. */
fun <R, C: MutableCollection<R>> DB.call(callable: String, parameters: Iterable<Any?>, into: C, mapper: Mapper<R>): C =
  withCall(callable, parameters) {
    resultSet?.use { it.mapCallResult(into, mapper) }
    into
  }

inline fun <R> DB.call(callable: String, vararg parameters: Any?, noinline mapper: Mapper<R>): List<R> =
  call(callable, parameters.asList(), mutableListOf(), mapper)

@JvmName("callRows")
inline fun <reified R: Any> DB.call(callable: String, vararg parameters: Any?): List<R> =
  call(callable, parameters.asList()) { create() }

fun <R> DB.call(callable: String, parameters: Iterable<Any?>, mapper: Mapper<R>) =
  call(callable, parameters, mutableListOf(), mapper) as List<R>

private fun callExpr(callable: String, parameters: Iterable<Any?>, returnSqlType: Int? = null) =
  "{${returnSqlType?.let { "?=" } ?: ""}call $callable(${parameters.joinToString { placeholder(it) }})}"

/** pgJDBC (in its default `select` escape mode) calls a refcursor-returning function as `select * from fn(...)`, so the outer ResultSet has one refcursor column */
private fun <R, C: MutableCollection<R>> ResultSet.mapCallResult(into: C, mapper: Mapper<R>) {
  if (metaData.columnCount == 1 && metaData.getColumnType(1) == Types.REF_CURSOR) {
    if (next()) (getObject(1) as? ResultSet)?.use { it.process(into::add, mapper) }
  } else process(into::add, mapper)
}

// TODO: add insert with mapper that returns the generated keys
@IgnorableReturnValue
fun DB.insert(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap, suffix: String = "") =
  insertBatch(table, listOf(values), suffix).first()

@IgnorableReturnValue
fun DB.insertBatch(@Language("SQL", prefix = selectFrom) table: String, values: Iterable<ValueMap>, suffix: String = ""): IntArray {
  val first = values.firstOrNull() ?: return intArrayOf()
  val hasGeneratedKeys = first.values.any { it is GeneratedKey<*> }
  val keysToSet = if (hasGeneratedKeys) first.filterValues { it !is GeneratedKey<*> } else first
  val valuesToSet = values.map { setValues(if (hasGeneratedKeys) it.filterValues { v -> v !is GeneratedKey<*> } else it) }
  return execBatch(insertExpr(table, keysToSet) + suffix, valuesToSet, if (hasGeneratedKeys) RETURN_GENERATED_KEYS else NO_GENERATED_KEYS) {
    if (hasGeneratedKeys) processGeneratedKeys(values)
  }
}

@Deprecated("Specify uniqueFields as a Set", replaceWith = ReplaceWith("upsert(table, values, setOf(uniqueFields), where, skipUpdateFields)"))
inline fun DB.upsert(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap, uniqueFields: String, where: Where = emptyList(), skipUpdateFields: Set<String> = setOf(uniqueFields)): Int =
  upsert(table, values, uniqueFields.split(',').mapTo(mutableSetOf()) { it.trim() }, where, skipUpdateFields)

@IgnorableReturnValue
fun DB.upsert(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap, uniqueFields: Set<String> = setOf("id"), where: Where = emptyList(), skipUpdateFields: Set<String> = uniqueFields): Int =
  upsertBatch(table, listOf(values), uniqueFields, where, skipUpdateFields).first()

@IgnorableReturnValue
fun DB.upsertBatch(@Language("SQL", prefix = selectFrom) table: String, values: Iterable<ValueMap>, uniqueFields: Set<String> = setOf("id"), where: Where = emptyList(), skipUpdateFields: Set<String> = uniqueFields): IntArray {
  val where = whereConvert(where.map { (k, v) -> "${q(table)}.${q(name(k))}" to v })
  val first = values.firstOrNull() ?: return intArrayOf()
  val updateExpr = first.keys.map { name(it) }.filter { it !in skipUpdateFields }
                   .joinToString { k -> q(k).let { "$it=excluded.$it" } }
  val whereValues = whereValues(where)
  val valuesToSet = values.map { setValues(it) + whereValues }
  val expr = if (isPostgres)
    insertExpr(table, first) + " on conflict (${uniqueFields.joinToString { q(it) }}) " +
      if (updateExpr.isEmpty()) "do nothing"
      else "do update set $updateExpr${whereExpr(where)}"
  else """
    merge into ${q(table)} using (${valuesExpr(first)}) as excluded ${columnsExpr(first)}
      on ${uniqueFields.joinToString(" and ") { "${q(table)}.${q(it)} = excluded.${q(it)}" }}
      ${if (updateExpr.isEmpty()) "" else "when matched${whereExpr(where).replace("where", "and")} then update set $updateExpr "}
      when not matched then insert ${columnsExpr(first)} values (${first.keys.joinToString { "excluded." + q(name(it)) }});
    """
  return execBatch(expr, valuesToSet)
}

internal fun insertExpr(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap) =
  "insert into ${q(table)} ${columnsExpr(values)} ${valuesExpr(values)}"

internal fun columnsExpr(values: ValueMap) = "(${values.keys.joinToString { q(name(it)) }})"
internal fun valuesExpr(values: ValueMap) = "values (${values.values.joinToString { placeholder(it) }})"

@IgnorableReturnValue
inline fun DB.update(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap, vararg where: ColValue?): Int =
  update(table, values, where.filterNotNull())

@IgnorableReturnValue
fun DB.update(@Language("SQL", prefix = selectFrom) table: String, values: ValueMap, where: Where): Int = whereConvert(where).let { where ->
  exec("update ${q(table)} set ${setExpr(values)}${whereExpr(where)}", setValues(values) + whereValues(where))
}

@IgnorableReturnValue
inline fun DB.delete(@Language("SQL", prefix = selectFrom) table: String, vararg where: ColValue?): Int = delete(table, where.filterNotNull())

@IgnorableReturnValue
fun DB.delete(@Language("SQL", prefix = selectFrom) table: String, where: Where): Int = whereConvert(where).let { where ->
  exec("delete from ${q(table)}${whereExpr(where)}", whereValues(where))
}

private fun isEmptyCollection(v: Any?) = v is Collection<*> && v.isEmpty() || v is Array<*> && v.isEmpty()

internal fun whereConvert(where: Where) = where.map { (k, v) -> k to whereValueConvert(k, v) }
internal fun whereValueConvert(key: ColName, v: Any?) =
  if (isEmptyCollection(v) && key.isCollectionType) emptyArray
  else when (v) {
    null -> isNull
    is Iterable<*> -> In(v)
    is Array<*> -> In(*v)
    is ClosedRange<*> -> Between(v)
    is OpenEndRange<*> -> BetweenExcl(v)
    else -> v
  }

private val ColName.isCollectionType get() = this is KProperty1<*, *> &&
  (returnType.classifier as? KClass<*>)?.java?.let { it.isArray || Iterable::class.java.isAssignableFrom(it) } == true

internal fun DB.setExpr(values: ValueMap) = values.entries.joinToString(", ") { (k, v) -> valueExpr(k, v) }
internal fun DB.whereExpr(where: Where) = if (where.isEmpty()) "" else " where " + where.join(" and ")

context(db: DB)
internal fun Iterable<ColValue>.join(separator: String) = joinToString(separator) { (k, v) -> db.valueExpr(k, v) }

private fun DB.valueExpr(k: ColName, v: Any?): String {
  val n = name(k)
  return if (v is SqlExpr) v.expr(this, n) else q(n) + "=" + placeholder(v)
}

internal fun name(key: ColName) = when(key) {
  is KProperty1<*, *> -> key.colName
  is String -> key
  else -> throw UnsupportedOperationException("$key should be a KProperty1 or String")
}

private val colNameCache = ConcurrentHashMap<KProperty1<*, *>, String>()
val KProperty1<*, *>.colName get() = colNameCache[this] ?: (findAnnotation<Column>()?.name ?: name).also { colNameCache[this] = it }

internal fun q(name: String) = if (name in namesToQuote) "\"$name\"" else name

internal fun placeholder(v: Any?) = if (v is SqlExpr) v.expr else "?"

internal fun DB.setValues(values: ValueMap) = values.values.flatValues()
internal fun DB.whereValues(where: Where) = where.mapNotNull { it.second }.flatValues()

context(db: DB)
internal fun Iterable<Any?>.flatValues() = flatMap { it.toIterable() }

context(db: DB)
private fun Any?.toIterable(): Iterable<Any?> = if (this is SqlExpr) values(db) else listOf(this)

operator fun PreparedStatement.set(i: Int, value: Any?) {
  if (value is InputStream) setBinaryStream(i, value)
  else if (value is Decimal) setObject(i, value.toString(), Types.OTHER)
  else if (value is JsonValue) setObject(i, value.json, Types.OTHER)
  else if (isEmptyCollection(value)) setObject(i, "{}", Types.OTHER)
  else setObject(i, JdbcConverter.to(value, connection))
}

fun PreparedStatement.setAll(values: Iterable<Any?>, startIndex: Int = 1) {
  var i = startIndex
  values.forEach { v -> this[i++] = v }
}

var Connection.applicationName get() = getClientInfo("ApplicationName")
                               set(value) { setClientInfo("ApplicationName", value) }

fun Connection.safeClose() = try { close() } catch (e: Exception) { logger().error("Failed to close $this: $e") }

inline fun <reified T: Wrapper> Wrapper.isWrapperFor(): Boolean = isWrapperFor(T::class.java)
inline fun <reified T: Wrapper> Wrapper.unwrap(): T = unwrap(T::class.java)
inline fun <T: Wrapper> Wrapper.unwrapOrNull(iface: Class<T>): T? = if (isWrapperFor(iface)) unwrap(iface) else null
inline fun <reified T: Wrapper> Wrapper.unwrapOrNull(): T? = unwrapOrNull(T::class.java)
