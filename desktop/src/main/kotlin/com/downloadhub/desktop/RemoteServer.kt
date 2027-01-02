package com.downloadhub.desktop

import com.downloadhub.core.DownloadItem
import com.downloadhub.core.DownloadStatus
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lets a phone on the same Wi-Fi watch the list and pause, resume or add downloads.
 *
 * Off by default. Same hand-written HTTP as [CaptureServer], because the JDK's own server
 * module is not in the shipped runtime. Safety: only private-network clients are served,
 * every request but the page and the login needs the cookie a correct PIN earns, writes also
 * need a custom header a cross-site page cannot send, and wrong PINs lock the door for a
 * minute. It cannot delete anything.
 *
 * Finished files go both ways: a phone fetches one by its id in the list, never by a path, and
 * can hand over one of its own, which is filed like any download.
 */
class RemoteServer(
    private val pin: () -> String,
    private val list: () -> List<DownloadItem>,
    private val pause: (String) -> Unit,
    private val resume: (String) -> Unit,
    private val add: (String) -> Unit,
    /** Takes a file of the given name and length; false when there is no room or it stopped early. */
    private val receive: (String, Long, InputStream) -> Boolean = { _, _, _ -> false }
) {
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private val session = CaptureServer.newToken()
    private var failures = 0
    private var lockedUntil = 0L

    @Synchronized
    fun start(): Boolean {
        if (running.get()) return true
        val socket = runCatching { ServerSocket(PORT, 16) }.getOrNull()
            ?: runCatching { ServerSocket(0, 16) }.getOrNull() ?: return false
        serverSocket = socket
        activePort = socket.localPort
        running.set(true)
        Thread({ acceptLoop(socket) }, "dlm-remote-accept").apply { isDaemon = true }.start()
        return true
    }

    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        activePort = 0
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running.get()) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                return
            } catch (_: Exception) {
                continue
            }
            Thread({
                runCatching { handle(client) }
                runCatching { client.close() }
            }, "dlm-remote").apply { isDaemon = true }.start()
        }
    }

    private fun handle(client: Socket) {
        client.soTimeout = 10_000
        val address = client.inetAddress
        if (!(address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress)) {
            respond(client, 403, "text/plain", "local network only")
            return
        }
        val input = BufferedInputStream(client.getInputStream())
        val parts = (input.readLine() ?: return).split(' ')
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        val target = parts[1]
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "")
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        val length = headers["content-length"]?.toLongOrNull() ?: 0
        // A file is not read into memory, nor before it is known who sends it.
        val upload = method == "POST" && path == "/api/file"
        val body = if (upload) "" else String(input.readNBytes(length.coerceIn(0, MAX_BODY.toLong()).toInt()), Charsets.UTF_8)
        val value = { name: String ->
            query.split('&').firstOrNull { it.startsWith("$name=") }?.substring(name.length + 1)
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        }

        if (method == "GET" && path == "/") {
            respond(client, 200, "text/html; charset=utf-8", PAGE)
            return
        }
        if (method == "POST" && path == "/login") {
            login(client, body)
            return
        }
        // The phone app's own downloads send the PIN each time, so they resume after this PC restarts.
        val basic = headers["authorization"]?.takeIf { it.startsWith("Basic ") }?.let { sent ->
            runCatching { String(java.util.Base64.getDecoder().decode(sent.substring(6).trim())).substringAfter(':') }.getOrNull()
        }
        val authorised = headers["cookie"].orEmpty().split(';').any { it.trim() == "mdm_remote=$session" } ||
            basic != null && rightPin(basic)
        if (!authorised) {
            respond(client, 401, "application/json", """{"ok":false}""")
            return
        }
        if (method == "GET" && path == "/api/list") {
            respond(client, 200, "application/json", listJson())
            return
        }
        if (method == "GET" && path == "/file") {
            val item = value("id")?.let { id -> list().firstOrNull { it.id == id } }
            val file = item?.let(::fileOf)
            if (file == null) respond(client, 404, "text/plain", "not here any more") else sendFile(client, file, headers)
            return
        }
        // Writes need a header a cross-site form cannot set.
        if (method != "POST" || headers["x-remote"] != "1") {
            respond(client, 403, "application/json", """{"ok":false}""")
            return
        }
        if (upload) {
            val name = com.downloadhub.core.LinkParser.sanitizeFileName(value("name").orEmpty())
            client.soTimeout = 60_000
            val kept = length > 0 && receive(name, length, input)
            respond(client, if (kept) 200 else 507, "application/json", """{"ok":$kept}""")
            return
        }
        val id = value("id")
        when (path) {
            "/api/pause" -> id?.let(pause)
            "/api/resume" -> id?.let(resume)
            "/api/add" -> body.trim().takeIf { it.startsWith("http", true) || it.startsWith("magnet:", true) }?.let(add)
            else -> {
                respond(client, 404, "application/json", """{"ok":false}""")
                return
            }
        }
        respond(client, 200, "application/json", """{"ok":true}""")
    }

    /** Checks a PIN; five wrong ones shut the door for a minute. */
    @Synchronized
    private fun rightPin(given: String): Boolean {
        val now = System.currentTimeMillis()
        val wanted = pin()
        if (now < lockedUntil) return false
        if (wanted.isNotEmpty() && given == wanted) {
            failures = 0
            return true
        }
        if (++failures >= 5) { lockedUntil = now + 60_000; failures = 0 }
        return false
    }

    /** The one file a finished download left, if it is still there; a folder is not sent. */
    private fun fileOf(item: DownloadItem): File? =
        item.location?.takeIf { item.status == DownloadStatus.COMPLETED }?.let(::File)?.takeIf { it.isFile }

    /** Sends [file], or the part of it a resumed download asks for. */
    private fun sendFile(client: Socket, file: File, headers: Map<String, String>) {
        val size = file.length()
        val tag = "\"${size.toString(36)}-${file.lastModified().toString(36)}\""
        val asked = headers["range"]?.takeIf { headers["if-range"] == null || headers["if-range"] == tag }
            ?.let { Regex("bytes=(\\d+)-(\\d*)").matchEntire(it.trim()) }
        val from = asked?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val to = minOf(asked?.groupValues?.get(2)?.toLongOrNull() ?: (size - 1), size - 1)
        val out = client.getOutputStream()
        if (asked != null && (from >= size || from > to)) {
            out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$size\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val name = java.net.URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        out.write(
            buildString {
                append(if (asked == null) "HTTP/1.1 200 OK\r\n" else "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-$to/$size\r\n")
                append("Content-Type: application/octet-stream\r\nContent-Length: ${to - from + 1}\r\nAccept-Ranges: bytes\r\nETag: $tag\r\n")
                append("Content-Disposition: attachment; filename*=UTF-8''$name\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n")
            }.toByteArray()
        )
        java.io.RandomAccessFile(file, "r").use { source ->
            source.seek(from)
            val buffer = ByteArray(128 * 1024)
            var left = to - from + 1
            while (left > 0) {
                val count = source.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (count < 0) break
                out.write(buffer, 0, count)
                left -= count
            }
        }
        out.flush()
    }

    /** One line of the request's head, read as bytes so that a file after it stays whole. */
    private fun InputStream.readLine(): String? {
        val line = java.io.ByteArrayOutputStream()
        while (line.size() < MAX_BODY) {
            val b = read()
            if (b < 0) return if (line.size() == 0) null else line.toString("UTF-8")
            if (b == '\n'.code) return line.toString("UTF-8").trimEnd('\r')
            line.write(b)
        }
        throw java.io.IOException("The request is too long")
    }

    private fun login(client: Socket, body: String) {
        if (rightPin(body.substringAfter("pin=", "").trim())) {
            respond(client, 200, "application/json", """{"ok":true}""",
                "Set-Cookie: mdm_remote=$session; HttpOnly; SameSite=Strict; Path=/")
        } else {
            respond(client, 403, "application/json", """{"ok":false}""")
        }
    }

    private fun listJson(): String = list().joinToString(",", "[", "]") { item ->
        val percent = if (item.totalBytes > 0) (item.bytesDownloaded * 100 / item.totalBytes).toInt() else 0
        """{"id":${q(item.id)},"name":${q(item.fileName)},"status":${q(item.status.name)},""" +
            """"percent":$percent,"speed":${q(com.downloadhub.core.DisplayFormat.speed(item.speedBytesPerSecond))},""" +
            """"size":${q(if (item.totalBytes > 0) com.downloadhub.core.DisplayFormat.bytes(item.totalBytes) else "")},""" +
            """"done":${item.status == DownloadStatus.COMPLETED},"file":${fileOf(item) != null}}"""
    }

    private fun q(text: String): String = buildString {
        append('"')
        text.forEach { c ->
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c < ' ' -> append(' ')
                else -> append(c)
            }
        }
        append('"')
    }

    private fun respond(client: Socket, status: Int, type: String, body: String, extra: String? = null) {
        runCatching {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val head = buildString {
                append("HTTP/1.1 ").append(status).append(' ').append(if (status == 200) "OK" else "Error").append("\r\n")
                append("Content-Type: ").append(type).append("\r\n")
                append("Content-Length: ").append(bytes.size).append("\r\n")
                append("Cache-Control: no-store\r\n")
                extra?.let { append(it).append("\r\n") }
                append("Connection: close\r\n\r\n")
            }
            val out = client.getOutputStream()
            out.write(head.toByteArray())
            out.write(bytes)
            out.flush()
        }
    }

    companion object {
        const val PORT = 38622
        private const val MAX_BODY = 8 * 1024

        @Volatile
        var activePort: Int = 0
            private set

        /** A six-digit PIN. */
        fun newPin(): String = (java.security.SecureRandom().nextInt(900_000) + 100_000).toString()

        /** This computer's address on the local network, for the phone to type. */
        fun lanAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()

        private val PAGE = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Downloads</title>
<style>
body{font-family:system-ui,sans-serif;margin:0;background:#14161a;color:#eee}
main{max-width:640px;margin:0 auto;padding:16px}
h1{font-size:20px}input,button{font:inherit;padding:10px;border-radius:8px;border:1px solid #444;background:#1d2026;color:#eee}
button{cursor:pointer}.row{display:flex;gap:8px;margin:8px 0}.row input{flex:1;min-width:0}
.item{background:#1d2026;border-radius:10px;padding:10px;margin:8px 0}
.bar{height:6px;background:#333;border-radius:3px;margin:6px 0}.bar i{display:block;height:6px;background:#b5e61d;border-radius:3px}
small{color:#9aa}.name{word-break:break-all}
</style></head><body><main>
<h1>Downloads</h1>
<div id="login" hidden><div class="row"><input id="pin" inputmode="numeric" placeholder="PIN shown on your PC"><button id="go">Sign in</button></div><small id="err"></small></div>
<div id="app" hidden>
<div class="row"><input id="link" placeholder="Paste a link or magnet"><button id="add">Add</button></div>
<div id="items"></div></div>
<script>
const H={'X-Remote':'1'};
const el=id=>document.getElementById(id);
async function load(){
 const r=await fetch('/api/list');
 if(r.status===401){el('login').hidden=false;el('app').hidden=true;return}
 el('login').hidden=true;el('app').hidden=false;
 const list=await r.json(), box=el('items');box.textContent='';
 for(const d of list){
  const div=document.createElement('div');div.className='item';
  const n=document.createElement('div');n.className='name';n.textContent=d.name;
  const bar=document.createElement('div');bar.className='bar';const i=document.createElement('i');i.style.width=d.percent+'%';bar.appendChild(i);
  const s=document.createElement('small');s.textContent=d.status+' · '+d.percent+'%'+(d.size?' · '+d.size:'')+(d.speed?' · '+d.speed:'');
  div.append(n,bar,s);
  if(!d.done){
   const b=document.createElement('button');const running=d.status==='RUNNING'||d.status==='QUEUED'||d.status==='RESOLVING';
   b.textContent=running?'Pause':'Resume';b.style.marginLeft='10px';
   b.onclick=async()=>{await fetch('/api/'+(running?'pause':'resume')+'?id='+encodeURIComponent(d.id),{method:'POST',headers:H});load()};
   div.append(b);
  }
  if(d.file){const a=document.createElement('a');a.textContent='Get';a.href='/file?id='+encodeURIComponent(d.id);a.style.cssText='margin-left:10px;color:#b5e61d';div.append(a);}
  box.append(div);
 }
}
el('go').onclick=async()=>{
 const r=await fetch('/login',{method:'POST',body:'pin='+el('pin').value});
 el('err').textContent=r.ok?'':'Wrong PIN, or locked for a minute.';load();
};
el('add').onclick=async()=>{
 const v=el('link').value.trim();if(!v)return;
 await fetch('/api/add',{method:'POST',headers:H,body:v});el('link').value='';setTimeout(load,500);
};
load();setInterval(()=>{if(!el('app').hidden)load()},2000);
</script></main></body></html>"""
    }
}
