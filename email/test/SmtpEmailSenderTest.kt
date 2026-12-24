package klite.email

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.fluent.en_GB.toStartWith
import ch.tutteli.atrium.api.verbs.expect
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import klite.Config
import klite.Email
import klite.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import javax.mail.Session
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

class SmtpEmailSenderTest {
  init { Config.useEnvFile() }
  val session = mockk<Session>(relaxed = true)
  val sender = SmtpEmailSender(session = session)

  @Test fun defaultFrom() {
    val from = sender.defaultFrom
    expect(from.email.value).toEqual("klite@azib.net")
  }

  @Test fun `sender name is the translated title of the content language by default`() {
    val configuredName = System.clearProperty("MAIL_FROM_NAME")
    try {
      expect(sentFrom(EmailContent("en", "hello"))).toEqual(Named(Email("klite@azib.net"), "Klite Test"))
      expect(sentFrom(EmailContent("et", "hello"))).toEqual(Named(Email("klite@azib.net"), "Klite näidis"))
    } finally {
      Config["MAIL_FROM_NAME"] = configuredName
    }
  }

  @Test fun `configured sender name is used for all languages`() {
    expect(sentFrom(EmailContent("et", "hello"))).toEqual(sender.defaultFrom)
  }

  @Test fun `sender provided by content takes precedence`() {
    val custom = Named(Email("custom@azib.net"), "Custom")
    expect(sentFrom(object: EmailContent("et", "hello") { override val from get() = custom })).toEqual(custom)
  }

  private fun sentFrom(content: EmailContent): Named {
    val session = mockk<Session>(relaxed = true)
    SmtpEmailSender(session = session).send(email, content)
    val message = slot<MimeMessage>()
    val toAddress = InternetAddress(email.value)
    verify { session.getTransport(toAddress).sendMessage(capture(message), [toAddress]) }
    return message.captured.from.first().toNamed()
  }

  @Test fun `send plain text`() = runTest {
    sender.send(email, subject = "Subject", body = "Body")
    val message = slot<MimeMessage>()
    val toAddress = InternetAddress(email.value)
    verify { session.getTransport(toAddress).sendMessage(capture(message), [toAddress]) }
    expect(message.captured.from.first().toNamed()).toEqual(sender.defaultFrom)
    expect(message.captured.subject).toEqual("Subject")
    expect(message.captured.contentType).toEqual("text/plain; charset=UTF-8")
    expect(message.captured.content).toEqual("Body")
  }

  @Test fun `send html`() = runTest {
    sender.send(email, subject = "Subject", body = "<Body>", bodyMimeType = MimeTypes.html)
    val message = slot<MimeMessage>()
    val toAddress = InternetAddress(email.value)
    verify { session.getTransport(toAddress).sendMessage(capture(message), [toAddress]) }
    expect(message.captured.contentType).toEqual("text/html; charset=UTF-8")
    expect(message.captured.content).toEqual("<Body>")
  }

  @Test fun `send with headers`() = runTest {
    val content = EmailContent("en", "hello", headers = mapOf("In-Reply-To" to "<1@example.com>", "References" to "<1@example.com>"))
    sender.send(email, content)
    val message = slot<MimeMessage>()
    val toAddress = InternetAddress(email.value)
    verify { session.getTransport(toAddress).sendMessage(capture(message), [toAddress]) }
    expect(message.captured.getHeader("In-Reply-To")[0]).toEqual("<1@example.com>")
    expect(message.captured.getHeader("References")[0]).toEqual("<1@example.com>")
  }

  @Test fun `send with attachment`() = runTest {
    sender.send(email, subject = "Subject", body = "Body", attachments = mapOf("hello.pdf" to ByteArray(0)))
    val message = slot<MimeMessage>()
    val toAddress = InternetAddress(email.value)
    verify { session.getTransport(toAddress).sendMessage(capture(message), [toAddress]) }
    expect(message.captured.from.size).toEqual(1)
    expect(message.captured.subject).toEqual("Subject")
    expect(message.captured.getHeader("Content-Type")[0]).toStartWith("multipart/mixed")
    val multipart = (message.captured.content as MimeMultipart)
    expect(multipart.getBodyPart(0).contentType).toEqual("text/plain; charset=UTF-8")
    expect(multipart.getBodyPart(0).content).toEqual("Body")
    expect(multipart.getBodyPart(1).contentType).toEqual("application/pdf; name=hello.pdf")
  }
}
