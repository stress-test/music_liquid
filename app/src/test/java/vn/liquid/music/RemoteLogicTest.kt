package vn.liquid.music

import org.junit.Assert.*
import org.junit.Test

class RemoteLogicTest {
    private val first = Pick("Bản thử một", "Liquid", "001", 10)
    private val second = Pick("Bản thử hai", "Liquid", "002", 11)

    @Test fun providerLinksStayScoped() {
        val id="0123456789ABCDEFGHIJKL"
        val link="https://open.spotify.com/intl-vn/track/$id?si=discard"
        val uri="spotify:track:$id"
        assertEquals(uri,spotifyTrack(link))
        assertEquals(uri,spotifyTrack(uri))
        assertNull(songLink(link))
        assertNull(spotifyTrack("https://open.spotify.com@notspotify.example/track/$id"))
        assertNull(spotifyTrack("https://open.spotify.com/playlist/$id"))
        assertNull(spotifyTrack("spotify:track:tooShort"))
        assertNull(spotifyTrack("https://music.youtube.com/watch?v=ABCD-efg_12"))
    }
    @Test fun acceptsOnlyCanonicalSongLinks() {
        val official = "https://music.youtube.com/watch?v=ABCD-efg_12"
        listOf(official, "$official&list=x", "https://youtu.be/ABCD-efg_12?si=example",
            "https://www.youtube.com/watch?v=ABCD-efg_12&t=2").forEach {
            assertEquals(official,songLink(it))
        }
        listOf("file:///tmp/x", "$official&v=12345678901", "https://other@youtu.be/ABCD-efg_12",
            "https://youtu.be:81/ABCD-efg_12", "https://music.youtube.com.test/watch?v=ABCD-efg_12",
            "http://youtu.be/ABCD-efg_12","https://youtu.be/test", "youtube:play").forEach {
            assertNull(songLink(it))
        }
    }

    @Test fun accentInsensitiveFilteringButNeverGuessQueueItem() {
        assertTrue(first.matches("Liquid ban thu mot"))
        assertEquals(second,queueMatch(Pick(second.title), listOf(first,second)))
        assertNull(queueMatch(Pick(first.title), listOf(first,first.copy(artist="Khác",queueId=12))))
        assertNull(queueMatch(Pick("Ban thu mot"),listOf(first)))
        assertNull(queueMatch(Pick("Bản thử một","Nghệ sĩ khác"),listOf(first)))
    }

    @Test fun oldPlayingStateIsNotEvidenceOfPlayback() {
        val sent = PendingPlay(Pick(first.title), first, true)
        assertEquals(RequestStatus.WAITING,sent.status(first,true,false))
        assertEquals(RequestStatus.NO_CHANGE,sent.status(first,true,true))
        assertEquals(RequestStatus.NO_CHANGE,sent.status(null,true,true))
    }

    @Test fun acknowledgeOnlyTheRequestedPlayingTrack() {
        val sent = PendingPlay(second,first,true)
        assertEquals(RequestStatus.WAITING,sent.status(second,false,false))
        assertEquals(RequestStatus.PLAYING,sent.status(second,true,false))
        assertEquals(RequestStatus.OTHER_TRACK,sent.status(second.copy(queueId=13),true,true))
        assertEquals(RequestStatus.NO_CHANGE,sent.status(second,false,true))
    }

    @Test fun linkAndWordsMatchTheirMetadata() {
        val link="https://music.youtube.com/watch?v=ABCD-efg_12"
        val sent = PendingPlay(Pick("url",uri=link),first,false)
        assertEquals(RequestStatus.PLAYING, sent.status(second.copy(mediaId="ABCD-efg_12"),true,false))
        assertEquals(RequestStatus.OTHER_TRACK,sent.status(second,true,true))
        assertEquals(RequestStatus.PLAYING,PendingPlay(Pick("Ban thu hai"),first,true).status(second,true,false))
        assertEquals(RequestStatus.OTHER_TRACK,PendingPlay(Pick("Chưa rõ"),first,true).status(second,true,true))
    }
}
