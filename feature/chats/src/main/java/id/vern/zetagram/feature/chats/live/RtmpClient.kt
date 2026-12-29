package id.vern.zetagram.feature.chats.live

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.Socket
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Minimal RTMP publish client for the Telegram live ingest: handshake,
 * AMF0 `connect`/`createStream`/`publish`, then FLV audio/video tags
 * over chunk streams. No playback, no shared objects; failures throw
 * [IOException] with the server status code when the server sent one.
 */
internal class RtmpClient(
    private val url: String,
    private val streamKey: String,
    private val onFailure: (String) -> Unit,
) {
    private var socket: Socket? = null
    private var output: DataOutputStream? = null
    private var input: BufferedInputStream? = null
    private var streamId: Int = 0
    private var transactionId: Int = 0
    @Volatile
    private var closed = false
    @Volatile
    var bytesSent: Long = 0
        private set

    private val writeLock = Any()
    private var serverChunkSize = DEFAULT_CHUNK_SIZE

    /** Connects and publishes; returns once the server accepts publish. */
    fun connectAndPublish() {
        val uri = URI(url)
        require(uri.scheme == "rtmp" || uri.scheme == "rtmps") {
            "unsupported RTMP url scheme: ${uri.scheme}"
        }
        val host = uri.host ?: throw IOException("RTMP url has no host")
        val secure = uri.scheme == "rtmps"
        val port = if (uri.port > 0) uri.port else if (secure) 443 else 1935
        val app = uri.path.trim('/')
        val sock = if (secure) {
            val ssl = javax.net.ssl.SSLSocketFactory.getDefault()
                .createSocket() as javax.net.ssl.SSLSocket
            // A raw SSLSocket verifies the chain but not that the
            // certificate names this host; endpoint identification
            // plus SNI must be set before the handshake starts.
            ssl.sslParameters = ssl.sslParameters.apply {
                endpointIdentificationAlgorithm = "HTTPS"
                runCatching { javax.net.ssl.SNIHostName(host) }
                    .getOrNull()
                    ?.let { serverNames = listOf(it) }
            }
            ssl
        } else {
            Socket()
        }
        sock.connect(java.net.InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        sock.soTimeout = READ_TIMEOUT_MS
        if (sock is javax.net.ssl.SSLSocket) {
            sock.startHandshake()
        }
        sock.tcpNoDelay = true
        socket = sock
        output = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 64 * 1024))
        input = BufferedInputStream(sock.getInputStream(), 64 * 1024)

        handshake()
        sendSetChunkSize(OUT_CHUNK_SIZE)

        val connectTxn = ++transactionId
        sendCommand(
            chunkStreamId = COMMAND_CHUNK_STREAM,
            messageStreamId = 0,
            values = listOf(
                Amf.StringValue("connect"),
                Amf.NumberValue(connectTxn.toDouble()),
                Amf.ObjectValue(
                    linkedMapOf(
                        "app" to Amf.StringValue(app),
                        "type" to Amf.StringValue("nonprivate"),
                        "flashVer" to Amf.StringValue("FMLE/3.0 (compatible; Zetagram)"),
                        "tcUrl" to Amf.StringValue(url),
                    ),
                ),
            ),
        )
        awaitCommandResult(connectTxn, "connect")

        // Ingest servers expect these before createStream; results are
        // not awaited (transaction 0).
        sendCommand(
            COMMAND_CHUNK_STREAM,
            0,
            listOf(
                Amf.StringValue("releaseStream"),
                Amf.NumberValue(0.0),
                Amf.NullValue,
                Amf.StringValue(streamKey),
            ),
        )
        sendCommand(
            COMMAND_CHUNK_STREAM,
            0,
            listOf(
                Amf.StringValue("FCPublish"),
                Amf.NumberValue(0.0),
                Amf.NullValue,
                Amf.StringValue(streamKey),
            ),
        )

        val createTxn = ++transactionId
        sendCommand(
            COMMAND_CHUNK_STREAM,
            0,
            listOf(
                Amf.StringValue("createStream"),
                Amf.NumberValue(createTxn.toDouble()),
                Amf.NullValue,
            ),
        )
        val created = awaitCommandResult(createTxn, "createStream")
        streamId = (created.lastOrNull() as? Amf.NumberValue)?.value?.toInt()
            ?: throw IOException("createStream returned no stream id")

        sendCommand(
            COMMAND_CHUNK_STREAM,
            streamId,
            listOf(
                Amf.StringValue("publish"),
                Amf.NumberValue(0.0),
                Amf.NullValue,
                Amf.StringValue(streamKey),
                Amf.StringValue("live"),
            ),
        )
        awaitPublishStart()
        sock.soTimeout = 0
        startReader()
    }

    /** Sends one FLV video tag body (starting with the frame-type byte). */
    fun sendVideoTag(timestampMs: Long, body: ByteArray) {
        sendMessage(VIDEO_CHUNK_STREAM, streamId, TYPE_VIDEO, timestampMs, body)
    }

    /** Sends one FLV audio tag body (starting with the sound-format byte). */
    fun sendAudioTag(timestampMs: Long, body: ByteArray) {
        sendMessage(AUDIO_CHUNK_STREAM, streamId, TYPE_AUDIO, timestampMs, body)
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching {
            if (streamId != 0) {
                sendCommand(
                    COMMAND_CHUNK_STREAM,
                    streamId,
                    listOf(
                        Amf.StringValue("FCUnpublish"),
                        Amf.NumberValue(0.0),
                        Amf.NullValue,
                        Amf.StringValue(streamKey),
                    ),
                )
                sendCommand(
                    COMMAND_CHUNK_STREAM,
                    streamId,
                    listOf(
                        Amf.StringValue("deleteStream"),
                        Amf.NumberValue(0.0),
                        Amf.NullValue,
                        Amf.NumberValue(streamId.toDouble()),
                    ),
                )
            }
        }
        runCatching { socket?.close() }
        socket = null
    }

    private fun handshake() {
        val out = output ?: throw IOException("RTMP socket not open")
        val inp = input ?: throw IOException("RTMP socket not open")
        val c1 = ByteArray(HANDSHAKE_SIZE)
        val time = (System.currentTimeMillis() / 1000).toInt()
        ByteBuffer.wrap(c1).order(ByteOrder.BIG_ENDIAN).putInt(time).putInt(0)
        java.security.SecureRandom().nextBytes(c1)
        // Restore the time fields after random fill.
        ByteBuffer.wrap(c1).order(ByteOrder.BIG_ENDIAN).putInt(time).putInt(0)
        synchronized(writeLock) {
            out.writeByte(3) // C0: RTMP version
            out.write(c1)
            out.flush()
        }
        val s0 = inp.read()
        if (s0 < 0) throw EOFException("RTMP server closed during handshake")
        if (s0 != 3) throw IOException("RTMP server version $s0 not supported")
        val s1 = readFully(inp, HANDSHAKE_SIZE)
        val s2 = readFully(inp, HANDSHAKE_SIZE)
        // C2 echoes S1.
        synchronized(writeLock) {
            out.write(s1)
            out.flush()
        }
        if (s2.size != HANDSHAKE_SIZE) throw IOException("RTMP handshake truncated")
    }

    private fun startReader() {
        thread(name = "rtmp-reader", isDaemon = true) {
            try {
                while (!closed) {
                    val message = readMessage() ?: break
                    handleServerMessage(message)
                }
            } catch (error: Exception) {
                if (!closed) {
                    onFailure("RTMP connection lost: ${error.message ?: "socket closed"}")
                }
            }
        }
    }

    private fun handleServerMessage(message: RtmpMessage) {
        when (message.type) {
            TYPE_SET_CHUNK_SIZE -> {
                if (message.body.size >= 4) {
                    serverChunkSize = ByteBuffer.wrap(message.body)
                        .order(ByteOrder.BIG_ENDIAN).int and 0x7fffffff
                }
            }
            TYPE_USER_CONTROL -> {
                if (message.body.size >= 6) {
                    val event = ByteBuffer.wrap(message.body)
                        .order(ByteOrder.BIG_ENDIAN).short.toInt()
                    if (event == 6) { // ping request -> ping response
                        val body = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
                            .putShort(7)
                            .putInt(
                                ByteBuffer.wrap(message.body, 2, 4)
                                    .order(ByteOrder.BIG_ENDIAN).int,
                            )
                            .array()
                        runCatching {
                            sendMessage(
                                PROTOCOL_CHUNK_STREAM,
                                0,
                                TYPE_USER_CONTROL,
                                0,
                                body,
                            )
                        }
                    }
                }
            }
            TYPE_COMMAND_AMF0 -> {
                val values = Amf.decodeAll(message.body)
                val status = values.filterIsInstance<Amf.ObjectValue>()
                    .firstOrNull()?.values?.get("code") as? Amf.StringValue
                if (status != null && status.value.startsWith("NetStream.Publish.")) {
                    if (status.value != "NetStream.Publish.Start") {
                        onFailure("RTMP publish rejected: ${status.value}")
                    }
                }
            }
        }
    }

    private fun awaitCommandResult(
        txn: Int,
        what: String,
    ): List<Amf.Value> {
        while (true) {
            val message = readMessage()
                ?: throw EOFException("RTMP server closed during $what")
            when (message.type) {
                TYPE_SET_CHUNK_SIZE, TYPE_WINDOW_ACK, TYPE_SET_PEER_BANDWIDTH,
                TYPE_USER_CONTROL -> handleServerMessage(message)
                TYPE_COMMAND_AMF0 -> {
                    val values = Amf.decodeAll(message.body)
                    val name = (values.firstOrNull() as? Amf.StringValue)?.value
                    val responseTxn = (values.getOrNull(1) as? Amf.NumberValue)
                        ?.value?.toInt()
                    if (responseTxn == txn) {
                        if (name == "_result") return values
                        val code = values.filterIsInstance<Amf.ObjectValue>()
                            .firstOrNull()?.values?.get("code")
                            as? Amf.StringValue
                        throw IOException(
                            "RTMP $what rejected: ${code?.value ?: name ?: "error"}",
                        )
                    }
                    // onStatus and friends while waiting.
                    handleServerMessage(message)
                }
            }
        }
    }

    private fun awaitPublishStart() {
        while (true) {
            val message = readMessage()
                ?: throw EOFException("RTMP server closed during publish")
            when (message.type) {
                TYPE_COMMAND_AMF0 -> {
                    val values = Amf.decodeAll(message.body)
                    val code = values.filterIsInstance<Amf.ObjectValue>()
                        .firstOrNull()?.values?.get("code") as? Amf.StringValue
                    when (code?.value) {
                        "NetStream.Publish.Start" -> return
                        null -> Unit
                        else -> if (code.value.startsWith("NetStream.Publish.")) {
                            throw IOException("RTMP publish rejected: ${code.value}")
                        }
                    }
                }
                else -> handleServerMessage(message)
            }
        }
    }

    private fun sendSetChunkSize(size: Int) {
        val body = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
            .putInt(size).array()
        sendMessage(PROTOCOL_CHUNK_STREAM, 0, TYPE_SET_CHUNK_SIZE, 0, body, raw = true)
    }

    private fun sendCommand(
        chunkStreamId: Int,
        messageStreamId: Int,
        values: List<Amf.Value>,
    ) {
        sendMessage(
            chunkStreamId,
            messageStreamId,
            TYPE_COMMAND_AMF0,
            0,
            Amf.encodeAll(values),
        )
    }

    private fun sendMessage(
        chunkStreamId: Int,
        messageStreamId: Int,
        type: Int,
        timestampMs: Long,
        body: ByteArray,
        raw: Boolean = false,
    ) {
        val out = output ?: throw IOException("RTMP socket not open")
        synchronized(writeLock) {
            var offset = 0
            var first = true
            val chunkSize = if (raw) DEFAULT_CHUNK_SIZE else OUT_CHUNK_SIZE
            while (first || offset < body.size) {
                if (first) {
                    writeBasicHeader(out, 0, chunkStreamId)
                    writeMedium(out, timestampMs.coerceAtMost(0xffffff).toInt())
                    writeMedium(out, body.size)
                    out.writeByte(type)
                    // Message stream id is little-endian in the header.
                    out.writeByte(messageStreamId and 0xff)
                    out.writeByte((messageStreamId shr 8) and 0xff)
                    out.writeByte((messageStreamId shr 16) and 0xff)
                    out.writeByte((messageStreamId shr 24) and 0xff)
                    if (timestampMs >= 0xffffff) {
                        out.writeInt(timestampMs.toInt())
                    }
                    first = false
                } else {
                    writeBasicHeader(out, 3, chunkStreamId)
                    if (timestampMs >= 0xffffff) {
                        out.writeInt(timestampMs.toInt())
                    }
                }
                val length = minOf(chunkSize, body.size - offset)
                out.write(body, offset, length)
                offset += length
                bytesSent += length
            }
            out.flush()
        }
    }

    private fun writeBasicHeader(out: DataOutputStream, format: Int, chunkStreamId: Int) {
        when {
            chunkStreamId < 64 -> out.writeByte((format shl 6) or chunkStreamId)
            chunkStreamId < 320 -> {
                out.writeByte(format shl 6)
                out.writeByte(chunkStreamId - 64)
            }
            else -> {
                out.writeByte((format shl 6) or 1)
                val value = chunkStreamId - 64
                out.writeByte(value and 0xff)
                out.writeByte((value shr 8) and 0xff)
            }
        }
    }

    private fun writeMedium(out: DataOutputStream, value: Int) {
        out.writeByte((value shr 16) and 0xff)
        out.writeByte((value shr 8) and 0xff)
        out.writeByte(value and 0xff)
    }

    private class ChunkState(
        var timestamp: Long = 0,
        var timestampDelta: Long = 0,
        var bodyLength: Int = 0,
        var type: Int = 0,
        var messageStreamId: Int = 0,
        var buffer: ByteArrayOutputStream = ByteArrayOutputStream(),
    )

    private class RtmpMessage(val type: Int, val body: ByteArray)

    private val chunkStates = HashMap<Int, ChunkState>()

    /** Reads one complete message, reassembling chunks. Null on EOF. */
    private fun readMessage(): RtmpMessage? {
        val inp = input ?: return null
        while (true) {
            val first = inp.read()
            if (first < 0) return null
            val format = first shr 6
            var chunkStreamId = first and 0x3f
            when (chunkStreamId) {
                0 -> chunkStreamId = 64 + readByte(inp)
                1 -> chunkStreamId = 64 + readByte(inp) + (readByte(inp) shl 8)
            }
            val state = chunkStates.getOrPut(chunkStreamId) { ChunkState() }
            when (format) {
                0 -> {
                    state.timestamp = readMedium(inp).toLong()
                    state.bodyLength = readMedium(inp)
                    state.type = readByte(inp)
                    state.messageStreamId = readByte(inp) or (readByte(inp) shl 8) or
                        (readByte(inp) shl 16) or (readByte(inp) shl 24)
                    state.timestampDelta = 0
                    if (state.timestamp >= 0xffffff) {
                        state.timestamp = readInt(inp).toLong() and 0xffffffffL
                    }
                    state.buffer.reset()
                }
                1 -> {
                    state.timestampDelta = readMedium(inp).toLong()
                    state.bodyLength = readMedium(inp)
                    state.type = readByte(inp)
                    if (state.timestampDelta >= 0xffffff) {
                        state.timestampDelta = readInt(inp).toLong() and 0xffffffffL
                    }
                    state.timestamp += state.timestampDelta
                    state.buffer.reset()
                }
                2 -> {
                    state.timestampDelta = readMedium(inp).toLong()
                    if (state.timestampDelta >= 0xffffff) {
                        state.timestampDelta = readInt(inp).toLong() and 0xffffffffL
                    }
                    state.timestamp += state.timestampDelta
                    state.buffer.reset()
                }
                3 -> {
                    if (state.buffer.size() == 0) {
                        // New message reusing the previous header; an
                        // extended timestamp may follow when the previous
                        // delta saturated. Servers we publish to do not
                        // send media, so this only covers control traffic.
                        state.timestamp += state.timestampDelta
                    }
                }
            }
            val remaining = state.bodyLength - state.buffer.size()
            val toRead = minOf(serverChunkSize, remaining)
            if (toRead > 0) {
                state.buffer.write(readFully(inp, toRead))
            }
            if (state.buffer.size() >= state.bodyLength) {
                val body = state.buffer.toByteArray()
                state.buffer.reset()
                return RtmpMessage(state.type, body)
            }
        }
    }

    private fun readByte(inp: BufferedInputStream): Int {
        val value = inp.read()
        if (value < 0) throw EOFException("RTMP stream ended")
        return value
    }

    private fun readMedium(inp: BufferedInputStream): Int =
        (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)

    private fun readInt(inp: BufferedInputStream): Int =
        (readByte(inp) shl 24) or (readByte(inp) shl 16) or
            (readByte(inp) shl 8) or readByte(inp)

    private fun readFully(inp: BufferedInputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = inp.read(buffer, offset, length - offset)
            if (read < 0) throw EOFException("RTMP stream ended")
            offset += read
        }
        return buffer
    }

    private companion object {
        const val HANDSHAKE_SIZE = 1536
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 15_000
        const val DEFAULT_CHUNK_SIZE = 128
        const val OUT_CHUNK_SIZE = 4096
        const val PROTOCOL_CHUNK_STREAM = 2
        const val COMMAND_CHUNK_STREAM = 3
        const val AUDIO_CHUNK_STREAM = 4
        const val VIDEO_CHUNK_STREAM = 6
        const val TYPE_SET_CHUNK_SIZE = 1
        const val TYPE_USER_CONTROL = 4
        const val TYPE_WINDOW_ACK = 5
        const val TYPE_SET_PEER_BANDWIDTH = 6
        const val TYPE_AUDIO = 8
        const val TYPE_VIDEO = 9
        const val TYPE_COMMAND_AMF0 = 20
    }
}

