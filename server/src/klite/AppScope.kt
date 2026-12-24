package klite

import java.lang.Thread.currentThread
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future

object AppScope {
  private val executor = Executors.newVirtualThreadPerTaskExecutor()
  private val log = logger()

  var contextCopier: () -> Runnable = { Runnable {} }

  fun <T> async(threadNameSuffix: String = "+async", task: Callable<T>): Future<T> {
    val threadName = currentThread().name
    val context = contextCopier()
    return executor.submit(Callable {
      currentThread().name = "$threadName$threadNameSuffix"
      try {
        context.run()
        task.call()
      } catch (e: Exception) {
        log.error("Async task failed", e)
        throw e
      }
    })
  }
}
