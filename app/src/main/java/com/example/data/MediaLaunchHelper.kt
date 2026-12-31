package com.example.data

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import java.net.URLEncoder
import java.util.Locale

data class ParsedMediaLink(
    val sourceType: WatchPartySourceType,
    val title: String,
    val appName: String,
    val packageName: String?,
    val mediaUrl: String?,
    val mediaId: String?
)

/**
 * Smart link parser + one-tap "Listen Along" & external app launcher for Teleparty-style
 * Watch & Listen Together sessions.
 */
object MediaLaunchHelper {

    private val YOUTUBE_ID_REGEX = Regex(
        "(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|embed/|shorts/|live/|v/)|music\\.youtube\\.com/watch\\?v=)([A-Za-z0-9_-]{11})"
    )
    private val YOUTUBE_QUERY_V_REGEX = Regex("[?&]v=([A-Za-z0-9_-]{11})")

    fun extractYouTubeId(rawUrl: String): String? {
        val clean = rawUrl.trim()
        YOUTUBE_ID_REGEX.find(clean)?.groupValues?.getOrNull(1)?.let { return it }
        if (clean.contains("youtube.com", ignoreCase = true) || clean.contains("youtu.be", ignoreCase = true)) {
            YOUTUBE_QUERY_V_REGEX.find(clean)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    fun normalizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // Convert spotify:track:XYZ style URIs copied from Spotify app into https://open.spotify.com/...
        if (trimmed.startsWith("spotify:", ignoreCase = true)) {
            val parts = trimmed.split(':').filter { it.isNotBlank() }
            if (parts.size >= 3) {
                val type = parts[1].lowercase(Locale.ROOT)
                val id = parts[2].substringBefore('?')
                if (type in listOf("track", "album", "playlist", "episode", "show", "artist") && id.isNotBlank()) {
                    return "https://open.spotify.com/$type/$id"
                }
            }
            return null
        }

        // Convert nflx://www.netflix.com/... deep links into standard https URLs
        val rewritten = if (trimmed.startsWith("nflx://", ignoreCase = true)) {
            "https://" + trimmed.removePrefix("nflx://").removePrefix("NFLX://").trimStart('/')
        } else {
            trimmed
        }

        val withScheme = if (rewritten.startsWith("http://", ignoreCase = true) ||
            rewritten.startsWith("https://", ignoreCase = true)
        ) {
            rewritten
        } else if (rewritten.contains('.') && !rewritten.contains(' ')) {
            "https://$rewritten"
        } else {
            return null
        }
        return runCatching {
            val uri = Uri.parse(withScheme)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme == "https" || scheme == "http") withScheme else null
        }.getOrNull()
    }

