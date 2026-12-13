package klite.ai

import ch.tutteli.atrium.api.fluent.en_GB.notToContain
import ch.tutteli.atrium.api.fluent.en_GB.toContain
import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import com.sun.net.httpserver.HttpServer
import klite.SnakeCase
import klite.base64Encode
import klite.json.JsonMapper
import klite.json.parse
import klite.nodes.Node
import org.junit.jupiter.api.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.time.Instant

class OpenAIClientTest {
  @Test fun `usage is passed to the text response`() {
    val json = """{"input_tokens":1152,"input_tokens_details":{"cache_write_tokens":1149,"cached_tokens":5},
      "output_tokens":251,"output_tokens_details":{"reasoning_tokens":146},"total_tokens":1403}"""
    val usage = JsonMapper(keys = SnakeCase).parse<Node>(json)
    val output = OpenAIClient.Output("o1", "message", listOf(OpenAIClient.Content("output_text", "hi")))
    val response = OpenAIClient.Response("r1", Instant.now(), "completed", "gpt-5", listOf(output), usage)

    expect(response.toGenericResponse())
      .toEqual(AIClient.Response("r1", "completed", "gpt-5", "hi", AIClient.TokenUsage("gpt-5", 1152, 251, 5, 146)))
  }

  @Test fun `usage without token details defaults them to zero`() {
    val usage = JsonMapper(keys = SnakeCase).parse<Node>("""{"input_tokens":10,"output_tokens":20}""")
    val output = OpenAIClient.Output("o1", "message", listOf(OpenAIClient.Content("output_text", "hi")))
    val response = OpenAIClient.Response("r1", Instant.now(), "completed", "gpt-5", listOf(output), usage)

    expect(response.toGenericResponse().usage).toEqual(AIClient.TokenUsage("gpt-5", 10, 20))
  }

  @Test fun `text response has no usage when it is absent`() {
    val output = OpenAIClient.Output("o1", "message", listOf(OpenAIClient.Content("output_text", "hi")))
    val response = OpenAIClient.Response("r1", Instant.now(), "completed", "gpt-5", listOf(output))

    expect(response.toGenericResponse().usage).toEqual(null)
  }

  @Test fun `created at is parsed from fractional epoch seconds returned by Mistral`() {
    val json = """{"id":"r1","created_at":1795618693.0,"status":"completed","model":"deepseek","output":[]}"""

    expect(JsonMapper(keys = SnakeCase, values = instantAsInt).parse<OpenAIClient.Response>(json).createdAt).toEqual(Instant.ofEpochSecond(1795618693))
  }

  @Test fun `remote document is referenced by url`() {
    val url = URI("https://files.pixit.vet/p1/visit/report.pdf")

    // OpenAI rejects filename together with file_url as mutually exclusive parameters
    expect(url.toOpenAIContent()).toEqual(OpenAIClient.Content(type = "input_file", fileUrl = url))
  }

  @Test fun `remote image is referenced by url`() {
    val url = URI("https://files.pixit.vet/p1/vaccination/scan.jpg")

    expect(url.toOpenAIContent()).toEqual(OpenAIClient.Content(type = "input_image", imageUrl = url))
  }

  @Test fun `local document is inlined as base64 data`() {
    val file = File.createTempFile("report", ".pdf").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    val content = file.toURI().toOpenAIContent()

    expect(content).toEqual(OpenAIClient.Content(type = "input_file", fileData = URI("data:application/pdf;base64,${file.readBytes().base64Encode()}"), filename = file.name))
  }

