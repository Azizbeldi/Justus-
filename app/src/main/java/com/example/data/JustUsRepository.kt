package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date

class JustUsRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val secureRandom = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun chunk(len: Int): String = buildString(len) {
            repeat(len) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
        }
        return "LOVE-${chunk(4)}-${chunk(4)}"
    }

    // --- Profile ---

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val email = auth.currentUser?.email ?: "$uid@justus.app"
        val defaultName = auth.currentUser?.displayName?.trim()?.take(60)
            ?.ifBlank { email.substringBefore('@').take(30) }
            ?: "My Love"
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to email.take(160),
                    "displayName" to defaultName.ifBlank { "My Love" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(UserProfile(id = uid, userId = uid, email = email, displayName = defaultName))
            } else {
                val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, userId = uid, email = email, displayName = defaultName)
                Result.success(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateProfile(
        displayName: String,
        avatarBase64: String? = null,
        coupleId: String? = null
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val batch = db.batch()
            val userUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarBase64 != null) {
                userUpdates["avatarBase64"] = avatarBase64
            }
            batch.update(userRef, userUpdates)
            if (!coupleId.isNullOrBlank()) {
                val memberRef = db.collection("couples").document(coupleId)
                    .collection("members").document(uid)
                val memberUpdates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (avatarBase64 != null) {
                    memberUpdates["avatarBase64"] = avatarBase64
                }
                batch.update(memberRef, memberUpdates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSpaceCustomization(
        coupleId: String,
        spaceTitle: String,
        spaceMotto: String
    ): Result<Unit> {
        val path = "couples/$coupleId"
        return try {
            requireUserId()
            val cleanTitle = spaceTitle.trim().take(50)
            val cleanMotto = spaceMotto.trim().take(120)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
                "spaceTitle" to if (cleanTitle.isNotEmpty()) cleanTitle else FieldValue.delete(),
                "spaceMotto" to if (cleanMotto.isNotEmpty()) cleanMotto else FieldValue.delete()
            )
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMood(coupleId: String, emoji: String, label: String): Result<Unit> {
        var path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(coupleId).collection("members").document(uid)
            path = ref.path
            val cleanEmoji = emoji.trim().take(16)
            val cleanLabel = label.trim().take(60)
            val updates = if (cleanEmoji.isEmpty() && cleanLabel.isEmpty()) {
                mapOf(
                    "moodEmoji" to FieldValue.delete(),
                    "moodLabel" to FieldValue.delete(),
                    "moodUpdatedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "moodEmoji" to cleanEmoji.ifEmpty { "♥" },
                    "moodLabel" to cleanLabel.ifEmpty { "Thinking of you" },
                    "moodUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Couple Space & Atomic Two-Person Pairing ---

    fun observeCoupleSpace(userId: String): Flow<CoupleSpace?> = flow {
        val path = "couples"
        emitAll(
            db.collection("couples")
                .whereArrayContains("memberUids", userId)
                .limit(2)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CoupleSpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .maxByOrNull { it.memberUids.size }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMembers(coupleId: String, userId: String): Flow<List<CoupleMember>> = flow {
        val path = "couples/$coupleId/members"
        emitAll(
            db.collection("couples").document(coupleId).collection("members")
                .whereArrayContains("memberUids", userId)
                .limit(2)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CoupleMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCoupleSpace(displayName: String, avatarBase64: String?): Result<String> {
        var path = "couples"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60).ifBlank { "My Love" }
            val coupleRef = db.collection("couples").document()
            val coupleId = coupleRef.id
            val inviteCode = generateInviteCode()
            path = coupleRef.path

            val batch = db.batch()
            batch.set(
                coupleRef,
                mapOf(
                    "createdBy" to uid,
                    "memberUids" to listOf(uid),
                    "activeInviteCode" to inviteCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val memberMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "coupleId" to coupleId,
                "memberUids" to listOf(uid),
                "displayName" to cleanName,
                "avatarBase64" to avatarBase64,
                "typing" to false,
                "locationSharingEnabled" to false,
                "activitySharingEnabled" to false,
                "activityMode" to ActivityMode.OFF.name,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(coupleRef.collection("members").document(uid), memberMap)
            batch.update(
                db.collection("users").document(uid),
                mapOf("coupleId" to coupleId, "updatedAt" to FieldValue.serverTimestamp())
            )
            // Include invite doc in the same atomic batch (validated via getAfter in rules)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L))
            batch.set(
                db.collection("invites").document(inviteCode),
                mapOf(
                    "coupleId" to coupleId,
                    "createdBy" to uid,
                    "active" to true,
                    "expiresAt" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(inviteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateInviteCode(couple: CoupleSpace): Result<String> {
        var path = "invites"
        return try {
            val uid = requireUserId()
            require(couple.memberUids.size == 1) { "Your private space already has 2/2 members." }
            val newCode = generateInviteCode()
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L))
            val batch = db.batch()
            if (!couple.activeInviteCode.isNullOrBlank()) {
                val oldInviteRef = db.collection("invites").document(couple.activeInviteCode)
                batch.update(
                    oldInviteRef,
                    mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val newInviteRef = db.collection("invites").document(newCode)
            path = newInviteRef.path
            batch.set(
                newInviteRef,
                mapOf(
                    "coupleId" to couple.id,
                    "createdBy" to uid,
                    "active" to true,
                    "expiresAt" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("couples").document(couple.id),
                mapOf(
                    "activeInviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSoloSpace(couple: CoupleSpace, clearUserCoupleId: Boolean = true): Result<Unit> {
        val path = "couples/${couple.id}"
        return try {
            val uid = requireUserId()
            require(couple.memberUids.size == 1 && couple.createdBy == uid) {
                "Only an unpaired space you created can be deleted."
            }
            val coupleRef = db.collection("couples").document(couple.id)
            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()

            // Collect nested chunks & ICE candidates before deleting parent docs
            val memoriesSnap = runCatching {
                coupleRef.collection("memories").whereArrayContains("memberUids", uid).get().await()
            }.getOrNull()
            memoriesSnap?.documents?.forEach { memDoc ->
                val chunksSnap = runCatching {
                    memDoc.reference.collection("chunks").whereArrayContains("memberUids", uid).get().await()
                }.getOrNull()
                chunksSnap?.documents?.forEach { refsToDelete += it.reference }
                refsToDelete += memDoc.reference
            }

            val callsSnap = runCatching {
                coupleRef.collection("calls").whereArrayContains("memberUids", uid).get().await()
            }.getOrNull()
            callsSnap?.documents?.forEach { callDoc ->
                val candsSnap = runCatching {
                    callDoc.reference.collection("candidates").whereArrayContains("memberUids", uid).get().await()
                }.getOrNull()
                candsSnap?.documents?.forEach { refsToDelete += it.reference }
                refsToDelete += callDoc.reference
            }

            val flatCols = listOf("messages", "dates", "touches", "prompts", "doodles", "games", "watchParty", "watchPartyChat")
            for (col in flatCols) {
                val snap = runCatching {
                    coupleRef.collection(col).whereArrayContains("memberUids", uid).get().await()
                }.getOrNull()
                snap?.documents?.forEach { refsToDelete += it.reference }
            }

            // Delete subcollection docs in safe batches of 400
            refsToDelete.chunked(400).forEach { group ->
                val batch = db.batch()
                group.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // Delete any invites owned by this solo space
            val invitesSnap = runCatching {
                db.collection("invites").whereEqualTo("createdBy", uid).get().await()
            }.getOrNull()

            // Final atomic teardown of member, couple, invites, and optional user pointer
            val finalBatch = db.batch()
            invitesSnap?.documents
                ?.filter { it.getString("coupleId") == couple.id }
                ?.forEach { finalBatch.delete(it.reference) }
            if (invitesSnap == null && !couple.activeInviteCode.isNullOrBlank()) {
                val invRef = db.collection("invites").document(couple.activeInviteCode)
                if (runCatching { invRef.get().await().exists() }.getOrDefault(false)) {
                    finalBatch.delete(invRef)
                }
            }
            finalBatch.delete(coupleRef.collection("members").document(uid))
            finalBatch.delete(coupleRef)
            if (clearUserCoupleId) {
                finalBatch.update(
                    db.collection("users").document(uid),
                    mapOf("coupleId" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCoupleWithInvite(
        rawCode: String,
        displayName: String,
        avatarBase64: String?,
        currentSoloSpace: CoupleSpace? = null
    ): Result<Unit> {
        var path = "invites"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase()
            require(code.matches(Regex("^LOVE-[A-Z0-9]{4}-[A-Z0-9]{4}$"))) {
                "Enter a valid code like LOVE-82K9-PQ7X."
            }
            val inviteRef = db.collection("invites").document(code)
            path = inviteRef.path
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invitation code not found."))
            }
            val invite = inviteSnap.toObject(CoupleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Invalid invitation code."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("This invitation code has already been used or revoked."))
            }
            val expMs = invite.expiresAt?.toDate()?.time ?: 0L
            if (expMs <= System.currentTimeMillis()) {
                return Result.failure(IllegalStateException("This invitation code has expired."))
            }
            if (invite.createdBy == uid) {
                return Result.failure(IllegalStateException("You cannot join your own invitation code. Share it with your partner!"))
            }

            val coupleRef = db.collection("couples").document(invite.coupleId)
            val newMembers = listOf(invite.createdBy, uid)
            val cleanName = displayName.trim().take(60).ifBlank { "My Love" }

            val batch = db.batch()
            batch.update(
                inviteRef,
                mapOf(
                    "active" to false,
                    "usedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                coupleRef,
                mapOf(
                    "memberUids" to newMembers,
                    "activeInviteCode" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val partnerMemberMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "coupleId" to invite.coupleId,
                "memberUids" to newMembers,
                "displayName" to cleanName,
                "avatarBase64" to avatarBase64,
                "typing" to false,
                "locationSharingEnabled" to false,
                "activitySharingEnabled" to false,
                "activityMode" to ActivityMode.OFF.name,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(coupleRef.collection("members").document(uid), partnerMemberMap)
            batch.update(
                coupleRef.collection("members").document(invite.createdBy),
                mapOf(
                    "memberUids" to newMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf("coupleId" to invite.coupleId, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()

            // Only clean up the user's previous solo space AFTER successfully joining the partner's space
            if (currentSoloSpace != null &&
                currentSoloSpace.id != invite.coupleId &&
                currentSoloSpace.memberUids.size == 1 &&
                currentSoloSpace.createdBy == uid
            ) {
                runCatching { deleteSoloSpace(currentSoloSpace, clearUserCoupleId = false) }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * When partner #2 joins after partner #1 created pre-join notes/memories/dates,
     * sync denormalized memberUids so both partners see everything immediately.
     */
    suspend fun syncPreJoinMemberUids(couple: CoupleSpace) {
        if (couple.memberUids.size != 2) return
        val uid = auth.currentUser?.uid ?: return
        val collections = listOf("messages", "memories", "dates", "prompts", "doodles", "games")
        val pendingUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
        val preJoinChunkedMemoryIds = mutableListOf<String>()

        for (col in collections) {
            runCatching {
                val snap = db.collection("couples").document(couple.id).collection(col)
                    .whereArrayContains("memberUids", uid)
                    .get().await()
                for (doc in snap.documents) {
                    val existingUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if (existingUids.size == 1) {
                        pendingUpdates += doc.reference to mapOf(
                            "memberUids" to couple.memberUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (col == "memories" && (doc.getLong("chunkCount") ?: 0L) > 0L) {
                            preJoinChunkedMemoryIds += doc.id
                        }
                    }
                }
            }
        }

        // Also expand memberUids on any chunked media docs belonging to pre-join memories
        for (memoryId in preJoinChunkedMemoryIds) {
            runCatching {
                val chunksSnap = db.collection("couples").document(couple.id)
                    .collection("memories").document(memoryId)
                    .collection("chunks")
                    .whereArrayContains("memberUids", uid)
                    .get().await()
                for (doc in chunksSnap.documents) {
                    val existingUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if (existingUids.size == 1) {
                        pendingUpdates += doc.reference to mapOf("memberUids" to couple.memberUids)
                    }
                }
            }
        }

        // Commit in safe batches well below Firestore's 500-operation ceiling
        pendingUpdates.chunked(400).forEach { group ->
            runCatching {
                val batch = db.batch()
                group.forEach { (ref, updates) -> batch.update(ref, updates) }
                batch.commit().await()
            }
        }
    }

    private suspend fun resolveFreshMemberUids(couple: CoupleSpace): List<String> {
        if (couple.memberUids.size >= 2) return couple.memberUids
        return runCatching {
            val snap = db.collection("couples").document(couple.id).get().await()
            val fresh = (snap.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (fresh.isNotEmpty()) fresh else couple.memberUids
        }.getOrDefault(couple.memberUids)
    }

    // --- Chat Messages ---

    fun observeMessages(
        coupleId: String,
        userId: String,
        limitCount: Long = MESSAGES_PAGE_SIZE
    ): Flow<List<ChatMessage>> = flow {
        val path = "couples/$coupleId/messages"
        emitAll(
            db.collection("couples").document(coupleId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .asReversed()
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun loadOlderMessages(
        coupleId: String,
        userId: String,
        beforeCreatedAt: Timestamp,
        pageSize: Long = MESSAGES_PAGE_SIZE
    ): Result<Pair<List<ChatMessage>, Boolean>> {
        val path = "couples/$coupleId/messages"
        return try {
            val snap = db.collection("couples").document(coupleId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .startAfter(beforeCreatedAt)
                .limit(pageSize + 1L)
                .get()
                .await()
            val all = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val hasMore = all.size > pageSize
            val page = all.take(pageSize.toInt()).asReversed()
            Result.success(page to hasMore)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        couple: CoupleSpace,
        senderName: String,
        type: MessageType,
        body: String,
        mediaBase64: String? = null,
        mediaMimeType: String? = null,
        fileName: String? = null,
        durationSec: Long? = null,
        replyTo: ChatMessage? = null
    ): Result<String> {
        var path = "couples/${couple.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanBody = body.trim().take(2000)
            require(cleanBody.isNotEmpty() || !mediaBase64.isNullOrBlank()) { "Cannot send an empty message." }
            val docRef = db.collection("couples").document(couple.id).collection("messages").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "coupleId" to couple.id,
                "senderUid" to uid,
                "senderName" to senderName.trim().take(60).ifBlank { "My Love" },
                "memberUids" to couple.memberUids,
                "messageType" to type.name,
                "body" to cleanBody,
                "mediaBase64" to mediaBase64,
                "mediaMimeType" to mediaMimeType?.take(80),
                "fileName" to fileName?.take(120),
                "durationSec" to durationSec?.coerceIn(0L, 300L),
                "replyToId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyToPreview" to replyTo?.let {
                    (it.body.ifBlank { it.fileName ?: it.parsedType.name }).take(120)
                },
                "seenByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesSeen(coupleId: String, messages: List<ChatMessage>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val unseen = messages.filter { it.senderUid != uid && uid !in it.seenByUids }
        if (unseen.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unseen.take(50).forEach { msg ->
                val updatedSeen = (msg.seenByUids + uid).distinct().take(2)
                batch.update(
                    db.collection("couples").document(coupleId).collection("messages").document(msg.id),
                    mapOf("seenByUids" to updatedSeen, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "couples/$coupleId/messages")
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(coupleId: String, messageId: String): Result<Unit> {
        val path = "couples/$coupleId/messages/$messageId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Typing, Live Location & Activity Status ---

    suspend fun setTyping(coupleId: String, typing: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("couples").document(coupleId).collection("members").document(uid)
                .update(mapOf("typing" to typing, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }
    }

    suspend fun updateLiveLocation(coupleId: String, latitude: Double, longitude: Double): Result<Unit> {
        var path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(coupleId).collection("members").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "locationSharingEnabled" to true,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "locationUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearLiveLocation(coupleId: String): Result<Unit> {
        var path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(coupleId).collection("members").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "locationSharingEnabled" to false,
                    "latitude" to FieldValue.delete(),
                    "longitude" to FieldValue.delete(),
                    "locationUpdatedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateActivityStatus(
        coupleId: String,
        label: String,
        appName: String,
        mode: ActivityMode
    ): Result<Unit> {
        var path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(coupleId).collection("members").document(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "activitySharingEnabled" to (mode != ActivityMode.OFF),
                "activityMode" to mode.name,
                "activityUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (mode == ActivityMode.OFF) {
                updates["activityLabel"] = FieldValue.delete()
                updates["activityAppName"] = FieldValue.delete()
                updates["activityUpdatedAt"] = FieldValue.delete()
            } else {
                updates["activityLabel"] = label.trim().take(100)
                if (appName.isNotBlank()) {
                    updates["activityAppName"] = appName.trim().take(60)
                } else {
                    updates["activityAppName"] = FieldValue.delete()
                }
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Memories ---

    fun observeMemories(
        coupleId: String,
        userId: String,
        limitCount: Long = MEMORIES_PAGE_SIZE
    ): Flow<List<MemoryItem>> = flow {
        val path = "couples/$coupleId/memories"
        emitAll(
            db.collection("couples").document(coupleId).collection("memories")
                .whereArrayContains("memberUids", userId)
                .orderBy("dateMillis", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun loadOlderMemories(
        coupleId: String,
        userId: String,
        beforeDateMillis: Long,
        pageSize: Long = MEMORIES_PAGE_SIZE
    ): Result<Pair<List<MemoryItem>, Boolean>> {
        val path = "couples/$coupleId/memories"
        return try {
            val snap = db.collection("couples").document(coupleId).collection("memories")
                .whereArrayContains("memberUids", userId)
                .orderBy("dateMillis", Query.Direction.DESCENDING)
                .startAfter(beforeDateMillis)
                .limit(pageSize + 1L)
                .get()
                .await()
            val all = snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val hasMore = all.size > pageSize
            val page = all.take(pageSize.toInt())
            Result.success(page to hasMore)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun addMemory(
        couple: CoupleSpace,
        authorName: String,
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String? = null,
        thumbnailBase64: String? = null,
        mediaMimeType: String? = null,
        durationSec: Long? = null,
        source: MemorySource = MemorySource.MANUAL,
        sourceRefId: String? = null,
        customMemoryId: String? = null
    ): Result<Unit> {
        var path = "couples/${couple.id}/memories"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "Please enter a title for this memory." }
            val memoriesCol = db.collection("couples").document(couple.id).collection("memories")
            val sanitizedCustomId = customMemoryId?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")?.take(120)
            val ref = if (!sanitizedCustomId.isNullOrBlank()) {
                memoriesCol.document(sanitizedCustomId)
            } else {
                memoriesCol.document()
            }
            path = ref.path
            if (!sanitizedCustomId.isNullOrBlank()) {
                if (ref.get().await().exists()) {
                    return Result.success(Unit)
                }
            }
            val cleanRefId = sourceRefId?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")?.take(120)?.takeIf { it.isNotEmpty() }
            val memberUids = resolveFreshMemberUids(couple)

            val inlineLimit = 520_000
            val chunkSize = 480_000
            val needsChunking = mediaBase64 != null && mediaBase64.length > inlineLimit
            val chunks = if (needsChunking && mediaBase64 != null) {
                mediaBase64.chunked(chunkSize)
            } else {
                emptyList()
            }
            require(chunks.size <= 40) { "Media exceeds the 15 MB cloud limit. Please use a shorter clip." }

            val payload = mutableMapOf<String, Any?>(
                "coupleId" to couple.id,
                "authorUid" to uid,
                "authorName" to authorName.trim().take(60).ifBlank { "My Love" },
                "memberUids" to memberUids,
                "title" to cleanTitle,
                "caption" to caption.trim().take(1000),
                "memoryType" to type.name,
                "mediaBase64" to if (needsChunking) null else mediaBase64,
                "thumbnailBase64" to thumbnailBase64?.takeIf { it.length <= 250_000 },
                "mediaMimeType" to mediaMimeType?.take(80),
                "chunkCount" to chunks.size.toLong(),
                "durationSec" to durationSec?.coerceIn(0L, 300L),
                "dateMillis" to dateMillis.coerceAtLeast(1L),
                "favorite" to false,
                "source" to source.name,
                "sourceRefId" to cleanRefId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()

            if (chunks.isNotEmpty()) {
                val chunksCol = ref.collection("chunks")
                // Batch 4 chunks (~1.9 MB) per commit to stay safely under Firestore's 10 MiB payload limit
                chunks.withIndex().chunked(4).forEach { group ->
                    val chunkBatch = db.batch()
                    for ((index, part) in group) {
                        chunkBatch.set(
                            chunksCol.document("chunk_$index"),
                            mapOf(
                                "coupleId" to couple.id,
                                "memoryId" to ref.id,
                                "chunkIndex" to index.toLong(),
                                "memberUids" to memberUids,
                                "data" to part,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    chunkBatch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadMemoryMediaBase64(coupleId: String, memory: MemoryItem): Result<String> {
        val inline = memory.mediaBase64
        if (!inline.isNullOrBlank()) {
            return Result.success(inline)
        }
        val path = "couples/$coupleId/memories/${memory.id}/chunks"
        return try {
            val uid = requireUserId()
            val snap = db.collection("couples").document(coupleId)
                .collection("memories").document(memory.id)
                .collection("chunks")
                .whereArrayContains("memberUids", uid)
                .orderBy("chunkIndex", Query.Direction.ASCENDING)
                .get()
                .await()
            val ordered = snap.documents
                .mapNotNull { doc ->
                    val idx = doc.getLong("chunkIndex") ?: return@mapNotNull null
                    val data = doc.getString("data") ?: return@mapNotNull null
                    idx to data
                }
            if (ordered.isEmpty()) {
                Result.failure(IllegalStateException("Media chunks not found."))
            } else {
                val joined = buildString {
                    ordered.forEach { append(it.second) }
                }
                Result.success(joined)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemoryFavorite(coupleId: String, memoryId: String, favorite: Boolean): Result<Unit> {
        val path = "couples/$coupleId/memories/$memoryId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("favorite" to favorite, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(coupleId: String, memoryId: String): Result<Unit> {
        val path = "couples/$coupleId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val chunksSnap = runCatching {
                db.document(path).collection("chunks")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
            }.getOrNull()
            chunksSnap?.documents?.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.delete(db.document(path))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Countdowns & Special Dates ---

    fun observeSpecialDates(coupleId: String, userId: String): Flow<List<SpecialDate>> = flow {
        val path = "couples/$coupleId/dates"
        emitAll(
            db.collection("couples").document(coupleId).collection("dates")
                .whereArrayContains("memberUids", userId)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SpecialDate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { MediaUtils.daysUntil(it.targetDateMillis, it.recurringYearly) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addSpecialDate(
        couple: CoupleSpace,
        title: String,
        note: String,
        type: DateType,
        targetDateMillis: Long,
        recurringYearly: Boolean
    ): Result<Unit> {
        var path = "couples/${couple.id}/dates"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Please enter a title for this date." }
            val ref = db.collection("couples").document(couple.id).collection("dates").document()
            path = ref.path
            ref.set(
                mapOf(
                    "coupleId" to couple.id,
                    "authorUid" to uid,
                    "memberUids" to couple.memberUids,
                    "title" to cleanTitle,
                    "note" to note.trim().take(300),
                    "dateType" to type.name,
                    "targetDateMillis" to targetDateMillis.coerceAtLeast(1L),
                    "recurringYearly" to recurringYearly,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSpecialDate(coupleId: String, dateId: String): Result<Unit> {
        val path = "couples/$coupleId/dates/$dateId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Love Touches ---

    fun observeTouches(coupleId: String, userId: String): Flow<List<LoveTouch>> = flow {
        val path = "couples/$coupleId/touches"
        emitAll(
            db.collection("couples").document(coupleId).collection("touches")
                .whereArrayContains("memberUids", userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LoveTouch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun sendLoveTouch(
        couple: CoupleSpace,
        senderName: String,
        emoji: String,
        label: String
    ): Result<Unit> {
        var path = "couples/${couple.id}/touches"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id).collection("touches").document()
            path = ref.path
            ref.set(
                mapOf(
                    "coupleId" to couple.id,
                    "senderUid" to uid,
                    "senderName" to senderName.trim().take(60).ifBlank { "My Love" },
                    "memberUids" to couple.memberUids,
                    "emoji" to emoji.take(16),
                    "label" to label.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- WebRTC Calls & Screen Sharing Signaling ---

    fun observeActiveCalls(coupleId: String, userId: String): Flow<List<CallSession>> = flow {
        val path = "couples/$coupleId/calls"
        emitAll(
            db.collection("couples").document(coupleId).collection("calls")
                .whereArrayContains("memberUids", userId)
                .whereIn("status", listOf(CallStatus.RINGING.name, CallStatus.ACTIVE.name))
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(5)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeCall(coupleId: String, callId: String, userId: String): Flow<CallSession?> = flow {
        val path = "couples/$coupleId/calls/$callId"
        emitAll(
            db.document(path)
                .snapshots()
                .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeIceCandidates(coupleId: String, callId: String, userId: String): Flow<List<IceCandidateDoc>> = flow {
        val path = "couples/$coupleId/calls/$callId/candidates"
        emitAll(
            db.collection("couples").document(coupleId).collection("calls").document(callId)
                .collection("candidates")
                .whereArrayContains("memberUids", userId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCall(
        couple: CoupleSpace,
        callerName: String,
        callType: CallType,
        offerSdp: String
    ): Result<String> {
        var path = "couples/${couple.id}/calls"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id).collection("calls").document()
            path = ref.path
            val payload = mapOf(
                "coupleId" to couple.id,
                "callerUid" to uid,
                "callerName" to callerName.trim().take(60).ifBlank { "My Love" },
                "memberUids" to couple.memberUids,
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "offerSdp" to offerSdp.take(30000),
                "offerSeq" to 1L,
                "answerSeq" to 0L,
                "audioMutedUids" to emptyList<String>(),
                "cameraMutedUids" to if (callType == CallType.AUDIO) listOf(uid) else emptyList(),
                "recordingConsentUids" to emptyList<String>(),
                "recordingActive" to false,
                "liveReactionSeq" to 0L,
                "durationSec" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun answerCall(
        coupleId: String,
        callId: String,
        answerSdp: String,
        answerSeq: Long
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "status" to CallStatus.ACTIVE.name,
                    "answerSdp" to answerSdp.take(30000),
                    "answerSeq" to answerSeq.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendRenegotiationOffer(
        coupleId: String,
        callId: String,
        offerSdp: String,
        offerSeq: Long,
        callType: CallType? = null
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "offerSdp" to offerSdp.take(30000),
                "offerSeq" to offerSeq.coerceIn(0L, 10000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (callType != null) {
                updates["callType"] = callType.name
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendRenegotiationAnswer(
        coupleId: String,
        callId: String,
        answerSdp: String,
        answerSeq: Long
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "answerSdp" to answerSdp.take(30000),
                    "answerSeq" to answerSeq.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallControls(
        coupleId: String,
        callId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            requireUserId()
            val payload = updates.toMutableMap().apply {
                this["updatedAt"] = FieldValue.serverTimestamp()
            }
            db.document(path).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun endCall(
        coupleId: String,
        callId: String,
        status: CallStatus,
        durationSec: Long
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            val uid = requireUserId()
            db.document(path).update(
                mapOf(
                    "status" to status.name,
                    "endedByUid" to uid,
                    "durationSec" to durationSec.coerceIn(0L, 86400L),
                    "recordingActive" to false,
                    "screenSharingUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        couple: CoupleSpace,
        callId: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        sdp: String
    ): Result<Unit> {
        var path = "couples/${couple.id}/calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id).collection("calls")
                .document(callId).collection("candidates").document()
            path = ref.path
            ref.set(
                mapOf(
                    "coupleId" to couple.id,
                    "callId" to callId,
                    "senderUid" to uid,
                    "memberUids" to couple.memberUids,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                    "sdp" to sdp.take(2048),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Daily Couple Spark Questions ---

    fun observePromptAnswers(coupleId: String, userId: String): Flow<List<DailyPromptAnswer>> = flow {
        val path = "couples/$coupleId/prompts"
        emitAll(
            db.collection("couples").document(coupleId).collection("prompts")
                .whereArrayContains("memberUids", userId)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DailyPromptAnswer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun submitPromptAnswer(
        couple: CoupleSpace,
        authorName: String,
        promptKey: String,
        questionText: String,
        answerText: String
    ): Result<Unit> {
        var path = "couples/${couple.id}/prompts"
        return try {
            val uid = requireUserId()
            val cleanKey = promptKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
            val docId = "${cleanKey}_${uid}".take(128)
            val ref = db.collection("couples").document(couple.id).collection("prompts").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "answerText" to answerText.trim().take(500),
                        "authorName" to authorName.trim().take(60).ifBlank { "My Love" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val memberUids = resolveFreshMemberUids(couple)
                ref.set(
                    mapOf(
                        "coupleId" to couple.id,
                        "authorUid" to uid,
                        "authorName" to authorName.trim().take(60).ifBlank { "My Love" },
                        "memberUids" to memberUids,
                        "promptKey" to cleanKey,
                        "questionText" to questionText.trim().take(240),
                        "answerText" to answerText.trim().take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Live Music (Now Playing) ---

    suspend fun updateNowPlaying(
        coupleId: String,
        title: String,
        artist: String,
        appName: String,
        packageName: String = "",
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ): Result<Unit> {
        var path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(coupleId).collection("members").document(uid)
            path = ref.path
            val cleanTitle = title.trim().take(100)
            val updates = if (cleanTitle.isEmpty()) {
                mapOf(
                    "nowPlayingTitle" to FieldValue.delete(),
                    "nowPlayingArtist" to FieldValue.delete(),
                    "nowPlayingApp" to FieldValue.delete(),
                    "nowPlayingPackage" to FieldValue.delete(),
                    "nowPlayingPositionMs" to FieldValue.delete(),
                    "nowPlayingDurationMs" to FieldValue.delete(),
                    "nowPlayingUpdatedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                val map = mutableMapOf<String, Any>(
                    "nowPlayingTitle" to cleanTitle,
                    "nowPlayingUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val cleanArtist = artist.trim().take(100)
                if (cleanArtist.isNotEmpty()) map["nowPlayingArtist"] = cleanArtist
                else map["nowPlayingArtist"] = FieldValue.delete()
                val cleanApp = appName.trim().take(60)
                if (cleanApp.isNotEmpty()) map["nowPlayingApp"] = cleanApp
                else map["nowPlayingApp"] = FieldValue.delete()
                val cleanPkg = packageName.trim().take(120)
                if (cleanPkg.isNotEmpty()) map["nowPlayingPackage"] = cleanPkg
                else map["nowPlayingPackage"] = FieldValue.delete()
                val safePos = positionMs.coerceIn(0L, 86_400_000L)
                val safeDur = durationMs.coerceIn(0L, 86_400_000L)
                map["nowPlayingPositionMs"] = safePos
                map["nowPlayingDurationMs"] = safeDur
                map
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Shared Lock-Screen / Home-Screen Doodles ---

    fun observeLatestDoodle(coupleId: String, userId: String): Flow<SharedDoodle?> = flow {
        val path = "couples/$coupleId/doodles/latest"
        emitAll(
            db.document(path)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(SharedDoodle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveSharedDoodle(
        couple: CoupleSpace,
        authorName: String,
        imageBase64: String?,
        noteText: String,
        bgHex: String
    ): Result<Unit> {
        var path = "couples/${couple.id}/doodles/latest"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id)
                .collection("doodles").document("latest")
            path = ref.path
            val cleanName = authorName.trim().take(60).ifBlank { "My Love" }
            val cleanNote = noteText.trim().take(140)
            val cleanBg = bgHex.trim().take(12).ifBlank { "#231521" }
            val cleanImg = imageBase64?.takeIf { it.isNotBlank() && it.length <= 600_000 }
            val memberUids = resolveFreshMemberUids(couple)
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "authorUid" to uid,
                    "authorName" to cleanName,
                    "memberUids" to memberUids,
                    "bgHex" to cleanBg,
                    "imageBase64" to (cleanImg ?: FieldValue.delete()),
                    "noteText" to (if (cleanNote.isNotEmpty()) cleanNote else FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "coupleId" to couple.id,
                    "authorUid" to uid,
                    "authorName" to cleanName,
                    "memberUids" to memberUids,
                    "bgHex" to cleanBg,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanImg != null) payload["imageBase64"] = cleanImg
                if (cleanNote.isNotEmpty()) payload["noteText"] = cleanNote
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Real-Time Couple Mini-Games ---

    fun observeGames(coupleId: String, userId: String): Flow<List<CoupleGameSession>> = flow {
        val path = "couples/$coupleId/games"
        emitAll(
            db.collection("couples").document(coupleId).collection("games")
                .whereArrayContains("memberUids", userId)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CoupleGameSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveGameState(
        couple: CoupleSpace,
        gameId: String,
        fullPayload: Map<String, Any>,
        updateMap: Map<String, Any>
    ): Result<Unit> {
        var path = "couples/${couple.id}/games/$gameId"
        return try {
            requireUserId()
            val ref = db.collection("couples").document(couple.id)
                .collection("games").document(gameId)
            path = ref.path
            val memberUids = resolveFreshMemberUids(couple)
            val snap = ref.get().await()
            if (snap.exists()) {
                val payload = updateMap.toMutableMap().apply {
                    this["memberUids"] = memberUids
                    this["updatedAt"] = FieldValue.serverTimestamp()
                }
                ref.update(payload).await()
            } else {
                val payload = fullPayload.toMutableMap().apply {
                    this["coupleId"] = couple.id
                    this["memberUids"] = memberUids
                    this["createdAt"] = FieldValue.serverTimestamp()
                    this["updatedAt"] = FieldValue.serverTimestamp()
                }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Real-Time Watch & Listen Together Party ---

    fun observeWatchParty(coupleId: String, userId: String): Flow<WatchPartySession?> = flow {
        val path = "couples/$coupleId/watchParty/room"
        emitAll(
            db.document(path)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(WatchPartySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun startOrReplaceWatchParty(
        couple: CoupleSpace,
        hostName: String,
        sourceType: WatchPartySourceType,
        title: String,
        artist: String? = null,
        appName: String? = null,
        packageName: String? = null,
        mediaUrl: String? = null,
        mediaId: String? = null,
        startPlaying: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ): Result<Unit> {
        var path = "couples/${couple.id}/watchParty/room"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id)
                .collection("watchParty").document("room")
            path = ref.path
            val memberUids = resolveFreshMemberUids(couple)
            val cleanHostName = hostName.trim().take(60).ifBlank { "My Love" }
            val cleanTitle = title.trim().take(160).ifBlank { "Watch Party" }
            val cleanArtist = artist?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val cleanApp = appName?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val cleanPkg = packageName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val cleanUrl = mediaUrl?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }
            val cleanId = mediaId?.trim()?.take(64)?.takeIf { it.isNotEmpty() }
            val safePos = positionMs.coerceIn(0L, 86_400_000L)
            val safeDur = durationMs.coerceIn(0L, 86_400_000L)
            val playback = if (startPlaying) WatchPartyPlaybackState.PLAYING.name else WatchPartyPlaybackState.PAUSED.name
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "hostUid" to uid,
                    "hostName" to cleanHostName,
                    "memberUids" to memberUids,
                    "sourceType" to sourceType.name,
                    "title" to cleanTitle,
                    "artist" to (cleanArtist ?: FieldValue.delete()),
                    "appName" to (cleanApp ?: FieldValue.delete()),
                    "packageName" to (cleanPkg ?: FieldValue.delete()),
                    "mediaUrl" to (cleanUrl ?: FieldValue.delete()),
                    "mediaId" to (cleanId ?: FieldValue.delete()),
                    "playbackState" to playback,
                    "positionMs" to safePos,
                    "durationMs" to safeDur,
                    "lastActionByUid" to uid,
                    "lastActionSeq" to FieldValue.increment(1L),
                    "countdownAtMs" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "coupleId" to couple.id,
                    "hostUid" to uid,
                    "hostName" to cleanHostName,
                    "memberUids" to memberUids,
                    "sourceType" to sourceType.name,
                    "title" to cleanTitle,
                    "playbackState" to playback,
                    "positionMs" to safePos,
                    "durationMs" to safeDur,
                    "lastActionByUid" to uid,
                    "lastActionSeq" to 1L,
                    "reactionSeq" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanArtist != null) payload["artist"] = cleanArtist
                if (cleanApp != null) payload["appName"] = cleanApp
                if (cleanPkg != null) payload["packageName"] = cleanPkg
                if (cleanUrl != null) payload["mediaUrl"] = cleanUrl
                if (cleanId != null) payload["mediaId"] = cleanId
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWatchPartyPlayback(
        coupleId: String,
        playbackState: WatchPartyPlaybackState,
        positionMs: Long,
        durationMs: Long? = null,
        countdownAtMs: Long? = null,
        clearCountdown: Boolean = false
    ): Result<Unit> {
        val path = "couples/$coupleId/watchParty/room"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "playbackState" to playbackState.name,
                "positionMs" to positionMs.coerceIn(0L, 86_400_000L),
                "lastActionByUid" to uid,
                "lastActionSeq" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (durationMs != null && durationMs >= 0L) {
                updates["durationMs"] = durationMs.coerceIn(0L, 86_400_000L)
            }
            when {
                countdownAtMs != null && countdownAtMs >= 0L -> updates["countdownAtMs"] = countdownAtMs
                clearCountdown -> updates["countdownAtMs"] = FieldValue.delete()
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendWatchPartyReaction(coupleId: String, emoji: String): Result<Unit> {
        val path = "couples/$coupleId/watchParty/room"
        return try {
            val uid = requireUserId()
            val cleanEmoji = emoji.trim().take(16).ifBlank { "❤️" }
            db.document(path).update(
                mapOf(
                    "reactionEmoji" to cleanEmoji,
                    "reactionSenderUid" to uid,
                    "reactionSeq" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun endWatchParty(coupleId: String): Result<Unit> {
        val path = "couples/$coupleId/watchParty/room"
        return try {
            val uid = requireUserId()
            val coupleRef = db.collection("couples").document(coupleId)
            val chatSnap = runCatching {
                coupleRef.collection("watchPartyChat")
                    .whereArrayContains("memberUids", uid)
                    .limit(100)
                    .get()
                    .await()
            }.getOrNull()
            val batch = db.batch()
            chatSnap?.documents?.forEach { batch.delete(it.reference) }
            batch.delete(coupleRef.collection("watchParty").document("room"))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeWatchPartyChat(coupleId: String, userId: String): Flow<List<WatchPartyChatMessage>> = flow {
        val path = "couples/$coupleId/watchPartyChat"
        emitAll(
            db.collection("couples").document(coupleId).collection("watchPartyChat")
                .whereArrayContains("memberUids", userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchPartyChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).reversed()
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun sendWatchPartyChat(
        couple: CoupleSpace,
        senderName: String,
        body: String
    ): Result<Unit> {
        val cleanBody = body.trim().take(400)
        if (cleanBody.isEmpty()) return Result.success(Unit)
        var path = "couples/${couple.id}/watchPartyChat"
        return try {
            val uid = requireUserId()
            val ref = db.collection("couples").document(couple.id)
                .collection("watchPartyChat").document()
            path = ref.path
            val memberUids = resolveFreshMemberUids(couple)
            val payload = mapOf(
                "coupleId" to couple.id,
                "senderUid" to uid,
                "senderName" to senderName.trim().take(60).ifBlank { "My Love" },
                "memberUids" to memberUids,
                "body" to cleanBody,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Privacy teardown on sign out (PDF page 67 fix!) ---

    suspend fun clearAllSharingOnSignOut(coupleId: String?) {
        if (coupleId.isNullOrBlank()) return
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("couples").document(coupleId).collection("members").document(uid)
                .update(
                    mapOf(
                        "locationSharingEnabled" to false,
                        "latitude" to FieldValue.delete(),
                        "longitude" to FieldValue.delete(),
                        "locationUpdatedAt" to FieldValue.delete(),
                        "activitySharingEnabled" to false,
                        "activityMode" to ActivityMode.OFF.name,
                        "activityLabel" to FieldValue.delete(),
                        "activityAppName" to FieldValue.delete(),
                        "activityUpdatedAt" to FieldValue.delete(),
                        "nowPlayingTitle" to FieldValue.delete(),
                        "nowPlayingArtist" to FieldValue.delete(),
                        "nowPlayingApp" to FieldValue.delete(),
                        "nowPlayingPackage" to FieldValue.delete(),
                        "nowPlayingPositionMs" to FieldValue.delete(),
                        "nowPlayingDurationMs" to FieldValue.delete(),
                        "nowPlayingUpdatedAt" to FieldValue.delete(),
                        "typing" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
    }

    companion object {
        const val MESSAGES_PAGE_SIZE = 50L
        const val MEMORIES_PAGE_SIZE = 20L
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
