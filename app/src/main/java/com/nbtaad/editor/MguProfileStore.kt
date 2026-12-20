package com.nbtaad.editor

import android.content.Context
import androidx.core.content.edit

data class MguSavedProfile(
    val ip: String,
    val port: Int,
    val privateKey: String?
)

class MguProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("mgu_profiles_store", Context.MODE_PRIVATE)

    fun saveProfile(vin: String, ip: String, port: Int, privateKey: String?) {
        val cleanVin = vin.trim().uppercase()
        prefs.edit {
            putString("${cleanVin}_ip", ip)
            putInt("${cleanVin}_port", port)
            if (!privateKey.isNullOrBlank()) {
                putString("${cleanVin}_key", privateKey)
            }
        }
    }

    fun getProfile(vin: String): MguSavedProfile? {
        val cleanVin = vin.trim().uppercase()
        val ip = prefs.getString("${cleanVin}_ip", null) ?: return null
        val port = prefs.getInt("${cleanVin}_port", 22)
        val key = prefs.getString("${cleanVin}_key", null)
        return MguSavedProfile(ip, port, key)
    }
}