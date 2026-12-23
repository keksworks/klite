package klite.json

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import klite.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.util.*

class JsonRendererTest {
  val mapper = JsonMapper()
  val uuid = UUID.fromString("b8ca58ec-ab15-11ed-93cc-8fdb43988a14")
  val tsId = TSID<Any>("1234567ab")
  val numCode = NumCode<Any>(123456789)

  @Test fun literals() {
    expect(mapper.render(null)).toEqual("null")
    expect(mapper.render(true)).toEqual("true")
    expect(mapper.render(false)).toEqual("false")
    expect(mapper.render(123.45)).toEqual("123.45")
  }

  @Test fun string() {
    expect(mapper.render("Hello")).toEqual("\"Hello\"")
    expect(mapper.render("Hello\n\t\"World\"\u001F\\")).toEqual("\"Hello\\n\\t\\\"World\\\"\\u001f\\\\\"")
  }

  @Test fun converter() {
    expect(mapper.render(uuid)).toEqual("\"$uuid\"")
    expect(mapper.render(tsId)).toEqual("\"$tsId\"")

    expect(mapper.render(numCode)).toEqual("$numCode")
    expect(Converter.from<NumCode<Any>>("123456789")).toEqual(numCode)

    val date = Converter.from<LocalDate>("2022-10-21")
    expect(mapper.render(date)).toEqual("\"2022-10-21\"")
  }

  @Test fun inline() {
    expect(mapper.render(InlineInt(123))).toEqual("123")
    expect(mapper.render(InlineString("abc"))).toEqual("\"abc\"")
  }

  @Test fun `full value classes`() {
    expect(mapper.render(Point(1, 2))).toEqual("""{"x":1,"y":2}""")
    expect(mapper.render(Label("a"))).toEqual("""{"text":"a"}""")
    expect(mapper.render(Marker(Point(1, 2), Label("a"), listOf(Point(3))))).toEqual("""{"point":{"x":1,"y":2},"label":{"text":"a"},"path":[{"x":3,"y":0}]}""")
    expect(mapper.render(listOf(Response.Found("a"), Response.Unknown))).toEqual("""[{"type":"Found","name":"a"},{"type":"Unknown"}]""")
  }

  @Test fun array() {
    expect(mapper.render(emptyList<Any>())).toEqual("[]")
    expect(mapper.render(listOf("a", 1, 3))).toEqual("[\"a\",1,3]")
    expect(mapper.render(arrayOf(1, null))).toEqual("[1,null]")
  }

  @Test fun objects() {
    expect(mapper.render(emptyMap<Any, Any>())).toEqual("{}")
    expect(mapper.render(mapOf("x" to 123, "y" to "abc"))).toEqual("""{"x":123,"y":"abc"}""")
    expect(mapper.render(mapOf(1 to mapOf(2 to arrayOf(1, 2, 3))))).toEqual("""{"1":{"2":[1,2,3]}}""")
  }

  @Test fun `json in json`() {
    val value = mapper.render(mapOf("a" to "\"foo\""))
    expect(mapper.render(mapOf("x" to value))).toEqual("""{"x":"{\"a\":\"\\\"foo\\\"\"}"}""")
  }

  @Test fun renderNulls() {
    expect(mapper.render(mapOf("x" to null))).toEqual("{}")
    expect(mapper.render(mapOf("x" to null, "y" to null, 1 to 2))).toEqual("""{"1":2}""")
    expect(mapper.copy(renderNulls = true).render(mapOf("x" to null))).toEqual("""{"x":null}""")
  }

  @Test fun classes() {
    val o = Hello("", uuid, LocalDate.parse("2022-10-21"), Instant.parse("2022-10-21T10:55:00Z"), Nested(567.toBigDecimal()), listOf(Nested(), Nested()))
    expect(mapper.render(o)).toEqual(/*language=JSON*/ """{"hellou":"","id":"b8ca58ec-ab15-11ed-93cc-8fdb43988a14","date":"2022-10-21","instant":"2022-10-21T10:55:00Z","nested":{"x":567,"y":123},"array":[{"x":0,"y":123},{"x":0,"y":123}],"map":{},"readOnly":true,"isBoolean":true,"computed":1}""")
    expect(mapper.render(o.toJsonValues())).toEqual(mapper.render(o))
  }

