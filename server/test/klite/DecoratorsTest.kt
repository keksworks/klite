package klite

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.fluent.en_GB.toThrow
import ch.tutteli.atrium.api.verbs.expect
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.io.IOException

class DecoratorsTest {
  val exchange = mockk<HttpExchange>()
  val handler = mockk<Handler>().also {
    coEvery { exchange.it() } returns "Result"
  }

  @Test fun before() {
    val before = mockk<Before>(relaxed = true)
    val wrapped = before.toDecorator().wrap(handler)
    expect(runBlocking { wrapped(exchange) }).toEqual("Result")
    coVerify { before.before(exchange) }
  }

  @Test fun `consecutive before handlers run in order without growing the stack`() {
    val events = mutableListOf<String>()
    fun before(name: String) = Before { events += name }.toDecorator()
    val around: Decorator = { ex, h -> events += "around"; h(ex) }
    val stackDepth: Handler = { Throwable().stackTrace.size }

    val depth = listOf(before("1"), around, before("2")).wrap(stackDepth)(exchange)
    events.clear()
    expect(listOf(before("1"), around, before("2"), before("3"), before("4")).wrap(stackDepth)(exchange)).toEqual(depth)
    expect(events).toEqual(mutableListOf("1", "around", "2", "3", "4"))
  }

  @Test fun after() {
    val after = mockk<After>(relaxed = true)
    val wrapped = after.toDecorator().wrap(handler)
    expect(runBlocking { wrapped(exchange) }).toEqual("Result")
    coVerify { after.after(exchange, null) }
  }

  @Test fun `after with exception`() {
    val after = mockk<After>(relaxed = true)
    coEvery { handler(exchange) } throws IOException()
    val wrapped = after.toDecorator().wrap(handler)
    expect { runBlocking { wrapped(exchange) }}.toThrow<IOException>()
    coVerify { after.after(exchange, any<IOException>()) }
  }

  @Test fun around() {
    val around1: Decorator = { ex, h -> "<<${h(ex)}>>" }
    val around2: Decorator = { ex, h -> "[[${h(ex)}]]" }
    val wrapped = listOf(around1, around2).wrap(handler)
    expect(runBlocking { wrapped(exchange) }).toEqual("<<[[Result]]>>")
  }
}
