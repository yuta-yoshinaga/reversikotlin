package reversi.infrastructure.web

/** Tracks requests that have entered the application and waits for them to finish. */
internal class InFlightRequests {
    private val lock =
        java.util.concurrent.locks
            .ReentrantLock()
    private val empty = lock.newCondition()
    private var count = 0

    /** Marks one request as active. */
    fun begin() {
        lock.lock()
        try {
            count++
        } finally {
            lock.unlock()
        }
    }

    /** Marks one request as complete and wakes shutdown waiters when none remain. */
    fun finish() {
        lock.lock()
        try {
            count--
            if (count == 0) empty.signalAll()
        } finally {
            lock.unlock()
        }
    }

    /** Waits for active requests to finish, up to the given duration in milliseconds. */
    fun awaitZero(timeoutMillis: Long) {
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000
        lock.lock()
        try {
            while (count > 0) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) return
                try {
                    empty.awaitNanos(remaining)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        } finally {
            lock.unlock()
        }
    }
}
