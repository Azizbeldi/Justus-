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
    PHOTO, VIDEO, NOTE, VOICE, MILESTONE;

    companion object {
        fun fromRaw(raw: String): MemoryType =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class MemorySource(val label: String) {
    MANUAL("Scrapbook"),
    CALL_MANUAL("Call Moment"),
    CALL_AUTO("Auto Call Moment"),
    CHAT_MANUAL("Saved from Chat"),
    CHAT_AUTO("Auto Chat Moment");

    companion object {
        fun fromRaw(raw: String?): MemorySource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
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

enum class CallType {
    AUDIO, VIDEO;

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: AUDIO
    }
}

enum class CallStatus {
    RINGING, ACTIVE, ENDED, DECLINED, MISSED;

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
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
    val spaceTitle: String? = null,
    val spaceMotto: String? = null,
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
    val moodEmoji: String? = null,
    val moodLabel: String? = null,
    val moodUpdatedAt: Timestamp? = null,
    val locationSharingEnabled: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationUpdatedAt: Timestamp? = null,
    val activitySharingEnabled: Boolean = false,
    val activityLabel: String? = null,
    val activityAppName: String? = null,
    val activityMode: String = ActivityMode.OFF.name,
    val activityUpdatedAt: Timestamp? = null,
    val nowPlayingTitle: String? = null,
    val nowPlayingArtist: String? = null,
    val nowPlayingApp: String? = null,
    val nowPlayingPackage: String? = null,
    val nowPlayingPositionMs: Long? = null,
    val nowPlayingDurationMs: Long? = null,
    val nowPlayingUpdatedAt: Timestamp? = null,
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

    fun isMusicFresh(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (nowPlayingTitle.isNullOrBlank()) return false
        val ts = nowPlayingUpdatedAt?.toDate()?.time ?: return false
        return (nowMillis - ts) <= 15 * 60 * 1000L
    }

    fun estimatedMusicPositionMs(nowMillis: Long = System.currentTimeMillis()): Long {
        val base = (nowPlayingPositionMs ?: 0L).coerceAtLeast(0L)
        val ts = nowPlayingUpdatedAt?.toDate()?.time ?: return base
        val elapsed = (nowMillis - ts).coerceAtLeast(0L)
        val total = base + elapsed
        val dur = nowPlayingDurationMs ?: 0L
        return if (dur > 0L) total.coerceAtMost(dur) else total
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
    val thumbnailBase64: String? = null,
    val mediaMimeType: String? = null,
    val chunkCount: Long = 0L,
    val durationSec: Long? = null,
    val dateMillis: Long = 0L,
    val favorite: Boolean = false,
    val source: String? = null,
    val sourceRefId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: MemoryType get() = MemoryType.fromRaw(memoryType)
    val parsedSource: MemorySource get() = MemorySource.fromRaw(source)
    val isChunkedMedia: Boolean get() = chunkCount > 0L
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

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = CallType.AUDIO.name,
    val status: String = CallStatus.RINGING.name,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val offerSeq: Long = 0L,
    val answerSeq: Long = 0L,
    val screenSharingUid: String? = null,
    val audioMutedUids: List<String> = emptyList(),
    val cameraMutedUids: List<String> = emptyList(),
    val recordingConsentUids: List<String> = emptyList(),
    val recordingActive: Boolean = false,
    val liveReactionEmoji: String? = null,
    val liveReactionSenderUid: String? = null,
    val liveReactionSeq: Long = 0L,
    val endedByUid: String? = null,
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCallType: CallType get() = CallType.fromRaw(callType)
    val parsedStatus: CallStatus get() = CallStatus.fromRaw(status)
    fun isTerminal(): Boolean =
        parsedStatus == CallStatus.ENDED || parsedStatus == CallStatus.DECLINED || parsedStatus == CallStatus.MISSED
}

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val callId: String = "",
    val senderUid: String = "",
    val memberUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val sdp: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyPromptAnswer(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    val promptKey: String = "",
    val questionText: String = "",
    val answerText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class RingtoneStyle(val label: String, val rawName: String?) {
    STARLIGHT("Starlight", "ringtone_starlight"),
    HEARTBEAT("Heartbeat", "ringtone_heartbeat"),
    VELVET("Velvet", "ringtone_velvet"),
    LULLABY("Lullaby", "ringtone_lullaby"),
    HARP("Sunset Harp", "ringtone_harp"),
    BELLS("Dream Bells", "ringtone_bells"),
    PIANO("Warm Piano", "ringtone_piano"),
    MARIMBA("Marimba Love", "ringtone_marimba"),
    CLASSIC("Classic Ring", "ringtone_classic"),
    SYSTEM("System", null);

    companion object {
        fun fromRaw(raw: String?): RingtoneStyle =
            entries.firstOrNull { it.name == raw } ?: STARLIGHT
    }
}

enum class NotifSoundStyle(val label: String, val rawName: String?) {
    BLOOM("Bloom", "notif_bloom"),
    SPARKLE("Sparkle", "notif_sparkle"),
    BUBBLE("Bubble", "notif_bubble"),
    DROP("Crystal Drop", "notif_drop"),
    POP("Sweet Kiss", "notif_pop"),
    PULSE("Heart Pulse", "notif_pulse"),
    CHIME("Wind Chime", "notif_chime"),
    DING("Soft Ding", "notif_ding"),
    SYSTEM("System", null);

    companion object {
        fun fromRaw(raw: String?): NotifSoundStyle =
            entries.firstOrNull { it.name == raw } ?: BLOOM
    }
}

enum class VibrationPattern(
    val label: String,
    val callPattern: LongArray,
    val alertPattern: LongArray
) {
    HEARTBEAT(
        label = "Heartbeat",
        callPattern = longArrayOf(0, 140, 110, 180, 680),
        alertPattern = longArrayOf(0, 120, 90, 160)
    ),
    GENTLE(
        label = "Gentle",
        callPattern = longArrayOf(0, 320, 600),
        alertPattern = longArrayOf(0, 90)
    ),
    SPARKLE(
        label = "Sparkle",
        callPattern = longArrayOf(0, 80, 70, 80, 70, 80, 620),
        alertPattern = longArrayOf(0, 70, 60, 70, 60, 70)
    ),
    WAVE(
        label = "Wave",
        callPattern = longArrayOf(0, 480, 260, 260, 560),
        alertPattern = longArrayOf(0, 180, 80, 90)
    ),
    OFF(
        label = "Off",
        callPattern = longArrayOf(),
        alertPattern = longArrayOf()
    );

    companion object {
        fun fromRaw(raw: String?): VibrationPattern =
            entries.firstOrNull { it.name == raw } ?: HEARTBEAT
    }
}

@Keep
@IgnoreExtraProperties
data class SharedDoodle(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    val imageBase64: String? = null,
    val noteText: String? = null,
    val bgHex: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class GameType(val label: String, val emoji: String) {
    TIC_TAC_TOE("Heart Tic-Tac-Toe", "❤️"),
    WOULD_YOU_RATHER("Would You Rather", "🤔"),
    QUIZ("Couple Quiz", "✨");

    companion object {
        fun fromRaw(raw: String?): GameType =
            entries.firstOrNull { it.name == raw } ?: TIC_TAC_TOE
    }
}

enum class GameStatus {
    ACTIVE, FINISHED;

    companion object {
        fun fromRaw(raw: String?): GameStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class CoupleGameSession(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val gameType: String = GameType.TIC_TAC_TOE.name,
    val status: String = GameStatus.ACTIVE.name,
    val boardState: String? = "_________",
    val turnUid: String? = null,
    val winnerUid: String? = null,
    val promptIndex: Long = 0L,
    val pickCreator: String? = null,
    val pickPartner: String? = null,
    val round: Long = 1L,
    val creatorWins: Long = 0L,
    val partnerWins: Long = 0L,
    val lastMoveByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: GameType get() = GameType.fromRaw(gameType)
    val parsedStatus: GameStatus get() = GameStatus.fromRaw(status)
}

enum class WatchPartySourceType(val label: String, val emoji: String) {
    YOUTUBE("YouTube", "▶️"),
    AUDIO_URL("Audio Stream", "🎧"),
    VIDEO_URL("Direct Video", "🎞️"),
    EXTERNAL_APP("Watch / Listen App", "🍿");

    companion object {
        fun fromRaw(raw: String?): WatchPartySourceType =
            entries.firstOrNull { it.name == raw } ?: EXTERNAL_APP
    }
}

enum class WatchPartyPlaybackState {
    PLAYING, PAUSED, ENDED;

    companion object {
        fun fromRaw(raw: String?): WatchPartyPlaybackState =
            entries.firstOrNull { it.name == raw } ?: PAUSED
    }
}

@Keep
@IgnoreExtraProperties
data class WatchPartySession(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val memberUids: List<String> = emptyList(),
    val sourceType: String = WatchPartySourceType.EXTERNAL_APP.name,
    val mediaUrl: String? = null,
    val mediaId: String? = null,
    val title: String = "",
    val artist: String? = null,
    val appName: String? = null,
    val packageName: String? = null,
    val playbackState: String = WatchPartyPlaybackState.PAUSED.name,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastActionByUid: String = "",
    val lastActionSeq: Long = 0L,
    val countdownAtMs: Long? = null,
    val reactionEmoji: String? = null,
    val reactionSenderUid: String? = null,
    val reactionSeq: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedSourceType: WatchPartySourceType get() = WatchPartySourceType.fromRaw(sourceType)
    val parsedPlaybackState: WatchPartyPlaybackState get() = WatchPartyPlaybackState.fromRaw(playbackState)

    fun estimatedPositionMs(nowMillis: Long = System.currentTimeMillis()): Long {
        val base = positionMs.coerceAtLeast(0L)
        if (parsedPlaybackState != WatchPartyPlaybackState.PLAYING) return base
        val cd = countdownAtMs
        if (cd != null && cd > 0L) {
            if (nowMillis < cd) return base
            val elapsed = (nowMillis - cd).coerceAtLeast(0L)
            val total = base + elapsed
            return if (durationMs > 0L) total.coerceAtMost(durationMs) else total
        }
        val ts = updatedAt?.toDate()?.time ?: return base
        val elapsed = (nowMillis - ts).coerceAtLeast(0L)
        val total = base + elapsed
        return if (durationMs > 0L) total.coerceAtMost(durationMs) else total
    }
}

@Keep
@IgnoreExtraProperties
data class WatchPartyChatMessage(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)