  @Test fun fieldsOnly() {
    val o = Hello("", uuid, LocalDate.parse("2022-10-21"), Instant.parse("2022-10-21T10:55:00Z"), Nested(567.toBigDecimal()), listOf(Nested(), Nested()))
    expect(JsonMapper(fieldsOnly = true).render(o)).toEqual(/*language=JSON*/ """{"hellou":"","id":"b8ca58ec-ab15-11ed-93cc-8fdb43988a14","date":"2022-10-21","instant":"2022-10-21T10:55:00Z","nested":{"x":567,"y":123},"array":[{"x":0,"y":123},{"x":0,"y":123}],"map":{},"readOnly":true,"isBoolean":true}""")
  }

  @Test fun `snake case`() {
    val mapper = JsonMapper(keys = SnakeCase)
    expect(mapper.render(mapOf("snakeCase" to 123))).toEqual("""{"snake_case":123}""")
  }

  @Test fun `upper camel case`() {
    val mapper = JsonMapper(keys = Capitalize)
    expect(mapper.render(mapOf("camelCase" to true))).toEqual("""{"CamelCase":true}""")
  }

  @Test fun valueConverter() {
    val mapper = JsonMapper(values = object: ValueConverter<Any?>() {
      override fun to(o: Any?) = when (o) {
        is LocalDate -> o.year
        is Nested -> o.x + o.y.toBigDecimal()
        else -> o
      }
    })
    expect(mapper.render(mapOf("date" to LocalDate.of(2022, 10, 21), "custom" to Nested()))).toEqual("""{"date":2022,"custom":123}""")
  }

  @Test fun `value converter can use the key`() {
    val mapper = JsonMapper(values = object: ValueConverter<Any?>() {
      override fun to(o: Any?, key: String?) = if (key == "x") "converted" else o
    })
    expect(mapper.render(Nested(1.toBigDecimal()))).toEqual("""{"x":"converted","y":123}""")
    expect(mapper.render(mapOf("x" to 1, "otherX" to 2))).toEqual("""{"x":"converted","otherX":2}""")
    expect(mapper.render(listOf(Nested(), Nested()))).toEqual("""[{"x":"converted","y":123},{"x":"converted","y":123}]""")
  }

  @Test fun `fast writer`() {
    val out = ByteArrayOutputStream()
    mapper.render(mapOf("x" to "ascii", "y" to "☕", "z" to "🎁"), out)
    expect(out.toByteArray().decodeToString()).toEqual("""{"x":"ascii","y":"☕","z":"🎁"}""")
  }

  @Test fun `sealed class rendering`() {
    val shape: Shape = Shape.Circle(5.0)
    expect(mapper.render(shape)).toEqual("""{"type":"Circle","radius":5.0}""")
  }

  @Test fun `sealed class rendering in container`() {
    val container = Container(Shape.Circle(5.0))
    expect(mapper.render(container)).toEqual("""{"shape":{"type":"Circle","radius":5.0}}""")
  }

  @Test fun `sealed class rendering with custom type property`() {
    val container = ContainerWithExplicitSubtypes(Shape.Circle(5.0))
    expect(mapper.render(container)).toEqual("""{"shape":{"kind":"circle","radius":5.0}}""")
  }

  @Test fun `sealed class array rendering`() {
    val shapes: List<Shape> = listOf(Shape.Circle(5.0), Shape.Rect(10, 20))
    expect(mapper.render(shapes)).toEqual("""[{"type":"Circle","radius":5.0},{"type":"Rect","width":10,"height":20}]""")
  }

  @Test fun `render string larger than buffer`() {
    val largeValue = "x".repeat(9000)
    val data = mapOf("key" to largeValue)
    val json = mapper.render(data)
    expect(json).toEqual("""{"key":"$largeValue"}""")
    expect(mapper.parse<Map<String, Any?>>(json)["key"]).toEqual(largeValue)
  }

  @Test fun `render array larger than buffer`() {
    val values = (1..3000).toList()
    val json = mapper.render(values)
    expect(json).toEqual(values.joinToString(",", "[", "]"))
    expect(mapper.parse<List<Int>>(json)).toEqual(values)
  }

  @Test fun `render large output to OutputStream`() {
    val largeValue = "x".repeat(9000)
    val data = mapOf("key" to largeValue)
    val out = ByteArrayOutputStream()
    mapper.render(data, out)
    expect(out.toByteArray().decodeToString()).toEqual("""{"key":"$largeValue"}""")
  }
}
