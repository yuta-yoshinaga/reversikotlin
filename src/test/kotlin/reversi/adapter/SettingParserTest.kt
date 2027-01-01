package reversi.adapter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SettingParserTest {
    @Test
    fun parsesKnownFieldsAndIgnoresPageOnlyFields() {
        val setting =
            assertNotNull(parseSetting("""{"Mode":1,"GameSpd":2,"MasuCnt":6,"EndInterVal":-8,"EndDrawInterVal":999,"Theme":"x"}"""))
        assertEquals(1, setting.mode.number)
        assertEquals(2, setting.speed.number)
        assertEquals(6, setting.boardSize)
        assertEquals(-8, setting.endInterval)
    }

    @Test
    fun rejectsInvalidTypesRangesAndDeepNesting() {
        listOf(
            "null",
            "[]",
            "1",
            "{}x",
            "{",
            "{Mode:1}",
            "{\"Mode\":01}",
            "{\"Mode\":1.0}",
            "{\"Mode\":1e0}",
            "{\"Mode\":\"1\"}",
            "{\"Mode\":true}",
            "{\"Mode\":null}",
            "{\"Mode\":2}",
            "{\"Player\":0}",
            "{\"Player\":3}",
            "{\"Assist\":2}",
            "{\"MasuCnt\":5}",
            "{\"MasuCnt\":21}",
            "{\"PlayerColor1\":null}",
            "{\"PlayerColor1\":1}",
            "{\"PlayerColor1\":\"${"x".repeat(65)}\"}",
        ).forEach { assertNull(parseSetting(it), it) }
        assertEquals(0, assertNotNull(parseSetting("{\"mode\":2}")).mode.number)
        assertEquals(0, assertNotNull(parseSetting("{\"Mode\":1,\"Mode\":0}")).mode.number)
        assertEquals(0, assertNotNull(parseSetting("{\"Mode\":-0}")).mode.number)
        assertNull(parseSetting("{\"Mode\":2147483648}"))
        assertNull(parseSetting("{\"EndInterVal\":9223372036854775808}"))
        assertNotNull(parseSetting("{\"Theme\":\"${"()[]{}".repeat(200)}\"}"))
        assertNull(parseSetting("[".repeat(100000) + "null" + "]".repeat(100000)))
    }
}
