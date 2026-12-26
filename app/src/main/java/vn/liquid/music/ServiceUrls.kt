package vn.liquid.music

import java.net.URI
import java.net.URLEncoder

private fun encodeTerm(text:String) = URLEncoder.encode(text,"UTF-8").replace("+","%20")

fun isServiceUrl(service:String, url:String):Boolean = runCatching {
    val uri = URI(url)
    val hosts = when (service) {
        "Spotify" -> setOf("open.spotify.com", "accounts.spotify.com")
        "SoundCloud" -> setOf("soundcloud.com","www.soundcloud.com","m.soundcloud.com","w.soundcloud.com","secure.soundcloud.com")
        "YouTube Music" -> setOf("music.youtube.com","www.youtube.com","m.youtube.com","consent.youtube.com")
        else -> emptySet()
    }
    uri.scheme == "https" && uri.rawUserInfo == null && uri.port in listOf(-1,443) &&
        uri.host?.lowercase() in hosts
}.getOrDefault(false)

fun serviceUrl(service:String, query:String):String {
    val term = query.trim()
    val q = encodeTerm(term)
    if (isServiceUrl(service,term)) {
        val uri = URI(term)
        val path = uri.path.orEmpty().trim('/')
        when (service) {
            "Spotify" -> if (uri.host=="open.spotify.com" &&
                Regex("(intl-[a-zA-Z-]+/)?(track|album|playlist)/[A-Za-z0-9]{22}").matches(path))
                    return "https://open.spotify.com/embed/"+path.split('/').takeLast(2).joinToString("/")
            "SoundCloud" -> if (uri.host in setOf("soundcloud.com","www.soundcloud.com","m.soundcloud.com") &&
                Regex("[a-zA-Z0-9_-]+/(sets/)?[a-zA-Z0-9_-]+").matches(path) && !path.startsWith("search/"))
                    return "https://w.soundcloud.com/player/?auto_play=false&url="+encodeTerm("https://soundcloud.com/$path")
            "YouTube Music" -> if (path=="watch" || path=="playlist") return term
        }
    }
    return when (service) {
        "Spotify" -> "https://open.spotify.com/" + if(term.isBlank()) "" else "search/$q"
        "SoundCloud" -> "https://soundcloud.com/" + if(term.isBlank()) "" else "search/sounds?q=$q"
        "YouTube Music" -> "https://music.youtube.com/" + if(term.isBlank()) "" else "search?q=$q"
        else -> error("Unknown music service")
    }
}
