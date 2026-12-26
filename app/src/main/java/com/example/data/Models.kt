package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MessageType {
    TEXT, IMAGE, VOICE, FILE, LOVE_NOTE;

    companion object {
        fun fromRaw(raw: String): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class MemoryType {
    PHOTO, NOTE, VOICE, MILESTONE;

    companion object {
        fun fromRaw(raw: String): MemoryType =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class DateType(val label: String) {
    ANNIVERSARY("Anniversary"),
    NEXT_MEETING("Next Meeting"),
    SPECIAL_DATE("Special Date");

    companion object {
        fun fromRaw(raw: String): DateType =
            entries.firstOrNull { it.name == raw } ?: SPECIAL_DATE
    }
}

enum class ActivityMode {
    OFF, MANUAL, AUTO;

    companion object {
        fun fromRaw(raw: String): ActivityMode =
            entries.firstOrNull { it.name == raw } ?: OFF
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val avatarBase64: String? = null,
    val coupleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoupleSpace(
    @DocumentId val id: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val activeInviteCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoupleInvite(
    @DocumentId val code: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val active: Boolean = false,
    val usedBy: String? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoupleMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val avatarBase64: String? = null,
    val typing: Boolean = false,
    val locationSharingEnabled: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationUpdatedAt: Timestamp? = null,
    val activitySharingEnabled: Boolean = false,
    val activityLabel: String? = null,
    val activityAppName: String? = null,
    val activityMode: String = ActivityMode.OFF.name,
    val activityUpdatedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isLocationFresh(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!locationSharingEnabled || latitude == null || longitude == null) return false
        val ts = locationUpdatedAt?.toDate()?.time ?: return false
        return (nowMillis - ts) <= 5 * 60 * 1000L
    }

    fun isActivityFresh(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!activitySharingEnabled || activityLabel.isNullOrBlank()) return false
        val ts = activityUpdatedAt?.toDate()?.time ?: return false
        return (nowMillis - ts) <= 30 * 60 * 1000L
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val body: String = "",
    val mediaBase64: String? = null,
    val mediaMimeType: String? = null,
    val fileName: String? = null,
    val durationSec: Long? = null,
    val replyToId: String? = null,
    val replyToPreview: String? = null,
    val seenByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: MessageType get() = MessageType.fromRaw(messageType)
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val caption: String = "",
    val memoryType: String = MemoryType.NOTE.name,
    val mediaBase64: String? = null,
    val mediaMimeType: String? = null,
    val durationSec: Long? = null,
    val dateMillis: Long = 0L,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: MemoryType get() = MemoryType.fromRaw(memoryType)
}

@Keep
@IgnoreExtraProperties
data class SpecialDate(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val authorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val note: String = "",
    val dateType: String = DateType.SPECIAL_DATE.name,
    val targetDateMillis: Long = 0L,
    val recurringYearly: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: DateType get() = DateType.fromRaw(dateType)
}

@Keep
@IgnoreExtraProperties
data class LoveTouch(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val emoji: String = "",
    val label: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
