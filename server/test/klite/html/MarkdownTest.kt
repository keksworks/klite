package klite.html

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import org.junit.jupiter.api.Test

class MarkdownTest {
  @Test fun mdToHtml() {
    expect("# Pet passport".mdToHtml()).toEqual("<h1>Pet passport</h1>")
    expect("### Details\nplain **bold** and *italic* text".mdToHtml())
      .toEqual("<h3>Details</h3>plain <strong>bold</strong> and <em>italic</em> text")
    expect("***both*** and `code`".mdToHtml()).toEqual("<em><strong>both</strong></em> and `code`")
  }

  @Test fun `mdToHtml keeps line breaks`() {
    expect("one\ntwo\n\nthree".mdToHtml()).toEqual("one<br>two<br><br>three")
    expect("".mdToHtml()).toEqual("")
  }

  @Test fun `mdToHtml opens links in a new tab`() {
    expect("[clinic](https://pixit.vet/clinics?x=1&y=2) and [mail](mailto:info@pixit.vet)".mdToHtml())
      .toEqual("""<a href="https://pixit.vet/clinics?x=1&amp;y=2" target="_blank">clinic</a> and """ +
        """<a href="mailto:info@pixit.vet" target="_blank">mail</a>""")
  }

  @Test fun `mdToHtml escapes html and makes unsafe links plain text`() {
    expect("<script>alert(1)</script>".mdToHtml()).toEqual("&lt;script&gt;alert(1)&lt;/script&gt;")
    expect("[click](javascript:alert(1))".mdToHtml()).toEqual("click")
    expect("[click](data:text/html,<b>)".mdToHtml()).toEqual("click")
  }
}
