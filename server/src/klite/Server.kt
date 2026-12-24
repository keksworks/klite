package klite

import com.sun.net.httpserver.HttpServer
import klite.RequestMethod.GET
import klite.StatusCode.NoContent
import klite.StatusCode.NotFound
import klite.StatusCode.OK
import java.lang.Runtime.getRuntime
import java.lang.System.nanoTime
import java.lang.Thread.currentThread
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

val Config.port: Int get() = optional("PORT", "8080").toInt()
val Config.shutdownTimeoutSec: Int get() = optional("SHUTDOWN_TIMEOUT_SEC", "5").toInt()

class Server(
  val listen: InetSocketAddress = InetSocketAddress(Config.port),
  val workerPool: ExecutorService = Executors.newVirtualThreadPerTaskExecutor(),
  registry: MutableRegistry = DependencyInjectingRegistry().apply {
    register<RequestLogger>()
    register<TextBody>()
    register<FormUrlEncodedParser>()
    register<FormDataParser>()
  },
  val requestIdGenerator: RequestIdGenerator = registry.require(),
  val errors: ErrorHandler = registry.require(),
  decorators: List<Decorator> = registry.requireAllDecorators(),
  val sessionStore: SessionStore? = registry.optional(),
  val notFoundHandler: Handler = { ErrorResponse(NotFound, path) },
  pathParamRegexer: PathParamRegexer = registry.require(),
  private val httpExchangeCreator: (OriginalHttpExchange, RouterConfig, SessionStore?, String) -> HttpExchange = ::HttpExchange,
): RouterConfig(registry, pathParamRegexer, decorators, registry.requireAll(), registry.requireAll()) {
  private val log = logger()

  init {
    registry.register(requestIdGenerator)
    currentThread().run { name = requestIdGenerator.prefix + "/" + name }
    val kliteVersion = javaClass.`package`.implementationVersion ?: "dev"
    log.info("klite ${kliteVersion}, config " + Config.active)
    Config.optional("NUM_WORKERS")?.let { log.warn("NUM_WORKERS is deprecated and has no effect on virtual threads") }
  }

  private val http = HttpServer.create().apply { executor = workerPool }
  private val requestsActive = AtomicInteger().also { Metrics.register("http_server_requests_active") { it.get() } }
  private val requestMetrics = RequestMetrics()

  val address: InetSocketAddress get() = http.address ?: error("Server not started")

  fun start(gracefulStopDelaySec: Int = Config.shutdownTimeoutSec, socketBacklog: Int = 2048) {
    http.bind(listen, socketBacklog)
    log.info("Listening on http://${if (address.address.isAnyLocalAddress) "localhost" else address.hostString}:${address.port}")
    http.start()
    if (gracefulStopDelaySec >= 0) getRuntime().addShutdownHook(thread(start = false) { stop(gracefulStopDelaySec) })
  }

  private val beforeStopHandlers = mutableListOf<Runnable>()
  fun beforeStop(handler: Runnable) { beforeStopHandlers += handler }

  private val onStopHandlers = mutableListOf<Runnable>()
  fun onStop(handler: Runnable) { onStopHandlers += handler }

  fun stop(delaySec: Int = Config.shutdownTimeoutSec) {
    log.info("Stopping gracefully, active requests: ${requestsActive.get()}, waiting up to $delaySec sec")
    beforeStopHandlers.reversed().forEach { it.run() }
    http.stop(delaySec)
    workerPool.shutdownNow()
    if (!workerPool.awaitTermination(1, SECONDS)) log.warn("Some requests did not stop after being interrupted")
    onStopHandlers.reversed().forEach { it.run() }
  }

  /** Adds a new router context. When handing a request, the longest matching router context is chosen */
  fun context(prefix: String, block: Router.() -> Unit = {}) =
    Router(prefix, registry, pathParamRegexer, decorators, renderers, parsers).also { router ->
      val notFoundRoute = NotFoundRoute(prefix, notFoundHandler)
      addContext(prefix, router) {
        val r = router.route(this)
        runHandler(this, prefix, r?.first ?: notFoundRoute, r?.second ?: PathParams.EMPTY)
      }
      router.block()
      notFoundRoute.decoratedHandler = router.decorators.wrap(notFoundHandler)
    }

  fun assets(prefix: String, handler: AssetsHandler) {
    val route = Route(GET, prefix.toRegex(), handler::class.annotations, handler = handler, originalPath = prefix).apply { decoratedHandler = decorators.wrap(handler) }
    addContext(prefix, this) { runHandler(this, "", route, PathParams.EMPTY) }
  }

  private fun addContext(prefix: String, config: RouterConfig, handler: HttpExchange.() -> Unit) {
    http.createContext(prefix) { ex ->
      val requestId = requestIdGenerator(ex.requestHeaders)
      currentThread().name = requestId
      httpExchangeCreator(ex, config, sessionStore, requestId).handler()
    }
  }

  private fun runHandler(exchange: HttpExchange, prefix: String, route: Route, pathParams: PathParams) {
    val start = nanoTime()
    try {
      requestsActive.incrementAndGet()
      exchange.route = route
      exchange.pathParams = pathParams
      val result = route.decoratedHandler.invoke(exchange)
      if (!exchange.isResponseStarted) exchange.handle(result)
      else if (result != null && result != Unit) log.warn("Response already started, cannot render $result")
    } catch (ignore: BodyNotAllowedException) {
    } catch (e: Throwable) {
      if (!workerPool.isShutdown || e !is InterruptedException || !exchange.isEventStream) handleError(exchange, e)
    } finally {
      exchange.close()
      requestsActive.decrementAndGet()
      requestMetrics.record(exchange, prefix, route, nanoTime() - start)
    }
  }

  private fun HttpExchange.handle(result: Any?) = when (result) {
    Unit -> send(NoContent)
    is StatusCode -> send(result)
    is ErrorResponse -> render(result.status, result)
    else -> render(OK, result)
  }

  private fun handleError(exchange: HttpExchange, e: Throwable) = try {
    errors.handle(exchange, e)
  } catch (ignore: BodyNotAllowedException) {
  } catch (e2: Throwable) {
    log.error("While handling $e", e2)
  }
}

interface Extension {
  fun install(server: Server) {}
  fun install(config: RouterConfig) {
    if (config is Server) install(config)
    else error("${this::class} needs to be used at the Server level, move it out of context call")
  }
}
