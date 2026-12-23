package klite

import java.lang.reflect.Modifier.isStatic

@JvmInline value class StatusCode(val value: Int) {
  companion {
    val OK = StatusCode(200)
    val Created = StatusCode(201)
    val Accepted = StatusCode(202)
    val NoContent = StatusCode(204)
    val Moved = StatusCode(301)
    val Found = StatusCode(302)
    val SeeOther = StatusCode(303)
    val NotModified = StatusCode(304)
    val TemporaryRedirect = StatusCode(307)
    val PermanentRedirect = StatusCode(308)
    val BadRequest = StatusCode(400)
    val Unauthorized = StatusCode(401)
    val Forbidden = StatusCode(403)
    val NotFound = StatusCode(404)
    val MethodNotAllowed = StatusCode(405)
    val NotAcceptable = StatusCode(406)
    val Timeout = StatusCode(408)
    val Conflict = StatusCode(409)
    val Gone = StatusCode(410)
    val PreconditionFailed = StatusCode(412)
    val PayloadTooLarge = StatusCode(413)
    val UnsupportedMediaType = StatusCode(415)
    val UnprocessableEntity = StatusCode(422)
    val Locked = StatusCode(423)
    val TooEarly = StatusCode(425)
    val TooManyRequests = StatusCode(429)
    val InternalServerError = StatusCode(500)
    val NotImplemented = StatusCode(501)
    val BadGateway = StatusCode(502)
    val ServiceUnavailable = StatusCode(503)
    val GatewayTimeout = StatusCode(504)
    val InsufficientStorage = StatusCode(507)

    private val reasons: Map<StatusCode, String> by lazy {
      StatusCode::class.java.declaredFields.filter { isStatic(it.modifiers) && it.type == Int::class.java }.associate {
        StatusCode(it.getInt(null)) to it.name.replace("[A-Z]".toRegex(), " $0").trim()
      } + (OK to "OK")
    }
  }

  val reason get() = reasons[this]
  val bodyAllowed get() = this != NoContent && this != NotModified
  val isError get() = value >= BadRequest.value
  /** 4xx means the request itself is wrong (malformed, unauthorized, rate limited), so retrying it won't help */
  val isClientError get() = value in BadRequest.value until InternalServerError.value
  override fun toString() = value.toString()
}
