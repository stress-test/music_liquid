@file:Suppress("DEPRECATION")

package vn.liquid.music

import android.app.NotificationManager
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState as PS
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.support.v4.media.MediaBrowserCompat
import androidx.compose.runtime.*

// Android authorizes active-session discovery via this component. There are no
// posted/removed callbacks, no notification queries and no persisted session data.
class SessionAccess : NotificationListenerService()

internal data class RemoteState(
    val installed: Boolean = false,
    val access: Boolean = false,
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val browsing: Boolean = false,
    val track: Track? = null,
    val current: Pick? = null,
    val queue: List<Pick> = emptyList(),
    val actions: Long = 0L,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val duration: Long = 0L,
    val position: Long = 0L,
    val updatedAt: Long = 0L,
    val speed: Float = 1f
) {
    fun supports(action: Long) = connected && (actions and action) != 0L
    fun elapsed(): Long {
        val delta = if (playing && updatedAt > 0L) (SystemClock.elapsedRealtime() - updatedAt).coerceAtLeast(0L) else 0L
        return (position + (delta * speed).toLong()).coerceIn(0L, duration.takeIf { it>0 } ?: Long.MAX_VALUE)
    }
    val canSearch get() = supports(PS.ACTION_PLAY_FROM_SEARCH) || supports(PS.ACTION_PREPARE_FROM_SEARCH)
    fun canSelect(song: Pick): Boolean {
        if (!connected) return false
        val pick = if (song.queueId == null) queueMatch(song,queue) ?: song else song
        if (pick.uri != null) return supports(PS.ACTION_PLAY_FROM_URI) || supports(PS.ACTION_PREPARE_FROM_URI)
        if (pick.queueId != null) {
            if (pick.queueId == current?.queueId) return playing || canToggle
            if (supports(PS.ACTION_SKIP_TO_QUEUE_ITEM)) return true
        }
        if (pick.mediaId != null && (supports(PS.ACTION_PLAY_FROM_MEDIA_ID) || supports(PS.ACTION_PREPARE_FROM_MEDIA_ID))) return true
        if (current != null && queueMatch(pick,listOf(current)) != null && (playing || canToggle)) return true
        return canSearch && pick.term.isNotBlank()
    }
    val canToggle get() = supports(PS.ACTION_PLAY_PAUSE) || supports(if (playing) PS.ACTION_PAUSE else PS.ACTION_PLAY)
}

/** Scoped to the selected provider on the visible remote panel. Only public Android transports, never a web or activity fallback. */
internal class SessionRemote(context: Context, private val target: String = YT_PACKAGE) {
    val title = if (target==SPOTIFY_PACKAGE) SPOTIFY_TAB else "YouTube Music"
    val shortName = if (target==SPOTIFY_PACKAGE) SPOTIFY_TAB else YT_TAB
    fun trackUri(value:String) = if (target==SPOTIFY_PACKAGE) spotifyTrack(value) else songLink(value)
    private val app = context.applicationContext
    private val key = ComponentName(app,SessionAccess::class.java)
    private val sessions = app.getSystemService(MediaSessionManager::class.java)
    private val notices = app.getSystemService(NotificationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var watching = false
    private var browser: MediaBrowserCompat? = null
    private var controller: MediaController? = null
    private var callback: MediaController.Callback? = null
    private var pending: PendingPlay? = null
    private var canResumeSelection = false
    private var searchVersion = 0
    var state by mutableStateOf(RemoteState())
        private set
    var info by mutableStateOf("")
        private set
    var results by mutableStateOf(emptyList<Pick>())
        private set
    var looking by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    private val changed = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        if (started && watching) select(controllers.orEmpty())
    }
    private val expiry = Runnable { read(expired = true) }
    private val connectExpiry = Runnable {
        if (state.connecting) {
            closeBrowser()
            state = state.copy(connecting = false, browsing = false)
        }
    }
    private val lookupExpiry = Runnable { resetLookup() }

