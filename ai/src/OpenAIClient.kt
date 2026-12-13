package klite.ai

import klite.*
import klite.ai.AIClient.TokenUsage
import klite.http.HttpException
import klite.http.timeout
import klite.json.JsonHttpClient
import klite.json.JsonMapper
import klite.nodes.*
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpResponse
import java.time.Instant
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import kotlin.time.Duration.Companion.minutes

// https://platform.openai.com/docs/api-reference/making-requests
open class OpenAIClient(
  httpClient: HttpClient,
  baseUrl: String = Config.optional("OPENAI_URL", "https://api.openai.com/v1"),
  apiKey: String = Config["OPENAI_API_KEY"],
  val model: String = Config["OPENAI_MODEL"],
  val params: Node = emptyMap(),
  val store: Boolean = Config.optional("OPENAI_STORE_RESPONSES", baseUrl.contains("openai.com/").toString()).toBoolean()
): AIClient {
  private val auth = "Bearer $apiKey"
  private val json = JsonMapper(keys = SnakeCase, values = instantAsInt)
  private val http = JsonHttpClient(baseUrl, http = httpClient, json = json, maxLoggedLen = maxLoggedLen, logStart = true,
    reqModifier = { header("Authorization", auth).timeout(timeout) }, errorHandler = ::throwError)

  private val conversations = Cache<String, List<Any?>>(10.minutes, prolongOnAccess = true)

  /** OpenAI states why it rejected a request in `error.message`, which is what the user needs, not the whole error json */
  private fun throwError(response: HttpResponse<*>, body: String): Nothing =
    throw HttpException(StatusCode(response.statusCode()), json.errorMessageOrNull(body) ?: body)

  override fun query(input: String, vararg fileUrl: URI, prevResponseId: String?, params: Node): AIClient.Response =
    query(toInput(input, fileUrl), params, prevResponseId).toGenericResponse(params).also { it.usage?.let(TokenMetrics::record) }

  override fun stream(input: String, vararg fileUrl: URI, params: Node): Sequence<String> =
    http.postSSE<Node>("/responses", mapOf("model" to model, "store" to store, "input" to toInput(input, fileUrl), "stream" to true) +
      this.params + params).mapNotNull { node ->
      if (node.text("type") == "response.output_text.delta") node.text("delta") else null
    }

  private fun toInput(input: String, fileUrl: Array<out URI>): Any = if (fileUrl.isNotEmpty()) listOf(Input(listOf(
    Content(text = input, type = "input_text")
  ) + fileUrl.map { it.toOpenAIContent() })) else input

  private fun Any.toInputItems(): List<Any?> = when (this) {
    is String -> listOf(Input(listOf(Content(text = this, type = "input_text"))))
    is List<*> -> this
    else -> listOf(this)
  }

  /** Replay the whole previous output: messages become assistant input, other items (e.g. reasoning) are sent back as-is */
  private fun Response.toHistoryItems(): List<Any?> = output.mapNotNull {
    when {
      it.type == "message" -> Input(it.content.orEmpty().map { it.toInputContent() }, it.role ?: "assistant")
      // reasoning items without any replayable payload (e.g. no encrypted content requested) are useless
      it.type == "reasoning" && it.content.isNullOrEmpty() && it.summary.isNullOrEmpty() && it.encryptedContent == null -> null
      else -> it
    }
  }

  private fun Content.toInputContent() = if (type == "output_text") copy(type = "input_text") else this

  open fun query(input: Any /* String | List<Input | Output> */, params: Node = emptyMap(), prevResponseId: String? = null): Response {
    val history = prevResponseId?.takeIf { !store }?.let { conversations[it] }
    val requestInput = if (history == null) input else history + input.toInputItems()
    val response = http.post<Response>("/responses", mapOf("model" to model, "store" to store) + this.params + params +
      mapOf("previous_response_id" to prevResponseId.takeIf { store }, "input" to requestInput))
    if (!store) conversations[response.id] = requestInput.toInputItems() + response.toHistoryItems()
    return response
  }

  data class Input(val content: List<Content>, val role: String = "user")
  data class Output(val id: String, val type: String, val content: List<Content>? = null, val role: String? = null,
                    val summary: List<Content>? = null, val encryptedContent: String? = null)
  data class Content(val type: String, val text: String? = null, val imageUrl: URI? = null, val fileUrl: URI? = null,
                     val fileData: URI? = null, val filename: String? = null, val detail: String? = null)
  data class Response(val id: String, val createdAt: Instant, val status: String, val model: String, val output: List<Output>, val usage: Node? = null) {
    fun toGenericResponse(params: Node = emptyMap()) = AIClient.Response(id, status, model, output.first { it.type == "message" }.content?.first()?.text!!, usage?.let {
      TokenUsage(model, it.tokens("inputTokens"), it.tokens("outputTokens"),
        it.atOrNull("inputTokensDetails")?.childOrNull<Number>("cachedTokens")?.toLong() ?: 0,
        it.atOrNull("outputTokensDetails")?.childOrNull<Number>("reasoningTokens")?.toLong() ?: 0,
        params)
    })
  }
}

internal fun URI.toOpenAIContent(): OpenAIClient.Content = when {
  isImage -> OpenAIClient.Content(imageUrl = if (scheme == "file") File(path).toBase64Url() else this, type = "input_image")
  scheme == "http" || scheme == "https" -> OpenAIClient.Content(fileUrl = this, type = "input_file")
  else -> OpenAIClient.Content(fileData = if (scheme == "file") File(path).toBase64Url() else this, filename = fileName, type = "input_file")
}

/** The reason OpenAI gives for a rejected request (e.g. that its input exceeded the context window, or a parameter is invalid) */
internal fun JsonMapper.errorMessageOrNull(body: String): String? =
  runCatching { parse<Node>(body, typeOf<Node>()).atOrNull("error")?.textOrNull("message") }.getOrNull()?.takeIf(String::isNotBlank)

private val URI.fileName: String? get() = when (scheme) {
  "data" -> "file." + (mimeType?.substringAfter('/') ?: "bin")
  else -> path?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
}

internal val instantAsInt = object: ValueConverter<Any?>() {
  override fun to(o: Any?) = when (o) {
    is Instant -> o.epochSecond
    is Enum<*> -> o.name.lowercase()
    else -> o
  }
  override fun from(o: Any?, type: KType?) =
    if (o is String && type?.classifier == Instant::class) Instant.ofEpochMilli((o.toDouble() * 1000).toLong()) else o
}
