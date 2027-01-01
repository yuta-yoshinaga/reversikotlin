package reversi

import reversi.domain.Picker
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

class ServerShutdownTest {
    private class FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    @Test
    fun `shutdown finishes a request whose body arrives after stop begins`() {
        val port = ServerSocket(0).use { it.localPort }
        val server = createServer(port, Path.of("public"), FirstPicker())
        server.start(wait = false)
        val socket = Socket("127.0.0.1", port)
        socket.soTimeout = 8_000
        socket.getOutputStream().write(
            "POST /FrontController HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: 10\r\nConnection: close\r\n\r\n"
                .toByteArray(),
        )
        val executor = Executors.newSingleThreadExecutor()
        try {
            Thread.sleep(500)
            val stopping = executor.submit { server.stop(100, 5_000, TimeUnit.MILLISECONDS) }
            Thread.sleep(1_000)
            socket.getOutputStream().write("func=reset".toByteArray())
            socket.getOutputStream().flush()
            val response = socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
            stopping.get(7, TimeUnit.SECONDS)
            assertTrue(response.startsWith("HTTP/1.1 200"), response)
            val contentLength =
                Regex("(?i)Content-Length: (\\d+)")
                    .find(response)
                    ?.groupValues
                    ?.get(1)
                    ?.toInt()
            val body = response.substringAfter("\r\n\r\n", "").toByteArray(Charsets.ISO_8859_1)
            assertTrue(contentLength != null && body.size == contentLength, response)
        } finally {
            socket.close()
            executor.shutdownNow()
            server.stop(100, 5_000, TimeUnit.MILLISECONDS)
        }
    }

    @Test
    fun `shutdown without requests finishes within one second`() {
        val port = ServerSocket(0).use { it.localPort }
        val server = createServer(port, Path.of("public"), FirstPicker()).start(wait = false)
        val started = System.nanoTime()
        server.stop(100, 1_000, TimeUnit.MILLISECONDS)
        val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        assertTrue(elapsedMillis < 1_000, "stop took ${elapsedMillis}ms")
    }

    @Test
    fun `shutdown stops waiting after five seconds for an unfinished request`() {
        val port = ServerSocket(0).use { it.localPort }
        val server = createServer(port, Path.of("public"), FirstPicker()).start(wait = false)
        val socket = Socket("127.0.0.1", port)
        socket.soTimeout = 8_000
        socket.getOutputStream().write(
            "POST /FrontController HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: 10\r\nConnection: close\r\n\r\n"
                .toByteArray(),
        )
        val executor = Executors.newSingleThreadExecutor()
        try {
            Thread.sleep(500)
            val started = System.nanoTime()
            val stopping = executor.submit { server.stop(100, 500, TimeUnit.MILLISECONDS) }
            stopping.get(7, TimeUnit.SECONDS)
            val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            assertTrue(elapsedMillis in 4_500..6_000, "stop took ${elapsedMillis}ms")
        } finally {
            socket.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun `head version has get headers and no response body`() {
        val port = ServerSocket(0).use { it.localPort }
        val server = createServer(port, Path.of("public"), FirstPicker()).start(wait = false)
        try {
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3_000
                socket.getOutputStream().write("HEAD /version HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n".toByteArray())
                val response = socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
                assertTrue(response.startsWith("HTTP/1.1 200"), response)
                assertTrue(Regex("(?i)Content-Length: \\d+").containsMatchIn(response), response)
                assertTrue(response.endsWith("\r\n\r\n"), response)
            }
        } finally {
            server.stop(100, 500, TimeUnit.MILLISECONDS)
        }
    }
}
