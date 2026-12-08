package com.example.layarlens

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val HOLD_MS = 2000L   // lama tahan untuk memicu
    const val ZONE_DP = 64      // ukuran area pemicu

    fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("layarlens", Context.MODE_PRIVATE)

    fun apiKey(c: Context): String = sp(c).getString("api_key", "").orEmpty()
    fun setApiKey(c: Context, v: String) = sp(c).edit().putString("api_key", v.trim()).apply()

    // 0 kanan-tengah, 1 kiri-tengah, 2 kanan-atas, 3 kiri-atas
    fun zone(c: Context): Int = sp(c).getInt("zone", 0)
    fun setZone(c: Context, v: Int) = sp(c).edit().putInt("zone", v).apply()

    fun showZone(c: Context): Boolean = sp(c).getBoolean("show_zone", true)
    fun setShowZone(c: Context, v: Boolean) = sp(c).edit().putBoolean("show_zone", v).apply()
}
