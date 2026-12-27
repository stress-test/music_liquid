package vn.liquid.music

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.*

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class AudioPipelineTest {
    // No network or music. Generate a four-second 440 Hz calibration signal.
    private fun calibration():ByteArray {
        val size=16000*2*4
        return ByteBuffer.allocate(44+size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36+size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(16000); putInt(32000)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(size)
            repeat(size/2) { putShort((12000*sin(2*PI*440*it/16000)).toInt().toShort()) }
        }.array()
    }

    @Test fun catalogSelectionResolvesAndProducesNonSilentPcm() {
        val address="https://hearthis.app/demo/probe/listen/?s=fixture"
        val track=parseHear("""{"uri":"${HEAR_API}demo/probe/","title":"Probe","duration":4,
            "user":{"username":"Demo"},"private":"0","fan_exclusive_play":0,
            "is_live":false,"stream_url":"$address"}""").single()
        verifyAudio(track,address)
    }

    @Test fun openAudioProducesNonSilentPcm() {
        val address=OPEN_API+"listen/00112233-4455-6677-8899-aabbccddeeff/"
        verifyAudio(Track(address,"Probe","Demo",null),address)
    }

    @Test fun radioResolvesStationWithoutPersistingStreamUrl() {
        val rows=parseRadio("""[{"stationuuid":"00112233-4455-6677-8899-aabbccddeeff","name":"Demo",
            "lastcheckok":1,"countrycode":"VN","ssl_error":0,"url_resolved":"https://audio-lss.vov.vn/test.m3u8"}]""")
        val item=rows.single().item()
        assertEquals(MimeTypes.APPLICATION_M3U8,item.localConfiguration?.mimeType)
        assertTrue(item.mediaId.startsWith(RADIO_API))
        assertEquals("https://audio-lss.vov.vn/test.m3u8",resolveExtra(item.mediaId))
    }

    private fun verifyAudio(track:Track,address:String) {
        val runner=InstrumentationRegistry.getInstrumentation()
        val context=runner.targetContext
        val signal=calibration()
        val seen=AtomicReference<String>()
        val audible=AtomicBoolean()
        val failure=AtomicReference<PlaybackException>()
        val upstream=DataSource.Factory {
            val source=ByteArrayDataSource(signal)
            object : DataSource by source {
                override fun open(dataSpec:DataSpec):Long {
                    seen.set(dataSpec.uri.toString())
                    return source.open(dataSpec)
                }
            }
        }
        val tee=TeeAudioProcessor(object:TeeAudioProcessor.AudioBufferSink {
            override fun flush(sampleRateHz:Int,channelCount:Int,encoding:Int) {}
            override fun handleBuffer(buffer:ByteBuffer) {
                val copy=buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                while (copy.remaining()>=2 && !audible.get())
                    if (abs(copy.short.toInt())>4000) audible.set(true)
            }
        })
        val renderers=object:DefaultRenderersFactory(context) {
            override fun buildAudioSink(context:Context,enableFloatOutput:Boolean,
                enableAudioTrackPlaybackParams:Boolean):AudioSink =
                DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(tee)).build()
        }
        lateinit var player:ExoPlayer
        val advanced=AtomicBoolean()
        runner.runOnMainSync {
            player=ExoPlayer.Builder(context,renderers)
                .setMediaSourceFactory(liquidMediaSourceFactory(context,upstream)).build()
            player.addListener(object:Player.Listener {
                override fun onPlayerError(error:PlaybackException) { failure.set(error) }
            })
            player.setMediaItem(track.item())
            player.prepare()
            player.play()
        }
        try {
            for (i in 0 until 120) {
                Thread.sleep(100)
                runner.runOnMainSync {
                    if(player.isPlaying && player.currentPosition>300) advanced.set(true)
                }
                if ((advanced.get() && audible.get()) || failure.get()!=null) break
            }
            failure.get()?.let { throw AssertionError("Audio pipeline failed",it) }
            assertEquals(address,seen.get())
            assertTrue("Audio sink received only silence",audible.get())
            assertTrue("Playback clock did not move",advanced.get())
        } finally { runner.runOnMainSync { player.release() } }
    }
}
