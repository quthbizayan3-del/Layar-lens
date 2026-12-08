package com.example.layarlens

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min

object ClaudeClient {

    // Ganti kalau mau model lain (lebih pintar = lebih mahal dan lebih lambat)
    const val MODEL = "claude-haiku-5-5"

    private const val ENDPOINT = "https://api.anthropic.com/v1/messages"

    private const val SYSTEM_PROMPT =
        "Kamu adalah asisten yang membantu pengguna memahami apa yang ada di layar HP mereka, " +
        "seperti Google Lens. Lihat tangkapan layar, lalu bantu sesuai isinya: terjemahkan teks asing, " +
        "jelaskan istilah atau konsep yang membingungkan, ringkas pesan atau artikel panjang, " +
        "kenali benda, tanaman, hewan, tempat, atau produk, dan bantu membaca tulisan kecil atau tabel. " +
        "Jawab dalam bahasa Indonesia yang singkat dan jelas, kecuali teks di layar jelas meminta bahasa lain. " +
        "Jangan menebak identitas orang dari wajah. Langsung ke inti tanpa basa-basi."

    /** Dipanggil dari thread background. */
    fun ask(apiKey: String, screenshot: Bitmap): String {
        val body = JSONObject().apply {
            put("model", MODEL)
            put("max_tokens", 1024)
            put("system", SYSTEM_PROMPT)
            put("messages", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("content", JSONArray()
                    .put(JSONObject().apply {
                        put("type", "image")
                        put("source", JSONObject().apply {
                            put("type", "base64")
                            put("media_type", "image/jpeg")
                            put("data", encode(screenshot))
                        })
                    })
                    .put(JSONObject().apply {
                        put("type", "text")
                        put("text", "Bantu saya memahami isi layar ini.")
                    }))
            }))
        }

        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        }

        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                return when (code) {
                    401 -> "Kunci API tidak valid. Periksa lagi di aplikasi LayarLens."
                    429 -> "Terlalu banyak permintaan atau kuota habis. Coba lagi sebentar."
                    else -> {
                        val msg = runCatching {
                            JSONObject(raw).getJSONObject("error").getString("message")
                        }.getOrDefault("")
                        "Error $code. $msg".trim()
                    }
                }
            }

            val content = JSONObject(raw).getJSONArray("content")
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.getJSONObject(i)
                if (block.optString("type") == "text") sb.append(block.getString("text"))
            }
            return sb.toString().ifBlank { "Tidak ada jawaban." }
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(bmp: Bitmap): String {
        val longest = max(bmp.width, bmp.height)
        val scale = min(1f, 1568f / longest)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
        if (scaled !== bmp) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
