package com.pristha.medreminder.reminder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log

/** Loops the device alarm sound on the ALARM stream while a reminder is showing. */
class AlarmSoundPlayer(private val context: Context) {

    private var player: MediaPlayer? = null

    fun start() {
        stop()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: return
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not play alarm sound", t)
        }
    }

    fun stop() {
        player?.let {
            try {
                it.stop()
            } catch (ignored: Throwable) {
            }
            it.release()
        }
        player = null
    }

    private companion object {
        const val TAG = "AlarmSoundPlayer"
    }
}
