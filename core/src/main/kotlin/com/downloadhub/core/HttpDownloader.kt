package com.downloadhub.core

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class HttpDownloader(
    private val store: DownloadStore,
    private val area: WorkArea,
    private val policies: TransferPolicyProvider,
    /**
     * The app-wide cap, shared by every transfer.
     *
     * Must be a single instance held by the caller. One was being created per download
     * inside the engine, which meant each transfer had a private bucket with no limit
     * ever set on it - so the "speed limit" setting did nothing on the desktop at all,
     * while looking like it worked on the phone.
     */
    private val speedLimiter: SpeedLimiter,
    /**
     * This one file's own cap, if it has one.
     *
     * Separate from [speedLimiter] because they answer different questions: the global
     * one stops every download together, this stops one file crowding out the rest.
     */
    private val itemSpeedLimiter: SpeedLimiter? = null,
    /** Resolved destination folder; null means the platform default. */
    private val destinationTreeUri: () -> String? = { null }
) {
    suspend fun download(item: DownloadItem) {
        try {
            transfer(item)
        } catch (e: IOException) {
            when {
                // A network that resets this site: once more, through the relay.
                ResetBypass.isReset(e.message) && ResetBypass.mark(item.url) -> download(item)
                // Some servers turn away any program they do not know: ask once as a browser.
                // A form is not sent twice.
                (e as? HttpStatusException)?.code == 403 && item.userAgent == null && item.request.body.isEmpty() ->
                    download(item.copy(userAgent = BROWSER_AGENT))
                else -> throw e
            }
        }
    }

    private suspend fun transfer(given: DownloadItem) = withContext(Dispatchers.IO) {
        // A row added before the link's own name was understood gets it on its next start.
        val item = rename(given, given.url, null, null)
        if (item !== given) store.updateMetadata(item.id, item.fileName, item.mimeType, item.category, item.totalBytes, System.currentTimeMillis())
        val work = area.workFile(item.id)
        val policy = runCatching { policies.policyFor(item.id) }.getOrDefault(TransferPolicy())
        // Telegram hands one file out a part at a time, so more connections only get in each other's way.
        val connections = if (Telegram.handles(item.url)) 1 else policy.connections
        proxy = policy.proxy
        second = policy.second
        if (item.url.startsWith("ftp://", ignoreCase = true)) {
            downloadFtp(item, work)
            return@withContext
        }
        val segments = SegmentState.fileFor(work)
        // A segment file means this download was started split, and its work file is
        // full-length already - the single-stream path below would read that as done.
        // A form's answer is made afresh each time: one connection, from the start.
        val form = item.request.body.isNotEmpty()
        // All here, only never saved: a split download whose list of parts was already dropped.
        // The link may have died since, so the server is not asked.
        if (!form && !segments.isFile && item.totalBytes > 0 && work.length() == item.totalBytes &&
            item.bytesDownloaded >= item.totalBytes - item.totalBytes / 50
        ) {
            promoteCompleted(item, work, downloaded = item.totalBytes, total = item.totalBytes)
            return@withContext
        }
        if (!form && (connections > 1 || segments.isFile) && downloadSegmented(item, work, segments, connections)) {
            return@withContext
        }
        var attempt = 0
        var drops = 0
        var restart = form
        var named = item

        while (true) {
            ensureActive()
            var existing = if (restart) 0L else work.length()
            if (restart) work.delete()

            val connection = open(item, if (existing > 0) "bytes=$existing-" else null)

            try {
                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_PARTIAL) {
                    val rangeStart = parseContentRangeStart(connection.getHeaderField("Content-Range"))
                    if (existing > 0 && rangeStart != existing) {
                        restart = true
                        attempt++
                        if (attempt < 2) continue
                    }
                } else if (responseCode == HttpURLConnection.HTTP_OK && existing > 0) {
                    existing = 0
                    work.delete()
                } else if (responseCode == 416 && existing > 0 && attempt == 0) {
                    val remoteTotal = parseUnsatisfiedTotal(connection.getHeaderField("Content-Range"))
                    if (remoteTotal == existing) {
                        promoteCompleted(named, work, downloaded = existing, total = remoteTotal)
                        return@withContext
                    }
                    restart = true
                    attempt++
                    if (attempt < 2) continue
                }

                if (responseCode !in 200..299) throw HttpStatusException(responseCode)

                if (existing == 0L && isWebPage(connection.contentType, connection.getHeaderField("Content-Disposition"), item.url, item.fileName)) {
                    throw WebPageException()
                }

                val responseEtag = connection.getHeaderField("ETag")
                val responseLastModified = connection.getHeaderField("Last-Modified")
                val responseMime = connection.contentType?.substringBefore(';')?.trim()
                val total = parseTotal(connection, responseCode, existing)
                val now = System.currentTimeMillis()
                named = rename(item, connection.url.toString(), connection.getHeaderField("Content-Disposition"), responseMime)
                if (named !== item) {
                    store.updateMetadata(item.id, named.fileName, item.mimeType ?: responseMime, named.category, total, now)
                }
                if (responseEtag != null || responseLastModified != null) {
                    store.updateValidators(item.id, responseEtag, responseLastModified, now)
                }
                if (responseMime != null && item.mimeType.isNullOrBlank()) {
                    store.updateMetadata(
                        item.id,
                        named.fileName,
                        responseMime,
                        named.category,
                        total,
                        now
                    )
                } else if (total > 0 && total != item.totalBytes) {
                    store.updateMetadata(
                        item.id,
                        named.fileName,
                        item.mimeType,
                        named.category,
                        total,
                        now
                    )
                }

                val append = responseCode == HttpURLConnection.HTTP_PARTIAL && existing > 0
                var downloaded = existing
                var windowStarted = System.currentTimeMillis()
                var windowBytes = 0L
                var lastUpdate = 0L

                try {
                connection.inputStream.use { input ->
                    FileOutputStream(work, append).use { output ->
                        // A larger read buffer keeps the socket busy on fast links.
                        val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            // Two gates in series: the app-wide cap, then this file's
                            // own if it has one.
                            NetworkMeter.add(count.toLong())
                            speedLimiter.acquire(count)
                            itemSpeedLimiter?.acquire(count)
                            output.write(buffer, 0, count)
                            downloaded += count
                            windowBytes += count
                            val current = System.currentTimeMillis()
                            if (current - lastUpdate >= 400) {
                                val elapsed = (current - windowStarted).coerceAtLeast(1L)
                                val speed = windowBytes * 1000L / elapsed
                                val percent = if (total > 0) {
                                    (downloaded * 100L / total).coerceIn(0, 100).toInt()
                                } else {
                                    0
                                }
                                store.updateProgress(
                                    item.id,
                                    downloaded,
                                    total,
                                    percent,
                                    speed,
                                    estimateEta(total, downloaded, speed),
                                    current
                                )
                                lastUpdate = current
                                windowStarted = current
                                windowBytes = 0
                            }
                        }
                        output.fd.sync()
                    }
                }
                // Java ends a cut-off reply quietly, so the size is what says it is whole.
                if (total > 0 && work.length() < total) throw IOException("The connection closed before the file was complete")
                } catch (dropped: IOException) {
                    // Go again from the bytes already on disk. A form is not sent twice.
                    if (form || ++drops > SEGMENT_RETRIES) throw dropped
                    restart = false
                    delay(1_000L * drops)
                    continue
                }

                val finalSize = work.length()
                val finalTotal = if (total > 0) total else finalSize
                val finalPercent = if (finalTotal > 0) {
                    (finalSize * 100L / finalTotal).coerceIn(0, 100).toInt()
                } else {
                    100
                }
                promoteCompleted(
                    named,
                    work,
                    downloaded = finalSize,
                    total = finalTotal,
                    percent = finalPercent
                )
                return@withContext
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                connection.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        Unit
    }

    /** One FTP connection, continued from the partial file when the server allows it. */
    private suspend fun downloadFtp(item: DownloadItem, work: File) {
        val (client, path) = FtpClient.open(item.url, item.request.username, item.request.password, proxy)
        client.use {
            val total = client.size(path).coerceAtLeast(0L)
            var existing = work.length()
            // Longer than the file on the server: it is not the same file any more.
            if (total > 0 && existing > total) {
                work.delete()
                existing = 0
            }
            if (total > 0 && existing == total) {
                promoteCompleted(item, work, downloaded = total, total = total)
                return
            }
            if (total > 0 && total != item.totalBytes) {
                store.updateMetadata(item.id, item.fileName, item.mimeType, item.category, total, System.currentTimeMillis())
            }
            val (stream, start) = client.retrieve(path, existing)
            var downloaded = start
            var windowStarted = System.currentTimeMillis()
            var windowBytes = 0L
            FileOutputStream(work, start > 0).use { output ->
                val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = stream.read(buffer)
                    if (count < 0) break
                    NetworkMeter.add(count.toLong())
                    speedLimiter.acquire(count)
                    itemSpeedLimiter?.acquire(count)
                    output.write(buffer, 0, count)
                    downloaded += count
                    windowBytes += count
                    val now = System.currentTimeMillis()
                    if (now - windowStarted >= 400) {
                        val speed = windowBytes * 1000L / (now - windowStarted)
                        val percent = if (total > 0) (downloaded * 100L / total).coerceIn(0, 100).toInt() else 0
                        store.updateProgress(item.id, downloaded, total, percent, speed, estimateEta(total, downloaded, speed), now)
                        windowStarted = now
                        windowBytes = 0
                    }
                }
                output.fd.sync()
            }
            client.finish()
            if (total > 0 && work.length() != total) throw IOException("The FTP download was incomplete")
            promoteCompleted(item, work, downloaded = work.length(), total = work.length())
        }
    }

    /** Set from the policy when a download starts; null follows the system proxy. */
    @Volatile
    private var proxy: java.net.Proxy? = null

    @Volatile
    private var second: SecondRoute? = null

    /** One request, with [range] and its If-Range validator when resuming. */
    private fun open(item: DownloadItem, range: String?, other: (URL) -> java.net.URLConnection? = { null }): HttpURLConnection {
        // A file-host page link becomes its direct URL here, so every connection of a
        // download (and a resume later) starts from the real file.
        var url = URL(HostResolver.resolve(item.url, proxy))
        var request = item.request
        if (Telegram.handles(item.url)) {
            // Served by us on the loopback address: no proxy, and time for Telegram to send a part.
            val local = connect(item, URL(Telegram.streamUrl(item.url)), request, range) { it.openConnection(java.net.Proxy.NO_PROXY) }
            local.readTimeout = 10 * 60_000
            if (local.responseCode == 502) throw IOException(local.responseMessage)
            return local
        }
        var connection = connect(item, url, request, range, other)
        // HttpURLConnection follows redirects only within one scheme, and "http moved to
        // https" is the commonest redirect there is.
        var hops = 0
        while (url.protocol == "http" && request.body.isEmpty() && hops++ < 5) {
            // A connection that fails is handed back as it is: callers deal with that where they read the answer.
            val code = try { connection.responseCode } catch (_: IOException) { break }
            val next = httpsUpgrade(url, code, connection.getHeaderField("Location")) ?: break
            connection.disconnect()
            // Cookies and logins were given for one site and stay with it.
            if (!next.host.equals(url.host, ignoreCase = true)) request = HttpRequestOptions()
            url = next
            connection = connect(item, url, request, range, other)
        }
        return connection
    }

    private fun connect(
        item: DownloadItem, url: URL, request: HttpRequestOptions, range: String?,
        other: (URL) -> java.net.URLConnection?
    ): HttpURLConnection {
        val raw = other(url)
            ?: ResetBypass.proxyFor(item.url, proxy)?.let { url.openConnection(it) } ?: url.openConnection()
        return (raw as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 35_000
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", item.userAgent ?: "ODM/1.0")
            // After the engine's own headers, so one typed for this download wins.
            request.applyTo(this)
            if (range != null) {
                setRequestProperty("Range", range)
                item.etag?.let { setRequestProperty("If-Range", it) }
                    ?: item.lastModified?.let { setRequestProperty("If-Range", it) }
            }
            request.sendBody(this)
        }
    }

    /** The server stopped answering byte ranges, so the split copy cannot be finished. */
    private class RangesRefused(message: String) : IOException(message)

    /**
     * Fetches the file over several connections at once, one byte range each.
     *
     * Returns false - having left nothing behind - when the server does not take ranges or
     * will not say how big the file is, and the caller falls back to one stream.
     */
    private suspend fun downloadSegmented(
        given: DownloadItem,
        work: File,
        segmentFile: File,
        connections: Int
    ): Boolean = coroutineScope {
        var item = given
        val saved = segmentFile.isFile
        var state = SegmentState.read(segmentFile)?.takeIf { it.total == work.length() }
        if (state == null) {
            // The work file is full-length from the start, so without its list it is only holes.
            if (saved) work.delete()
            segmentFile.delete()
            // A partial from one stream - started before the connection count was raised -
            // is finished the way it was begun rather than thrown away.
            if (work.length() > 0L) return@coroutineScope false
            val (total, named) = probeRangeTotal(item) ?: return@coroutineScope false
            item = named
            // Below two segments' worth the split costs more than it saves.
            if (total < 2 * SegmentState.MIN_SEGMENT_BYTES) return@coroutineScope false
            state = SegmentState.plan(total, connections)
            work.delete()
            state.write(segmentFile)
            RandomAccessFile(work, "rw").use { it.setLength(total) }
        }
        val source = item
        val plan = state
        val total = plan.total

        val others = mirrorsOf(source, work)
        // Read once, and only if a mirror is there to be compared with it.
        val own = lazy { sample(source, total) }

        try {
            FileChannel.open(work.toPath(), StandardOpenOption.WRITE).use { channel ->
                val ticker = launch { reportProgress(source.id, plan, segmentFile) }
                try {
                    // Its own scope, so a worker's failure comes out of it as that failure
                    // rather than as the cancellation of everything around it.
                    // Again while a range is left over from a worker the server turned away.
                    while (!plan.isComplete) {
                        val working = AtomicInteger(connections)
                        coroutineScope {
                            repeat(connections) { worker ->
                                // Every other one takes the second network, if there is one.
                                val route = second?.takeIf { worker % 2 == 1 }
                                launch(Dispatchers.IO) {
                                    // The connections are shared out over the addresses; one that does not
                                    // hold this very file, or stops answering, gives its place to the first.
                                    var from = others.getOrNull(worker % (others.size + 1) - 1)
                                        ?.takeIf { mirror -> own.value?.let { it.contentEquals(sample(mirror, total)) } == true } ?: source
                                    // Each worker keeps taking ranges until none is left to share.
                                    while (true) {
                                        val segment = plan.steal() ?: plan.takeTail() ?: break
                                        if (from === source) {
                                            if (!fetchSegment(source, segment, channel, working, route)) return@launch
                                            continue
                                        }
                                        val served = try {
                                            fetchSegment(from, segment, channel, working, route, retries = 0)
                                        } catch (error: IOException) {
                                            null
                                        }
                                        if (served != true) {
                                            if (served == false) working.incrementAndGet()
                                            segment.active = false
                                            from = source
                                        }
                                    }
                                    working.decrementAndGet()
                                }
                            }
                        }
                    }
                } finally {
                    ticker.cancel()
                    // Whatever happened - paused, failed, done - the next resume starts
                    // from what is actually on disk.
                    channel.force(false)
                    plan.write(segmentFile)
                }
            }
        } catch (refused: RangesRefused) {
            // The file changed on the server or it stopped taking ranges: the pieces
            // already fetched cannot be trusted together, so start again in one stream.
            segmentFile.delete()
            work.delete()
            return@coroutineScope false
        }

        // The list goes last: a save that fails or is cut short is then done again from
        // disk, without the link, which may have expired.
        promoteCompleted(source, work, downloaded = total, total = total)
        segmentFile.delete()
        true
    }

    /** The other addresses of [item], each asked plainly: cookies, logins and validators belong to the first. */
    private fun mirrorsOf(item: DownloadItem, work: File): List<DownloadItem> =
        (item.mirrors + FileSources.read(FileSources.fileFor(work))?.urls.orEmpty()).distinct()
            .filter { it != item.url && it.startsWith("http", ignoreCase = true) }
            .map { item.copy(url = it, mirrors = emptyList(), etag = null, lastModified = null, request = HttpRequestOptions()) }

    /** Some bytes from the middle of the file, or null when it is not [total] long or does not take ranges. */
    private fun sample(item: DownloadItem, total: Long): ByteArray? = try {
        val size = minOf(SAMPLE_BYTES, total)
        readRange(item, (total - size) / 2, size.toInt(), total)
    } catch (error: IOException) {
        null
    }

    private fun readRange(item: DownloadItem, from: Long, size: Int, total: Long): ByteArray {
        val connection = open(item, "bytes=$from-${from + size - 1}")
        try {
            val range = connection.getHeaderField("Content-Range")
            if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL || parseContentRangeStart(range) != from || parseUnsatisfiedTotal(range) != total) {
                throw IOException("That address holds a different file")
            }
            return ByteArray(size).also { java.io.DataInputStream(connection.inputStream).readFully(it) }
        } finally {
            connection.disconnect()
        }
    }

    /** Fetches again every part that does not match its published checksum, from the other addresses first. */
    private suspend fun repair(item: DownloadItem, work: File) {
        val known = FileSources.read(FileSources.fileFor(work)) ?: return
        val total = work.length()
        var broken = known.broken(work)
        val sources = mirrorsOf(item, work) + item
        // With one checksum for the whole file, a repair is the whole download again: done once.
        for (source in if (known.hashes.size == 1) sources.take(1) else sources) {
            if (broken.isEmpty()) break
            try {
                RandomAccessFile(work, "rw").use { output ->
                    broken.forEach { part ->
                        var at = part.first
                        while (at <= part.last) {
                            currentCoroutineContext().ensureActive()
                            val bytes = readRange(source, at, minOf(REPAIR_BYTES, part.last - at + 1).toInt(), total)
                            NetworkMeter.add(bytes.size.toLong())
                            speedLimiter.acquire(bytes.size)
                            itemSpeedLimiter?.acquire(bytes.size)
                            output.seek(at)
                            output.write(bytes)
                            at += bytes.size
                        }
                    }
                }
            } catch (error: IOException) {
                continue
            }
            broken = known.broken(work)
        }
        if (broken.isNotEmpty()) throw ChecksumException()
        FileSources.fileFor(work).delete()
    }

    /**
     * Waits out the last bytes with the other connections, and shares them if they crawl:
     * one slow connection must not hold a whole file at 99%. Null once there is nothing to do.
     */
    private suspend fun SegmentState.takeTail(): Segment? {
        withTimeoutOrNull(SLOW_TAIL_MILLIS) { while (!isComplete) delay(50) }
        return steal(SegmentState.TAIL_SPLIT_BYTES)
    }

    /**
     * [item] under the name its server gives it, and the category that goes with it.
     *
     * The name was guessed from the link when it was added; the response knows better
     * (Content-Disposition, the URL after redirects, the type). A name the user typed
     * differs from the guess and is left alone, and so is a category they picked.
     */
    private fun rename(item: DownloadItem, url: String, disposition: String?, mime: String?): DownloadItem {
        val guesses = setOf("download", LinkParser.fileNameFrom(item.url, null, item.mimeType), LinkParser.pathName(item.url))
        if (item.fileName !in guesses) return item
        val better = LinkParser.resolveDownloadName(url, disposition, mime, item.fileName)
        // A redirect to an address without a real name must not cost the file the one it has.
        val said = LinkParser.dispositionName(disposition)
        val nameless = if (said != null) '.' !in said else !LinkParser.hasKnownType(LinkParser.fileNameFrom(url))
        if (better == item.fileName || (nameless && LinkParser.hasKnownType(item.fileName))) return item
        val guessedCategory = LinkParser.categoryFor(item.source, item.fileName, item.mimeType)
        val category = if (item.category == guessedCategory) LinkParser.categoryFor(item.source, better, item.mimeType ?: mime) else item.category
        return item.copy(fileName = better, category = category)
    }

    /** The full size and the name, if the server answers a one-byte range with a 206 that says the size. */
    private fun probeRangeTotal(item: DownloadItem): Pair<Long, DownloadItem>? {
        val connection = open(item, "bytes=0-0")
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) return null
            // Left to the single-stream path, which reports it.
            if (isWebPage(connection.contentType, connection.getHeaderField("Content-Disposition"), item.url, item.fileName)) return null
            val total = parseUnsatisfiedTotal(connection.getHeaderField("Content-Range"))?.takeIf { it > 0 }
                ?: return null
            val now = System.currentTimeMillis()
            val etag = connection.getHeaderField("ETag")
            val lastModified = connection.getHeaderField("Last-Modified")
            if (etag != null || lastModified != null) store.updateValidators(item.id, etag, lastModified, now)
            val mime = connection.contentType?.substringBefore(';')?.trim()
            val named = rename(item, connection.url.toString(), connection.getHeaderField("Content-Disposition"), mime)
            store.updateMetadata(item.id, named.fileName, item.mimeType ?: mime, named.category, total, now)
            total to named
        } catch (error: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /**
     * One worker: fills [segment] from where it got to, retrying a dropped connection.
     * False when the server turned this connection away while others are still being
     * served: the range goes back for one of them and this worker stops.
     */
    private suspend fun fetchSegment(
        item: DownloadItem,
        segment: Segment,
        channel: FileChannel,
        working: AtomicInteger,
        route: SecondRoute?,
        retries: Int = SEGMENT_RETRIES
    ): Boolean {
        val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
        var failures = 0
        while (!segment.isComplete) {
            currentCoroutineContext().ensureActive()
            val from = segment.next
            // Only what really came over the second network counts against it.
            var extra = false
            val connection = open(item, "bytes=$from-${segment.end}") { url -> route?.open(url)?.also { extra = true } }
            try {
                val code = connection.responseCode
                val start = parseContentRangeStart(connection.getHeaderField("Content-Range"))
                if (code >= 400 && code != 416) throw HttpStatusException(code)
                if (code != HttpURLConnection.HTTP_PARTIAL || start != from) {
                    throw RangesRefused("Server answered a range with HTTP $code")
                }
                connection.inputStream.use { input ->
                    while (!segment.isComplete) {
                        currentCoroutineContext().ensureActive()
                        // Not below 0: another worker may have just taken the rest of this range.
                        val wanted = (segment.length - segment.done).coerceIn(0L, buffer.size.toLong()).toInt()
                        val count = input.read(buffer, 0, wanted)
                        if (count < 0) break
                        NetworkMeter.add(count.toLong())
                        speedLimiter.acquire(count)
                        itemSpeedLimiter?.acquire(count)
                        val bytes = ByteBuffer.wrap(buffer, 0, count)
                        var position = segment.next
                        while (bytes.hasRemaining()) position += channel.write(bytes, position)
                        segment.done += count
                        if (extra && route?.used(count.toLong()) == false) break
                    }
                }
                // A reply with nothing in it counts, or a broken server is asked forever.
                if (segment.next == from && !segment.isComplete) throw IOException("The server sent nothing")
                failures = 0
            } catch (refused: RangesRefused) {
                // A carrier that rewrites replies must not throw away what Wi-Fi fetched.
                if (route != null && working.decrementAndGet() > 0) {
                    segment.active = false
                    return false
                }
                if (route != null) working.incrementAndGet()
                throw refused
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                // A second network that fails is dropped, and the first carries on.
                val refusedExtra = route != null || (error as? HttpStatusException)?.code in listOf(403, 429, 503)
                if (refusedExtra) {
                    if (working.decrementAndGet() > 0) {
                        segment.active = false
                        return false
                    }
                    working.incrementAndGet()
                }
                // A gone link stays gone. A 403 may be a limit on connections that is about to clear.
                val allowed = when ((error as? HttpStatusException)?.code) {
                    401, 404, 410 -> minOf(retries, 1)
                    403 -> minOf(retries, 3)
                    else -> retries
                }
                if (++failures > allowed) throw error
                delay(1_000L * failures)
            } finally {
                connection.disconnect()
            }
        }
        return true
    }

    /** Publishes speed and progress every 400 ms, and saves the segment file every few seconds. */
    private suspend fun reportProgress(id: String, plan: SegmentState, segmentFile: File) {
        var lastBytes = plan.downloaded
        var lastTime = System.currentTimeMillis()
        var lastSaved = lastTime
        while (true) {
            delay(400)
            val now = System.currentTimeMillis()
            val bytes = plan.downloaded
            val speed = (bytes - lastBytes) * 1000L / (now - lastTime).coerceAtLeast(1L)
            val percent = (bytes * 100L / plan.total).coerceIn(0, 100).toInt()
            store.updateProgress(id, bytes, plan.total, percent, speed, estimateEta(plan.total, bytes, speed), now)
            lastBytes = bytes
            lastTime = now
            if (now - lastSaved >= 3_000L) {
                runCatching { plan.write(segmentFile) }
                lastSaved = now
            }
        }
    }

    private suspend fun promoteCompleted(
        item: DownloadItem,
        work: File,
        downloaded: Long = work.length(),
        total: Long = if (item.totalBytes > 0) item.totalBytes else downloaded,
        percent: Int = 100
    ) {
        repair(item, work)
        val now = System.currentTimeMillis()
        // Saving can mean copying the whole file, so the row must not sit at 99% meanwhile.
        store.updateProgress(item.id, downloaded, total, percent, 0, -1, now)
        val published = area.publishFile(
            source = work,
            preferredName = item.fileName,
            destinationTreeUri = destinationTreeUri(),
            // The engine already worked out what kind of file this is from the
            // response, so the platform files it without re-reading the extension.
            category = item.category
        )
        store.updateOutputPath(item.id, published.location, now)
        store.updateProgress(item.id, downloaded, total, percent, 0, -1, now)
        store.setStatus(item.id, DownloadStatus.COMPLETED, null, now)
        if (!published.location.startsWith("content:")) {
            area.scan(File(published.location))
        }
    }

    private fun parseContentRangeStart(value: String?): Long? =
        value?.substringAfter("bytes ", "")?.substringBefore('-')?.trim()?.toLongOrNull()

    private fun parseUnsatisfiedTotal(value: String?): Long? =
        value?.substringAfter('/')?.trim()?.toLongOrNull()

    private fun parseTotal(connection: HttpURLConnection, responseCode: Int, existing: Long): Long {
        val contentRangeTotal = connection.getHeaderField("Content-Range")
            ?.substringAfter('/', "")
            ?.trim()
            ?.toLongOrNull()
        if (contentRangeTotal != null && contentRangeTotal > 0) return contentRangeTotal
        val length = connection.contentLengthLong
        return if (length > 0) {
            if (responseCode == HttpURLConnection.HTTP_PARTIAL) existing + length else length
        } else {
            0
        }
    }

    private fun estimateEta(total: Long, downloaded: Long, speed: Long): Long {
        if (total <= 0 || speed <= 0 || downloaded >= total) return -1
        return (total - downloaded) / speed
    }

    private companion object {
        const val TRANSFER_BUFFER_BYTES = 256 * 1024
        /** Dropped connections one segment survives before the download fails. */
        const val SEGMENT_RETRIES = 4
        /** How long the last bytes may take before the idle connections share them. */
        const val SLOW_TAIL_MILLIS = 2_000L
        /** How much of a mirror is compared with the first address before it is trusted. */
        const val SAMPLE_BYTES = 64L * 1024
        const val REPAIR_BYTES = 1L * 1024 * 1024
        const val BROWSER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    }
}

