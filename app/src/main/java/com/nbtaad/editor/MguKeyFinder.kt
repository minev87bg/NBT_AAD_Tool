package com.nbtaad.editor

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.BufferedReader
import java.io.InputStreamReader

data class FoundKey(
    val uri: Uri,
    val displayName: String,
    val minutesAgo: Long,
    val content: String
)

object MguKeyFinder {

    private const val MAX_AGE_SECONDS = 30 * 60L // 30 минути

    fun findRecentPrivateKey(context: Context): FoundKey? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null

        val nowSeconds = System.currentTimeMillis() / 1000L
        val minDateSeconds = nowSeconds - MAX_AGE_SECONDS

        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.DATE_MODIFIED,
            MediaStore.Downloads.SIZE
        )

        val selection = "${MediaStore.Downloads.DATE_MODIFIED} >= ? AND ${MediaStore.Downloads.SIZE} > 0 AND ${MediaStore.Downloads.SIZE} < 32768"
        val selectionArgs = arrayOf(minDateSeconds.toString())
        val sortOrder = "${MediaStore.Downloads.DATE_MODIFIED} DESC"

        val cursor = context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        ) ?: return null

        cursor.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Downloads._ID)
            val nameCol = it.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
            val dateCol = it.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)

            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                val name = it.getString(nameCol) ?: "unknown_key"
                val dateMod = it.getLong(dateCol)
                val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)

                val keyContent = readAndValidateKey(context, uri)
                if (keyContent != null) {
                    val minsAgo = ((nowSeconds - dateMod) / 60L).coerceAtLeast(0)
                    return FoundKey(
                        uri = uri,
                        displayName = name,
                        minutesAgo = minsAgo,
                        content = keyContent
                    )
                }
            }
        }
        return null
    }

    fun readAndValidateKey(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val text = BufferedReader(InputStreamReader(stream)).readText()
                normalizePrivateKey(text)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun normalizePrivateKey(raw: String): String? {
        val clean = raw.replace("\r\n", "\n").replace("\r", "\n").trim()
        val isValidHeader = clean.contains("-----BEGIN OPENSSH PRIVATE KEY-----") ||
                clean.contains("-----BEGIN RSA PRIVATE KEY-----") ||
                clean.contains("-----BEGIN PRIVATE KEY-----")
        return if (isValidHeader && clean.contains("-----END ")) {
            clean + "\n"
        } else {
            null
        }
    }
}