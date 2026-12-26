package vn.liquid.music
import org.junit.Test
import org.junit.Assert.*

class ServiceTest {
    @Test fun vietnamese() {
        for (s in listOf("YouTube Music","Spotify","SoundCloud")) {
            val url = serviceUrl(s,"Nhạc Việt & mới")
            assertTrue(isServiceUrl(s,url))
            assertTrue(url.contains("Nh%E1%BA%A1c%20Vi%E1%BB%87t%20%26%20m%E1%BB%9Bi"))
            assertTrue(isServiceUrl(s,serviceUrl(s,"")))
        }
    }
    @Test fun embeddedPlayers() {
        assertTrue(serviceUrl("SoundCloud","https://soundcloud.com/artist/sample").startsWith("https://w.soundcloud.com/player/"))
        assertTrue(serviceUrl("Spotify","https://open.spotify.com/track/0123456789012345678901?si=test").contains("/embed/track/"))
    }
    @Test fun boundaries() {
        for(u in listOf("intent://play","https://music.youtube.com.fake.example","https://bad@music.youtube.com","file:///test","http://music.youtube.com","https://open.spotify.com"))
            assertFalse(isServiceUrl("YouTube Music",u))
    }
}