  @Test fun `local image is inlined as base64 data`() {
    val file = File.createTempFile("scan", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    val content = file.toURI().toOpenAIContent()

    expect(content).toEqual(OpenAIClient.Content(type = "input_image", imageUrl = URI("data:image/jpeg;base64,${file.readBytes().base64Encode()}")))
  }

  @Test fun `data url document is inlined as is`() {
    val data = URI("data:application/pdf;base64,AAAA")
    expect(data.toOpenAIContent()).toEqual(OpenAIClient.Content(type = "input_file", fileData = data, filename = "file.pdf"))
  }

  @Test fun `error message is taken from a rejected request`() {
    val body = """{"error":{"message":"Your input exceeds the context window of this model.","type":"invalid_request_error",
      "param":"input","code":"context_length_exceeded"}}"""

    expect(JsonMapper().errorMessageOrNull(body)).toEqual("Your input exceeds the context window of this model.")
  }

  @Test fun `error message is absent for a body that is not an error json`() {
    expect(JsonMapper().errorMessageOrNull("Bad Gateway")).toEqual(null)
  }

  @Test fun `response storing defaults to the provider`() {
    expect(OpenAIClient(HttpClient.newHttpClient(), baseUrl = "https://api.openai.com/v1", apiKey = "key", model = "gpt").store)
      .toEqual(true)
    expect(OpenAIClient(HttpClient.newHttpClient(), baseUrl = "https://inference.hetzner.com/v1", apiKey = "key", model = "gpt").store)
      .toEqual(false)
  }

  @Test fun `previous input and output are replayed when responses are not stored`() {
    CapturingServer().use { server ->
      val client = OpenAIClient(HttpClient.newHttpClient(), baseUrl = server.url, apiKey = "key", model = "gpt", store = false)
      client.query("first")
      client.query("second", prevResponseId = "r1")

      val request = server.requests[1]
      expect(request).notToContain("previous_response_id")
      expect(request).toContain("\"store\":false")
      expect(request).toContain("\"text\":\"first\"")
      expect(request).toContain("\"text\":\"ok\"")
      expect(request).toContain("\"text\":\"second\"")
      expect(request).toContain("\"role\":\"assistant\"")
      expect(request.indexOf("\"first\"") < request.indexOf("\"ok\"")).toEqual(true)
      expect(request.indexOf("\"ok\"") < request.indexOf("\"second\"")).toEqual(true)
    }
  }

  @Test fun `replayed output text is converted into an accepted input type`() {
    CapturingServer().use { server ->
      val client = OpenAIClient(HttpClient.newHttpClient(), baseUrl = server.url, apiKey = "key", model = "gpt", store = false)
      client.query("first")
      client.query("second", prevResponseId = "r1")

      val request = server.requests[1]
      expect(request).toContain("\"text\":\"ok\",\"type\":\"input_text\"")
      expect(request).notToContain("output_text")
    }
  }

  @Test fun `previous files are replayed when responses are not stored`() {
    CapturingServer().use { server ->
      val client = OpenAIClient(HttpClient.newHttpClient(), baseUrl = server.url, apiKey = "key", model = "gpt", store = false)
      client.query("first", URI("data:application/pdf;base64,AAAA"))
      client.query("Try again", prevResponseId = "r1")

      expect(server.requests[1]).toContain("\"file_data\":\"data:application/pdf;base64,AAAA\"")
    }
  }

  @Test fun `whole previous output including reasoning is replayed when responses are not stored`() {
    val output = """[
      {"id":"rs1","type":"reasoning","content":[{"type":"reasoning_text","text":"thinking"}]},
      {"id":"rs2","type":"reasoning","summary":[{"type":"summary_text","text":"summary"}],"encrypted_content":"secret"},
      {"id":"o1","type":"message","role":"assistant","content":[{"type":"output_text","text":"ok"}]}
    ]"""
    CapturingServer(output).use { server ->
      val client = OpenAIClient(HttpClient.newHttpClient(), baseUrl = server.url, apiKey = "key", model = "gpt", store = false)
      client.query("first")
      client.query("second", prevResponseId = "r1")

      val request = server.requests[1]
      expect(request).toContain("\"text\":\"thinking\"")
      expect(request).toContain("\"text\":\"summary\"")
      expect(request).toContain("\"encrypted_content\":\"secret\"")
      expect(request).toContain("\"text\":\"ok\"")
    }
  }

  @Test fun `previous response id is sent when responses are stored`() {
    CapturingServer().use { server ->
      val client = OpenAIClient(HttpClient.newHttpClient(), baseUrl = server.url, apiKey = "key", model = "gpt", store = true)
      client.query("first")
      client.query("second", prevResponseId = "r1")

      expect(server.requests[1]).toContain("\"previous_response_id\":\"r1\"")
      expect(server.requests[1]).toContain("\"store\":true")
    }
  }
}

private class CapturingServer(private val output: String = """[
  {"id":"o1","type":"message","content":[{"type":"output_text","text":"ok"}]}
]"""): AutoCloseable {
  val requests = mutableListOf<String>()
  private val http = HttpServer.create(InetSocketAddress(0), 0)
  val url get() = "http://localhost:${http.address.port}"

  init {
    http.createContext("/") { exchange ->
      requests += exchange.requestBody.readBytes().decodeToString()
      val body = """{"id":"r${requests.size}","created_at":0,"status":"completed","model":"gpt","output":$output}""".toByteArray()
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }
    http.start()
  }

  override fun close() = http.stop(0)
}
