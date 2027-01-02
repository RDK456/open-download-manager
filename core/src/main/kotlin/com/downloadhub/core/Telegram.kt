package com.downloadhub.core

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * The user's own Telegram account, through TDLib. Signs in, reads the file behind a t.me
 * post and searches for files.
 *
 * The downloaders stay as they are: a post is served to them as an ordinary HTTP file on the
 * loopback address, so progress, pause and resume work like any other download.
 *
 * Every function that talks to Telegram blocks; call it off the UI thread.
 */
object Telegram {
    sealed class State {
        /** Not started, or TDLib is still opening the saved session. */
        object Starting : State()
        object NeedPhone : State()
        object NeedCode : State()
        object NeedPassword : State()
        /** [link] is what the QR code holds; scan it with Telegram on the phone. */
        data class Qr(val link: String) : State()
        object Ready : State()
    }

    data class Found(val name: String, val size: Long, val link: String, val chat: String)

    private class Post(val fileId: Int, val name: String, val size: Long, val mime: String)

    private val current = MutableStateFlow<State>(State.Starting)
    val state: StateFlow<State> = current

    /** Where the app has to unpack its native library before the first use. */
    var loadNative: () -> Unit = {}

    private var directory: File? = null
    private var apiId = 0
    private var apiHash = ""
    private var device = ""
    private var version = ""
    private var client: Client? = null

    /** True when the app was built with its Telegram key. */
    val available: Boolean get() = apiId != 0 && directory != null

    private val marker get() = directory?.let { File(it, "signed-in") }

    /** True once an account is signed in, known without waiting for TDLib to start. */
    val signedIn: Boolean get() = available && marker?.exists() == true

    fun configure(dir: File, apiId: Int, apiHash: String, device: String, version: String) {
        this.directory = dir
        this.apiId = apiId
        this.apiHash = apiHash
        this.device = device
        this.version = version
    }

    private val postLink = Regex("""^https?://(?:www\.)?(?:t|telegram)\.me/(?:c/\d+|[A-Za-z]\w{3,})(?:/\d+){1,2}/?(?:\?.*)?$""")

    /** A link to one message, such as https://t.me/channel/19. */
    fun isPost(link: String): Boolean = postLink.matches(link.trim())

    /** Whether a download of [link] goes through the account rather than the web. */
    fun handles(link: String): Boolean = signedIn && isPost(link)

    /** A post this build can download once an account is signed in, whether or not one is. */
    fun isAccountPost(link: String): Boolean = available && isPost(link)

    /** A post whose download has to wait for the user to sign in. */
    fun needsSignIn(link: String): Boolean = isAccountPost(link) && !signedIn

    @Synchronized
    fun start() {
        check(available) { "This build has no Telegram key" }
        if (client != null) return
        current.value = State.Starting
        loadNative()
        loadNative = {}
        Client.execute(TdApi.SetLogVerbosityLevel(1))
        client = Client.create({ update -> onUpdate(update) }, null, null)
    }