/** AMF0 values needed by the RTMP command channel. */
internal object Amf {
    sealed class Value
    data class NumberValue(val value: Double) : Value()
    data class BooleanValue(val value: Boolean) : Value()
    data class StringValue(val value: String) : Value()
    data class ObjectValue(val values: Map<String, Value>) : Value()
    data object NullValue : Value()

    fun encodeAll(values: List<Value>): ByteArray {
        val out = ByteArrayOutputStream()
        values.forEach { encode(out, it) }
        return out.toByteArray()
    }

    fun decodeAll(body: ByteArray): List<Value> {
        val values = mutableListOf<Value>()
        var offset = 0
        while (offset < body.size) {
            val (value, next) = decode(body, offset)
            values += value
            offset = next
        }
        return values
    }

    private fun encode(out: ByteArrayOutputStream, value: Value) {
        when (value) {
            is NumberValue -> {
                out.write(0x00)
                val bits = java.lang.Double.doubleToLongBits(value.value)
                for (shift in 56 downTo 0 step 8) {
                    out.write(((bits shr shift) and 0xff).toInt())
                }
            }
            is BooleanValue -> {
                out.write(0x01)
                out.write(if (value.value) 1 else 0)
            }
            is StringValue -> {
                out.write(0x02)
                writeShortString(out, value.value)
            }
            is ObjectValue -> {
                out.write(0x03)
                value.values.forEach { (key, entry) ->
                    writeShortString(out, key)
                    encode(out, entry)
                }
                out.write(0)
                out.write(0)
                out.write(0x09)
            }
            NullValue -> out.write(0x05)
        }
    }

