package vn.liquid.music

import java.net.URI

internal const val YT_PACKAGE = "com.google.android.apps.youtube.music"
internal const val YT_TAB = "YT Music"
internal const val SPOTIFY_TAB = "Spotify"
internal const val SPOTIFY_PACKAGE = "com.spotify.music"

// Accept canonical Spotify track links only. A transport argument is never opened as a website.
internal fun spotifyTrack(value:String): String? {
    val raw=value.trim()
    if (Regex("spotify:track:[a-zA-Z0-9]{22}").matches(raw)) return raw
    val uri=runCatching { URI(raw) }.getOrNull() ?: return null
    if (uri.scheme!="https" || uri.userInfo!=null || uri.port != -1 ||
        uri.host?.lowercase()!="open.spotify.com") return null
    val id=Regex("/(?:intl-[a-zA-Z]{2}/)?track/([a-zA-Z0-9]{22})/?")
        .matchEntire(uri.rawPath)?.groupValues?.get(1) ?: return null
    return "spotify:track:$id"
}

// Parse a public share link only as a transport argument. Strip tracking parameters,
// playlist side effects and arbitrary URLs. Never dereference it in Liquid.
internal fun songLink(value: String): String? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return null
    val id = when (uri.host?.lowercase()) {
        "youtu.be" -> uri.rawPath.removePrefix("/")
        "music.youtube.com","youtube.com","www.youtube.com","m.youtube.com" -> {
            if (uri.rawPath != "/watch") return null
            uri.rawQuery?.split('&')?.singleOrNull { it.startsWith("v=") }?.drop(2)
        }
        else -> null
    } ?: return null
    if (!Regex("[a-zA-Z0-9_-]{11}").matches(id)) return null
    return "https://music.youtube.com/watch?v=$id"
}

internal data class Pick(
    val title: String, val artist: String = "", val mediaId: String? = null,
    val queueId: Long? = null, val uri: String? = null
) {
    val term get() = listOf(title,artist).filter { it.isNotBlank() }.joinToString(" ").trim()
    fun matches(query: String): Boolean {
        val key = foldWords(term)
        return foldWords(query).split(" ").all { it in key }
    }
}

internal fun queueMatch(want: Pick, queue: List<Pick>): Pick? {
    // Only use an unambiguous exact match for automatic queue navigation.
    if (want.uri != null) return null
    return queue.singleOrNull {
        (want.mediaId == null || want.mediaId == it.mediaId) &&
        (it.title.equals(want.title, true) && (want.artist.isBlank() || it.artist.equals(want.artist, true)) ||
            it.term.equals(want.term, true))
    }
}

internal enum class RequestStatus { WAITING, PLAYING, OTHER_TRACK, NO_CHANGE }

internal data class PendingPlay(val want: Pick, val before: Pick?, val wasPlaying: Boolean) {
    // Paused is never enough to infer selection. Require the precise requested identity
    // and a change from the previous metadata before issuing the single resume.
    fun selected(now: Pick?): Boolean {
        if (now == null || now == before || now.title.isBlank()) return false
        return when {
            want.queueId != null -> want.queueId == now.queueId && now.title.equals(want.title,true)
            want.uri != null -> now.uri == want.uri || now.mediaId == want.uri.substringAfter("v=")
            want.mediaId != null -> want.mediaId == now.mediaId
            else -> queueMatch(want,listOf(now)) != null
        }
    }
    fun status(now: Pick?, playing: Boolean, expired: Boolean): RequestStatus {
        val changed = now != before || !wasPlaying
        if (playing && changed && now != null && now.title.isNotBlank()) {
            val agrees = when {
                want.queueId != null && now.queueId != null ->
                    now.queueId == want.queueId && now.title.equals(want.title,true)
                want.mediaId != null && now.mediaId != null -> want.mediaId == now.mediaId
                want.uri != null -> now.uri == want.uri || now.mediaId == want.uri.substringAfter("v=")
                else -> {
                    val expected = foldWords(want.term)
                    val words = foldWords(now.term).split(' ').toSet()
                    expected.isNotEmpty() && expected.split(' ').all { it in words }
                }
            }
            if (agrees) return RequestStatus.PLAYING
            if (expired && now != before) return RequestStatus.OTHER_TRACK
        }
        return if (expired) RequestStatus.NO_CHANGE else RequestStatus.WAITING
    }
}
