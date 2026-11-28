package com.beuntje.fmradio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var pkgInput: EditText
    private lateinit var adapter: AppAdapter
    private lateinit var radio: RadioController
    private val timeFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        logView = findViewById(R.id.logView)
        logScroll = findViewById(R.id.logScroll)
        pkgInput = findViewById(R.id.pkgInput)
        radio = RadioController(this) { log(it, "action") }

        OnlineLogger.onLocalError = { msg -> appendLocal(msg) }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                log("CRASH in ${t.name}: ${e.javaClass.name}: ${e.message}\n${e.stackTraceToString()}", "error")
                Thread.sleep(1500) // geef de achtergrondthread tijd om te posten
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }

        adapter = AppAdapter(
            onClick = { pkgInput.setText(it.packageName); log("Doel gekozen: ${it.packageName}") },
            onCopy = { copy(it) }
        )
        findViewById<RecyclerView>(R.id.appList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        findViewById<Button>(R.id.startBtn).setOnClickListener { safe("start") { radio.startAny(pkgInput.text.toString().trim()) } }
        findViewById<Button>(R.id.playLocalBtn).setOnClickListener { safe("play") { radio.playRadio("com.acloud.stub.localradio") } }
        findViewById<Button>(R.id.playExBtn).setOnClickListener { safe("play") { radio.playRadio("com.acloud.stub.extradio") } }
        findViewById<Button>(R.id.playFmBtn).setOnClickListener { safe("play") { radio.playRadio("com.android.fmradio") } }
        findViewById<Button>(R.id.playTargetBtn).setOnClickListener { safe("play") { radio.playRadio(pkgInput.text.toString().trim()) } }
        findViewById<Button>(R.id.prevBtn).setOnClickListener { safe("prev") { radio.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) } }
        findViewById<Button>(R.id.playPauseBtn).setOnClickListener { safe("playpause") { radio.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) } }
        findViewById<Button>(R.id.nextBtn).setOnClickListener { safe("next") { radio.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) } }
        findViewById<Button>(R.id.broadcastBtn).setOnClickListener { safe("broadcast") { radio.broadcastTest() } }
        findViewById<Button>(R.id.dumpBtn).setOnClickListener {
            safe("dump") {
                listOf("com.android.fmradio", "com.acloud.stub.localradio", "com.acloud.stub.extradio")
                    .forEach { radio.dumpComponents(it); radio.dumpManifestStrings(it) }
            }
        }
        fun freqClick(id: Int, action: String) = findViewById<Button>(id).setOnClickListener {
            safe("freq") {
                val mhz = findViewById<EditText>(R.id.freqInput).text.toString().replace(',', '.').toDouble()
                radio.setFrequency(mhz, action)
            }
        }
        freqClick(R.id.freqBtn, "xy.setfm.freq")
        freqClick(R.id.freqOpenBtn, "xy.open.freq")
        freqClick(R.id.freqYunosBtn, "com.yunos.intent.FM_SET_CURRENT")
        findViewById<Button>(R.id.scanNextBtn).setOnClickListener { safe("scan next") { radio.simpleBroadcast("xy.android.fm_scan_next") } }
        findViewById<Button>(R.id.scanPrevBtn).setOnClickListener { safe("scan prev") { radio.simpleBroadcast("xy.android.fm_scan_prev") } }
        findViewById<Button>(R.id.dexBtn).setOnClickListener {
            safe("dex") { listOf("com.android.fmradio", "com.acloud.stub.extradio", "com.acloud.stub.localradio").forEach { radio.dumpDexStrings(it) } }
        }
        findViewById<Button>(R.id.rescanBtn).setOnClickListener { scan() }

        log(
            "Gestart. Apparaat=${Build.MANUFACTURER} ${Build.MODEL}, SDK=${Build.VERSION.SDK_INT}, " +
                "release=${Build.VERSION.RELEASE}, logger=${OnlineLogger.URL_STRING}",
            "info"
        )
        scan()
    }

    private fun scan() {
        safe("scan") {
            val apps = AppScanner.scan(this)
            adapter.submit(apps)
            log("Scan klaar: ${apps.size} apps", "scan")
            OnlineLogger.send(
                timestamp(), "scan", "app-lijst",
                mapOf("apps" to org.json.JSONArray(apps.map { "${it.label} | ${it.packageName}" }))
            )
        }
    }

    private fun copy(app: AppInfo) {
        safe("copy") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("package", app.packageName))
            log("Gekopieerd: ${app.packageName}")
        }
    }

    private fun safe(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            log("$what: ${e.javaClass.name}: ${e.message}", "error")
        }
    }

    private fun timestamp() = timeFmt.format(Date())

    private fun appendLocal(line: String) {
        runOnUiThread {
            logView.append("${timestamp()} $line\n")
            logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private fun log(msg: String, type: String = "log") {
        val ts = timestamp()
        runOnUiThread {
            logView.append("$ts $msg\n")
            logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
        OnlineLogger.send(ts, type, msg)
    }

    private fun logKey(source: String, event: KeyEvent) {
        val action = if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else if (event.action == KeyEvent.ACTION_UP) "UP" else "${event.action}"
        val name = KeyEvent.keyCodeToString(event.keyCode)
        val ts = timestamp()
        val msg = "[$source] key=${event.keyCode} $name action=$action"
        runOnUiThread {
            logView.append("$ts $msg\n")
            logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
        OnlineLogger.send(
            ts, "key", msg,
            mapOf("source" to source, "keyCode" to event.keyCode, "keyName" to name, "action" to action)
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        try {
            logKey("onKeyDown", event)
        } catch (_: Throwable) {
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        try {
            logKey("dispatchKeyEvent", event)
        } catch (_: Throwable) {
        }
        return super.dispatchKeyEvent(event)
    }
}
