package vn.liquid.music

import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as PS
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Real binder traffic with a silent in-process test provider. Never installs or impersonates YouTube Music. */
@RunWith(AndroidJUnit4::class)
class TransportTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val context = runner.targetContext
    private lateinit var session: MediaSession
    private lateinit var remote: SessionRemote
    private var pausedSelection = false
    private val received = LinkedBlockingQueue<String>()
    private val flags = PS.ACTION_PLAY or PS.ACTION_PAUSE or PS.ACTION_PLAY_FROM_SEARCH or
        PS.ACTION_PLAY_FROM_MEDIA_ID or PS.ACTION_SEEK_TO or PS.ACTION_SKIP_TO_QUEUE_ITEM or
        PS.ACTION_PLAY_FROM_URI or PS.ACTION_SKIP_TO_NEXT or PS.ACTION_SKIP_TO_PREVIOUS
    private fun main(work: () -> Unit) = runner.runOnMainSync { work() }
    private fun publish(title:String, playing:Boolean, actions:Long=flags, id:Long=1) {
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,"Thử nghiệm")
            .putLong(MediaMetadata.METADATA_KEY_DURATION,30000).build())
        session.setPlaybackState(PS.Builder().setState(if (playing) PS.STATE_PLAYING else PS.STATE_PAUSED,0L,1f)
            .setActions(actions).setActiveQueueItemId(id).build())
    }
    private fun await(timeout:Long=4000L, check:()->Boolean) {
        val end=SystemClock.elapsedRealtime()+timeout
        while(SystemClock.elapsedRealtime()<end) {
            var result=false
            main { result = check() }
            if(result) return
            Thread.sleep(75)
        }
        fail("Timed out waiting for Android session callback")
    }
    private fun expect(value:String) = assertEquals(value,received.poll(4,TimeUnit.SECONDS))
    @Before fun setup() {
        main {
            session = MediaSession(context,"Liquid-test-only")
            session.setCallback(object:MediaSession.Callback(){
                override fun onPlayFromSearch(query:String,extras:Bundle?) {
                    received.add("query:$query")
                    if(query=="Bản thử mới") publish(query,true)
                }
                override fun onPrepareFromSearch(query:String,extras:Bundle?) {
                    received.add("prepare:$query")
                    pausedSelection=true
                    publish("Bài hai",false,id=2)
                }
                override fun onPlayFromMediaId(mediaId:String, extras:Bundle?) { received.add("id:$mediaId") }
                override fun onPlayFromUri(uri:Uri, extras:Bundle?) { received.add("uri:$uri") }
                override fun onPause(){ received.add("pause"); publish("Đang thử",false) }
                override fun onPlay(){
                    received.add("play")
                    if(pausedSelection) publish("Bài hai",true,id=2) else publish("Đang thử",true)
                }
                override fun onSkipToQueueItem(id:Long){ received.add("queue:$id"); publish("Bài hai",!pausedSelection,id=id) }
                override fun onSkipToNext(){ received.add("next") }
                override fun onSkipToPrevious(){ received.add("previous") }
                override fun onSeekTo(pos:Long){ received.add("seek:$pos") }
            })
            session.setQueue(listOf(MediaSession.QueueItem(MediaDescription.Builder()
                .setTitle("Bài hai").setSubtitle("Thử nghiệm").setMediaId("two").build(), 2)))
            publish("Đang thử",true)
            session.isActive=true
            remote = SessionRemote(context, context.packageName)
            remote.attach(session.controller)
        }
        await { remote.state.connected && remote.state.playing }
    }

    @After fun release() = main { remote.stop(); session.release() }

    @Test fun packageIsolationAndNoCommandsAfterDetach() {
        main {
            val exact = SessionRemote(context)
            exact.attach(session.controller)
            assertFalse(exact.state.connected)
            exact.stop()
            remote.stop()
            remote.toggle()
            remote.play(Pick("Đang thử"))
            assertNull(remote.state.current)
        }
        assertNull(received.poll(300,TimeUnit.MILLISECONDS))
    }
    @Test fun findActiveSessionThroughAndroid() {
        // Only the isolated CI emulator opts into this case. Never grant anything from the APK.
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("checkAccess")=="true")
        main {
            remote.stop()
            remote.start()
        }
        await { remote.state.access && remote.state.connected && remote.state.current?.title=="Đang thử" }
        main { remote.toggle() }
        expect("pause")
        await { !remote.state.playing }
    }

    @Test fun selectedPausedQueueItemResumesOnlyOnce() {
        main { pausedSelection=true; publish("Đang thử",false) }
        await { !remote.state.playing }
        main { remote.play(Pick("Bài hai")) }
        expect("queue:2")
        expect("play")
        await { remote.state.playing && remote.state.current?.queueId==2L && !remote.busy }
        assertNull(received.poll(300,TimeUnit.MILLISECONDS))
    }

    @Test fun prepareOnlySearchResumesAfterProviderSelectsRequestedTitle() {
        main {
            session.setQueue(emptyList())
            publish("Đang thử",false,PS.ACTION_PREPARE_FROM_SEARCH or PS.ACTION_PLAY)
        }
        await { remote.state.queue.isEmpty() && !remote.state.playing && remote.state.canSearch && !remote.state.supports(PS.ACTION_PLAY_FROM_SEARCH) }
        main { remote.play(Pick("Bài hai")) }
        expect("prepare:Bài hai")
        expect("play")
        await { remote.state.playing && remote.state.current?.title=="Bài hai" && !remote.busy }
        assertNull(received.poll(300,TimeUnit.MILLISECONDS))
    }

    @Test fun prepareOnlyNeverPlaysAnUnrelatedSelection() {
        main {
            session.setQueue(emptyList())
            publish("Đang thử",false,PS.ACTION_PREPARE_FROM_SEARCH or PS.ACTION_PLAY)
        }
        await { remote.state.queue.isEmpty() && !remote.state.playing && remote.state.supports(PS.ACTION_PREPARE_FROM_SEARCH) }
        main { remote.play(Pick("Yêu cầu khác")) }
        expect("prepare:Yêu cầu khác")
        await { remote.state.current?.title=="Bài hai" }
        assertNull(received.poll(600,TimeUnit.MILLISECONDS))
    }

    @Test fun pausedCurrentTrackCanResumeWithOnlyPlayPermission() {
        main { publish("Đang thử",false,PS.ACTION_PLAY) }
        await { remote.state.actions==PS.ACTION_PLAY }
        main { assertTrue(remote.state.canSelect(Pick("Đang thử"))); remote.play(Pick("Đang thử")) }
        expect("play")
        await { remote.state.playing }
    }

    @Test fun searchWaitsForCallback() {
        main { remote.play(Pick("Bản thử mới")) }
        expect("query:Bản thử mới")
        await { !remote.busy && remote.state.current?.title=="Bản thử mới" && remote.info.contains("đã xác nhận") }
    }
    @Test fun ignoredSearchDoesNotClaimSuccess() {
        main { remote.play(Pick("Không phản hồi")) }
        expect("query:Không phản hồi")
        await(13500) { !remote.busy && remote.info.startsWith("Chưa xác nhận") }
    }
    @Test fun queueAndControls() {
        main { remote.play(Pick("Bài hai")) }
        expect("queue:2")
        await { remote.state.current?.queueId == 2L && !remote.busy }
        main { remote.toggle() }
        expect("pause")
        await { !remote.state.playing }
        main { remote.toggle() }
        expect("play")
        main { remote.skip(true); remote.skip(false); remote.seek(75000L) }
        expect("next"); expect("previous"); expect("seek:30000")
    }
    @Test fun shareLinkAndId() {
        val url="https://music.youtube.com/watch?v=ABCD-efg_12"
        main { remote.play(Pick("URL", uri=url)) }
        expect("uri:$url")
        main { remote.toggle() }
        expect("pause")
        main { remote.play(Pick("Test",mediaId="item")) }
        expect("id:item")
    }
    @Test fun wrongProviderLinkCannotTriggerTextSearch() {
        main { remote.play(Pick("Wrong provider", uri="spotify:track:0123456789ABCDEFGHIJKL")) }
        assertNull(received.poll(300,TimeUnit.MILLISECONDS))
    }
    @Test fun capabilityAndDisconnect() {
        main { publish("Đang thử",true,PS.ACTION_PAUSE) }
        await { remote.state.actions == PS.ACTION_PAUSE }
        main { remote.play(Pick("Không được hỗ trợ")); remote.skip(true); remote.seek(20) }
        assertNull(received.poll(300,TimeUnit.MILLISECONDS))
        main { session.release() }
        await { !remote.state.connected && remote.state.queue.isEmpty() }
    }
}
