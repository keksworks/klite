package klite.xml

import ch.tutteli.atrium.api.fluent.en_GB.message
import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.fluent.en_GB.toThrow
import ch.tutteli.atrium.api.verbs.expect
import klite.SnakeCase
import klite.ValueConverter
import klite.nodes.at
import klite.nodes.nodes
import klite.nodes.text
import klite.nodes.value
import org.intellij.lang.annotations.Language
import org.junit.jupiter.api.Test
import javax.xml.stream.XMLStreamException
import kotlin.reflect.KType
import org.w3c.dom.Document as DomDocument

class XmlParserTest {
  val parser = XmlParser()

  @Language("XML")
  val xml = """
      <transportMovement>
        <id schemeAgencyId="AGENCY1">123</id>
        <modeCode>SEA</modeCode>
        <dangerousGoodsIndicator>true</dangerousGoodsIndicator>
      </transportMovement>
    """.trimIndent()

  @Language("XML")
  val xmlWithNamespaces = """
      <x:transportMovement xmlns:x="http://example.com/x" xmlns:z="http://example.com/z">
        <z:id z:schemeAgencyId="AGENCY1">123</z:id>
        <z:modeCode>SEA</z:modeCode>
        <x:dangerousGoodsIndicator>true</x:dangerousGoodsIndicator>
      </x:transportMovement>
    """.trimIndent()

  @Language("XML")
  val xmlWithRepeating = """
    <library>
      <book id="1">
        <title>The Hobbit</title>
        <author>Tolkien</author>
      </book>
      <book id="2">
        <title>Dune</title>
        <author>Herbert</author>
      </book>
      <book id="12">
        <title>12 Chairs</title>
        <author>Ilf</author>
        <author>Petrov</author>
      </book>
    </library>
  """

  @Test fun parse() {
    expect(parser.parse<Identifier>(xml)).toEqual(
      Identifier("123", "AGENCY1", "SEA", dangerousGoods = true))
  }

  private fun dom(@Language("XML") xml: String): DomDocument = secureDocumentBuilderFactory().parse(xml)

  @Test fun parseFromDom() {
    expect(parser.parse<Identifier>(dom(xml))).toEqual(
      Identifier("123", "AGENCY1", "SEA", dangerousGoods = true))
    expect(parser.parse(dom(xml), Identifier::class)).toEqual(
      Identifier("123", "AGENCY1", "SEA", dangerousGoods = true))
  }

  @Test fun parseFromDomWithNamespaces() {
    expect(parser.parse<Identifier>(dom(xmlWithNamespaces))).toEqual(
      Identifier("123", "AGENCY1", "SEA", dangerousGoods = true))
  }

  @Test fun parseFromDomWithNestedRepeatedElements() {
    expect(parser.parse<Library>(dom(xmlWithRepeating))).toEqual(
      parser.parse<Library>(xmlWithRepeating))
  }

  @Test fun namespaces() {
    expect(parser.parse<Identifier>(xmlWithNamespaces)).toEqual(
      Identifier("123", "AGENCY1", "SEA", dangerousGoods = true))
  }

  @Test fun `external entities are not resolved`() {
    @Language("XML") val xxe = """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><transportMovement><id>&xxe;</id></transportMovement>"""
    expect { parser.parse<Identifier>(xxe) }.toThrow<XMLStreamException>()
  }

  @Test fun parsePathMap() {
    expect(parser.parsePathMap(xmlWithNamespaces)).toEqual(
      mapOf(
        "/transportMovement/id" to "123",
        "/transportMovement/id/@schemeAgencyId" to "AGENCY1",
        "/transportMovement/modeCode" to "SEA",
        "/transportMovement/dangerousGoodsIndicator" to "true",
      ))
  }

  @Test fun parseNodes() {
    val result = parser.parseNodes(xmlWithNamespaces)
    expect(result).toEqual(
      mapOf("transportMovement" to mapOf(
        "id" to "123",
        "id@schemeAgencyId" to "AGENCY1",
        "modeCode" to "SEA",
        "dangerousGoodsIndicator" to "true",
      )))
    expect(result.at("transportMovement").value<Boolean>("dangerousGoodsIndicator")).toEqual(true)
  }

