package vn.liquid.music

import org.junit.Test
import org.junit.Assert.*
import java.io.IOException

class ServiceTest {
    @Test fun vietnameseTerm() {
        assertEquals("Nh%E1%BA%A1c%20Vi%E1%BB%87t%20%26%20m%E1%BB%9Bi", encodeTerm("Nhạc Việt & mới"))
    }

    @Test fun stableIdentitiesOnly() {
        assertTrue(isOnlineId(AUDIO+"Az345/stream"))
        assertTrue(isOnlineId(CLOUD+"soundcloud:tracks:123/streams"))
        assertTrue(isOnlineId("https://archive.org/download/sample/Track%201.mp3"))
        for(id in listOf(AUDIO+"Az345/stream?key=tmp", CLOUD+"3/streams", AUDIO+"../stream",
            "https://api.audius.co.fake.example/v1/tracks/X/stream", "content://demo", "file:///tmp")) {
            assertFalse(isOnlineId(id))
        }
    }

    @Test fun audiusRequiresStreamingPermission() {
        val ok = """{"id":"abc","title":"Mẫu","user":{"name":"Thử"},"is_streamable":true,"access":{"stream":true}}"""
        val rejected = listOf(ok.replace("stream\":true","stream\":false"),
            ok.replace("able\":true","able\":false"),ok.replace("\"id\"","\"is_stream_gated\":true,\"id\""),
            ok.replace("\"id\"","\"allowed_api_keys\":[\"example\"],\"id\""))
        for (item in rejected) assertTrue(parseAudius("""{"data":[$item]}""").isEmpty())
        val song = parseAudius("""{"data":[$ok,$ok]}""").single()
        assertEquals("Mẫu",song.title)
        assertEquals(AUDIO+"abc/stream",song.id)
    }

    @Test fun publicPlayableOnly() {
        val song = """{"title":"Test","urn":"soundcloud:tracks:39","access":"playable","sharing":"public","user":{"username":"U"},"permalink_url":"https://soundcloud.com/u/test"}"""
        assertEquals("U", parseCloud("""{"collection":[$song]}""").single().artist)
        assertTrue(parseCloud("["+song.replace("playable","preview")+"]").isEmpty())
        assertTrue(parseCloud("["+song.replace("public","private")+"]").isEmpty())
        assertTrue(parseCloud("["+song.replace("playable","blocked")+"]").isEmpty())
    }

    @Test fun hlsFallback() {
        assertEquals("https://media.sndcdn.com/example",chooseHls("""{"hls_aac_96_url":"https://media.sndcdn.com/example"}"""))
    }
    @Test(expected=IOException::class) fun badHlsOrigin() {
        chooseHls("""{"hls_aac_160_url":"https://media.sndcdn.com.evil.example/"}""")
    }
}
