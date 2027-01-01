package reversi.infrastructure.web

import kotlinx.coroutines.sync.Mutex
import java.security.SecureRandom

/** A game and its per-session request lock. */
class SessionBox<G : Any>(
    /** Game state stored in this session. */
    val game: G,
    /** Serializes requests that update this session. */
    val mutex: Mutex = Mutex(),
)

/** Stores active sessions with an idle lifetime and bounded capacity. */
class Sessions<G : Any> {
    private data class Entry<G : Any>(
        val box: SessionBox<G>,
        var lastUsed: Long,
    )

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry<G>>()

    /** Finds and refreshes a live session. */
    fun find(
        id: String,
        nowMillis: Long,
    ): SessionBox<G>? =
        synchronized(lock) {
            val entry = entries[id] ?: return@synchronized null
            if (nowMillis - entry.lastUsed >= DAY) {
                entries.remove(id)
                null
            } else {
                entry.lastUsed = nowMillis
                entry.box
            }
        }

    /** Creates a session with a cryptographically random identifier. */
    fun insert(
        box: SessionBox<G>,
        nowMillis: Long,
    ): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        val id = bytes.joinToString("") { "%02x".format(it) }
        store(id, box, nowMillis)
        return id
    }

    /** Stores a session, evicting the least recently used entry at capacity. */
    fun store(
        id: String,
        box: SessionBox<G>,
        nowMillis: Long,
    ) = synchronized(lock) {
        entries.entries.removeIf { nowMillis - it.value.lastUsed >= DAY }
        if (id !in entries && entries.size >= LIMIT) {
            entries.entries
                .minByOrNull { it.value.lastUsed }
                ?.key
                ?.let(entries::remove)
        }
        entries[id] = Entry(box, nowMillis)
    }

    /** Returns the current number of stored sessions. */
    fun size(): Int = synchronized(lock) { entries.size }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
        const val LIMIT = 10_000
        val random = SecureRandom()
    }
}