  @Test fun parseNodesWithRepeating() {
    val library = parser.parseNodes(xmlWithRepeating).at("library")
    expect(library).toEqual(mapOf(
      "book" to [
        mapOf("@id" to "1", "title" to "The Hobbit", "author" to "Tolkien"),
        mapOf("@id" to "2", "title" to "Dune", "author" to "Herbert"),
        mapOf("@id" to "12", "title" to "12 Chairs", "author" to ["Ilf", "Petrov"])
      ]
    ))

    expect(library.nodes("book").first().text("title")).toEqual("The Hobbit")
    expect(library.nodes("book").last().text("@id")).toEqual("12")
  }

  data class Identifier(
    @XmlPath("/transportMovement/id") // from root
    val id: String,

    @XmlPath("id/@schemeAgencyId") // relative
    val type: String,

    @XmlPath("modeCode")
    val mode: String,

    @XmlPath("dangerousGoodsIndicator")
    val dangerousGoods: Boolean = false
  )

  @Language("XML")
  val xmlWithRepeatedSimple = """
    <library>
      <book>The Hobbit</book>
      <book>Dune</book>
      <book>Narnia</book>
    </library>
  """.trimIndent()

  data class SimpleLibrary(
    @XmlPath("library/book") val books: List<String>
  )

  @Test fun parseWithRepeatedElements() {
    val result = parser.parse<SimpleLibrary>(xmlWithRepeatedSimple)
    expect(result.books).toEqual(["The Hobbit", "Dune", "Narnia"])
  }

  data class Book(
    @XmlPath("@id") val id: Int,
    val title: String,
    @XmlPath("author") val authors: List<String>
  )

  data class Library(
    @XmlPath("library/book") val books: List<Book>
  )

  @Test fun parseWithNestedRepeatedElements() {
    val result = parser.parse<Library>(xmlWithRepeating)
    expect(result.books).toEqual([
      Book(1, "The Hobbit", ["Tolkien"]),
      Book(2, "Dune", ["Herbert"]),
      Book(12, "12 Chairs", ["Ilf", "Petrov"]),
    ])
  }

  @Test fun `xml with root attributes`() {
    data class RootAttrs(@XmlPath("@id") val id: Int, @XmlPath("@name") val name: String)
    @Language("XML") val xml = """<item id="42" name="test"/>"""
    val result = parser.parse<RootAttrs>(xml)
    expect(result.id).toEqual(42)
    expect(result.name).toEqual("test")
  }

  data class NestedItem(val value: String)
  data class RootWithNested(
    @XmlPath("@requestId") val requestId: String,
    val item: NestedItem,
    @XmlPath("tag") val tags: List<String>
  )

  @Test fun `xml with nested objects`() {
    @Language("XML") val xml = """
      <root requestId="req-1">
        <item><value>hello</value></item>
        <tag>a</tag>
        <tag>b</tag>
      </root>
    """
    val result = parser.parse<RootWithNested>(xml)
    expect(result.requestId).toEqual("req-1")
    expect(result.item).toEqual(NestedItem("hello"))
    expect(result.tags).toEqual(["a", "b"])
  }

  @Test fun `nested default values`() {
    data class Inner(val x: String, val y: String = "default")
    data class RootWithDefaults(@XmlPath("inner") val inner: Inner)
    @Language("XML") val xml = """<root><inner><x>1</x></inner></root>"""
    val result = parser.parse<RootWithDefaults>(xml)
    expect(result.inner.x).toEqual("1")
    expect(result.inner.y).toEqual("default")
  }

  data class Item(@XmlPath("@id") val id: String, val name: String)
  data class Container(@XmlPath("root/item") val items: List<Item>)

