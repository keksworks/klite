package klite

typealias Handler = HttpExchange.() -> Any?
typealias Decorator = (exchange: HttpExchange, handler: Handler) -> Any?

fun Decorator.wrap(handler: Handler): Handler {
  if (this is BeforeDecorator) return if (handler is BeforeHandler) BeforeHandler([before] + handler.befores, handler.handler) else BeforeHandler([before], handler)
  return { invoke(this, handler) }
}
fun List<Decorator>.wrap(handler: Handler) = foldRight(handler) { d, h -> d.wrap(h) }

fun interface Before {
  fun before(exchange: HttpExchange)
}

fun Before.toDecorator(): Decorator = BeforeDecorator(this)

private class BeforeDecorator(val before: Before): Decorator {
  override fun invoke(exchange: HttpExchange, handler: Handler) = wrap(handler)(exchange)
}

private class BeforeHandler(val befores: List<Before>, val handler: Handler): (HttpExchange) -> Any? {
  override fun invoke(exchange: HttpExchange): Any? {
    befores.forEach { it.before(exchange) }
    return handler(exchange)
  }
}

fun interface After {
  fun after(exchange: HttpExchange, error: Throwable?)
}

fun After.toDecorator(): Decorator = { ex, handler ->
  var error: Throwable? = null
  try { handler(ex) }
  catch (e: Throwable) { error = e; throw e }
  finally { after(ex, error) }
}

fun Registry.requireAllDecorators() =
  requireAll<Before>().map { it.toDecorator() } + requireAll() + requireAll<After>().map { it.toDecorator() }
