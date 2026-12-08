package com.example.layarlens

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.hypot

class LensAccessibilityService : AccessibilityService() {

    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val main = Handler(Looper.getMainLooper())
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private var job: Future<*>? = null

    private var zoneView: View? = null
    private var panel: LinearLayout? = null
    private var panelText: TextView? = null
    private var panelBar: ProgressBar? = null
    private var lastResult = ""

    private var downX = 0f
    private var downY = 0f
    private val fire = Runnable { onHoldCompleted() }

    // Harus disimpan sebagai properti supaya tidak dibuang oleh garbage collector
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.post { addZone() }
    }

    // ---------- lifecycle ----------

    override fun onServiceConnected() {
        super.onServiceConnected()
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefsListener)
        addZone()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        main.removeCallbacks(fire)
        job?.cancel(true)
        runCatching { Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefsListener) }
        removeZone()
        closePanel()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    // ---------- area pemicu (transparan) ----------

    private fun addZone() {
        removeZone()
        val size = dp(Prefs.ZONE_DP)
        val visible = Prefs.showZone(this)

        val v = View(this).apply {
            setBackgroundColor(if (visible) 0x4D2196F3 else Color.TRANSPARENT)
            setOnTouchListener { _, ev -> handleTouch(ev) }
        }

        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        when (Prefs.zone(this)) {
            0 -> lp.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            1 -> lp.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            2 -> { lp.gravity = Gravity.END or Gravity.TOP; lp.y = dp(140) }
            else -> { lp.gravity = Gravity.START or Gravity.TOP; lp.y = dp(140) }
        }
        runCatching {
            wm.addView(v, lp)
            zoneView = v
        }
    }

    private fun removeZone() {
        zoneView?.let { runCatching { wm.removeView(it) } }
        zoneView = null
    }

    private fun handleTouch(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                main.removeCallbacks(fire)
                main.postDelayed(fire, Prefs.HOLD_MS)
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(this).scaledTouchSlop * 2
                if (hypot(ev.rawX - downX, ev.rawY - downY) > slop) main.removeCallbacks(fire)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> main.removeCallbacks(fire)
        }
        return true
    }

    // ---------- tangkap layar + tanya Claude ----------

    private fun onHoldCompleted() {
        zoneView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

        val key = Prefs.apiKey(this)
        if (key.isBlank()) {
            showPanel("Kunci API belum diisi. Buka aplikasi LayarLens lalu isi kunci API.", false)
            return
        }

        // Tutup panel lama dulu supaya tidak ikut tertangkap di screenshot
        val hadPanel = panel != null
        closePanel()
        main.postDelayed({ capture(key) }, if (hadPanel) 250L else 0L)
    }

    private fun capture(key: String) {
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val hw = result.hardwareBuffer
                    val bmp: Bitmap? = try {
                        Bitmap.wrapHardwareBuffer(hw, result.colorSpace)?.let { hwBmp ->
                            val soft = hwBmp.copy(Bitmap.Config.ARGB_8888, false)
                            hwBmp.recycle()
                            soft
                        }
                    } finally {
                        hw.close()
                    }

                    if (bmp == null) {
                        showPanel("Gagal membaca tangkapan layar.", false)
                        return
                    }

                    showPanel("Menganalisis layar…", true)
                    job?.cancel(true)
                    job = io.submit {
                        val answer = try {
                            ClaudeClient.ask(key, bmp)
                        } catch (e: Exception) {
                            "Gagal terhubung. Periksa koneksi internet. (${e.javaClass.simpleName})"
                        }
                        bmp.recycle()
                        main.post { showPanel(answer, false) }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    showPanel("Gagal mengambil tangkapan layar (kode $errorCode). Coba lagi.", false)
                }
            }
        )
    }

    // ---------- panel hasil ----------

    private fun showPanel(text: String, loading: Boolean) {
        ensurePanel()
        panelText?.text = text
        panelBar?.visibility = if (loading) View.VISIBLE else View.GONE
        if (!loading) lastResult = text
    }

    private fun ensurePanel() {
        if (panel != null) return
        val ctx = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light)
        val r = dp(20).toFloat()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            elevation = dp(10).toFloat()
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(ctx).apply {
            text = "LayarLens"
            textSize = 16f
            setTextColor(0xFF111111.toInt())
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Button(ctx).apply {
            text = "Salin"
            isAllCaps = false
            setOnClickListener { copyResult() }
        })
        header.addView(Button(ctx).apply {
            text = "Tutup"
            isAllCaps = false
            setOnClickListener { closePanel() }
        })
        root.addView(header)

        val bar = ProgressBar(ctx).apply { isIndeterminate = true }
        root.addView(bar, LinearLayout.LayoutParams(dp(28), dp(28)))

        val tv = TextView(ctx).apply {
            textSize = 15f
            setTextColor(0xFF222222.toInt())
            setLineSpacing(0f, 1.15f)
        }
        root.addView(ScrollView(ctx).apply { addView(tv) })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            resources.displayMetrics.heightPixels / 2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM }

        runCatching {
            wm.addView(root, lp)
            panel = root
            panelText = tv
            panelBar = bar
        }
    }

    private fun closePanel() {
        job?.cancel(true)
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        panelText = null
        panelBar = null
    }

    private fun copyResult() {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("LayarLens", lastResult))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
