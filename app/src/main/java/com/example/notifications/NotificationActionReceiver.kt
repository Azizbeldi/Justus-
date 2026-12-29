package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.R
import com.example.audio.JustUsSoundManager
import com.example.data.CallStatus
import com.example.data.MessageType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Handles direct notification actions without requiring the user to open JustUs:
 *  - Inline Direct Reply to partner messages (WhatsApp-style)
 *  - Decline incoming call directly from the lock screen / shade
 *  - End ongoing call directly from the active call notification
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext
        val coupleId = intent.getStringExtra(EXTRA_COUPLE_ID) ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                when (action) {
                    ACTION_REPLY_MESSAGE -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_REPLY_TEXT)
                            ?.toString()
                            ?.trim()
                            ?.take(2000)
                        if (!replyText.isNullOrEmpty()) {
                            val coupleSnap = db.collection("couples").document(coupleId).get().await()
                            val memberUids = (coupleSnap.get("memberUids") as? List<*>)
                                ?.filterIsInstance<String>()
                                ?.takeIf { it.isNotEmpty() }
                                ?: listOf(uid)
                            val senderName = Firebase.auth.currentUser?.displayName
                                ?.trim()?.take(60)?.ifBlank { "My Love" } ?: "My Love"
                            val payload = mapOf(
                                "coupleId" to coupleId,
                                "senderUid" to uid,
                                "senderName" to senderName,
                                "memberUids" to memberUids,
                                "messageType" to MessageType.TEXT.name,
                                "body" to replyText,
                                "seenByUids" to listOf(uid),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            db.collection("couples").document(coupleId)
                                .collection("messages")
                                .add(payload)
                                .await()
                            JustUsNotificationManager.cancelChatNotification(appCtx)
                        }
                    }

                    ACTION_DECLINE_CALL -> {
                        val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: return@launch
                        NotificationDedupStore.markCallDismissed(appCtx, callId)
                        JustUsSoundManager.stopRingtone()
                        JustUsNotificationManager.cancelIncomingCallNotification(appCtx)
                        db.collection("couples").document(coupleId)
                            .collection("calls").document(callId)
                            .update(
                                mapOf(
                                    "status" to CallStatus.DECLINED.name,
                                    "endedByUid" to uid,
                                    "recordingActive" to false,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    }

                    ACTION_END_CALL -> {
                        val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: return@launch
                        JustUsSoundManager.stopRingtone()
                        JustUsNotificationManager.cancelIncomingCallNotification(appCtx)
                        db.collection("couples").document(coupleId)
                            .collection("calls").document(callId)
                            .update(
                                mapOf(
                                    "status" to CallStatus.ENDED.name,
                                    "endedByUid" to uid,
                                    "recordingActive" to false,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    }

                    ACTION_SEND_HEART_BACK -> {
                        val coupleSnap = db.collection("couples").document(coupleId).get().await()
                        val memberUids = (coupleSnap.get("memberUids") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.takeIf { it.isNotEmpty() }
                            ?: listOf(uid)
                        val senderName = Firebase.auth.currentUser?.displayName
                            ?.trim()?.take(60)?.ifBlank { "My Love" } ?: "My Love"
                        db.collection("couples").document(coupleId)
                            .collection("touches")
                            .add(
                                mapOf(
                                    "coupleId" to coupleId,
                                    "senderUid" to uid,
                                    "senderName" to senderName,
                                    "memberUids" to memberUids,
                                    "emoji" to "❤️",
                                    "label" to "Sent love back!",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        JustUsNotificationManager.cancelTouchNotification(appCtx)
                    }
                }
            } catch (_: Exception) {
                // Swallow to keep background receiver crash-free
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY_MESSAGE = "com.example.action.REPLY_MESSAGE"
        const val ACTION_DECLINE_CALL = "com.example.action.DECLINE_CALL"
        const val ACTION_END_CALL = "com.example.action.END_CALL"
        const val ACTION_SEND_HEART_BACK = "com.example.action.SEND_HEART_BACK"
        const val KEY_REPLY_TEXT = "key_reply_text"
        const val EXTRA_COUPLE_ID = "extra_couple_id"
        const val EXTRA_CALL_ID = "extra_call_id"
    }
}
