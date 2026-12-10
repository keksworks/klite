package klite.html

import org.intellij.lang.annotations.Language

// Simple helpers for outputting server-side HTML as Kotlin template strings

@Language("html")
fun <T> Iterable<T>.each(transform: (IndexedValue<T>) -> String) = withIndex().joinToString(separator = "", transform = transform)

fun String.escapeHtml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
fun String.lnToBr() = replace("\r\n", "\n").replace("\n", "<br>")
fun String.escapeJs() = replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"").replace("`", "\\`").replace("$", "\\$").replace("<", "\\u003c")

/** Usage: """${+dataToBeEscaped}""" */
operator fun Any?.unaryPlus() = this?.toString()?.escapeHtml() ?: ""
