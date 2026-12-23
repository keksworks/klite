package klite

import java.io.OutputStream
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.time.Duration

fun String?.trimToNull() = this?.trim()?.takeIf { it.isNotEmpty() }

fun OutputStream.write(s: String) = write(s.toByteArray())
fun OutputStream.writeln(s: String? = null) { if (s != null) write(s); write(10) }
fun OutputStream.writecrlf(s: String? = null) { if (s != null) write(s); write(13); write(10) }

@Suppress("UNCHECKED_CAST")
fun <K, V> notNullValues(vararg pairs: Pair<K, V?>?) = pairs.filter { it?.second != null } as List<Pair<K, V>>
fun <K, V> mapOfNotNull(vararg pairs: Pair<K, V?>?) = notNullValues(*pairs).toMap()

val KType.java get() = (classifier as KClass<*>).java

/** true for single-value `@JvmInline` classes, but not for full value classes, which behave like data classes */
val KClass<*>.isInline get() = java.isAnnotationPresent(JvmInline::class.java)

private val unboxMethods = ConcurrentHashMap<Class<*>, MethodHandle>()
fun Any.unboxInline() = unboxMethods.getOrPut(javaClass) {
  MethodHandles.lookup().unreflect(javaClass.getMethod("unbox-impl"))
}.invoke(this)

fun UUID(uuid: String) = UUID.fromString(uuid)
val String.uuid: UUID get() = UUID(this)

fun <T: Comparable<T>> T.min(o: T) = if (this <= o) this else o
fun <T: Comparable<T>> T.max(o: T) = if (this >= o) this else o

fun sleep(duration: Duration) = Thread.sleep(duration.inWholeMilliseconds)
