package reversi.infrastructure.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class SessionsTest {
    @Test
    fun `storing a found box preserves its identity`() {
        val sessions = Sessions<Any>()
        val id = sessions.insert(SessionBox(Any()), 1000)
        val box = requireNotNull(sessions.find(id, 1001))
        sessions.store(id, box, 1002)
        assertSame(box, sessions.find(id, 1003))
    }

    @Test
    fun `replacing a full session does not evict another session`() {
        val sessions = Sessions<Any>()
        val firstId = sessions.insert(SessionBox(Any()), 0)
        val secondId = sessions.insert(SessionBox(Any()), 1)
        val firstBox = requireNotNull(sessions.find(firstId, 2))
        repeat(9_998) { sessions.insert(SessionBox(Any()), 3L + it) }
        sessions.store(firstId, firstBox, 20_000)
        assertEquals(10_000, sessions.size())
        assertNotNull(sessions.find(secondId, 20_001))
    }

    @Test
    fun `sessions expire after a day from their last use`() {
        val sessions = Sessions<Any>()
        val id = sessions.insert(SessionBox(Any()), 1000)
        assertNotNull(sessions.find(id, 1000 + DAY - 1))
        assertNull(sessions.find(id, 1000 + 2 * DAY - 1))
        assertEquals(0, sessions.size())
    }

    @Test
    fun `capacity eviction removes least recently used entry`() {
        val sessions = Sessions<Any>()
        val first = sessions.insert(SessionBox(Any()), 0)
        val second = sessions.insert(SessionBox(Any()), 1)
        assertNotEquals(first, second)
        repeat(9_998) { sessions.insert(SessionBox(Any()), 2L + it) }
        assertNotNull(sessions.find(first, 20_000))
        sessions.insert(SessionBox(Any()), 20_001)
        assertEquals(10_000, sessions.size())
        assertNotNull(sessions.find(first, 20_002))
        assertNull(sessions.find(second, 20_002))
    }

    private companion object {
        const val DAY = 86_400_000L
    }
}
