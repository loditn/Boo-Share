package com.example.data

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONObject

enum class MemoryType {
    PHOTO,
    NOTE,
    LINK,
    EVENT;

    companion object {
        fun fromRaw(raw: String): MemoryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOTE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val activeSpaceId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoupleSpace(
    @DocumentId val id: String = "",
    val name: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val inviteCode: String = "",
    val keySalt: String = "",
    val keyCheckCiphertext: String = "",
    val keyCheckIv: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpaceInvite(
    @DocumentId val id: String = "",
    val spaceId: String = "",
    val spaceName: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val keySalt: String = "",
    val keyCheckCiphertext: String = "",
    val keyCheckIv: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedMemory(
    @DocumentId val id: String = "",
    val type: String = MemoryType.NOTE.name,
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val ciphertext: String = "",
    val iv: String = "",
    val pinned: Boolean = false,
    val reaction: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface MemoryPayload {
    data class Photo(
        val caption: String,
        val photoBase64: String,
        val locationLabel: String = ""
    ) : MemoryPayload

    data class Note(
        val title: String,
        val body: String,
        val moodTag: String = "Love Note"
    ) : MemoryPayload

    data class Link(
        val title: String,
        val url: String,
        val comment: String = ""
    ) : MemoryPayload

    data class Event(
        val title: String,
        val startEpochMs: Long,
        val endEpochMs: Long,
        val location: String = "",
        val notes: String = "",
        val allDay: Boolean = false
    ) : MemoryPayload
}

data class DecryptedMemory(
    val id: String,
    val type: MemoryType,
    val senderUid: String,
    val senderName: String,
    val memberUids: List<String>,
    val payload: MemoryPayload,
    val pinned: Boolean,
    val reaction: String?,
    val createdAt: Timestamp?,
    val updatedAt: Timestamp?
) {
    val sortTimeMs: Long
        get() = (createdAt ?: updatedAt ?: Timestamp(0, 0)).toDate().time
}

object PayloadCodec {
    fun encode(payload: MemoryPayload): String {
        val json = JSONObject()
        when (payload) {
            is MemoryPayload.Photo -> {
                json.put("kind", "PHOTO")
                json.put("caption", payload.caption)
                json.put("photoBase64", payload.photoBase64)
                json.put("locationLabel", payload.locationLabel)
            }
            is MemoryPayload.Note -> {
                json.put("kind", "NOTE")
                json.put("title", payload.title)
                json.put("body", payload.body)
                json.put("moodTag", payload.moodTag)
            }
            is MemoryPayload.Link -> {
                json.put("kind", "LINK")
                json.put("title", payload.title)
                json.put("url", payload.url)
                json.put("comment", payload.comment)
            }
            is MemoryPayload.Event -> {
                json.put("kind", "EVENT")
                json.put("title", payload.title)
                json.put("startEpochMs", payload.startEpochMs)
                json.put("endEpochMs", payload.endEpochMs)
                json.put("location", payload.location)
                json.put("notes", payload.notes)
                json.put("allDay", payload.allDay)
            }
        }
        return json.toString()
    }

    fun decode(type: MemoryType, jsonString: String): MemoryPayload {
        val json = JSONObject(jsonString)
        return when (type) {
            MemoryType.PHOTO -> MemoryPayload.Photo(
                caption = json.optString("caption", ""),
                photoBase64 = json.optString("photoBase64", ""),
                locationLabel = json.optString("locationLabel", "")
            )
            MemoryType.NOTE -> MemoryPayload.Note(
                title = json.optString("title", "Sweet Note"),
                body = json.optString("body", ""),
                moodTag = json.optString("moodTag", "Love Note")
            )
            MemoryType.LINK -> MemoryPayload.Link(
                title = json.optString("title", "Shared Link"),
                url = json.optString("url", ""),
                comment = json.optString("comment", "")
            )
            MemoryType.EVENT -> {
                val start = json.optLong("startEpochMs", System.currentTimeMillis())
                val end = json.optLong("endEpochMs", start + 3_600_000L)
                MemoryPayload.Event(
                    title = json.optString("title", "Shared Date"),
                    startEpochMs = start,
                    endEpochMs = end,
                    location = json.optString("location", ""),
                    notes = json.optString("notes", ""),
                    allDay = json.optBoolean("allDay", false)
                )
            }
        }
    }
}

/**
 * Strictly validates web URLs to permit only http:// or https:// with a non-blank host,
 * blocking javascript:, data:, file:, intent:, and malformed schemes.
 */
fun sanitizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.length > 2048) return null
    val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    return try {
        val parsed = Uri.parse(withScheme)
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host
        if ((scheme == "https" || scheme == "http") && !host.isNullOrBlank() && host.contains(".")) {
            parsed.toString()
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

fun extractDisplayDomain(url: String): String {
    return try {
        Uri.parse(url).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }
}
