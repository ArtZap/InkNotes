package dev.inknotes.data

import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * One background thread, in order, like [java.util.concurrent.Executors.newSingleThreadExecutor],
 * but the thread ends after [idleSeconds] without work and comes back with the next task: a
 * notebook tab in the background keeps no threads.
 */
fun idleExecutor(name: String, idleSeconds: Long = 20, background: Boolean = false): ExecutorService =
    ThreadPoolExecutor(1, 1, idleSeconds, TimeUnit.SECONDS, LinkedBlockingQueue()) { r -> if (background) backgroundThread(name, r) else Thread(r, name) }
        .apply { allowCoreThreadTimeOut(true) }

/**
 * A thread for work nobody waits on (recognition, the search index, thumbnails) at Android's
 * background priority: the pen and the drawing of the page always go first. Java's priority
 * alone is not heard by Android's scheduler; the thread's nice value is.
 */
fun backgroundThread(name: String, r: Runnable, daemon: Boolean = false): Thread = Thread({
    runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
    r.run()
}, name).apply { isDaemon = daemon }
