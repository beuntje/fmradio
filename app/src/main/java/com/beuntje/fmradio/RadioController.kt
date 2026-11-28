package com.beuntje.fmradio

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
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

    // Probeert eerst de launcher-intent, daarna elke activity van het pakket.
    fun startAny(pkg: String): Boolean {
        try {
            val pm = context.packageManager
            pm.getLaunchIntentForPackage(pkg)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(it)
                log("Start $pkg via launch-intent: OK")
                return true
            }
            val main = Intent(Intent.ACTION_MAIN).setPackage(pkg)
            val candidates = pm.queryIntentActivities(main, 0).map { it.activityInfo.name }.toMutableList()
            val info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            info.activities?.forEach { if (it.name !in candidates) candidates.add(it.name) }
            log("Activities van $pkg: $candidates")
            for (name in candidates) {
                try {
                    context.startActivity(
                        Intent().setComponent(ComponentName(pkg, name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    log("Start $pkg/$name: OK")
                    return true
                } catch (e: Throwable) {
                    log("Start $pkg/$name: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
        } catch (e: Throwable) {
            log("StartAny $pkg: ${e.javaClass.name}: ${e.message}")
        }
        return false
    }

    // Start de radio-app en stuurt daarna een play-commando.
    fun playRadio(pkg: String) {
        val started = startAny(pkg)
        Handler(Looper.getMainLooper()).postDelayed({
            if (started) log("Play-commando naar $pkg")
            mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            try {
                val intent = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                intent.putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
                context.sendBroadcast(intent)
                intent.putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
                context.sendBroadcast(intent)
                log("MEDIA_BUTTON PLAY naar $pkg: OK")
            } catch (e: Throwable) {
                log("MEDIA_BUTTON PLAY $pkg: ${e.javaClass.name}: ${e.message}")
            }
        }, 2000)
    }

    // Logt alle componenten + exported-status + APK-pad, zodat intents/receivers van de radio-app te vinden zijn.
    fun dumpComponents(pkg: String) {
        try {
            val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS
            val info = context.packageManager.getPackageInfo(pkg, flags)
            log("DUMP $pkg versie=${info.versionName} apk=${info.applicationInfo.sourceDir}")
            fun line(kind: String, name: String, exported: Boolean, perm: String?) =
                log("DUMP $pkg $kind $name exported=$exported perm=$perm")
            info.activities?.forEach { line("activity", it.name, it.exported, null) }
            info.services?.forEach { line("service", it.name, it.exported, it.permission) }
            info.receivers?.forEach { line("receiver", it.name, it.exported, it.permission) }
            info.providers?.forEach { line("provider", it.name, it.exported, it.readPermission) }
        } catch (e: Throwable) {
            log("DUMP $pkg: ${e.javaClass.name}: ${e.message}")
        }
    }

    // Leest de string-pool van de binaire AndroidManifest.xml (bevat actions, extras, categorieen).
    fun dumpManifestStrings(pkg: String) {
        try {
            val apk = context.packageManager.getApplicationInfo(pkg, 0).sourceDir
            val data = java.util.zip.ZipFile(apk).use { zip ->
                zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes()
            }
            val bb = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val count = bb.getInt(16)
            val utf8 = (bb.getInt(24) and 0x100) != 0
            val poolStart = 8
            val stringsStart = poolStart + bb.getInt(poolStart + 20)
            val offsetsStart = poolStart + (bb.getShort(poolStart + 2).toInt() and 0xFFFF)
            val out = ArrayList<String>()
            for (i in 0 until count) {
                var pos = stringsStart + bb.getInt(offsetsStart + 4 * i)
                val str = if (utf8) {
                    var len = data[pos].toInt() and 0xFF
                    pos += if (len and 0x80 != 0) 2 else 1
                    len = data[pos].toInt() and 0xFF
                    pos += if (len and 0x80 != 0) 2 else 1
                    var end = pos
                    while (end < data.size && data[end].toInt() != 0) end++
                    String(data, pos, end - pos, Charsets.UTF_8)
                } else {
                    var len = bb.getShort(pos).toInt() and 0xFFFF
                    pos += 2
                    if (len and 0x8000 != 0) { len = ((len and 0x7FFF) shl 16) or (bb.getShort(pos).toInt() and 0xFFFF); pos += 2 }
                    String(data, pos, len * 2, Charsets.UTF_16LE)
                }
                if (str.isNotBlank() && !str.startsWith("android.R") && str.length < 120) out.add(str)
            }
            val interesting = out.filter { it.contains('.') || it.contains("freq", true) || it.contains("fm", true) }
            log("MANIFEST $pkg (${out.size} strings): ${interesting.joinToString(" | ")}")
        } catch (e: Throwable) {
            log("MANIFEST $pkg: ${e.javaClass.name}: ${e.message}")
        }
    }

    private val freqKeys = listOf("freq", "frequency", "fm_freq", "fmfreq", "value", "data", "FREQ", "channel", "fm")

    // Onbekende extra-namen en formaten: we sturen meerdere varianten en loggen elke.
    fun setFrequency(mhz: Double, action: String) {
        val variants = listOf<Pair<String, (Intent, String) -> Unit>>(
            "int x100" to { i, k -> i.putExtra(k, Math.round(mhz * 100).toInt()) },
            "int x10" to { i, k -> i.putExtra(k, Math.round(mhz * 10).toInt()) },
            "float" to { i, k -> i.putExtra(k, mhz.toFloat()) },
            "string" to { i, k -> i.putExtra(k, mhz.toString()) }
        )
        run {
            for ((label, put) in variants) {
                try {
                    val intent = Intent(action)
                    freqKeys.forEach { put(intent, it) }
                    context.sendBroadcast(intent)
                    log("Freq $mhz via $action ($label): OK")
                } catch (e: Throwable) {
                    log("Freq $action ($label): ${e.javaClass.name}: ${e.message}")
                }
            }
        }
    }

    fun simpleBroadcast(action: String) {
        try {
            context.sendBroadcast(Intent(action))
            log("Broadcast $action: OK")
        } catch (e: Throwable) {
            log("Broadcast $action: ${e.javaClass.name}: ${e.message}")
        }
    }

    // Zoekt (op een achtergrondthread) in dex en native libs naar strings met freq/xy./xygala/yunos.
    fun dumpDexStrings(pkg: String) {
        Thread {
            try {
                val ai = context.packageManager.getApplicationInfo(pkg, 0)
                val found = LinkedHashSet<String>()
                val keep = { t: String ->
                    t.contains("freq", true) || t.startsWith("xy.") || t.contains("xygala") ||
                        t.contains("yunos") || t.contains("setfm", true)
                }
                log("DEX $pkg: start")
                java.util.zip.ZipFile(ai.sourceDir).use { zip ->
                    zip.entries().asSequence().filter { it.name.endsWith(".dex") }.forEach { e ->
                        zip.getInputStream(e).use { scanPrintable(it, keep, found) }
                    }
                }
                java.io.File(ai.nativeLibraryDir ?: "").listFiles()?.filter { it.name.endsWith(".so") }?.forEach { f ->
                    f.inputStream().use { scanPrintable(it, keep, found) }
                }
                val list = found.toList()
                if (list.isEmpty()) log("DEX $pkg: niets gevonden")
                list.chunked(40).forEachIndexed { i, c -> log("DEX $pkg [$i]: ${c.joinToString(" | ")}") }
                log("DEX $pkg: klaar (${list.size} strings)")
            } catch (e: Throwable) {
                log("DEX $pkg: ${e.javaClass.name}: ${e.message}")
            }
        }.start()
    }

    private fun scanPrintable(input: java.io.InputStream, keep: (String) -> Boolean, out: MutableSet<String>) {
        val buf = ByteArray(65536)
        val sb = StringBuilder()
        fun flush() {
            if (sb.length in 3..60 && out.size < 400) {
                val t = sb.toString()
                if (keep(t)) out.add(t)
            }
            sb.setLength(0)
        }
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            for (i in 0 until n) {
                val b = buf[i].toInt()
                if (b in 32..126) {
                    if (sb.length < 200) sb.append(b.toChar())
                } else flush()
            }
        }
        flush()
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
