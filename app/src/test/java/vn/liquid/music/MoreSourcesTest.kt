package vn.liquid.music

import org.junit.Assert.*
import org.junit.Test

class MoreSourcesTest {
    private val uuid="d183f610-cbee-4fe9-a7db-69556de50102"
    private val stream="https://hearthis.app/test/tone/listen/?s=1234"
    private val hear="""{"uri":"${HEAR_API}test/tone/","title":"Tín hiệu","duration":"3",
        "user":{"username":"Demo"},"private":"0","fan_exclusive_play":0,"is_live":false,
        "stream_url":"$stream","release_timestamp":"1700000000"}"""
    private val open="""{"results":[{"title":"Song","listen_url":"/api/v2/listen/$uuid/",
        "content_category":"music","is_playable":true,"uploads":[{}],
        "artist_credit":[{"credit":"An"},{"credit":"Ly"}]}]}"""
    private val radio="""[{"name":"VOV3","stationuuid":"$uuid","countrycode":"VN",
        "lastcheckok":1,"ssl_error":0,"url_resolved":"https://audio-lss.vov.vn/test.m3u8"}]"""

    @Test fun publicHearThisUsesShortLivedUrlAndStableIdentity() {
        val row=parseHear("[$hear,$hear]").single()
        assertEquals(HEAR,extraSource(row.id))
        assertFalse(row.id.contains("?"))
        assertEquals(stream,resolveExtra(row.id))
        assertEquals("2023-11-15",row.releaseDay)
        assertEquals(row.id,parseHear(hear.replace("1234","5678")).single().id)
        assertEquals(stream.replace("1234","5678"),resolveExtra(row.id))
    }
    @Test fun closedOrUnrelatedStreamsAreExcluded() {
        for (bad in listOf(hear.replace("\"0\"","\"1\""),hear.replace("play\":0","play\":1"),
            hear.replace("false","true"),hear.replace("hearthis.app","hearthis.app.example.org"),
            hear.replace("tone/listen","other/listen"),hear.replace("https://hearthis.app","http://hearthis.app")))
            assertTrue(parseHear(bad).isEmpty())
        assertNull(extraSource(HEAR_API+"test/../tone/"))
    }
    @Test fun openAudioRequiresPlayableMusicWithAnUpload() {
        val song=parseOpen(open).single()
        assertEquals(OPEN_AUDIO,extraSource(song.id))
        assertEquals("An, Ly",song.artist)
        assertEquals(OPEN_API+"listen/$uuid/",resolveExtra(song.id))
        for (bad in listOf(open.replace("true","false"),open.replace("music","podcast"),
            open.replace("[{}]","[]"),open.replace(uuid,"../other")))
            assertTrue(parseOpen(bad).isEmpty())
    }
    @Test fun stationKeepsLiveHintAndRejectsFailedChecks() {
        val station=parseRadio(radio).single()
        assertTrue(station.live)
        assertTrue(station.id.endsWith("#hls"))
        assertEquals("https://audio-lss.vov.vn/test.m3u8",resolveExtra(station.id))
        for (bad in listOf(radio.replace("ok\":1","ok\":0"),radio.replace("error\":0","error\":1"),
            radio.replace("https:","http:"),radio.replace("vov.vn","vov.vn.example.com")))
            assertTrue(parseRadio(bad).isEmpty())
    }
    @Test fun federatedSearchNormalizesVietnameseAndKeepsSourceVariants() {
        fun row(id:String,title:String)=Track(id,title,"An",null)
        val copy=row("a","Đường về nhà")
        val tracks=combineMatches("duong ve nha",listOf(listOf(row("b","Đường về nhà live"),copy),
            listOf(copy,row("c","Đường về nhà"),row("d","Về quê"))))
        assertEquals(listOf("a","c","b"),tracks.map{it.id})
    }
}
