package klite.json

import klite.*
import java.net.*
import java.time.*
import java.util.*
import java.util.regex.Pattern
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.primaryConstructor

/** @param skipFields names of optional properties to omit from the generated schema */
fun KType.toJsonSchema(response: Boolean = false, skipFields: Set<String> = emptySet()): Map<String, Any?>? {
  val cls = classifier as? KClass<*> ?: return null
  if (cls.qualifiedName?.startsWith("kotlin.Function") == true) return null // workaround for https://youtrack.jetbrains.com/issue/KT-83608
  return when {
    cls == Nothing::class -> mapOf("type" to "null")
    cls == Boolean::class -> mapOf("type" to "boolean")
    cls == Int::class -> mapOf("type" to "integer", "format" to "int32")
    cls == Long::class -> mapOf("type" to "integer", "format" to "int64")
    cls == Float::class -> mapOf("type" to "number", "format" to "float")
    cls == Double::class -> mapOf("type" to "number", "format" to "double")
    cls.isSubclassOf(Number::class) -> mapOf("type" to "number")
    cls.isSubclassOf(Enum::class) -> mapOf("type" to "string", "enum" to cls.java.enumConstants.toList())
    cls.isSubclassOf(Array::class) || cls.isSubclassOf(Iterable::class) -> mapOf("type" to "array", "items" to arguments.firstOrNull()?.type?.toJsonSchema(response, skipFields))
    cls.isSubclassOf(Map::class) -> mapOfNotNull("type" to "object",
      "propertyNames" to arguments.getOrNull(0)?.type?.toJsonSchema(response, skipFields)?.takeIf { it["type"] == "string" },
      "additionalProperties" to arguments.getOrNull(1)?.type?.toJsonSchema(response, skipFields))
    cls.isSubclassOf(CharSequence::class) || Converter.supports(cls) && cls != Any::class -> mapOfNotNull("type" to "string", "format" to when (cls) {
      LocalDate::class, Date::class -> "date"
      OffsetTime::class -> "time"
      LocalTime::class -> "time-local"
      Instant::class, OffsetDateTime::class -> "date-time"
      LocalDateTime::class -> "date-time-local"
      Period::class, Duration::class -> "duration"
      URI::class, URL::class -> "uri"
      UUID::class -> "uuid"
      Email::class -> "email"
      Phone::class -> "phone"
      InetAddress::class, Inet4Address::class -> "ipv4"
      Inet6Address::class -> "ipv6"
      Regex::class, Pattern::class -> "regex"
      else -> null
    })
    else -> {
      val required = cls.publicProperties.values.filter { p ->
        !p.returnType.isMarkedNullable && (response || cls.primaryConstructor?.parameters?.find { it.name == p.name }?.isOptional != true)
      }.map { it.name }.toSet()
      mapOfNotNull("type" to "object",
        "properties" to cls.publicProperties
          .filterKeys { it !in skipFields || it in required }
          .mapValues { it.value.returnType.toJsonSchema(response, skipFields) }
          .takeIf { it.isNotEmpty() },
        "required" to required.takeIf { it.isNotEmpty() })
    }
  }
}
