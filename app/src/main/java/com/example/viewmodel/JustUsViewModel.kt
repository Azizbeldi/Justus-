package com.example.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.call.CallSessionCoordinator
import com.example.call.CallUiState
import com.example.data.ActivityMode
import com.example.data.CallSession
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.DailyPromptAnswer
import com.example.data.DateType
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.LoveTouch
import com.example.data.MemoryItem
import com.example.data.MemorySource
import com.example.data.MemoryType
import com.example.data.MessageType
import com.example.data.SpecialDate
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JustUsViewModel(
    appContext: Context,
    private val repository: JustUsRepository,
    val currentUserId: String
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val callCoordinator = CallSessionCoordinator(
        context = appContext,
        repository = repository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onToast = { _toastMessage.tryEmit(it) }
    )

    val callState: StateFlow<CallUiState> = callCoordinator.state

    init {
        viewModelScope.launch {
            repository.ensureUserProfile().onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load profile")

    val coupleSpace: StateFlow<UiState<CoupleSpace?>> =
        repository.observeCoupleSpace(currentUserId)
            .map { couple ->
                if (couple != null && couple.memberUids.size == 2) {
                    viewModelScope.launch { repository.syncPreJoinMemberUids(couple) }
                }
                couple
            }
            .toUiStateFlow("Failed to load couple space")

    val members: StateFlow<UiState<List<CoupleMember>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeMembers(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load partners")

    val messages: StateFlow<UiState<List<ChatMessage>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeMessages(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load messages")

    val memories: StateFlow<UiState<List<MemoryItem>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeMemories(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load memories")

    val specialDates: StateFlow<UiState<List<SpecialDate>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeSpecialDates(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load countdowns")

    val touches: StateFlow<UiState<List<LoveTouch>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeTouches(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load touches")

    val promptAnswers: StateFlow<UiState<List<DailyPromptAnswer>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observePromptAnswers(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load daily prompts")

    private val activeCallsFlow: Flow<List<CallSession>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeActiveCalls(couple.id, currentUserId)
        }

    init {
        viewModelScope.launch {
            activeCallsFlow
                .catch { /* Handled via UiState flows */ }
                .collect { calls ->
                    callCoordinator.onActiveCallsSnapshot(calls)
                }
        }
    }

    fun syncCallContext(couple: CoupleSpace?, partner: CoupleMember?, localPrefs: LocalPrefs) {
        callCoordinator.updateContext(
            couple = couple,
            myName = currentDisplayName(),
            partner = partner,
            localPrefs = localPrefs
        )
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(friendlyFirestoreMessage(firestoreError ?: error).ifBlank { fallbackError }))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun currentCouple(): CoupleSpace? =
        (coupleSpace.value as? UiState.Success)?.data

    private fun currentProfile(): UserProfile? =
        (userProfile.value as? UiState.Success)?.data

    private fun currentDisplayName(): String =
        currentProfile()?.displayName?.ifBlank { "My Love" } ?: "My Love"

    fun createSpace() {
        val profile = currentProfile()
        viewModelScope.launch {
            _isBusy.value = true
            repository.createCoupleSpace(
                displayName = profile?.displayName ?: "My Love",
                avatarBase64 = profile?.avatarBase64
            ).onSuccess { code ->
                _toastMessage.tryEmit("Private space created! Invite code: $code")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    fun regenerateInvite() {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.regenerateInviteCode(couple)
                .onSuccess { code -> _toastMessage.tryEmit("New invite code: $code") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun joinSpace(code: String) {
        val profile = currentProfile()
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinCoupleWithInvite(
                rawCode = code,
                displayName = profile?.displayName ?: "My Love",
                avatarBase64 = profile?.avatarBase64
            ).onSuccess {
                _toastMessage.tryEmit("Welcome to your private space together!")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    fun updateProfile(name: String, avatarBase64: String? = null) {
        val coupleId = currentCouple()?.id
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(name, avatarBase64, coupleId)
                .onSuccess { _toastMessage.tryEmit("Profile saved") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun updateSpaceCustomization(spaceTitle: String, spaceMotto: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateSpaceCustomization(couple.id, spaceTitle, spaceMotto)
                .onSuccess { _toastMessage.tryEmit("Couple space updated!") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun updateMood(emoji: String, label: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.updateMood(couple.id, emoji, label)
                .onSuccess {
                    if (emoji.isNotBlank() || label.isNotBlank()) {
                        _toastMessage.tryEmit("Vibe updated: $emoji $label")
                    }
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun submitPromptAnswer(promptKey: String, questionText: String, answerText: String) {
        val couple = currentCouple() ?: return
        if (answerText.isBlank()) return
        viewModelScope.launch {
            repository.submitPromptAnswer(couple, currentDisplayName(), promptKey, questionText, answerText)
                .onSuccess { _toastMessage.tryEmit("Answer shared with your partner!") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun sendMessage(
        type: MessageType,
        body: String,
        mediaBase64: String? = null,
        mediaMimeType: String? = null,
        fileName: String? = null,
        durationSec: Long? = null,
        replyTo: ChatMessage? = null,
        autoSaveToMemories: Boolean = false,
        onSent: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.sendMessage(
                couple = couple,
                senderName = currentDisplayName(),
                type = type,
                body = body,
                mediaBase64 = mediaBase64,
                mediaMimeType = mediaMimeType,
                fileName = fileName,
                durationSec = durationSec,
                replyTo = replyTo
            ).onSuccess { messageId ->
                onSent()
                repository.setTyping(couple.id, false)
                if (autoSaveToMemories && (type == MessageType.IMAGE || type == MessageType.VOICE || type == MessageType.LOVE_NOTE)) {
                    val memoryType = when (type) {
                        MessageType.IMAGE -> MemoryType.PHOTO
                        MessageType.VOICE -> MemoryType.VOICE
                        else -> MemoryType.NOTE
                    }
                    val title = when (type) {
                        MessageType.IMAGE -> "Photo shared in chat"
                        MessageType.VOICE -> "Voice note in chat"
                        MessageType.LOVE_NOTE -> "Love note from ${currentDisplayName()}"
                        else -> "Chat moment"
                    }
                    repository.addMemory(
                        couple = couple,
                        authorName = currentDisplayName(),
                        title = title,
                        caption = body.ifBlank { fileName ?: "" },
                        type = memoryType,
                        dateMillis = System.currentTimeMillis(),
                        mediaBase64 = mediaBase64,
                        mediaMimeType = mediaMimeType,
                        durationSec = durationSec,
                        source = MemorySource.CHAT_AUTO,
                        sourceRefId = messageId,
                        customMemoryId = "chat_$messageId"
                    )
                }
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun saveChatMessageToMemory(msg: ChatMessage) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            val memoryType = when (msg.parsedType) {
                MessageType.IMAGE -> MemoryType.PHOTO
                MessageType.VOICE -> MemoryType.VOICE
                else -> MemoryType.NOTE
            }
            val title = when (msg.parsedType) {
                MessageType.IMAGE -> "Photo from ${msg.senderName}"
                MessageType.VOICE -> "Voice note from ${msg.senderName}"
                MessageType.LOVE_NOTE -> "Love note from ${msg.senderName}"
                MessageType.FILE -> msg.fileName ?: "Shared file"
                MessageType.TEXT -> "Quote from ${msg.senderName}"
            }
            val caption = when (msg.parsedType) {
                MessageType.IMAGE -> msg.body
                MessageType.VOICE -> "Saved voice note (${msg.durationSec ?: 0}s)."
                else -> msg.body.ifBlank { msg.fileName ?: "" }
            }
            repository.addMemory(
                couple = couple,
                authorName = msg.senderName.ifBlank { currentDisplayName() },
                title = title,
                caption = caption,
                type = memoryType,
                dateMillis = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                mediaBase64 = if (memoryType == MemoryType.PHOTO || memoryType == MemoryType.VOICE) msg.mediaBase64 else null,
                mediaMimeType = if (memoryType == MemoryType.PHOTO || memoryType == MemoryType.VOICE) msg.mediaMimeType else null,
                durationSec = msg.durationSec,
                source = MemorySource.CHAT_MANUAL,
                sourceRefId = msg.id,
                customMemoryId = "chat_${msg.id}"
            ).onSuccess {
                _toastMessage.tryEmit("Saved to Our Moments ♥")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun markSeen(items: List<ChatMessage>) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.markMessagesSeen(couple.id, items)
        }
    }

    fun deleteMessage(messageId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteMessage(couple.id, messageId)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun setTyping(typing: Boolean) {
        val couple = currentCouple() ?: return
        viewModelScope.launch { repository.setTyping(couple.id, typing) }
    }

    fun updateLiveLocation(latitude: Double, longitude: Double) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.updateLiveLocation(couple.id, latitude, longitude)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun clearLiveLocation() {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.clearLiveLocation(couple.id)
                .onSuccess { _toastMessage.tryEmit("Live location stopped and cleared.") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun updateActivityStatus(label: String, appName: String, mode: ActivityMode) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.updateActivityStatus(couple.id, label, appName, mode)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun addMemory(
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String? = null,
        mediaMimeType: String? = null,
        durationSec: Long? = null,
        source: MemorySource = MemorySource.MANUAL,
        onSaved: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.addMemory(
                couple = couple,
                authorName = currentDisplayName(),
                title = title,
                caption = caption,
                type = type,
                dateMillis = dateMillis,
                mediaBase64 = mediaBase64,
                mediaMimeType = mediaMimeType,
                durationSec = durationSec,
                source = source
            ).onSuccess {
                _toastMessage.tryEmit("Memory saved to Our Moments")
                onSaved()
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    fun toggleMemoryFavorite(memory: MemoryItem) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.toggleMemoryFavorite(couple.id, memory.id, !memory.favorite)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun deleteMemory(memoryId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteMemory(couple.id, memoryId)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun addSpecialDate(
        title: String,
        note: String,
        type: DateType,
        targetDateMillis: Long,
        recurringYearly: Boolean,
        onSaved: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.addSpecialDate(couple, title, note, type, targetDateMillis, recurringYearly)
                .onSuccess {
                    _toastMessage.tryEmit("Countdown added")
                    onSaved()
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun deleteSpecialDate(dateId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteSpecialDate(couple.id, dateId)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun sendLoveTouch(emoji: String, label: String) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.sendLoveTouch(couple, currentDisplayName(), emoji, label)
                .onSuccess { _toastMessage.tryEmit("Sent $emoji $label") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    // --- Call Actions ---

    fun startCall(callType: CallType) = callCoordinator.startOutgoingCall(callType)
    fun acceptCall(call: CallSession, withVideo: Boolean) = callCoordinator.acceptIncomingCall(call, withVideo)
    fun declineCall(call: CallSession) = callCoordinator.declineIncomingCall(call)
    fun hangUpCall() = callCoordinator.hangUp()
    fun toggleMicMute() = callCoordinator.toggleMicMute()
    fun toggleSpeakerphone() = callCoordinator.toggleSpeakerphone()
    fun toggleCamera() = callCoordinator.toggleCamera()
    fun switchCamera() = callCoordinator.switchCamera()
    fun startScreenShare(projectionData: Intent) = callCoordinator.startScreenShare(projectionData)
    fun stopScreenShare() = callCoordinator.stopScreenShare()
    fun setCallMinimized(minimized: Boolean) = callCoordinator.setMinimized(minimized)
    fun captureCallSnapshot() = callCoordinator.captureCallPhotoMoment(manual = true)
    fun toggleRecordingConsent() = callCoordinator.toggleRecordingConsent()
    fun sendCallReaction(emoji: String) = callCoordinator.sendLiveReaction(emoji)

    fun showToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    suspend fun clearSharingBeforeSignOut() {
        callCoordinator.teardownForSignOut()
        repository.clearAllSharingOnSignOut(currentCouple()?.id)
    }

    override fun onCleared() {
        callCoordinator.dispose()
        super.onCleared()
    }
}

