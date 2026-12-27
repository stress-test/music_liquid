package vn.liquid.music

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MimeTypes
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.ensureActive
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.concurrent.Executor

data class Track(
    val id: String, val title: String, val artist: String,
    private val initialArt: Bitmap?,
    val artworkUrl: String? = null,
    val permalink: String? = null,
    val releaseDay: String? = null,
    private val covers: Covers? = null
) {
    val art: Bitmap?
        @Composable get() {
            val source = covers ?: return initialArt
            // A reused row must never inherit a pending or completed image for another URI.
            val image = remember(id, source) { mutableStateOf(source.cached(id)) }
            LaunchedEffect(id, source) {
                if (image.value == null) image.value = source.load(id)
            }
            return image.value
        }
}

class Covers(private val decode: (Uri) -> Bitmap?) {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val missing = LruCache<String, Boolean>(512)
    private val decoding = Mutex()

    fun cached(id: String): Bitmap? = cache.get(id)

    suspend fun load(id: String): Bitmap? = withContext(Dispatchers.IO) {
        decoding.withLock {
            ensureActive()
            cached(id)?.let { return@withLock it }
            if (missing.get(id) == true) return@withLock null
            val bitmap = decode(Uri.parse(id))
            if (bitmap == null) missing.put(id, true) else cache.put(id, bitmap)
            bitmap
        }
    }
}

data class ImportProgress(val done: Int = 0, val total: Int = 0, val failed: Int = 0) {
    val active get() = done < total
}

data class MusicUi(
    val tracks: List<Track> = emptyList(),
    val current: Track? = null,
    val playing: Boolean = false,
    private val clock: LongState = mutableLongStateOf(0L),
    val duration: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Boolean = false,
    val buffering: Boolean = false,
    val error: String? = null,
    val queue: List<Track> = emptyList()
) {
    val position: Long get() = clock.longValue
}

// Use the Media3 queue index even when the visible order is shuffled.
internal fun MusicUi.trackFor(id: String?, queueById: Map<String, Track>): Track? {
    if (id == null) return null
    return queueById[id] ?: current?.takeIf { it.id == id }
}

private const val SC_API = "https://api.soundcloud.com/"
internal fun Track.item() = MediaItem.Builder().setMediaId(id).setUri(id)
    .apply { if (id.startsWith(SC_API) || (live && id.endsWith("#hls"))) setMimeType(MimeTypes.APPLICATION_M3U8) }
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist)
        .setExtras(Bundle().apply {
            putString("cover", artworkUrl)
            putString("link", permalink)
            putString("releaseDay", releaseDay)
        }).build()).build()
private fun MediaItem.track() = Track(mediaId, mediaMetadata.title?.toString().orEmpty(),
    mediaMetadata.artist?.toString().orEmpty(), null, mediaMetadata.extras?.getString("cover"),
    mediaMetadata.extras?.getString("link"), mediaMetadata.extras?.getString("releaseDay"))

