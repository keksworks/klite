package klite.html

private val mdHeading = Regex("^(#{1,6})\\s+(.+)$")
private val mdBold = Regex("""\*\*([^*]+)\*\*""")
private val mdItalic = Regex("""\*([^*]+)\*""")
private val mdLink = Regex("""\[([^]]+)]\(((?:[^()\s]|\([^()\s]*\))+)\)""")
private val safeLink = Regex("""(?i)^(https?://|mailto:|/|#)""")

/** Renders basic Markdown of model answers: headings, bold/italic text, line breaks and links that open in a new tab.
 *  Everything else, including any html in the text, is escaped. */
fun String.mdToHtml() = lines().joinToString("") { line ->
  val heading = mdHeading.matchEntire(line)
  if (heading == null) line.inlineMdToHtml() + "<br>"
  else "<h${heading.groupValues[1].length}>${heading.groupValues[2].inlineMdToHtml()}</h${heading.groupValues[1].length}>"
}.removeSuffix("<br>")

private fun String.inlineMdToHtml() = escapeHtml()
  .replace(mdBold, "<strong>\$1</strong>")
  .replace(mdItalic, "<em>\$1</em>")
  .replace(mdLink) { link ->
    val (text, url) = link.destructured
    if (safeLink.containsMatchIn(url)) """<a href="$url" target="_blank">$text</a>""" else text
  }
