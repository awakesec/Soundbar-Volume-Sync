package app.soundbarvolumesync

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SonosClientTest {
    private val requests = mutableListOf<Pair<String, String>>()
    private var code = 200
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val action = x.requestHeaders.getFirst("SOAPACTION").orEmpty()
            requests += action to x.requestBody.readBytes().decodeToString()
            val reply = when {
                action.endsWith("#GetVolume\"") -> "<CurrentVolume>17</CurrentVolume>"
                action.endsWith("#GetMute\"") -> "<CurrentMute>1</CurrentMute>"
                else -> "<roomName>Den</roomName><modelName>Sonos Ray</modelName><UDN>uuid:RINCON_1</UDN>"
            }.toByteArray()
            x.sendResponseHeaders(code, reply.size.toLong())
            x.responseBody.use { it.write(reply) }
        }
        start()
    }
    private val client = SonosClient("127.0.0.1", server.address.port)

    @After fun stop() = server.stop(0)

    @Test fun `reads level and description`() {
        assertEquals(Level(17, true), client.level())
        assertEquals(Speaker("RINCON_1", "Den", "Sonos Ray", "127.0.0.1"), client.describe())
    }

    @Test fun `sends volume and mute`() {
        client.setVolume(23)
        client.setMute(true)
        assertTrue(requests[0].second.contains("<DesiredVolume>23</DesiredVolume>"))
        assertTrue(requests[1].second.contains("<DesiredMute>1</DesiredMute>"))
    }

    @Test fun `error status throws`() {
        code = 500
        assertThrows(IOException::class.java) { client.level() }
    }
}