  @Test fun `duplicate complex children at nested level become list`() {
    @Language("XML") val xml = """
      <root>
        <item id="1"><name>First</name></item>
        <item id="2"><name>Second</name></item>
        <item id="3"><name>Third</name></item>
      </root>
    """.trimIndent()
    val result = parser.parse<Container>(xml)
    expect(result.items).toEqual([
      Item("1", "First"),
      Item("2", "Second"),
      Item("3", "Third"),
    ])
  }

  data class Author(val name: String)
  data class BookWithAuthors(
    @XmlPath("@id") val id: Int,
    val title: String,
    @XmlPath("author") val authors: List<Author>
  )
  data class LibraryWithAuthors(@XmlPath("library/book") val books: List<BookWithAuthors>)

  @Test fun `complex collection elements are recursively built`() {
    @Language("XML") val xml = """
      <library>
        <book id="1">
          <title>The Hobbit</title>
          <author><name>Tolkien</name></author>
        </book>
        <book id="2">
          <title>Dune</title>
          <author><name>Herbert</name></author>
        </book>
      </library>
    """.trimIndent()
    val result = parser.parse<LibraryWithAuthors>(xml)
    expect(result.books).toEqual([
      BookWithAuthors(1, "The Hobbit", [Author("Tolkien")]),
      BookWithAuthors(2, "Dune", [Author("Herbert")]),
    ])
  }

  data class OnlyChild(val name: String)
  data class SingleComplexList(@XmlPath("root/child") val children: List<OnlyChild>)

  @Test fun `single complex child in list is wrapped correctly`() {
    @Language("XML") val xml = """<root><child><name>Only</name></child></root>"""
    val result = parser.parse<SingleComplexList>(xml)
    expect(result.children).toEqual([OnlyChild("Only")])
  }

  data class TextOnlyId(@XmlPath("") val value: String)
  data class ParentWithTextChild(
    @XmlPath("@requestId") val requestId: String,
    val id: TextOnlyId,
    @XmlPath("tag") val tags: List<String>
  )

  @Test fun `text-only element mapped to complex type`() {
    @Language("XML") val xml = """
      <root requestId="req-1">
        <id>ABC-123</id>
        <tag>a</tag>
      </root>
    """.trimIndent()
    val result = parser.parse<ParentWithTextChild>(xml)
    expect(result.requestId).toEqual("req-1")
    expect(result.id).toEqual(TextOnlyId("ABC-123"))
    expect(result.tags).toEqual(["a"])
  }

  data class AttrAndTextId(@XmlPath("") val value: String, @XmlPath("@scheme") val scheme: String?)
  data class ParentWithAttrChild(
    val id: AttrAndTextId,
    @XmlPath("tag") val tags: List<String>
  )

  @Test fun `element with text and attribute mapped to complex type`() {
    @Language("XML") val xml = """
      <root>
        <id scheme="ISO">XYZ-789</id>
        <tag>x</tag>
        <tag>y</tag>
      </root>
    """.trimIndent()
    val result = parser.parse<ParentWithAttrChild>(xml)
    expect(result.id).toEqual(AttrAndTextId("XYZ-789", "ISO"))
    expect(result.tags).toEqual(["x", "y"])
  }

  data class DeepNestedId(@XmlPath("") val value: String, @XmlPath("@type") val type: String? = null)
  data class InnerItem(val id: DeepNestedId, val description: String)
  data class OuterItem(@XmlPath("@id") val id: Int, val inner: InnerItem)
  data class DeepRoot(@XmlPath("root/item") val items: List<OuterItem>)

  @Test fun `deeply nested complex collections with text-only children`() {
    @Language("XML") val xml = """
      <root>
        <item id="1">
          <inner>
            <id type="primary">AAA</id>
            <description>First item</description>
          </inner>
        </item>
        <item id="2">
          <inner>
            <id>BBB</id>
            <description>Second item</description>
          </inner>
        </item>
      </root>
    """.trimIndent()
    val result = parser.parse<DeepRoot>(xml)
    expect(result.items).toEqual([
      OuterItem(1, InnerItem(DeepNestedId("AAA", "primary"), "First item")),
      OuterItem(2, InnerItem(DeepNestedId("BBB"), "Second item")),
    ])
  }

