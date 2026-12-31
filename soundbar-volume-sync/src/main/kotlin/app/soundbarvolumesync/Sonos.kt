package app.soundbarvolumesync

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL

data class Speaker(val id: String, val room: String, val model: String, val host: String)

/** Sonos local UPnP control. All calls block and throw IOException on failure. */
class SonosClient(private val host: String, private val port: Int = 1400) {
    fun describe(): Speaker {
        val xml = request("/xml/device_description.xml", null, null)
        return Speaker(
            id = tag(xml, "UDN").removePrefix("uuid:"),
            room = tag(xml, "roomName"),
            model = tag(xml, "modelName"),
            host = host,
        )
    }

    fun level() = Level(
        volume = number(call("GetVolume"), "CurrentVolume"),
        muted = number(call("GetMute"), "CurrentMute") == 1,
    )

    fun setVolume(volume: Int) {
        call("SetVolume", "<DesiredVolume>$volume</DesiredVolume>")
    }

    fun setMute(muted: Boolean) {
        call("SetMute", "<DesiredMute>${if (muted) 1 else 0}</DesiredMute>")
    }

    private fun call(action: String, args: String = "") = request(
        "/MediaRenderer/RenderingControl/Control",
        "\"$SERVICE#$action\"",
        """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" """ +
            """s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body>""" +
            """<u:$action xmlns:u="$SERVICE"><InstanceID>0</InstanceID><Channel>Master</Channel>""" +
            """$args</u:$action></s:Body></s:Envelope>""",
    )

    private fun request(path: String, soapAction: String?, body: String?): String {
        val c = URL("http", host, port, path).openConnection() as HttpURLConnection
        c.connectTimeout = TIMEOUT_MS
        c.readTimeout = TIMEOUT_MS
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            c.setRequestProperty("SOAPACTION", soapAction)
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode != 200) {
            c.errorStream?.close()
            throw IOException("Sonos returned HTTP ${c.responseCode}")
        }
        return c.inputStream.use { it.readBytes().decodeToString() }
    }

    private fun tag(xml: String, name: String) =
        Regex("<$name>(.*?)</$name>").find(xml)?.groupValues?.get(1)
            ?: throw IOException("Sonos reply has no $name")

    private fun number(xml: String, name: String) =
        tag(xml, name).toIntOrNull() ?: throw IOException("Sonos reply has a bad $name")

    companion object {
        private const val SERVICE = "urn:schemas-upnp-org:service:RenderingControl:1"
        private const val TIMEOUT_MS = 2_000

        /** SSDP search; only finds speakers on the TV's own subnet. */
        fun discover(): List<Speaker> {
            val message = (
                "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\nST: urn:schemas-upnp-org:device:ZonePlayer:1\r\n\r\n"
                ).toByteArray()
            val hosts = linkedSetOf<String>()
            DatagramSocket().use { socket ->
                socket.soTimeout = 500
                val group = InetAddress.getByName("239.255.255.250")
                repeat(3) { socket.send(DatagramPacket(message, message.size, group, 1900)) }
                val end = System.nanoTime() + 3_000_000_000L
                while (System.nanoTime() < end) {
                    val reply = DatagramPacket(ByteArray(2048), 2048)
                    try {
                        socket.receive(reply)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    if ("Sonos" in String(reply.data, 0, reply.length)) {
                        reply.address.hostAddress?.let(hosts::add)
                    }
                }
            }
            return hosts.mapNotNull { runCatching { SonosClient(it).describe() }.getOrNull() }
        }
    }
}
