package cz.druheoci.glasses

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.util.Log
import android.view.KeyEvent

/**
 * Ťuknutí na dotykovou plochu brýlí pošle telefonu i mediální povel „přehrát/pozastavit“ (AVRCP).
 * Android ho doručí aplikaci, která naposledy přehrávala zvuk a má aktivní MediaSession – jinak
 * třeba Spotify. Dokud je aplikace v popředí, držíme vlastní aktivní MediaSession ve stavu PLAYING
 * a krátce „přehrajeme“ ticho, takže povel přijde k nám a místo hudby spustí kontrolu platby.
 */
/**
 * Mapování (Ray-Ban Meta posílá gesta dotykové plochy jako AVRCP povely):
 * PLAY_PAUSE / PLAY / PAUSE / HEADSETHOOK = 1× ťuknutí, NEXT = 2×, PREVIOUS = 3×. Keycode se vždy loguje.
 */
class MediaButtonClaim(
    context: Context,
    private val onTap: () -> Unit,
    private val onDoubleTap: () -> Unit = {},
    private val onTripleTap: () -> Unit = {},
) {
  private val session =
      MediaSession(context, "DruheOci").apply {
        setCallback(
            object : MediaSession.Callback() {
              override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                val event =
                    if (Build.VERSION.SDK_INT >= 33) mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    else @Suppress("DEPRECATION") mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                if (event?.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                  Log.i(TAG, "mediální tlačítko z brýlí: ${KeyEvent.keyCodeToString(event.keyCode)}")
                  when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> onTap()
                    KeyEvent.KEYCODE_MEDIA_NEXT -> onDoubleTap()
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> onTripleTap()
                    else -> Unit
                  }
                }
                return true // spotřebovat – nepustit dál k jiné aplikaci
              }

              // Bluetooth AVRCP na novějším Androidu volá přímo transport controls (ne onMediaButtonEvent).
              override fun onPlay() = transport("PLAY", onTap)

              override fun onPause() = transport("PAUSE", onTap)

              override fun onSkipToNext() = transport("NEXT", onDoubleTap)

              override fun onSkipToPrevious() = transport("PREVIOUS", onTripleTap)
            })
        setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                .build())
      }

  private fun transport(name: String, action: () -> Unit) {
    Log.i(TAG, "mediální povel z brýlí (transport): $name")
    action()
  }

  /** Aktivní, dokud je aplikace v popředí nebo běží služba na pozadí. */
  fun claim() {
    session.isActive = true
    playSilence()
  }

  /** Mimo aplikaci (bez služby) ať ťuknutí ovládá hudbu jako obvykle. */
  fun release() {
    session.isActive = false
  }

  fun destroy() = session.release()

  /** 300 ms ticha: Android posílá mediální tlačítka aplikaci, která naposledy přehrávala. */
  private fun playSilence() {
    try {
      val rate = 16_000
      val samples = ShortArray(rate * 3 / 10)
      val track =
          AudioTrack.Builder()
              .setAudioAttributes(
                  AudioAttributes.Builder()
                      .setUsage(AudioAttributes.USAGE_MEDIA)
                      .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                      .build())
              .setAudioFormat(
                  AudioFormat.Builder()
                      .setSampleRate(rate)
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                      .build())
              .setTransferMode(AudioTrack.MODE_STATIC)
              .setBufferSizeInBytes(samples.size * 2)
              .build()
      track.write(samples, 0, samples.size)
      track.setNotificationMarkerPosition(samples.size)
      track.setPlaybackPositionUpdateListener(
          object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack) = t.release()

            override fun onPeriodicNotification(t: AudioTrack) {}
          })
      track.play()
    } catch (e: Exception) {
      Log.w(TAG, "ticho pro MediaSession selhalo: ${e.javaClass.simpleName}")
    }
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