  data class SnakeProps(
    val myValue: String,
    // Relative paths locate descendant elements before reading their attributes.
    @XmlPath("my_value/@data_type") val dataType: String
  )

  @Test fun `key converter transforms element and attribute names`() {
    val snakeParser = XmlParser(keys = SnakeCase)
    @Language("XML") val xml = """
      <root>
        <my_value data_type="test">hello</my_value>
      </root>
    """.trimIndent()
    val result = snakeParser.parse<SnakeProps>(xml)
    expect(result.myValue).toEqual("hello")
    expect(result.dataType).toEqual("test")
  }

  data class CustomValueProps(
    val count: Int,
    val label: String
  )

  @Test fun `value converter transforms text content`() {
    val upperValuesParser = XmlParser(values = object : ValueConverter<Any?>() {
      override fun from(o: Any?): Any? = when (o) {
        is String -> o.uppercase()
        else -> o
      }
    })
    @Language("XML") val xml = """<root><count>5</count><label>hello</label></root>"""
    val result = upperValuesParser.parse<CustomValueProps>(xml)
    expect(result.count).toEqual(5)
    expect(result.label).toEqual("HELLO")
  }

  data class CombinedChild(val itemName: String, val description: String)

  @Test fun `both key and value converters together`() {
    val customParser = XmlParser(
      keys = SnakeCase,
      values = object : ValueConverter<Any?>() {
        override fun from(o: Any?): Any? = when (o) {
          is String -> o.reversed()
          else -> o
        }
      }
    )
    @Language("XML") val xml = """
      <root>
        <item_name>The Hobbit</item_name>
        <description>A classic</description>
      </root>
    """.trimIndent()
    val result = customParser.parse<CombinedChild>(xml)
    expect(result.itemName).toEqual("tibboH ehT")
    expect(result.description).toEqual("cissalc A")
  }

  data class Color(val r: Int, val g: Int, val b: Int)
  data class Paint(val name: String, val color: Color)

  @Test fun `value converter receives target type for type-specific conversion`() {
    val colorParser = XmlParser(values = object : ValueConverter<Any?>() {
      override fun from(o: Any?, type: KType?): Any? {
        if (o is String && type?.classifier == Color::class) {
          val parts = o.split(",").map { it.trim().toInt() }
          return Color(parts[0], parts[1], parts[2])
        }
        return o
      }
    })
    @Language("XML") val xml = """<root><name>sky</name><color>100,150,200</color></root>"""
    val result = colorParser.parse<Paint>(xml)
    expect(result.name).toEqual("sky")
    expect(result.color).toEqual(Color(100, 150, 200))
  }

  @Test fun `compound path matches inner element with attributes`() {
    data class City(@XmlPath("city/country/name") val country: String, @XmlPath("city/country/@code") val countryCode: String?)
    @Language("XML") val xml = """<root><city><country code="EE"><name>Estonia</name></country></city></root>"""
    val result = parser.parse<City>(xml)
    expect(result.country).toEqual("Estonia")
    expect(result.countryCode).toEqual("EE")
  }

  data class RegistrationItem(val id: String, @XmlPath("registrationCountry/code") val countryCode: String?)
  data class Document(@XmlPath("item") val items: List<RegistrationItem>)

  @Test fun `compound path in nested list`() {
    @Language("XML") val xml = """<doc><item><id>1</id><registrationCountry><code>EE</code></registrationCountry></item><item><id>2</id><registrationCountry><code>FI</code></registrationCountry></item></doc>"""
    val result = parser.parse<Document>(xml)
    expect(result.items).toEqual([RegistrationItem("1", "EE"), RegistrationItem("2", "FI")])
  }

