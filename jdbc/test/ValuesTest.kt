package klite.jdbc

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.sql.ResultSet

class ValuesTest {
  @Test fun create() {
    val rs = mockk<ResultSet> {
      every { findColumn(any()) } answers {
        when (firstArg<String>()) {
          "hello", "world", "list", "colName" -> 1
          else -> throw java.sql.SQLException("not found")
        }
      }
      every { getObject("hello") } returns "Hello"
      every { getInt("world") } returns 42
      every { wasNull() } returns false
      every { getObject("list") } returns mockk<java.sql.Array> { every { array } returns arrayOf(4, 5)}
      every { getObject("colName") } returns "colValue"
    }
    expect(rs.create<SomeData>()).toEqual(SomeData("Hello", 42, list = [4, 5], propName = "colValue"))
  }

  @Test fun `create with some values provided`() {
    val rs = mockk<ResultSet>()
    expect(rs.create(SomeData::hello to "Hello", SomeData::world to 42, SomeData::nullable to null,
      SomeData::list to [9], SomeData::propName to "propName"))
      .toEqual(SomeData("Hello", 42, list = [9], propName = "propName"))
  }

  @Test fun `create with JsonColumn`() {
    val rs = mockk<ResultSet> {
      every { getString("tags") } returns """["a","b"]"""
      every { getString("meta") } returns """{"key":"value"}"""
    }
    expect(rs.create<JsonData>()).toEqual(JsonData(["a", "b"], mapOf("key" to "value")))
  }

  data class SomeData(
    val hello: String,
    val world: Int,
    val nullable: String? = null,
    val list: List<Int> = [1, 2],
    @Column("colName") val propName: String
  )

  data class JsonData(
    @JsonColumn val tags: List<String>,
    @JsonColumn val meta: Map<String, String>
  )
}
