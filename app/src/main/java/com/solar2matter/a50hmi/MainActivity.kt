package com.solar2matter.a50hmi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var webView: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lastBackMs = 0L

    @Volatile private var battPct = -1
    @Volatile private var battChg = false
    @Volatile private var battTempC = 0.0
    @Volatile private var battMv = 0

    private val battReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val temp10 = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            battMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            if (level >= 0 && scale > 0) {
                battPct = (level * 100) / scale
            }
            battChg = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                       status == BatteryManager.BATTERY_STATUS_FULL)
            battTempC = temp10 / 10.0
            pushBatteryToJs()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersiveFullscreen()

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = true
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = true
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    pushBatteryToJs()
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(NativeBridge(), "S2MNative")
            addJavascriptInterface(NativeBridge(), "SolarCoreApp")
        }

        setContentView(webView)
        tts = TextToSpeech(this, this)

        registerReceiver(battReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        webView.loadUrl("file:///android_asset/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleNativeBack ? window.handleNativeBack() : false") { res ->
                    if (res != "true") {
                        val now = System.currentTimeMillis()
                        if (now - lastBackMs < 2000L) {
                            finish()
                        } else {
                            lastBackMs = now
                            Toast.makeText(this@MainActivity, "اضغط رجوع مرة أخرى للخروج", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        })
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    override fun onDestroy() {
        try { unregisterReceiver(battReceiver) } catch (_: Exception) {}
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun applyImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val ctrl = WindowInsetsControllerCompat(window, window.decorView)
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
        ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun pushBatteryToJs() {
        if (battPct < 0) return
        val js = String.format(Locale.US, "if(window.onNativeBattery)window.onNativeBattery(%d,%s,%.1f);", battPct, if (battChg) "true" else "false", battTempC)
        runOnUiThread {
            if (::webView.isInitialized) {
                webView.evaluateJavascript(js, null)
            }
        }
    }

    inner class NativeBridge {

        @JavascriptInterface
        fun copyText(text: String) {
            runOnUiThread {
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SolarCore", text))
                    Toast.makeText(this@MainActivity, "✅ تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun saveTextFile(filename: String, content: String, mimeType: String) {
            val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
            thread(start = true) {
                var ok = false
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val vals = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                            put(MediaStore.Downloads.MIME_TYPE, mimeType)
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SolarCore")
                        }
                        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, vals)
                        if (uri != null) {
                            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                            ok = true
                        }
                    } else {
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SolarCore")
                        if (!dir.exists()) dir.mkdirs()
                        File(dir, safeName).writeText(content, Charsets.UTF_8)
                        ok = true
                    }
                } catch (_: Exception) {}
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "✅ تم حفظ $safeName في Downloads/SolarCore" else "❌ تعذر حفظ الملف",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun setBrightness(percent: Int) {
            val clamped = percent.coerceIn(2, 100)
            runOnUiThread {
                val lp = window.attributes
                lp.screenBrightness = clamped / 100.0f
                window.attributes = lp
            }
        }

        @JavascriptInterface
        fun setKeepScreenOn(enable: Boolean) {
            runOnUiThread {
                if (enable) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        @JavascriptInterface
        fun speak(text: String, lang: String) {
            if (!ttsReady || text.isBlank()) return
            runOnUiThread {
                val loc = if (lang.startsWith("ar", true)) Locale("ar") else Locale.US
                tts?.language = loc
                tts?.setSpeechRate(0.95f)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "s2m_alert")
            }
        }

        @JavascriptInterface
        fun getBatteryJson(): String {
            return JSONObject().apply {
                put("pct", battPct)
                put("chg", battChg)
                put("temp", battTempC)
                put("mv", battMv)
            }.toString()
        }

        @JavascriptInterface
        fun setAutoBoot(enable: Boolean) {
            getSharedPreferences("s2m_native", Context.MODE_PRIVATE)
                .edit().putBoolean("auto_boot", enable).apply()
        }

        @JavascriptInterface
        fun getAutoBoot(): Boolean {
            return getSharedPreferences("s2m_native", Context.MODE_PRIVATE)
                .getBoolean("auto_boot", false)
        }

        @JavascriptInterface
        fun discoverNodes() {
            thread(start = true) {
                val found = JSONArray()
                val seenIps = HashSet<String>()
                var sock: DatagramSocket? = null
                var mLock: WifiManager.MulticastLock? = null
                try {
                    val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    mLock = wm?.createMulticastLock("s2m_disc")?.apply { setReferenceCounted(true); acquire() }

                    sock = DatagramSocket().apply {
                        broadcast = true
                        soTimeout = 450
                    }
                    val req = "S2M_DISCOVER".toByteArray(Charsets.UTF_8)
                    val targets = mutableListOf(InetAddress.getByName("255.255.255.255"))

                    // Add local subnet broadcast if available
                    wm?.dhcpInfo?.let { dhcp ->
                        if (dhcp.ipAddress != 0 && dhcp.netmask != 0) {
                            val bcast = (dhcp.ipAddress and dhcp.netmask) or dhcp.netmask.inv()
                            val b = byteArrayOf(
                                (bcast and 0xFF).toByte(),
                                ((bcast shr 8) and 0xFF).toByte(),
                                ((bcast shr 16) and 0xFF).toByte(),
                                ((bcast shr 24) and 0xFF).toByte()
                            )
                            targets.add(InetAddress.getByAddress(b))
                        }
                    }

                    for (addr in targets) {
                        try { sock.send(DatagramPacket(req, req.size, addr, 4210)) } catch (_: Exception) {}
                    }

                    val deadline = System.currentTimeMillis() + 1800L
                    val buf = ByteArray(1024)
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val pkt = DatagramPacket(buf, buf.size)
                            sock.receive(pkt)
                            val str = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                            if (str.startsWith("{")) {
                                val obj = JSONObject(str)
                                val ip = obj.optString("ip", pkt.address.hostAddress ?: "")
                                if (ip.isNotEmpty() && seenIps.add(ip)) {
                                    obj.put("ip", ip)
                                    found.put(obj)
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                            // keep waiting until deadline
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try { sock?.close() } catch (_: Exception) {}
                    try { if (mLock?.isHeld == true) mLock.release() } catch (_: Exception) {}
                }

                val safeJson = JSONObject.quote(found.toString())
                runOnUiThread {
                    webView.evaluateJavascript("if(window.onNativeDiscover)window.onNativeDiscover($safeJson);", null)
                }
            }
        }
    }
}