    fun parseSharedMediaLink(rawInput: String, fallbackTitle: String = ""): ParsedMediaLink? {
        val cleanUrl = normalizeHttpsUrl(rawInput) ?: return null
        val lower = cleanUrl.lowercase(Locale.ROOT)

        // 1. YouTube & YouTube Music — real embedded IFrame player sync for watch links!
        val ytId = extractYouTubeId(cleanUrl)
        if (ytId != null) {
            val isYtMusic = lower.contains("music.youtube.com")
            return ParsedMediaLink(
                sourceType = WatchPartySourceType.YOUTUBE,
                title = fallbackTitle.trim().ifBlank { if (isYtMusic) "YouTube Music track" else "YouTube video" }.take(160),
                appName = if (isYtMusic) "YouTube Music" else "YouTube",
                packageName = if (isYtMusic) "com.google.android.apps.youtube.music" else "com.google.android.youtube",
                mediaUrl = cleanUrl,
                mediaId = ytId
            )
        }

        // 2. Direct audio stream URLs
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (listOf(".mp3", ".m4a", ".wav", ".ogg", ".aac", ".flac").any { pathOnly.endsWith(it) }) {
            val guessName = pathOnly.substringAfterLast('/').substringBeforeLast('.')
                .replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
            return ParsedMediaLink(
                sourceType = WatchPartySourceType.AUDIO_URL,
                title = fallbackTitle.trim().ifBlank { guessName.ifBlank { "Audio track" } }.take(160),
                appName = "Audio Stream",
                packageName = null,
                mediaUrl = cleanUrl,
                mediaId = null
            )
        }

        // 3. Direct video stream URLs
        if (listOf(".mp4", ".webm", ".m3u8", ".mkv", ".mov").any { pathOnly.endsWith(it) }) {
            val guessName = pathOnly.substringAfterLast('/').substringBeforeLast('.')
                .replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
            return ParsedMediaLink(
                sourceType = WatchPartySourceType.VIDEO_URL,
                title = fallbackTitle.trim().ifBlank { guessName.ifBlank { "Video stream" } }.take(160),
                appName = "Video Stream",
                packageName = null,
                mediaUrl = cleanUrl,
                mediaId = null
            )
        }

        // 4. External streaming apps (DRM-protected or dedicated apps — synced remote + countdown + deep-link!)
        // Check music.youtube.com BEFORE generic youtube.com so playlists/albums open YT Music.
        val (appName, pkg, smartLabel) = when {
            "netflix.com" in lower -> Triple(
                "Netflix",
                "com.netflix.mediaclient",
                if ("/watch/" in lower || "/title/" in lower) "Netflix Movie/Show" else "Netflix session"
            )
            "spotify.com" in lower -> Triple(
                "Spotify",
                "com.spotify.music",
                when {
                    "/track/" in lower -> "Spotify Track"
                    "/playlist/" in lower -> "Spotify Playlist"
                    "/album/" in lower -> "Spotify Album"
                    "/episode/" in lower -> "Spotify Podcast"
                    else -> "Spotify session"
                }
            )
            "music.youtube.com" in lower -> Triple(
                "YouTube Music",
                "com.google.android.apps.youtube.music",
                if ("playlist" in lower) "YouTube Music Playlist" else "YouTube Music"
            )
            "youtube.com" in lower || "youtu.be" in lower -> Triple(
                "YouTube",
                "com.google.android.youtube",
                if ("playlist" in lower) "YouTube Playlist" else "YouTube"
            )
            "music.apple.com" in lower -> Triple("Apple Music", "com.apple.android.music", "Apple Music track")
            "disneyplus.com" in lower -> Triple("Disney+", "com.disney.disneyplus", "Disney+ session")
            "primevideo.com" in lower || "amazon." in lower -> Triple("Prime Video", "com.amazon.avod.thirdpartyclient", "Prime Video session")
            "soundcloud.com" in lower -> Triple("SoundCloud", "com.soundcloud.android", "SoundCloud track")
            "twitch.tv" in lower -> Triple("Twitch", "tv.twitch.android.app", "Twitch stream")
            "hulu.com" in lower -> Triple("Hulu", "com.hulu.plus", "Hulu session")
            "max.com" in lower || "hbomax.com" in lower -> Triple("Max", "com.wbd.stream", "Max session")
            "crunchyroll.com" in lower -> Triple("Crunchyroll", "com.crunchyroll.crunchyroid", "Crunchyroll anime")
            "anghami.com" in lower -> Triple("Anghami", "com.anghami", "Anghami track")
            "deezer.com" in lower -> Triple("Deezer", "deezer.android.app", "Deezer track")
            else -> Triple("Web Link", null, "Shared Link")
        }

        return ParsedMediaLink(
            sourceType = WatchPartySourceType.EXTERNAL_APP,
            title = fallbackTitle.trim().ifBlank { smartLabel }.take(160),
            appName = appName,
            packageName = pkg,
            mediaUrl = cleanUrl,
            mediaId = null
        )
    }