    fun start() {
        stop()
        started = true
        val installed = runCatching { app.packageManager.getApplicationInfo(target,0).enabled }.getOrDefault(false)
        state = RemoteState(installed = installed)
        if (!installed) return
        val access = if (Build.VERSION.SDK_INT >= 27) {
            notices.isNotificationListenerAccessGranted(key)
        } else {
            Settings.Secure.getString(app.contentResolver,"enabled_notification_listeners")
                ?.split(':')?.any { ComponentName.unflattenFromString(it) == key } == true
        }
        state = state.copy(access = access)
        if (access) {
            try {
                sessions.addOnActiveSessionsChangedListener(changed, key, handler)
                watching = true
                select(sessions.getActiveSessions(key))
            } catch (_: SecurityException) {
                state = state.copy(access = false)
            }
        }
        // Use only services the provider exports and permits us to bind to.
        val discover = Intent("android.media.browse.MediaBrowserService").setPackage(target)
        val service = app.packageManager.queryIntentServices(discover,0).map { it.serviceInfo }
            .firstOrNull { it.exported && it.enabled && it.packageName == target &&
                (it.permission == null || app.checkSelfPermission(it.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
            ?: return
        state = state.copy(connecting = true)
        val component = ComponentName(service.packageName,service.name)
        lateinit var candidate: MediaBrowserCompat
        val link = object: MediaBrowserCompat.ConnectionCallback() {
            override fun onConnected() {
                if (!started || browser !== candidate) return
                handler.removeCallbacks(connectExpiry)
                val peer = browserController()
                if (peer == null) { onConnectionFailed(); return }
                if (controller == null) attach(peer)
                state = state.copy(connecting = false, browsing = peer.sessionToken == controller?.sessionToken)
            }
            override fun onConnectionSuspended() = onConnectionFailed()
            override fun onConnectionFailed() {
                if (browser !== candidate) return
                closeBrowser()
                state = state.copy(connecting = false, browsing = false)
                refreshActive()
            }
        }
        try {
            candidate = MediaBrowserCompat(app, component, link, null)
            browser = candidate
            handler.postDelayed(connectExpiry,5500)
            candidate.connect()
        } catch (_: RuntimeException) {
            closeBrowser()
            state = state.copy(connecting = false)
        }
    }

    private fun browserController(): MediaController? = runCatching {
        val token = browser?.takeIf { it.isConnected }?.sessionToken?.token as? MediaSession.Token
        token?.let { MediaController(app,it) }?.takeIf { it.packageName == target }
    }.getOrNull()

    private fun select(peers: List<MediaController>) {
        val choices = peers.filter { it.packageName == target }
        val selected = choices.firstOrNull { it.playbackState?.state == PS.STATE_PLAYING }
            ?: choices.firstOrNull { it.sessionToken == controller?.sessionToken }
            ?: choices.firstOrNull() ?: browserController()
        attach(selected)
    }

    private fun refreshActive() {
        if (!started) return
        val peers = if (watching) runCatching { sessions.getActiveSessions(key) }.getOrDefault(emptyList())
            else emptyList()
        select(peers)
    }

    private fun closeBrowser() {
        handler.removeCallbacks(connectExpiry)
        resetLookup()
        val old = browser
        browser = null
        runCatching { old?.disconnect() }
    }

    fun stop() {
        started = false
        if (watching) runCatching { sessions.removeOnActiveSessionsChangedListener(changed) }
        watching = false
        handler.removeCallbacksAndMessages(null)
        closeBrowser()
        detach()
        info = ""
        state = RemoteState()
    }

    private fun detach() {
        val old = controller
        controller = null
        callback?.let { cb -> runCatching { old?.unregisterCallback(cb) } }
        callback = null
        resetLookup()
        finish("")
        state = RemoteState(installed = state.installed, access = state.access, connecting = state.connecting)
    }

    // Same package check for both browser and active-session paths.
    internal fun attach(peer: MediaController?) {
        if (peer != null && peer.packageName != target) return
        if (peer?.sessionToken == controller?.sessionToken) return
        detach()
        if (peer == null) return
        controller = peer
        val cb = object : MediaController.Callback() {
            private fun sync() { if (controller === peer) read() }
            override fun onPlaybackStateChanged(state: PS?) = sync()
            override fun onMetadataChanged(metadata: MediaMetadata?) = sync()
            override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = sync()
            override fun onSessionDestroyed() {
                if (controller !== peer) return
                closeBrowser()
                detach()
                info = "Phiên đã kết thúc. Hãy kết nối lại."
            }
        }
        callback = cb
        try {
            peer.registerCallback(cb,handler)
            state = state.copy(connected = true, browsing = browserController()?.sessionToken == peer.sessionToken)
            read()
        } catch (_: RuntimeException) { detach() }
    }

    private fun read(expired: Boolean = false) {
        val peer = controller ?: return
        try {
            val ps = peer.playbackState
            val meta = peer.metadata
            val desc = meta?.description
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: desc?.title?.toString().orEmpty()
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
                ?: desc?.subtitle?.toString().orEmpty()
            val current = if (title.isBlank()) null else Pick(title,artist,desc?.mediaId,
                ps?.activeQueueItemId?.takeIf { it != MediaSession.QueueItem.UNKNOWN_ID.toLong() },
                desc?.mediaUri?.toString()?.let(::trackUri))
            val cover = desc?.iconBitmap?.takeUnless { it.isRecycled }
            val queue = peer.queue.orEmpty().mapNotNull { item ->
                val d = item.description
                val name = d.title?.toString()?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
                Pick(name,d.subtitle?.toString().orEmpty(),d.mediaId,item.queueId)
            }
            state = state.copy(
                current = current, queue = queue,
                track = current?.let { Track("remote:" + (it.mediaId ?: it.term), it.title, it.artist, cover) },
                actions = ps?.actions ?: 0L, playing = ps?.state == PS.STATE_PLAYING,
                buffering = ps?.state == PS.STATE_BUFFERING || ps?.state == PS.STATE_CONNECTING,
                duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
                position = ps?.position?.coerceAtLeast(0L) ?: 0L, updatedAt = ps?.lastPositionUpdateTime ?: 0L,
                speed = ps?.playbackSpeed ?: 1f)
            if (ps?.state == PS.STATE_ERROR) {
                finish("${this.title} báo lỗi phát. Kiểm tra tài khoản hoặc chọn bài khác.")
                return
            }
            val request = pending ?: return
            // Some providers prepare the selection without starting their player.
            if (!expired && canResumeSelection && ps?.state == PS.STATE_PAUSED &&
                request.selected(current) && state.canToggle) {
                canResumeSelection = false
                send { play() }
                return
            }
            when (request.status(current,state.playing,expired)) {
                RequestStatus.PLAYING -> finish("${this.title} đã xác nhận phát bài.")
                RequestStatus.OTHER_TRACK -> finish("Phiên đang phát một bài khác. Kiểm tra tên bài bên dưới.")
                RequestStatus.NO_CHANGE -> finish("Chưa xác nhận được bài yêu cầu. Thử chọn bài trong hàng đợi.")
                RequestStatus.WAITING -> Unit
            }
        } catch (_: RuntimeException) {
            detach()
            info = "Mất kết nối với phiên nhạc."
        }
    }

    private fun resetLookup() {
        searchVersion++
        handler.removeCallbacks(lookupExpiry)
        looking = false
        results = emptyList()
    }

    fun search(query: String) {
        resetLookup()
        val source = browser ?: return
        if (!state.browsing || !source.isConnected || query.isBlank() || query.contains("://")) return
        val version = searchVersion
        looking = true
        handler.postDelayed(lookupExpiry, 6000)
        try {
            source.search(query.trim().take(180), null, object : MediaBrowserCompat.SearchCallback() {
                override fun onSearchResult(query: String, extras: Bundle?, items: MutableList<MediaBrowserCompat.MediaItem>) {
                    if (version != searchVersion || browser !== source) return
                    handler.removeCallbacks(lookupExpiry)
                    looking = false
                    results = items.filter { it.isPlayable }.mapNotNull { item ->
                        val d = item.description
                        val title = d.title?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                        Pick(title,d.subtitle?.toString().orEmpty(),d.mediaId)
                    }.distinctBy { it.mediaId ?: it.term }.take(40)
                }
                override fun onError(query: String, extras: Bundle?) {
                    if (version == searchVersion) resetLookup()
                }
            })
        } catch (_: RuntimeException) { resetLookup() }
    }

    private fun finish(message: String) {
        handler.removeCallbacks(expiry)
        pending = null
        canResumeSelection = false
        busy = false
        info = message
    }

    private fun send(block: MediaController.TransportControls.() -> Unit) {
        val targetController = controller ?: return
        try { block(targetController.transportControls) }
        catch (_: RuntimeException) { finish("Phiên đã từ chối lệnh điều khiển.") }
    }

    fun play(song: Pick) {
        if (controller == null || busy || (song.uri != null && trackUri(song.uri)==null)) return
        val pick = if (song.queueId == null) queueMatch(song, state.queue) ?: song else song
        val current = state.current
        if ((pick.queueId != null && pick.queueId == current?.queueId) ||
            (pick.queueId == null && current != null && queueMatch(pick,listOf(current)) != null && (state.playing || state.canToggle))) {
            if (!state.playing && state.canToggle) toggle()
            else info = if (state.playing) "Bài này đang phát." else "Phiên không cho tiếp tục phát."
            return
        }
        val uri = pick.uri?.let(::trackUri)
        var preparing = false
        val action: MediaController.TransportControls.() -> Unit = when {
            pick.queueId != null && state.supports(PS.ACTION_SKIP_TO_QUEUE_ITEM) ->
                { -> skipToQueueItem(pick.queueId) }
            pick.mediaId != null && state.supports(PS.ACTION_PLAY_FROM_MEDIA_ID) ->
                { -> playFromMediaId(pick.mediaId,null) }
            pick.mediaId != null && state.supports(PS.ACTION_PREPARE_FROM_MEDIA_ID) -> {
                preparing = true
                val prepare: MediaController.TransportControls.() -> Unit = { prepareFromMediaId(pick.mediaId,null) }
                prepare
            }
            uri != null && state.supports(PS.ACTION_PLAY_FROM_URI) ->
                { -> playFromUri(Uri.parse(uri),null) }
            uri != null && state.supports(PS.ACTION_PREPARE_FROM_URI) -> {
                preparing = true
                val prepare: MediaController.TransportControls.() -> Unit = { prepareFromUri(Uri.parse(uri),null) }
                prepare
            }
            pick.uri == null && pick.term.isNotBlank() && state.canSearch -> {
                val term = pick.term.take(220)
                val extras = Bundle().apply {
                    putString(SearchManager.QUERY,term)
                    putString(MediaStore.EXTRA_MEDIA_FOCUS, if (pick.artist.isNotBlank())
                        MediaStore.Audio.Media.ENTRY_CONTENT_TYPE else "vnd.android.cursor.item/*")
                    if (pick.artist.isNotBlank()) {
                        putString(MediaStore.EXTRA_MEDIA_TITLE,pick.title)
                        putString(MediaStore.EXTRA_MEDIA_ARTIST,pick.artist)
                    }
                }
                preparing = !state.supports(PS.ACTION_PLAY_FROM_SEARCH)
                val searchAction: MediaController.TransportControls.() -> Unit = {
                    if (preparing) prepareFromSearch(term,extras) else playFromSearch(term,extras)
                }
                searchAction
            }
            else -> {
                info = "Phiên không hỗ trợ phát theo yêu cầu này. Thử chọn bài trong hàng đợi."
                return
            }
        }
        canResumeSelection = preparing || !state.playing
        pending = PendingPlay(pick,state.current,state.playing)
        busy = true
        info = "Đang chờ $title xác nhận…"
        handler.postDelayed(expiry, 10000L)
        send(action)
    }

    fun toggle() {
        if (!state.canToggle) return
        finish("")
        val wasPlaying = state.playing
        send { if (wasPlaying) pause() else play() }
    }

    fun skip(next: Boolean) {
        if (!state.supports(if (next) PS.ACTION_SKIP_TO_NEXT else PS.ACTION_SKIP_TO_PREVIOUS)) return
        finish("")
        send { if (next) skipToNext() else skipToPrevious() }
    }

    fun seek(value: Long) {
        if (state.duration > 0 && state.supports(PS.ACTION_SEEK_TO))
            send { seekTo(value.coerceIn(0,state.duration)) }
    }
}