    private fun onUpdate(update: TdApi.Object) {
        if (update !is TdApi.UpdateAuthorizationState) return
        when (val auth = update.authorizationState) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val dir = directory ?: return
                client?.send(
                    TdApi.SetTdlibParameters(
                        false, File(dir, "db").absolutePath, File(dir, "files").absolutePath, ByteArray(0),
                        true, true, true, false, apiId, apiHash, "en", device, "", version
                    ), null
                )
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                marker?.delete()
                current.value = State.NeedPhone
            }
            is TdApi.AuthorizationStateWaitCode -> current.value = State.NeedCode
            is TdApi.AuthorizationStateWaitPassword -> current.value = State.NeedPassword
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> current.value = State.Qr(auth.link)
            is TdApi.AuthorizationStateReady -> {
                marker?.apply { parentFile?.mkdirs(); writeText("") }
                current.value = State.Ready
            }
            is TdApi.AuthorizationStateLoggingOut -> marker?.delete()
            is TdApi.AuthorizationStateClosed -> synchronized(this) {
                client = null
                current.value = State.Starting
            }
        }
    }

    private fun <T : TdApi.Object> call(query: TdApi.Function<T>, seconds: Long = 60): T {
        val active = client ?: throw IOException("Telegram is not running")
        val reply = CompletableFuture<TdApi.Object>()
        active.send(query) { reply.complete(it) }
        val result = reply.get(seconds, TimeUnit.SECONDS)
        if (result is TdApi.Error) throw IOException("Telegram: ${result.message}")
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** Sign-in steps. Each throws with Telegram's own words when it is refused. */
    fun phone(number: String) { call(TdApi.SetAuthenticationPhoneNumber(number, null)) }
    fun code(value: String) { call(TdApi.CheckAuthenticationCode(value.trim())) }
    fun password(value: String) { call(TdApi.CheckAuthenticationPassword(value)) }
    fun qr() { call(TdApi.RequestQrCodeAuthentication(LongArray(0))) }

    fun logout() {
        marker?.delete()
        call(TdApi.LogOut())
    }

    /** Opens the saved session and waits for it. */
    private fun ready() {
        start()
        val until = System.currentTimeMillis() + 30_000
        while (current.value != State.Ready) {
            if (current.value != State.Starting || System.currentTimeMillis() > until) {
                // Signed out from another device while the app was closed.
                if (current.value != State.Starting) marker?.delete()
                throw IOException("Sign in to Telegram first")
            }
            Thread.sleep(100)
        }
    }

    // ---- files ----

    private fun fileOf(message: TdApi.Message): Post? {
        fun post(file: TdApi.File, name: String, fallback: String, mime: String) = Post(
            file.id,
            LinkParser.sanitizeFileName(name.ifBlank { "telegram-${message.id shr 20}.$fallback" }),
            if (file.size > 0) file.size else file.expectedSize,
            mime.ifBlank { "application/octet-stream" }
        )
        return when (val content = message.content) {
            is TdApi.MessageDocument -> content.document.let { post(it.document, it.fileName, "bin", it.mimeType) }
            is TdApi.MessageVideo -> content.video.let { post(it.video, it.fileName, "mp4", it.mimeType) }
            is TdApi.MessageAudio -> content.audio.let { post(it.audio, it.fileName, "mp3", it.mimeType) }
            is TdApi.MessageAnimation -> content.animation.let { post(it.animation, it.fileName, "mp4", it.mimeType) }
            is TdApi.MessageVoiceNote -> post(content.voiceNote.voice, "", "ogg", content.voiceNote.mimeType)
            is TdApi.MessageVideoNote -> post(content.videoNote.video, "", "mp4", "video/mp4")
            is TdApi.MessagePhoto -> content.photo.sizes.maxByOrNull { it.width * it.height }?.let { post(it.photo, "", "jpg", "image/jpeg") }
            else -> null
        }
    }

    private fun post(link: String): Post {
        ready()
        val message = call(TdApi.GetMessageLinkInfo(link)).message
            ?: throw IOException("Telegram: this account cannot open that post. Join the channel first.")
        return fileOf(message) ?: throw IOException("Telegram: that post has no file")
    }

    /** The one file behind a post link. */
    fun file(link: String): Found = post(link.trim()).let { Found(it.name, it.size, link.trim(), "") }

    /** Files matching [query]: in your chats, then in public channels whose name matches. */
    fun search(query: String): List<Found> {
        if (isPost(query)) return listOf(file(query))
        ready()
        val filters = listOf(
            TdApi.SearchMessagesFilterDocument(), TdApi.SearchMessagesFilterVideo(), TdApi.SearchMessagesFilterAudio()
        )
        val messages = mutableListOf<TdApi.Message>()
        filters.forEach { filter ->
            runCatching { messages += call(TdApi.SearchMessages(null, query, "", 30, filter, null, 0, 0)).messages }
        }
        // Related: channels found by name, searched for the words and, failing that, their latest files.
        runCatching { call(TdApi.SearchPublicChats(query, null)).chatIds.take(5) }.getOrDefault(emptyList()).forEach { chat ->
            filters.take(2).forEach { filter ->
                fun inChat(words: String) = runCatching {
                    call(TdApi.SearchChatMessages(chat, null, words, null, 0, 0, 15, filter)).messages.toList()
                }.getOrDefault(emptyList())
                messages += inChat(query).ifEmpty { inChat("") }
            }
        }
        val names = HashMap<Long, String>()
        return messages.distinctBy { it.chatId to it.id }.mapNotNull { message ->
            val file = fileOf(message) ?: return@mapNotNull null
            // Private chats have no message links, so their files cannot be queued from here.
            val link = runCatching { call(TdApi.GetMessageLink(message.chatId, message.id, 0, 0, "", false, false)).link }
                .getOrNull() ?: return@mapNotNull null
            val chat = names.getOrPut(message.chatId) { runCatching { call(TdApi.GetChat(message.chatId)).title }.getOrDefault("") }
            Found(file.name, file.size, link, chat)
        }
    }

    // ---- the loopback file server ----

    private var server: ServerSocket? = null
    private val secret = UUID.randomUUID().toString()
    private val locks = ConcurrentHashMap<Int, Any>()
    private const val CHUNK = 1L shl 20

    /** The address the downloader reads instead of the t.me page. */
    @Synchronized
    fun streamUrl(link: String): String {
        val socket = server ?: ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).also { opened ->
            server = opened
            thread(isDaemon = true, name = "telegram-files") {
                while (true) {
                    val client = runCatching { opened.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) { runCatching { client.use(::serve) } }
                }
            }
        }
        return "http://127.0.0.1:${socket.localPort}/$secret?post=" + URLEncoder.encode(link.trim(), "UTF-8")
    }

    /** The first and last byte a Range header asks for, or null when it cannot be met. */
    internal fun range(header: String?, size: Long): LongRange? {
        if (header == null) return 0 until size
        val match = Regex("""bytes=(\d+)-(\d*)""").matchEntire(header.trim()) ?: return 0 until size
        val from = match.groupValues[1].toLongOrNull() ?: return null
        val to = match.groupValues[2].toLongOrNull() ?: (size - 1)
        return if (from >= size || to < from) null else from..minOf(to, size - 1)
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 30_000
        val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val request = input.readLine()?.split(' ') ?: return
        var rangeHeader: String? = null
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Range:", ignoreCase = true)) rangeHeader = line.substringAfter(':').trim()
        }
        val output = socket.getOutputStream()
        fun head(status: String, vararg headers: String) {
            output.write(("HTTP/1.1 $status\r\n" + headers.joinToString("") { "$it\r\n" } + "Connection: close\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
        }
        val target = request.getOrNull(1).orEmpty()
        if (!target.startsWith("/$secret?post=")) return head("404 Not Found", "Content-Length: 0")
        val post = try {
            post(URLDecoder.decode(target.substringAfter("?post="), "UTF-8"))
        } catch (e: Exception) {
            val why = (e.message ?: "Telegram failed").replace(Regex("[\\r\\n]"), " ")
            return head("502 $why", "Content-Length: 0")
        }
        val bytes = range(rangeHeader, post.size) ?: return head("416 Range Not Satisfiable", "Content-Range: bytes */${post.size}", "Content-Length: 0")
        val encoded = URLEncoder.encode(post.name, "UTF-8").replace("+", "%20")
        val headers = arrayOf(
            "Content-Type: ${post.mime}",
            "Content-Length: ${bytes.last - bytes.first + 1}",
            "Accept-Ranges: bytes",
            "Content-Disposition: attachment; filename*=UTF-8''$encoded"
        )
        if (rangeHeader == null) head("200 OK", *headers)
        else head("206 Partial Content", *headers, "Content-Range: bytes ${bytes.first}-${bytes.last}/${post.size}")
        if (request[0] == "HEAD") return
        send(post, bytes, output)
    }

    private fun send(post: Post, bytes: LongRange, output: OutputStream) {
        var offset = bytes.first
        while (offset <= bytes.last) {
            val count = minOf(CHUNK, bytes.last - offset + 1)
            // TDLib cancels an earlier request for the same file, so one part at a time.
            val data = synchronized(locks.getOrPut(post.fileId) { Any() }) {
                call(TdApi.DownloadFile(post.fileId, 32, offset, count, true), seconds = 600)
                call(TdApi.ReadFilePart(post.fileId, offset, count)).data
            }
            if (data.isEmpty()) throw IOException("Telegram sent nothing")
            output.write(data)
            offset += data.size
        }
        output.flush()
        // The download has its own copy now; TDLib's would double the space used.
        if (bytes.last == post.size - 1) runCatching { call(TdApi.DeleteFile(post.fileId)) }
    }
}

/** Telegram beside the other places to search, once an account is signed in. */
fun telegramSearchSources(): List<SearchSource> = if (!Telegram.signedIn) emptyList() else listOf(
    object : SearchSource {
        override val id = "Telegram"
        override val label = "Telegram"
        override val groups = SearchGroup.entries.toSet()
        override val reportsHealth = false
        override suspend fun search(query: String): List<SearchResult> = withContext(Dispatchers.IO) {
            Telegram.search(query.trim()).map { found ->
                // The link stands in for the hash: it is what makes two results the same one.
                SearchResult(
                    infoHash = found.link,
                    name = if (found.chat.isBlank()) found.name else "${found.name} · ${found.chat}",
                    sizeBytes = found.size, seeders = 0, leechers = 0, source = id, magnet = found.link
                ).also { it.reportsHealth = false }
            }
        }
    }
)