  @Test fun `parsePathMap with filter`() {
    @Language("XML") val xml = """<root><name>Estonia</name><code>EE</code><population>1300000</population></root>"""
    val filtered = parser.parsePathMap(xml) { it.endsWith("/name") || it.endsWith("/code") }
    expect(filtered).toEqual(mapOf("/root/name" to "Estonia", "/root/code" to "EE"))
    expect(filtered.containsKey("/root/population")).toEqual(false)

    val all = parser.parsePathMap(xml)
    expect(all.containsKey("/root/population")).toEqual(true)
  }

  @Test fun `missing required attribute value`() {
    data class Item(@XmlPath("@id") val id: Int)
    expect { parser.parse<Item>("<root/>") }.toThrow<IllegalStateException>()
      .message.toEqual("@id is required")
  }

  @Test fun `missing required element value`() {
    data class Item(val id: Int)
    expect { parser.parse<Item>("<root><id/></root>") }.toThrow<IllegalStateException>()
      .message.toEqual("id is required")
  }

  @Test fun `missing required string value`() {
    data class Item(val name: String)
    expect { parser.parse<Item>("<root><name/></root>") }.toThrow<IllegalStateException>()
      .message.toEqual("name is required")
  }

  @Test fun `missing required string attribute`() {
    data class Item(@XmlPath("@id") val id: String)
    expect { parser.parse<Item>("<root/>") }.toThrow<IllegalStateException>()
      .message.toEqual("@id is required")
  }

  @Test fun `nullable value stays null when missing`() {
    data class Item(@XmlPath("@id") val id: Int?, val count: Int?)
    expect(parser.parse<Item>("<root><count/></root>")).toEqual(Item(null, null))
  }

  @Test fun `missing required node`() {
    data class Item(val id: Int, val name: String)
    expect { parser.parse<Item>("<root><id>1</id></root>") }.toThrow<IllegalArgumentException>()
      .message.toEqual("Cannot create Item from {id=1}: missing name")
  }

  data class WithNode(@XmlPath("name") val name: String, @XmlPath("data") val data: XmlNode?)

  @Test fun `node property parses as map`() {
    @Language("XML") val xml = """<root><name>test</name><data attr="a"><x>1</x><y>2</y></data></root>"""
    val result = parser.parse<WithNode>(xml)
    expect(result.name).toEqual("test")
    expect(result.data).toEqual(mapOf("@attr" to "a", "x" to "1", "y" to "2"))
  }

  data class WithPropertyFilter(
    @XmlPath("root/items/Property[@name=CompressionType]") val compressionType: String? = null,
    @XmlPath("root/items/Property[@name=MimeType]") val mimeType: String? = null
  )

  @Test fun `attribute predicate filters by attribute value`() {
    @Language("XML") val xml = """
      <root>
        <items>
          <Property name="MimeType">text/xml</Property>
          <Property name="CompressionType">application/gzip</Property>
        </items>
      </root>
    """.trimIndent()
    val result = parser.parse<WithPropertyFilter>(xml)
    expect(result.compressionType).toEqual("application/gzip")
    expect(result.mimeType).toEqual("text/xml")
  }

  @Test fun `attribute predicate returns null when missing`() {
    @Language("XML") val xml = """
      <root>
        <items>
          <Property name="MimeType">text/xml</Property>
        </items>
      </root>
    """.trimIndent()
    val result = parser.parse<WithPropertyFilter>(xml)
    expect(result.compressionType).toEqual(null)
    expect(result.mimeType).toEqual("text/xml")
  }

  @Test fun `parsePathMap with repeating elements and attributes`() {
    @Language("XML") val xml = """
      <root>
        <header>Title</header>
        <items>
          <item id="1"><name>A</name></item>
          <item id="2"><name>B</name></item>
        </items>
      </root>
    """.trimIndent()
    val result = parser.parsePathMap(xml)
    expect(result).toEqual(mapOf(
      "/root/header" to "Title",
      "/root/items/item/@id" to "1",
      "/root/items/item/name" to "A",
      "/root/items/item#2/@id" to "2",
      "/root/items/item#2/name" to "B"
    ))
  }
}