    /**
     * One-tap "Listen Along": opens the exact song partner is hearing and asks the music app
     * to immediately play it (via MEDIA_PLAY_FROM_SEARCH), with smart fallbacks to Spotify,
     * YouTube Music, and YouTube search so it ALWAYS works!
     */
    fun listenAlongToPartner(
        context: Context,
        title: String,
        artist: String = "",
        appName: String = "",
        packageName: String? = null
    ): Result<String> {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("No song title available yet."))
        }
        val fullQuery = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        val candidatePackages = buildList {
            if (!packageName.isNullOrBlank()) add(packageName)
            val lowerApp = appName.lowercase(Locale.ROOT)
            if ("spotify" in lowerApp) add("com.spotify.music")
            if ("youtube music" in lowerApp || "yt music" in lowerApp) add("com.google.android.apps.youtube.music")
            if ("youtube" in lowerApp) add("com.google.android.youtube")
            if ("apple" in lowerApp) add("com.apple.android.music")
            if ("soundcloud" in lowerApp) add("com.soundcloud.android")
            if ("deezer" in lowerApp) add("deezer.android.app")
            if ("anghami" in lowerApp) add("com.anghami")
            // Universal smart fallbacks
            add("com.spotify.music")
            add("com.google.android.apps.youtube.music")
            add("com.google.android.youtube")
        }.distinct()

        val pm = context.packageManager
        for (pkg in candidatePackages) {
            val playIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(pkg)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
                putExtra(MediaStore.EXTRA_MEDIA_TITLE, cleanTitle)
                if (cleanArtist.isNotBlank()) {
                    putExtra(MediaStore.EXTRA_MEDIA_ARTIST, cleanArtist)
                }
                putExtra(SearchManager.QUERY, fullQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (playIntent.resolveActivity(pm) != null) {
                val ok = runCatching { context.startActivity(playIntent) }.isSuccess
                if (ok) {
                    val label = friendlyAppName(pkg, appName)
                    return Result.success("Playing \"$cleanTitle\" in $label")
                }
            }
        }

        // Fallback to browser / deep-link search (prefers Spotify web if partner is on Spotify, else YouTube Music)
        val encoded = runCatching { URLEncoder.encode(fullQuery, "UTF-8") }.getOrDefault(fullQuery)
        val searchUrl = when {
            "spotify" in appName.lowercase(Locale.ROOT) || packageName == "com.spotify.music" ->
                "https://open.spotify.com/search/$encoded"
            else ->
                "https://music.youtube.com/search?q=$encoded"
        }
        return runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            "Opened \"$cleanTitle\" to listen along!"
        }
    }

    fun openExternalMedia(
        context: Context,
        mediaUrl: String?,
        packageName: String? = null,
        title: String = "",
        artist: String = "",
        appName: String = ""
    ): Result<String> {
        val safeUrl = mediaUrl?.let { normalizeHttpsUrl(it) }
        val isGenericHomepage = safeUrl.isNullOrBlank() || run {
            val path = Uri.parse(safeUrl).path.orEmpty().trim('/')
            path.isEmpty() && Uri.parse(safeUrl).query.isNullOrEmpty()
        }
        // If user only has a generic app homepage (like https://open.spotify.com) plus a real song title,
        // try Play-From-Search so it jumps right to that exact song/movie instead of just the home screen!
        if (isGenericHomepage && title.isNotBlank() && !title.endsWith("Night", ignoreCase = true) && !title.endsWith("session", ignoreCase = true)) {
            val isMusicApp = appName.contains("Spotify", ignoreCase = true) ||
                appName.contains("Music", ignoreCase = true) ||
                appName.contains("SoundCloud", ignoreCase = true) ||
                appName.contains("Deezer", ignoreCase = true) ||
                appName.contains("Anghami", ignoreCase = true)
            if (isMusicApp) {
                val res = listenAlongToPartner(context, title, artist, appName, packageName)
                if (res.isSuccess) return res
            }
        }
        if (!safeUrl.isNullOrBlank()) {
            // Try opening directly in the target native app first
            if (!packageName.isNullOrBlank()) {
                val nativeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(nativeIntent) }.isSuccess) {
                    return Result.success("Opened in ${appName.ifBlank { "app" }}!")
                }
            }
            val genericIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(genericIntent) }.isSuccess) {
                return Result.success("Opened ${appName.ifBlank { "link" }}!")
            }
        }
        if (title.isNotBlank()) {
            return listenAlongToPartner(context, title, artist, appName, packageName)
        }
        if (!packageName.isNullOrBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                return Result.success("Opened ${appName.ifBlank { "app" }}!")
            }
        }
        return Result.failure(IllegalStateException("Could not open that media app on this device."))
    }

    fun buildYouTubeSearchUrl(query: String): String {
        val encoded = runCatching { URLEncoder.encode(query.trim(), "UTF-8") }.getOrDefault(query.trim())
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun formatTimeMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        else String.format(Locale.US, "%d:%02d", mins, secs)
    }

    private fun friendlyAppName(pkg: String, fallback: String): String = when (pkg) {
        "com.spotify.music" -> "Spotify"
        "com.google.android.apps.youtube.music" -> "YouTube Music"
        "com.google.android.youtube" -> "YouTube"
        "com.apple.android.music" -> "Apple Music"
        "com.soundcloud.android" -> "SoundCloud"
        "deezer.android.app" -> "Deezer"
        "com.anghami" -> "Anghami"
        else -> fallback.ifBlank { "music app" }
    }
}
