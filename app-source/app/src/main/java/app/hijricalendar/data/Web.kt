package app.hijricalendar.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Fetches public pages and files. Nothing is sent but the address, and the name of the app instead of the phone's. */
object Web {
    private const val TIMEOUT_MILLIS = 15_000
    private const val MAX_BYTES = 1_000_000

    /** A site that answered, but not with what was asked for. [answer] is what it said. */
    class Refusal(val code: Int, val answer: String) : IOException("HTTP $code")

    /** Waits for the text at [address], so call it in the background. Throws an [IOException] if there is none. */
    fun get(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            // Android would otherwise send the phone's model and version.
            connection.setRequestProperty("User-Agent", "Ahilla")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw Refusal(connection.responseCode, connection.errorStream?.use(::readLimited)?.decodeToString().orEmpty())
            }
            return connection.inputStream.use(::readLimited).decodeToString()
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream): ByteArray {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return bytes.toByteArray()
            bytes.write(buffer, 0, count)
            if (bytes.size() > MAX_BYTES) throw IOException("The file is too big")
        }
    }
}
