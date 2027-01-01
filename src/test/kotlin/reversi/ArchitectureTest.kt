package reversi

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArchitectureTest {
    @Test
    fun `layer imports point inward`() {
        val root = Path.of("src/main/kotlin/reversi")
        val files = Files.walk(root).use { paths -> paths.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.toList() }
        assertTrue(files.isNotEmpty())
        val imports = files.associateWith { path -> Files.readAllLines(path).filter { it.startsWith("import ") } }

        fun forbidden(
            layer: String,
            patterns: List<String>,
        ) {
            imports.filterKeys { it.toString().contains("/$layer/") }.forEach { (path, lines) ->
                patterns.forEach { pattern -> assertFalse(lines.any { it.startsWith("import $pattern") }, "$path imports $pattern") }
            }
        }
        forbidden("domain", listOf("reversi.usecase", "reversi.adapter", "reversi.infrastructure", "io.ktor", "kotlinx.serialization"))
        forbidden("usecase", listOf("reversi.adapter", "reversi.infrastructure", "io.ktor", "kotlinx.serialization"))
        forbidden("adapter", listOf("reversi.infrastructure", "io.ktor"))
    }
}
