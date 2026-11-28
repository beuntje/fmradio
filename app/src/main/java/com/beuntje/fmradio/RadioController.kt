package com.beuntje.fmradio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent

class RadioController(private val context: Context, private val log: (String) -> Unit) {

    fun startApp(pkg: String) {
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent == null) {
                log("Start $pkg: launch-intent is null")
                return
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            log("Start $pkg: OK")
        } catch (e: Throwable) {
            log("Start $pkg: ${e.javaClass.name}: ${e.message}")
        }
    }

    fun mediaKey(keyCode: Int) {
        val name = KeyEvent.keyCodeToString(keyCode)
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, keyCode, 0))
            log("dispatchMediaKeyEvent $name: verstuurd (DOWN+UP)")
        } catch (e: Throwable) {
            log("dispatchMediaKeyEvent $name: ${e.javaClass.name}: ${e.message}")
        }
    }

    fun broadcastTest() {
        val actions = listOf(
            "com.microntek.radio.next",
            "com.microntek.radio.prev",
            "com.microntek.radio.power",
            "com.android.fmradio.next"
        )
        for (action in actions) {
            try {
                context.sendBroadcast(Intent(action))
                log("Broadcast $action: OK")
            } catch (e: Throwable) {
                log("Broadcast $action: ${e.javaClass.name}: ${e.message}")
            }
        }
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            try {
                val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
                intent.putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_NEXT))
                context.sendBroadcast(intent)
                log("Broadcast MEDIA_BUTTON NEXT action=$action: OK")
            } catch (e: Throwable) {
                log("Broadcast MEDIA_BUTTON action=$action: ${e.javaClass.name}: ${e.message}")
            }
        }
    }
}