    private fun writeShortString(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.write((bytes.size shr 8) and 0xff)
        out.write(bytes.size and 0xff)
        out.write(bytes)
    }

    private fun decode(body: ByteArray, offset: Int): Pair<Value, Int> {
        var pos = offset
        fun need(count: Int) {
            if (pos + count > body.size) throw IOException("truncated AMF0 value")
        }
        need(1)
        return when (val marker = body[pos++].toInt() and 0xff) {
            0x00 -> {
                need(8)
                var bits = 0L
                repeat(8) { bits = (bits shl 8) or (body[pos++].toLong() and 0xff) }
                NumberValue(java.lang.Double.longBitsToDouble(bits)) to pos
            }
            0x01 -> {
                need(1)
                BooleanValue(body[pos++] != 0.toByte()) to pos
            }
            0x02 -> {
                val (text, next) = readShortString(body, pos)
                StringValue(text) to next
            }
            0x03, 0x08 -> {
                if (marker == 0x08) {
                    need(4)
                    pos += 4 // ECMA array count
                }
                val map = linkedMapOf<String, Value>()
                while (true) {
                    val (key, next) = readShortString(body, pos)
                    pos = next
                    need(1)
                    if (key.isEmpty() && (body[pos].toInt() and 0xff) == 0x09) {
                        pos++
                        break
                    }
                    val (entry, after) = decode(body, pos)
                    map[key] = entry
                    pos = after
                }
                ObjectValue(map) to pos
            }
            0x05, 0x06 -> NullValue to pos
            0x0c -> {
                need(4)
                val length = ByteBuffer.wrap(body, pos, 4)
                    .order(ByteOrder.BIG_ENDIAN).int
                pos += 4
                need(length)
                val text = String(body, pos, length, Charsets.UTF_8)
                StringValue(text) to pos + length
            }
            else -> throw IOException("unsupported AMF0 marker $marker")
        }
    }

    private fun readShortString(body: ByteArray, offset: Int): Pair<String, Int> {
        if (offset + 2 > body.size) throw IOException("truncated AMF0 string")
        val length = ((body[offset].toInt() and 0xff) shl 8) or
            (body[offset + 1].toInt() and 0xff)
        val start = offset + 2
        if (start + length > body.size) throw IOException("truncated AMF0 string")
        return String(body, start, length, Charsets.UTF_8) to start + length
    }
}
