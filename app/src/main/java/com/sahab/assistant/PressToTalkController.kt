package com.sahab.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.Button
import android.widget.TextView

/**
 * Owns the press-and-hold voice capture UI flow in the main activity.
 *
 * The service remains responsible for speech recognition and dispatch; this
 * controller only starts/ends the capture session and displays its transient
 * live transcript while the user's finger is held down.
 */
internal class PressToTalkController(
    private val activity: Activity,
    private val statusText: TextView,
    private val transcriptText: TextView,
    private val listenButton: Button,
    private val audioPermissionRequestCode: Int
) {
    private var started = false
    private var receiverRegistered = false

    private val liveTranscriptReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SahabVoiceService.ACTION_LIVE_TRANSCRIPT ||
                activity.isFinishing || activity.isDestroyed || !started
            ) return
            val liveText = intent.getStringExtra(SahabVoiceService.EXTRA_LIVE_TRANSCRIPT).orEmpty()
            transcriptText.text = liveText
            transcriptText.visibility = if (liveText.isBlank()) View.GONE else View.VISIBLE
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun onStart() {
        if (receiverRegistered) return
        val filter = IntentFilter(SahabVoiceService.ACTION_LIVE_TRANSCRIPT)
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(liveTranscriptReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            activity.registerReceiver(liveTranscriptReceiver, filter)
        }
        receiverRegistered = true
    }

    fun onStop() {
        if (receiverRegistered) {
            activity.unregisterReceiver(liveTranscriptReceiver)
            receiverRegistered = false
        }
        finish()
    }

    fun start() {
        if (started) return
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "امنح سحاب إذن الميكروفون، ثم اضغط مطولاً للتسجيل."
            activity.requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                audioPermissionRequestCode
            )
            return
        }
        transcriptText.text = ""
        transcriptText.visibility = View.GONE
        try {
            activity.startForegroundService(
                Intent(activity, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_PRESS_TO_TALK_START)
            )
            started = true
            statusText.text = "استمع الآن... ارفع إصبعك لإرسال الكلام إلى سحاب."
            listenButton.text = "●"
            listenButton.contentDescription = "جارٍ الاستماع؛ ارفع إصبعك للإرسال"
        } catch (error: Exception) {
            statusText.text = "تعذر بدء التسجيل الصوتي: ${error.message ?: "تحقق من إذن الميكروفون"}"
        }
    }

    fun finish() {
        if (!started) return
        started = false
        val releaseRequested = try {
            activity.startService(
                Intent(activity, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_PRESS_TO_TALK_END)
            )
            true
        } catch (_: Exception) {
            false
        }
        transcriptText.text = ""
        transcriptText.visibility = View.GONE
        listenButton.text = "🎙"
        listenButton.contentDescription = "اضغط مطولاً للتحدث إلى سحاب"
        statusText.text = if (releaseRequested) {
            "تم استلام التسجيل؛ جارٍ إنهاء التعرف على الكلام..."
        } else {
            "تعذر إنهاء جلسة التعرف الصوتي."
        }
    }
}
