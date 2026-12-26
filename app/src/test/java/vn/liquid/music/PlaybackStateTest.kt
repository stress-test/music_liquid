package vn.liquid.music

import androidx.compose.runtime.LongState
import org.junit.Assert.*
import org.junit.Test

class PlaybackStateTest {
    private val library = List(100) { Track("content://test/$it", "Song $it", "Artist", null) }

    @Test fun ticksKeepLibraryAndSelectedTrack() {
        val clock = object : LongState { override var longValue = 0L }
        var ui = MusicUi(tracks = library, clock = clock)
        for (index in 90..99) {
            ui = ui.copy(current = ui.trackFor(library[index].id, emptyList()))
            repeat(40) { tick ->
                clock.longValue = tick * 250L
                assertEquals(clock.longValue, ui.position)
                assertSame(library, ui.tracks)
                assertSame(library[index], ui.current)
            }
        }
    }

    @Test fun missingItemCannotReusePreviousTitleOrCover() {
        val ui = MusicUi(tracks = library, current = library.last(), clock = zero)
        val remote = Track("https://example.org/stream", "Live", "", null)
        assertNull(ui.trackFor(null, emptyList()))
        assertNull(ui.trackFor("unknown", emptyList()))
        assertSame(remote, ui.trackFor(remote.id, listOf(remote)))
        assertSame(library[65], ui.trackFor(library[65].id, listOf(remote)))
    }

    @Test fun unreadableFilesDoNotKeepProgressActive() {
        assertTrue(ImportProgress(99, 100, 2).active)
        assertFalse(ImportProgress(100, 100, 2).active)
        assertFalse(ImportProgress().active)
    }

    private val zero = object : LongState { override val longValue = 0L }
}
