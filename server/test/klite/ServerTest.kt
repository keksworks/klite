package klite

import ch.tutteli.atrium.api.fluent.en_GB.*
import ch.tutteli.atrium.api.verbs.expect
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import klite.sse.startEventStream
import java.lang.Thread.sleep
import java.lang.Thread.startVirtualThread
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import kotlin.random.Random

class ServerTest {
  @Test fun `bind server to any available port`() {
    val server = Server(listen = InetSocketAddress(0))
    try {
      server.start(gracefulStopDelaySec = -1)
      expect(server.address.port).toBeGreaterThan(0)
    } finally {
      server.stop(0)
    }
  }

  @Test fun `bind server to custom port`() {
    val port = Random.nextInt(1024, 65535) + 1
    val server = Server(listen = InetSocketAddress(port))
    try {
      server.start(gracefulStopDelaySec = -1)
      expect(server.address.port).toEqual(port)
    } finally {
      server.stop(0)
    }
  }

  val server = Server()

  @Test fun `expose bound address if server is started`() {
    expect(server.listen.port).toEqual(8080)
    expect { server.address.port }.toThrow<IllegalStateException>().message.toEqual("Server not started")
  }

  @Test fun `use Extension`() {
    var installed = false
    val extension = object: Extension {
      override fun install(server: Server) {
        installed = true
      }
    }
    server.use(extension)
    expect(installed).toEqual(true)
  }

  @Test fun `use Runnable`() {
    val extension = mockk<Runnable>(relaxUnitFun = true)
    server.use(extension)
    verify { extension.run() }
  }

  @Test fun `use BodyRenderer & BodyParser`() {
    val body = TextBody()
    server.use(body)
    expect(server.renderers).toContain(body)
    expect(server.parsers).toContain(body)
  }

  @Test fun `stop handlers run before and after HTTP shutdown`() {
    val events = mutableListOf<String>()
    val server = Server(listen = InetSocketAddress(0))
    server.beforeStop { events += "beforeStop" }
    server.onStop { events += "onStop" }
    server.start(gracefulStopDelaySec = -1)
    server.stop(0)
    expect(events).toEqual(["beforeStop", "onStop"])
  }

  @Test fun `stop waits for regular requests, then interrupts event streams before running stop handlers`() {
    val events: MutableList<String> = CopyOnWriteArrayList()
    val started = CountDownLatch(2)
    val errors = mockk<ErrorHandler>()
    val server = Server(listen = InetSocketAddress(0), errors = errors)
    server.context("/api") {
      get("/regular") {
        started.countDown()
        sleep(300)
        events += "regular finished"
      }
      get("/stream") {
        startEventStream().flush()
        started.countDown()
        try { sleep(60_000) } finally {
          sleep(100)
          events += "stream interrupted"
        }
      }
    }
    server.onStop { events += "onStop" }
    server.start(gracefulStopDelaySec = -1)
    ["regular", "stream"].forEach { path ->
      startVirtualThread { runCatching { URI("http://localhost:${server.address.port}/api/$path").toURL().readText() } }
    }
    expect(started.await(5, SECONDS)).toEqual(true)

    server.stop(1)
    expect(events).toEqual(["regular finished", "stream interrupted", "onStop"])
    verify(exactly = 0) { errors.handle(any(), any()) }
  }
}