/** Where an http request was redirected to, when that is an https address; else null. */
internal fun httpsUpgrade(from: URL, code: Int, location: String?): URL? {
    if (code !in setOf(301, 302, 303, 307, 308) || location == null) return null
    return runCatching { URL(from, location) }.getOrNull()?.takeIf { it.protocol == "https" }
}

private class HttpStatusException(val code: Int) : IOException("Server returned HTTP $code")

/** Not a connection problem, so not tried again by itself. */
class ChecksumException : Exception("The file does not match its publisher's checksum")

/** The address answered with a web page: the app hands the row to yt-dlp rather than save the page. */
class WebPageException : IOException("This link is a web page, not a file")

/** A page nobody asked for: not an attachment, and neither the link nor the row's name says .html. */
internal fun isWebPage(contentType: String?, disposition: String?, url: String, fileName: String): Boolean {
    val mime = contentType.orEmpty().substringBefore(';').trim().lowercase()
    if (mime != "text/html" && mime != "application/xhtml+xml") return false
    if (disposition.orEmpty().trim().startsWith("attachment", true)) return false
    val wanted = Regex("""\.(x?html?|mht)$""", RegexOption.IGNORE_CASE)
    return !wanted.containsMatchIn(url.substringBefore('?').substringBefore('#')) && !wanted.containsMatchIn(fileName)
}
