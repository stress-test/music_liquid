package vn.liquid.music

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DiscoveryTest {
    @Test fun dateUsesVietnamTimeAndOmitsUnreleasedRows() {
        val today = LocalDate.of(2025, 6, 1)
        assertEquals("2025-06-01",releaseDay("2025-05-31T23:00:00Z",today))
        assertNull(releaseDay("2025-06-01T22:00:00Z",today))
        assertNull(releaseDay("2025-02-30",today))
        assertNull(releaseDay("",today))
    }

    @Test fun recentFeedNeedsPermissionDateAndMusic() {
        val item = """{"id":"abc","title":"Đêm Trắng","user":{"name":"U"},"release_date":"2025-04-05","duration":210,"is_streamable":true,"access":{"stream":true}}"""
        fun parse(row: String) = parseAudius("""{"data":[$row]}""",discover=true)
        assertEquals("2025-04-05",parse(item).single().releaseDay)
        for (bad in listOf(item.replace("210","11"),item.replace("stream\":true","stream\":false"),
            item.replace("2025-04-05",""), item.replace("Đêm Trắng","News bulletin"))) {
            assertTrue(parse(bad).isEmpty())
        }
    }

    @Test fun feedOrderDiversityAndAccentInsensitiveSearch() {
        val rows = (1..6).map { Track("$it","Đêm $it","Nắng",null,releaseDay="2025-06-0$it") }
        val songs = rows + rows.last().copy(id="7") + rows.first().copy(id="8",artist="Mưa")
        assertEquals(listOf("6","5","4","8"),orderFeed(songs,"").map { it.id })
        assertEquals("1",orderFeed(songs,"dem 1 nang").single().id)
    }

    @Test fun chartPreservesRankAndNeverGuessesTheFile() {
        val chart = parseChart("""{"feed":{"results":[{},{"name":"Mưa","artistName":"Hạ","releaseDate":"2025-05-02"}]}}""").single()
        assertEquals(2,chart.rank)
        val song = Track("content://files/1","MƯA","Hạ",null)
        assertSame(song,LocalIndex(listOf(song)).match(chart))
        assertNull(LocalIndex(listOf(song,song.copy(id="content://files/2"))).match(chart))
        assertNull(LocalIndex(listOf(song.copy(artist="Ha"))).match(chart))
        assertNull(LocalIndex(listOf(song.copy(title="Mưa Remix"))).match(chart))
    }
}
