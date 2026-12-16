package klite.sample.klite.jdbc

import ch.tutteli.atrium.api.fluent.en_GB.*
import ch.tutteli.atrium.api.verbs.expect
import klite.Decimal
import klite.d
import klite.jdbc.*
import klite.nodes.Node
import klite.sample.TempTableDBTest
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.BigDecimal.ZERO
import java.sql.Types
import java.util.*
import java.util.UUID.randomUUID

open class JdbcExtensionsTest: TempTableDBTest() {
  @Test fun `insert & query`() {
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "hello" to "Hello", "world" to 42.d))

    val id2 = randomUUID()
    db.insert(table, mapOf("id" to id2, "hello" to "Hello2"))

    db.insertBatch(table, (3..10).map { mapOf("id" to randomUUID(), "hello" to "Hello$it", "world" to it) })
    db.insertBatch(table, emptyList())

    expect(db.select(table, id) { getUuid() }).toEqual(id)

    expect(db.select(table, "hello" to "Hello") { getUuid() }).toContain(id)

    expect(db.select(table, "world" to null) { getUuid() }).toContain(id2)
    expect(db.select(table, "world" to isNull) { getUuid() }).toContain(id2)
    expect(db.select(table, "world" to notNull) { getUuid() }).notToContain(id2)
    expect(db.select(table, "world" notDistinct null) { getUuid() }).toContain(id2)

    expect(db.select<SomeData>(table)).toContain(SomeData("Hello", 42, id = id))
    expect(db.select(table, "hello" to "World") { getUuid() }).toBeEmpty()

    expect(db.select(table, "hello" gt "Hello") { getUuid() }).toContain(id2)
    expect(db.select(table, "hello" to listOf("Hello", "Hello2")) { getUuid() }).toContain(id, id2)
    expect(db.select(table, "hello" to listOf("Hello", "Hello2"), suffix = "order by hello desc") { getUuid() }).toContainExactly(id2, id)
    expect(db.select(table, "hello" to listOf("Hello", "Hello2"), suffix = "limit 1") { getUuid() }).toContainExactly(id)
    expect(db.select(table, "hello" to emptyList<String>()) { getUuid() }).toBeEmpty()
    expect(db.select(table, "hello" to NotIn("Hello2")) { getUuid() }).toContain(id)
    expect(db.select(table, "hello" to NotIn(emptyList<String>())) { getUuid() }).toContain(id, id2)
    expect(db.select(table, "world" to 42.d) { getUuid() }).toContainExactly(id)

    expect(db.select(table, emptyList(), "where world is null") { getUuid() }).toContainExactly(id2)
    expect(db.select("$table a join $table b on a.id = b.id", emptyList()) { getUuid("b.id") }).toContain(id, id2)

    expect { db.insert(table, mapOf("id" to id2, "hello" to "Hello2")) }
      .toThrow<AlreadyExistsException>().messageToContain("errors.alreadyExists: id=$id2")
  }

  @Test fun `query and select with named parameters`() {
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "hello" to "Hello", "world" to 42))
    val id2 = randomUUID()
    db.insert(table, mapOf("id" to id2, "hello" to "World", "world" to 10))

    expect(db.query("select id from $table where hello = :hello or world > :world", ":hello" to "Hello", ":world" to 40) { getUuid() })
      .toContainExactly(id)
    expect(db.select(table, "id" to id, ":min" to 40, suffix = "or world >= :min") { getUuid() })
      .toContainExactly(id)
    expect(db.select(table, "id" to id2, ":filter" to "Hello", suffix = "or hello = :filter order by hello desc") { getUuid() })
      .toContainExactly(id2, id)
  }

  @Test fun generatedKey() {
    val generatedKey = GeneratedKey<Int>()
    db.insert(table, mapOf("id" to randomUUID(), "hello" to "Hello", "gen" to generatedKey))
    expect(generatedKey.value).toBeGreaterThanOrEqualTo(1)
  }

  @Test fun `generatedKeys batch`() {
    val values = (1..2).map { mapOf("id" to randomUUID(), "hello" to "Hello", "gen" to GeneratedKey<Int>()) }
    db.insertBatch(table, values)
    values.forEach {
      expect((it["gen"] as GeneratedKey<Int>).value).toBeGreaterThanOrEqualTo(1)
    }
  }

  @Test fun `generatedKey with type`() {
    val generatedKey = GeneratedKey(BigDecimal::class)
    db.insert(table, mapOf("id" to randomUUID(), "hello" to "BD", "gen" to generatedKey))
    expect(generatedKey.value).toBeGreaterThan(ZERO)
  }

  @Test fun upsert() {
    val data = SomeData("World", 37)
    val data2 = SomeData("World2", null, mapOf("x" to 1))
    expect(db.upsert(table, data.toDBValues())).toEqual(1)
    expect(db.upsert(table, data.toDBValues())).toEqual(1)
    expect(db.upsertBatch(table, [data.toDBValues(), data.toDBValues(), data2.toDBValues()]).toList()).toContainExactly(1, 1, 1)
    expect(db.upsert(table, data.toDBValues(), where = listOf(SomeData::world neq 37))).toEqual(0)

    var loaded: SomeData = db.select(table, data.id) { create() }
    expect(loaded).toEqual(data)
    val loaded2: SomeData = db.select(table, data2.id) { create() }
    expect(loaded2).toEqual(data2)

    expect(db.upsert(table, data.toDBValues(SomeData::world to 38), skipUpdateFields = setOf(SomeData::world.name))).toEqual(1)
    loaded = db.select(table, data.id) { create() }
    expect(loaded).toEqual(data)
  }

  @Test fun `batch with mixed empty and non-empty arrays`() {
    val table = "array_values"
    db.exec("create table $table(id uuid primary key, tags text[], owner_ids uuid[])")
    val empty = mapOf("id" to randomUUID(), "tags" to emptyList<String>(), "owner_ids" to emptyList<UUID>())
    val filled = mapOf("id" to randomUUID(), "tags" to listOf("a", "b"), "owner_ids" to listOf(randomUUID()))

    expect(db.insertBatch(table, listOf(empty, filled)).toList()).toContainExactly(1, 1)
    expect(db.upsertBatch(table, listOf(filled, empty)).toList()).toContainExactly(1, 1)

    expect(db.select(table, filled["id"]) { (getArray("tags").array as Array<*>).toList() }).toContainExactly("a", "b")
    expect(db.select(table, filled["id"]) { (getArray("owner_ids").array as Array<*>).toList() }).toHaveSize(1)
    expect(db.select(table, empty["id"]) { (getArray("tags").array as Array<*>).toList() }).toBeEmpty()
    expect(db.select(table, empty["id"]) { (getArray("owner_ids").array as Array<*>).toList() }).toBeEmpty()
  }

  @Test fun `decimal column type is inferred from an untyped parameter`() {
    val table = "decimal_values"
    db.exec("create table $table(id uuid primary key, price numeric)")
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "price" to 12.5.d))
    db.update(table, mapOf("price" to 13.d), "id" to id)
    db.upsert(table, mapOf("id" to id, "price" to 14.d))

    expect(db.select(table, "price" to 14.d) { get<Decimal>("price") }).toContainExactly(14.d)
  }

  @Test fun `json column type is inferred from an untyped parameter`() {
    val table = "json_values"
    db.exec("create table $table(id uuid primary key, data json, meta jsonb)")
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "data" to jsonb(mapOf("a" to "x")), "meta" to jsonb(mapOf("b" to "y"))))
    db.upsert(table, mapOf("id" to id, "data" to jsonb(mapOf("a" to "x2")), "meta" to jsonb(mapOf("b" to "y2"))))

    expect(db.select(table, "id" to id) { getJson<Map<String, String>>("data") }).toContainExactly(mapOf("a" to "x2"))
    expect(db.select(table, "id" to id) { getJson<Map<String, String>>("meta") }).toContainExactly(mapOf("b" to "y2"))
  }

  @Test fun `count with keyword table name`() {
    db.exec("""create table "limit"(id uuid primary key, hello varchar)""")
    db.insert("limit", mapOf("id" to randomUUID(), "hello" to "Hello"))
    expect(db.count("limit")).toEqual(1L)
  }

  @Test fun `upsert with keyword identifiers`() {
    db.exec("""create table "limit"(id uuid primary key, "group" varchar unique, hello varchar)""")
    expect(db.upsert("limit", mapOf("id" to randomUUID(), "group" to "g", "hello" to "h1"), setOf("group"))).toEqual(1)
    expect(db.upsert("limit", mapOf("id" to randomUUID(), "group" to "g", "hello" to "h2"), setOf("group"))).toEqual(1)
    expect(db.select("limit", "group" to "g") { getString("hello") }).toContainExactly("h2")
  }

  @Test fun upsertWithKeysOnly() {
    db.exec("create table only_id(id text primary key)")
    expect(db.upsert("only_id", OnlyId().toDBValues())).toEqual(1)
  }

  @Test fun `update and delete`() {
    val data = SomeData("World", 37)
    db.insert(table, data.toDBValues())

    expect(db.update(table, mapOf("world" to 39), "id" to data.id)).toEqual(1)
    expect(db.select(table, data.id) { create<SomeData>() }).toEqual(data.copy(world = 39))

    db.delete(table, "world" to 39)
    expect { db.select(table, data.id) { } }.toThrow<NoSuchElementException>()
  }

  @Test fun call() {
    expect(db.call("length", "hello", returnSqlType = Types.INTEGER)).toEqual(5)
  }

  @Test fun `call maps function returning table`() {
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "hello" to "Hello", "world" to 42))
    db.insert(table, mapOf("id" to randomUUID(), "hello" to "World", "world" to 10))
    db.exec("""
      create or replace function call_test_rows(min_world int) returns setof $table as $$
        select * from $table where world >= min_world
      $$ language sql
    """)

    expect(db.call<SomeData>("call_test_rows", 20)).toContainExactly(SomeData("Hello", 42, id = id))
    expect(db.call("call_test_rows", 20) { create<SomeData>() }).toContainExactly(SomeData("Hello", 42, id = id))
    expect(db.call("call_test_rows", listOf(20), mutableListOf()) { getUuid() }).toContainExactly(id)
  }

  @Test fun `call maps function returning cursor`() {
    val id = randomUUID()
    db.insert(table, mapOf("id" to id, "hello" to "Hello", "world" to 42))
    db.insert(table, mapOf("id" to randomUUID(), "hello" to "World", "world" to 10))
    db.exec("""
      create or replace function call_test_cursor(min_world int) returns refcursor as $$
        declare c refcursor;
        begin
          open c for select * from $table where world >= min_world;
          return c;
        end
      $$ language plpgsql
    """)

    expect(db.call("call_test_cursor", 20) { create<SomeData>() }).toContainExactly(SomeData("Hello", 42, id = id))
  }

  data class SomeData(val hello: String, val world: Int?, @JsonColumn val json: Node? = null, val id: UUID = randomUUID())
  data class OnlyId(val id: UUID = randomUUID())
}