private const val LIBRARY = "music_library"

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    private val prefs by lazy { getSharedPreferences(LIBRARY, 0) }
    private val handler = Handler(Looper.getMainLooper())
    private val checkpoint = object : Runnable {
        override fun run() {
            val player = session?.player ?: return
            if (player.isPlaying) {
                savePlayback(player)
                handler.postDelayed(this, 10_000L)
            }
        }
    }

    private fun savePlayback(player: Player) {
        val edit = prefs.edit()
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putBoolean("repeatOne", player.repeatMode == Player.REPEAT_MODE_ONE)
        player.currentMediaItem?.let { item ->
            val ended = player.playbackState == Player.STATE_ENDED
            edit.putString("lastTrack", item.mediaId)
                .putLong("lastPosition", if (ended || isStation(item.mediaId)) 0L else player.currentPosition.coerceAtLeast(0L))
        } ?: run {
            if (prefs.getString("lastTrack", null)?.startsWith(SC_API) == true &&
                !prefs.contains("onlineQueue")) edit.remove("lastTrack").remove("lastPosition")
        }
        edit.apply()
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                handler.removeCallbacks(checkpoint)
                if (player.isPlaying) handler.postDelayed(checkpoint, 10_000L)
            }
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED
                )
            ) savePlayback(player)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(liquidMediaSourceFactory(this))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
        if (prefs.getBoolean("repeatOne", false)) player.repeatMode = Player.REPEAT_MODE_ONE
        player.addListener(listener)
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        handler.removeCallbacks(checkpoint)
        session?.run {
            player.removeListener(listener)
            savePlayback(player)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

class Engine(application: Application) : AndroidViewModel(application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val resolver = application.contentResolver
    private val prefs = application.getSharedPreferences(LIBRARY, 0)
    private val clock = mutableLongStateOf(0L)
    private val covers = Covers(::readCover)
    private val progress = MutableStateFlow(ImportProgress())
    val importProgress: StateFlow<ImportProgress> = progress
    private val mutable = MutableStateFlow(MusicUi(clock = clock))
    val ui: StateFlow<MusicUi> = mutable
    private val imports = Mutex()
    private val connection = MediaController.Builder(
        application,
        androidx.media3.session.SessionToken(application, ComponentName(application, PlaybackService::class.java))
    ).buildAsync()
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null
    private var online = emptyList<Track>()
    private var pendingCloud = false
    private var clearOnConnect = false
    private var byId = emptyMap<String, Track>()
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
        }
    }

    init {
        connection.addListener({
            scope.launch {
                val player = runCatching { connection.get() }.getOrNull() ?: return@launch
                controller = player
                player.addListener(listener)
                val action = pending
                pending = null
                pendingCloud = false
                if (clearOnConnect) clearSoundCloud()
                if (player.mediaItemCount == 0) restoreOnline(player)
                appendMissing(player)
                sync(true)
                action?.invoke()
                while (isActive) {
                    delay(250)
                    if (player.isPlaying) clock.longValue = player.currentPosition.coerceAtLeast(0L)
                }
            }
        }, Executor { it.run() })
        scope.launch {
            imports.withLock {
                val saved = withContext(Dispatchers.IO) {
                    val ids = runCatching { JSONArray(prefs.getString("ids", "[]") ?: "[]") }
                        .getOrDefault(JSONArray())
                    List(ids.length()) { Uri.parse(ids.optString(it)) }
                }
                load(saved, false)
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        scope.launch { imports.withLock { load(uris, true) } }
    }

    private suspend fun load(uris: List<Uri>, persist: Boolean) {
        val old = ui.value.tracks
        val known = old.mapTo(hashSetOf()) { it.id }
        val additions = withContext(Dispatchers.IO) {
            val files = uris.distinct().filterNot { it.toString() in known }
            var failed = 0
            progress.value = ImportProgress(total = files.size)
            files.mapIndexedNotNull { index, uri ->
                ensureActive()
                if (persist && uri.scheme == "content") runCatching {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val track = if (uri.scheme == "content") readTrack(uri) else null
                if (track == null) failed++
                progress.value = ImportProgress(index + 1, files.size, failed)
                track
            }
        }
        if (additions.isEmpty()) return
        val all = old + additions
        mutable.value = ui.value.copy(tracks = all, current = ui.value.current ?: all.first())
        if (persist) prefs.edit().putString("ids", JSONArray(all.map { it.id }).toString()).apply()
        controller?.let(::appendMissing)
        sync(true)
    }

    private fun readCover(uri: Uri): Bitmap? = runCatching {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(getApplication<Application>(), uri)
            reader.embeddedPicture?.let(::thumbnail)
        } finally {
            reader.release()
        }
    }.getOrNull()

    private fun readTrack(uri: Uri): Track? = runCatching {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(getApplication<Application>(), uri)
            val title = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
                }
            }.getOrNull() ?: "Không có tiêu đề"
            val artist = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: "Chưa rõ nghệ sĩ"
            Track(uri.toString(), title, artist, null, covers = covers)
        } finally {
            reader.release()
        }
    }.getOrNull()

    private fun thumbnail(bytes: ByteArray): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        opts.inJustDecodeBounds = false
        opts.inSampleSize = 1
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 320) opts.inSampleSize *= 2
        opts.inPreferredConfig = Bitmap.Config.RGB_565
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun restoreOnline(player: Player) {
        val id = prefs.getString("lastTrack", null) ?: return
        if (!isOnlineId(id) || id.startsWith(SC_API)) return
        val saved = runCatching {
            val list = JSONArray(prefs.getString("onlineQueue", "[]") ?: "[]")
            List(list.length()) {
                val row = list.getJSONArray(it)
                Track(row.getString(0), row.getString(1), row.getString(2), null,
                    row.optString(3).takeIf { it.isNotBlank() }, row.optString(4).takeIf { it.isNotBlank() },
                    row.optString(5).takeIf { it.isNotBlank() })
            }.filter { isOnlineId(it.id) && !it.id.startsWith(SC_API) }.distinctBy { it.id }
        }.getOrNull() ?: return
        val index = saved.indexOfFirst { it.id == id }
        if (index < 0) return
        online = saved
        player.setMediaItems(saved.map { it.item() }, index,
            if (isStation(id)) C.TIME_UNSET else prefs.getLong("lastPosition", 0L).coerceAtLeast(0L))
    }

    fun playOnline(results: List<Track>, selected: Track) {
        if (!isOnlineId(selected.id)) return
        val player = controller ?: run { pendingCloud = selected.id.startsWith(SC_API); pending = { playOnline(results, selected) }; return }
        online = (results + selected).filter { isOnlineId(it.id) && it.id.startsWith(SC_API) == selected.id.startsWith(SC_API) }.distinctBy { it.id }
        val index = online.indexOfFirst { it.id == selected.id }
        saveQueue(online)
        player.setMediaItems(online.map { it.item() }, index, if(selected.live) C.TIME_UNSET else 0L)
        player.prepare()
        player.play()
        sync(true)
    }

    private fun saveQueue(queue: List<Track>) {
        if (queue.any { !isOnlineId(it.id) || it.id.startsWith(SC_API) }) {
            prefs.edit().remove("onlineQueue").apply()
            return
        }
        val saved = JSONArray()
        queue.forEach {
            saved.put(JSONArray().put(it.id).put(it.title).put(it.artist)
                .put(it.artworkUrl.orEmpty().substringBefore('?'))
                .put(it.permalink.orEmpty().substringBefore('?')).put(it.releaseDay.orEmpty()))
        }
        prefs.edit().putString("onlineQueue", saved.toString()).apply()
    }

    fun playNext(track: Track): Boolean {
        val player = controller ?: return false
        if (!player.isConnected || player.shuffleModeEnabled ||
            !player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) ||
            !isOnlineId(track.id) || track.id.startsWith(SC_API)) return false
        val current = player.currentMediaItemIndex
        if (current !in 0 until player.mediaItemCount) return false
        val queue = MutableList(player.mediaItemCount) { index ->
            val item = player.getMediaItemAt(index)
            byId[item.mediaId] ?: item.track()
        }
        if (queue[current].id == track.id ||
            queue.any { !isOnlineId(it.id) || it.id.startsWith(SC_API) }) return false
        val existing = queue.indexOfFirst { it.id == track.id }
        // Moving an earlier item also shifts the current item one slot to the left.
        val target = if (existing in 0 until current) current else current + 1
        if (existing < 0) {
            queue.add(target, track)
            player.addMediaItem(target, track.item())
        } else if (existing != target) {
            queue.add(target, queue.removeAt(existing))
            player.moveMediaItem(existing, target)
        }
        // Keep position, play intent and repeat-one unchanged, even after a network failure.
        saveQueue(queue)
        sync(true)
        return true
    }

    private fun appendMissing(player: Player) {
        if (player.mediaItemCount > 0 && isOnlineId(player.getMediaItemAt(0).mediaId)) return
        val existing = (0 until player.mediaItemCount).mapTo(hashSetOf()) { player.getMediaItemAt(it).mediaId }
        val items = ui.value.tracks.filterNot { it.id in existing }.map { it.item() }
        if (items.isEmpty()) return
        // A service still playing in the background owns its queue and position.
        if (existing.isNotEmpty()) {
            player.addMediaItems(items)
            return
        }
        val savedId = prefs.getString("lastTrack", null)
        val index = items.indexOfFirst { it.mediaId == savedId }
        val position = if (index >= 0) prefs.getLong("lastPosition", 0L).coerceAtLeast(0L) else 0L
        // Restore paused. Only explicit playback controls should start audio.
        player.setMediaItems(items, index.coerceAtLeast(0), position)
    }

    private fun sync(refreshQueue: Boolean = false) {
        val p = controller ?: return
        val state = ui.value
        var queue = state.queue
        if (refreshQueue || state.queue.size != p.mediaItemCount) {
            val known = (state.tracks + online).associateBy { it.id }
            val natural = List(p.mediaItemCount) { index ->
                val item = p.getMediaItemAt(index)
                known[item.mediaId] ?: item.track()
            }
            byId = natural.associateBy { it.id }
            online = natural.filter { isOnlineId(it.id) }
            queue = if (p.shuffleModeEnabled) {
                val timeline = p.currentTimeline
                var index = timeline.getFirstWindowIndex(true)
                buildList<Track> {
                    while (index in natural.indices && size < natural.size) {
                        add(natural[index])
                        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
                    }
                }.takeIf { it.size == natural.size } ?: natural
            } else natural
        }
        val id = p.currentMediaItem?.mediaId
        clock.longValue = p.currentPosition.coerceAtLeast(0L)
        mutable.value = state.copy(
            queue = queue,
            current = state.trackFor(id, byId) ?: p.currentMediaItem?.track(),
            buffering = p.playbackState == Player.STATE_BUFFERING,
            error = p.playerError?.let {
                if (id?.startsWith(SC_API)==true && CloudSession.token.value==null) "Cần nhập lại mã SoundCloud."
                else if (id != null && isOnlineId(id)) when (it.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Máy chủ từ chối hoặc không còn bản phát."
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Kết nối gián đoạn. Kiểm tra mạng."
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Định dạng phát không được hỗ trợ."
                    else -> if (isStation(id)) "Chưa kết nối được với đài." else "Chưa mở được bản thu từ nguồn này."
                }
                else "Không mở được tệp nhạc. Hãy chọn lại tệp."
            },
            playing = p.isPlaying,
            duration = p.duration.takeUnless { it == C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L,
            shuffle = p.shuffleModeEnabled,
            repeat = p.repeatMode != Player.REPEAT_MODE_OFF
        )
    }

    fun play(track: Track) {
        if (isOnlineId(track.id)) {
            playOnline(online, track)
            return
        }
        val player = controller ?: run { pendingCloud = false; pending = { play(track) }; return }
        if (player.mediaItemCount > 0 && isOnlineId(player.getMediaItemAt(0).mediaId)) {
            val local = ui.value.tracks
            val target = local.indexOfFirst { it.id == track.id }
            if (target < 0) return
            online = emptyList()
            player.setMediaItems(local.map { it.item() }, target, 0L)
            player.prepare()
            player.play()
            sync(true)
            return
        }
        appendMissing(player)
        val index = (0 until player.mediaItemCount).firstOrNull {
            player.getMediaItemAt(it).mediaId == track.id
        } ?: return
        player.seekToDefaultPosition(index)
        player.prepare()
        player.play()
        sync()
    }

    fun jumpTo(track: Track) {
        val player = controller ?: return
        val index = (0 until player.mediaItemCount).firstOrNull {
            player.getMediaItemAt(it).mediaId == track.id
        } ?: return
        player.seekToDefaultPosition(index)
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
        player.play()
        sync()
    }

    fun clearSoundCloud() {
        if (pendingCloud) {
            pending = null
            pendingCloud = false
        }
        val edit = prefs.edit()
        if (prefs.getString("lastTrack", null)?.startsWith(SC_API) == true) {
            edit.remove("lastTrack").remove("lastPosition")
        }
        val saved = runCatching { JSONArray(prefs.getString("onlineQueue", "[]") ?: "[]") }.getOrNull()
        if (saved?.optJSONArray(0)?.optString(0)?.startsWith(SC_API) == true) edit.remove("onlineQueue")
        edit.apply()
        val player = controller ?: run { clearOnConnect = true; return }
        clearOnConnect = false
        if (player.mediaItemCount == 0 || !player.getMediaItemAt(0).mediaId.startsWith(SC_API)) return
        online = emptyList()
        player.pause()
        player.stop()
        player.clearMediaItems()
        appendMissing(player)
        sync(true)
    }

    fun toggle() {
        val player = controller
        if (player == null || player.mediaItemCount == 0) {
            ui.value.current?.let(::play)
            return
        }
        if (player.playWhenReady && player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED && player.playerError == null) {
            player.pause()
        } else {
            val current = ui.value.current
            if (player.playerError != null && current!=null) invalidateAddress(current.id)
            if (current?.live==true) {
                player.stop()
                player.seekToDefaultPosition()
            } else if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
            player.play()
        }
        sync()
    }

    fun previous() = skip(-1)
    fun next() = skip(1)

    private fun skip(direction: Int) {
        val player = controller ?: return
        appendMissing(player)
        val count = player.mediaItemCount
        if (count == 0) return
        val index = if (direction > 0) player.nextMediaItemIndex else player.previousMediaItemIndex
        val timeline = player.currentTimeline
        val target = when {
            index != C.INDEX_UNSET -> index
            direction > 0 -> timeline.getFirstWindowIndex(player.shuffleModeEnabled)
            else -> timeline.getLastWindowIndex(player.shuffleModeEnabled)
        }
        if (target == C.INDEX_UNSET) return
        player.seekToDefaultPosition(target)
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
        player.play()
        sync()
    }

    fun seek(ms: Long) {
        if (ui.value.current?.live == true) return
        val duration = ui.value.duration
        if (duration <= 0L) return
        controller?.seekTo(ms.coerceIn(0L, duration))
        sync()
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
        sync()
    }

    fun toggleRepeat() {
        val player = controller ?: return
        player.repeatMode = if (ui.value.repeat) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        sync()
    }

    override fun onCleared() {
        scope.cancel()
        controller?.removeListener(listener)
        MediaController.releaseFuture(connection)
        super.onCleared()
    }
}
