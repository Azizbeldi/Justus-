package com.example.data

import android.service.notification.NotificationListenerService

/**
 * Minimal NotificationListenerService used solely so Android grants JustUs
 * access to MediaSessionManager.getActiveSessions() for reading the currently
 * playing song title, artist, and music app name.
 *
 * This service intentionally does NOT read, log, or upload any notification
 * messages or text.
 */
class NowPlayingListenerService : NotificationListenerService()
