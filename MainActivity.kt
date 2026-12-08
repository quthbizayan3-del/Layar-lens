package com.example.layarlens

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }

        fun label(t: String, size: Float = 15f, bold: Boolean = false, top: Int = 12) =
            TextView(this).apply {
                text = t
                textSize = size
                if (bold) setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(top), 0, 0)
            }

        root.addView(label("LayarLens", 26f, true, 0))
        root.addView(label("Tahan area transparan di layar selama 2 detik untuk memindai dan menjelaskan isi layar."))

        status = label("", 15f, true, 16)
        root.addView(status)

        root.addView(Button(this).apply {
            text = "Buka pengaturan aksesibilitas"
            isAllCaps = false
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        root.addView(label("Kunci API Anthropic", 15f, true, 24))
        val keyInput = EditText(this).apply {
            hint = "sk-ant-..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.apiKey(this@MainActivity))
        }
        root.addView(keyInput)
        root.addView(Button(this).apply {
            text = "Simpan kunci"
            isAllCaps = false
            setOnClickListener {
                Prefs.setApiKey(this@MainActivity, keyInput.text.toString())
                Toast.makeText(this@MainActivity, "Tersimpan", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(label("Posisi area pemicu", 15f, true, 24))
        val names = listOf("Kanan-tengah", "Kiri-tengah", "Kanan-atas", "Kiri-atas")
        val group = RadioGroup(this)
        val ids = names.mapIndexed { i, n ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = n
                setOnClickListener { Prefs.setZone(this@MainActivity, i) }
            }
            group.addView(rb)
            rb.id
        }
        group.check(ids[Prefs.zone(this).coerceIn(0, ids.lastIndex)])
        root.addView(group)

        root.addView(CheckBox(this).apply {
            text = "Tampilkan area pemicu (matikan kalau posisinya sudah pas)"
            isChecked = Prefs.showZone(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setShowZone(this@MainActivity, checked) }
        })

        root.addView(
            label(
                "Privasi: tangkapan layar dikirim ke Claude API hanya saat kamu menahan area pemicu. " +
                    "Jangan dipakai saat layar menampilkan kata sandi atau data sensitif.",
                13f, false, 24
            )
        )

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        status.text = if (serviceEnabled()) {
            "Layanan: AKTIF"
        } else {
            "Layanan: belum aktif. Aktifkan LayarLens di pengaturan Aksesibilitas."
        }
    }

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val cls = LensAccessibilityService::class.java.name
        val full = "$packageName/$cls"
        val short = "$packageName/.${cls.removePrefix("$packageName.")}"
        return enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
