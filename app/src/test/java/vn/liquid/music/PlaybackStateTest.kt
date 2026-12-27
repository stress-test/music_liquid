package vn.liquid.music

import androidx.compose.runtime.LongState
import org.junit.Assert.*
import org.junit.Test

class PlaybackStateTest {
    private val library = List(100) { Track("content://test/$it", "Song $it", "Artist", null) }

    @Test fun ticksKeepLibraryAndSelectedTrack() {
        val clock = object : LongState { override var longValue = 0L }
        val indexById = library.associateBy { it.id }
        val shuffled = library.reversed()
        var ui = MusicUi(tracks = library, clock = clock, queue = shuffled)
        for (index in 90..99) {
            ui = ui.copy(current = ui.trackFor(library[index].id, indexById))
            repeat(40) { tick ->
                clock.longValue = tick * 250L
                assertEquals(clock.longValue, ui.position)
                assertSame(library, ui.tracks)
                assertSame(shuffled, ui.queue)
                assertSame(library[index], ui.current)
            }
        }
    }

    @Test fun missingItemCannotReusePreviousTitleOrCover() {
        val ui = MusicUi(tracks = library, current = library.last(), clock = zero)
        val remote = Track("https://example.org/stream", "Live", "", null)
        assertNull(ui.trackFor(null, emptyMap()))
        assertNull(ui.trackFor("unknown", emptyMap()))
        assertSame(remote, ui.trackFor(remote.id, mapOf(remote.id to remote)))
        assertSame(library[65], ui.trackFor(library[65].id, library.associateBy { it.id }))
    }

    @Test fun refreshedQueueWinsOverOldMetadataForSameId() {
        val old = Track("stream", "Old", "Artist", null)
        val next = Track(old.id, "New", "Artist", null, "https://example.org/art", "https://example.org/page")
        val ui = MusicUi(current = old, clock = zero)
        val selected = ui.trackFor(old.id, mapOf(next.id to next))
        assertSame(next, selected)
        assertEquals("https://example.org/art", selected?.artworkUrl)
        assertEquals("https://example.org/page", selected?.permalink)
    }

    @Test fun unreadableFilesDoNotKeepProgressActive() {
        assertTrue(ImportProgress(99, 100, 2).active)
        assertFalse(ImportProgress(100, 100, 2).active)
        assertFalse(ImportProgress().active)
    }

    private val zero = object : LongState { override val longValue = 0L }
}
