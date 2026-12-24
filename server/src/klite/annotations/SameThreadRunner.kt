package klite.annotations

import java.util.concurrent.LinkedBlockingQueue
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.Continuation
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.startCoroutine

class SameThreadRunner: AbstractCoroutineContextElement(ContinuationInterceptor.Key), ContinuationInterceptor {
  private val queue = LinkedBlockingQueue<() -> Unit>()
  @Volatile private var finished = false

  override fun <T> interceptContinuation(continuation: Continuation<T>) = Continuation(continuation.context) {
    queue.put { continuation.resumeWith(it) }
    if (finished) runQueued()
  }

  private fun runQueued() {
    while (true) (queue.poll() ?: break)()
  }

  fun run(block: suspend () -> Any?): Any? {
    var result: Result<Any?>? = null
    block.startCoroutine(Continuation(this) { result = it })
    while (result == null) queue.take()()
    finished = true
    runQueued()
    return result.getOrThrow()
  }
}
