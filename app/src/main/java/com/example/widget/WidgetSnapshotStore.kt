package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.DecryptedMemory
import com.example.data.MemoryPayload
import com.example.data.MemoryType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WidgetDisplaySnapshot(
    val memoryId: String,
    val type: MemoryType,
    val title: String,
    val body: String,
    val senderName: String,
    val spaceName: String,
    val timeLabel: String,
    val fromPartner: Boolean,
    val photoPath: String?
)

class WidgetSnapshotStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val photoFile: File
        get() = File(appContext.filesDir, WIDGET_PHOTO_FILENAME)

    fun isPartnerOnlyPreferred(): Boolean = prefs.getBoolean(KEY_PARTNER_ONLY, true)

    fun setPartnerOnlyPreferred(partnerOnly: Boolean) {
        prefs.edit().putBoolean(KEY_PARTNER_ONLY, partnerOnly).apply()
    }

    fun updateFromMemories(
        spaceName: String,
        currentUserId: String,
        memories: List<DecryptedMemory>,
        explicitPinMemory: DecryptedMemory? = null
    ): WidgetDisplaySnapshot? {
        val eligible = memories
            .filter { it.type == MemoryType.PHOTO || it.type == MemoryType.NOTE }
            .sortedByDescending { it.sortTimeMs }

        val chosen = explicitPinMemory?.takeIf { it.type == MemoryType.PHOTO || it.type == MemoryType.NOTE }
            ?: run {
                val fromPartner = eligible.firstOrNull { it.senderUid != currentUserId }
                if (isPartnerOnlyPreferred() && fromPartner != null) {
                    fromPartner
                } else {
                    eligible.firstOrNull()
                }
            }

        if (chosen == null) {
            clearSnapshot()
            BooShareWidgetProvider.updateAllWidgets(appContext)
            return null
        }

        val timeFmt = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
        val timeLabel = timeFmt.format(Date(chosen.sortTimeMs.takeIf { it > 0 } ?: System.currentTimeMillis()))
        val isFromPartner = chosen.senderUid != currentUserId

        var savedPhotoPath: String? = null
        val title: String
        val body: String

        when (val payload = chosen.payload) {
            is MemoryPayload.Photo -> {
                title = payload.caption.ifBlank { "Shared a photo" }
                body = payload.locationLabel.ifBlank { "From ${chosen.senderName}" }
                try {
                    val bytes = Base64.decode(payload.photoBase64, Base64.NO_WRAP)
                    photoFile.writeBytes(bytes)
                    savedPhotoPath = photoFile.absolutePath
                } catch (_: Exception) {
                    savedPhotoPath = null
                }
            }
            is MemoryPayload.Note -> {
                title = payload.title.ifBlank { "Love Note" }
                body = payload.body
                if (photoFile.exists()) photoFile.delete()
            }
            else -> return null
        }

        prefs.edit()
            .putString(KEY_MEMORY_ID, chosen.id)
            .putString(KEY_TYPE, chosen.type.name)
            .putString(KEY_TITLE, title)
            .putString(KEY_BODY, body)
            .putString(KEY_SENDER, chosen.senderName)
            .putString(KEY_SPACE_NAME, spaceName)
            .putString(KEY_TIME_LABEL, timeLabel)
            .putBoolean(KEY_FROM_PARTNER, isFromPartner)
            .putString(KEY_PHOTO_PATH, savedPhotoPath)
            .apply()

        BooShareWidgetProvider.updateAllWidgets(appContext)
        return loadSnapshot()
    }

    fun loadSnapshot(): WidgetDisplaySnapshot? {
        val id = prefs.getString(KEY_MEMORY_ID, null) ?: return null
        val type = MemoryType.fromRaw(prefs.getString(KEY_TYPE, MemoryType.NOTE.name) ?: MemoryType.NOTE.name)
        return WidgetDisplaySnapshot(
            memoryId = id,
            type = type,
            title = prefs.getString(KEY_TITLE, "") ?: "",
            body = prefs.getString(KEY_BODY, "") ?: "",
            senderName = prefs.getString(KEY_SENDER, "Partner") ?: "Partner",
            spaceName = prefs.getString(KEY_SPACE_NAME, "Boo Share") ?: "Boo Share",
            timeLabel = prefs.getString(KEY_TIME_LABEL, "") ?: "",
            fromPartner = prefs.getBoolean(KEY_FROM_PARTNER, false),
            photoPath = prefs.getString(KEY_PHOTO_PATH, null)
        )
    }

    fun loadPhotoBitmap(): Bitmap? {
        val path = prefs.getString(KEY_PHOTO_PATH, null) ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun clearSnapshot() {
        prefs.edit()
            .remove(KEY_MEMORY_ID)
            .remove(KEY_TYPE)
            .remove(KEY_TITLE)
            .remove(KEY_BODY)
            .remove(KEY_SENDER)
            .remove(KEY_SPACE_NAME)
            .remove(KEY_TIME_LABEL)
            .remove(KEY_FROM_PARTNER)
            .remove(KEY_PHOTO_PATH)
            .apply()
        if (photoFile.exists()) {
            photoFile.delete()
        }
        BooShareWidgetProvider.updateAllWidgets(appContext)
    }

    private companion object {
        const val PREFS_NAME = "boo_share_widget_snapshot"
        const val WIDGET_PHOTO_FILENAME = "widget_latest_photo.jpg"
        const val KEY_PARTNER_ONLY = "partner_only_preferred"
        const val KEY_MEMORY_ID = "memory_id"
        const val KEY_TYPE = "type"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_SENDER = "sender"
        const val KEY_SPACE_NAME = "space_name"
        const val KEY_TIME_LABEL = "time_label"
        const val KEY_FROM_PARTNER = "from_partner"
        const val KEY_PHOTO_PATH = "photo_path"
    }
}
