package com.example.ui.screens

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.MediaLaunchHelper
import com.example.data.WatchPartyPlaybackState
import com.example.data.WatchPartySession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private fun sanitizeVideoId(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(20)

private fun escapeJsString(raw: String): String =
    raw.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSyncPlayer(
    videoId: String,
    isPlaying: Boolean,
    targetPositionMs: Long,
    lastActionSeq: Long,
    onPositionTick: (positionMs: Long, durationMs: Long) -> Unit,
    onUserStateToggle: (playing: Boolean, positionMs: Long) -> Unit,
    onUserSeek: (positionMs: Long) -> Unit,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeId = remember(videoId) { sanitizeVideoId(videoId) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var playerReady by remember { mutableStateOf(false) }
    var embedBlocked by remember { mutableStateOf(false) }
    var localSuppressUntilMs by remember { mutableLongStateOf(0L) }
    var lastAppliedSeq by remember { mutableLongStateOf(-1L) }
    var lastReportedPosMs by remember { mutableLongStateOf(targetPositionMs) }
    var lastReportedWallMs by remember { mutableLongStateOf(0L) }

    val latestOnTick by rememberUpdatedState(onPositionTick)
    val latestOnToggle by rememberUpdatedState(onUserStateToggle)
    val latestOnSeek by rememberUpdatedState(onUserSeek)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestTargetPos by rememberUpdatedState(targetPositionMs)

    val html = remember(safeId) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
          <style>
            html, body { margin:0; padding:0; width:100%; height:100%; background:#0B0810; overflow:hidden; }
            #player { position:absolute; top:0; left:0; width:100%; height:100%; border:0; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var player = null;
            var suppressEvent = false;
            var tag = document.createElement('script');
            tag.src = "https://www.youtube.com/iframe_api";
            document.head.appendChild(tag);

            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                videoId: '$safeId',
                playerVars: {
                  playsinline: 1,
                  rel: 0,
                  modestbranding: 1,
                  controls: 1,
                  origin: 'https://www.youtube-nocookie.com'
                },
                events: {
                  onReady: function() {
                    if (window.JustUsYT) window.JustUsYT.onReady();
                  },
                  onStateChange: function(e) {
                    if (suppressEvent) return;
                    if (!player || typeof player.getCurrentTime !== 'function') return;
                    var pos = Math.round((player.getCurrentTime() || 0) * 1000);
                    var dur = Math.round((player.getDuration() || 0) * 1000);
                    if (window.JustUsYT) window.JustUsYT.onState(e.data, pos, dur);
                  },
                  onError: function(e) {
                    if (window.JustUsYT) window.JustUsYT.onError(e.data || 0);
                  }
                }
              });
            }

            window.syncCommand = function(play, posMs) {
              if (!player || typeof player.getCurrentTime !== 'function') return;
              suppressEvent = true;
              try {
                var targetSec = Math.max(0, (posMs || 0) / 1000.0);
                var curSec = player.getCurrentTime() || 0;
                if (Math.abs(curSec - targetSec) > 2.2) {
                  player.seekTo(targetSec, true);
                }
                if (play) {
                  player.playVideo();
                } else {
                  player.pauseVideo();
                }
              } catch (err) {}
              setTimeout(function() { suppressEvent = false; }, 1100);
            };

            setInterval(function() {
              if (!player || typeof player.getCurrentTime !== 'function') return;
              try {
                var pos = Math.round((player.getCurrentTime() || 0) * 1000);
                var dur = Math.round((player.getDuration() || 0) * 1000);
                if (window.JustUsYT) window.JustUsYT.onTick(pos, dur);
              } catch (err) {}
            }, 1000);
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    // Apply remote play/pause/seek whenever room seq or effective playback changes (incl. 3-2-1 countdown release)
    LaunchedEffect(playerReady, lastActionSeq, isPlaying, targetPositionMs) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!playerReady) return@LaunchedEffect
        if (lastAppliedSeq == lastActionSeq && abs(lastReportedPosMs - targetPositionMs) <= 2500L) {
            // Still ensure play/pause matches when countdown ends without seq changing
            wv.evaluateJavascript("window.syncCommand($isPlaying, $lastReportedPosMs);", null)
            return@LaunchedEffect
        }
        lastAppliedSeq = lastActionSeq
        localSuppressUntilMs = System.currentTimeMillis() + 1400L
        lastReportedPosMs = targetPositionMs
        lastReportedWallMs = System.currentTimeMillis()
        wv.evaluateJavascript("window.syncCommand($isPlaying, $targetPositionMs);", null)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0E0A14))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
    ) {
        if (embedBlocked || safeId.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "This video restricts in-app embeds",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Open it in YouTube and stay synced with our countdown & live chat!",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenExternally,
                    modifier = Modifier.testTag("watch_party_yt_fallback_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open in YouTube")
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#0B0810"))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onReady() {
                                post {
                                    playerReady = true
                                    localSuppressUntilMs = System.currentTimeMillis() + 1400L
                                    lastReportedWallMs = System.currentTimeMillis()
                                    evaluateJavascript("window.syncCommand($latestIsPlaying, $latestTargetPos);", null)
                                }
                            }

                            @JavascriptInterface
                            fun onTick(posMs: Long, durMs: Long) {
                                post {
                                    val now = System.currentTimeMillis()
                                    if (playerReady && lastReportedWallMs > 0L && now >= localSuppressUntilMs) {
                                        val elapsed = (now - lastReportedWallMs).coerceAtLeast(0L)
                                        val expectedPos = if (latestIsPlaying) lastReportedPosMs + elapsed else lastReportedPosMs
                                        if (abs(posMs - expectedPos) > 4500L) {
                                            // User dragged the YouTube scrubber directly — push seek to both phones!
                                            localSuppressUntilMs = now + 1500L
                                            latestOnSeek(posMs)
                                        }
                                    }
                                    lastReportedPosMs = posMs
                                    lastReportedWallMs = now
                                    latestOnTick(posMs, durMs)
                                }
                            }

                            @JavascriptInterface
                            fun onState(stateCode: Int, posMs: Long, durMs: Long) {
                                post {
                                    lastReportedPosMs = posMs
                                    lastReportedWallMs = System.currentTimeMillis()
                                    if (durMs > 0L) latestOnTick(posMs, durMs)
                                    if (System.currentTimeMillis() < localSuppressUntilMs) return@post
                                    // YT states: 1 = PLAYING, 2 = PAUSED
                                    if (stateCode == 1 && !latestIsPlaying) {
                                        localSuppressUntilMs = System.currentTimeMillis() + 1000L
                                        latestOnToggle(true, posMs)
                                    } else if (stateCode == 2 && latestIsPlaying) {
                                        localSuppressUntilMs = System.currentTimeMillis() + 1000L
                                        latestOnToggle(false, posMs)
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onError(code: Int) {
                                post {
                                    if (code == 101 || code == 150 || code == 100 || code == 2) {
                                        embedBlocked = true
                                    }
                                }
                            }
                        }, "JustUsYT")
                        loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                }
            )
            if (!playerReady) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA0E0A14)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DirectVideoSyncPlayer(
    mediaUrl: String,
    isPlaying: Boolean,
    targetPositionMs: Long,
    lastActionSeq: Long,
    onPositionTick: (positionMs: Long, durationMs: Long) -> Unit,
    onUserStateToggle: (playing: Boolean, positionMs: Long) -> Unit,
    onUserSeek: (positionMs: Long) -> Unit,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeUrl = remember(mediaUrl) { MediaLaunchHelper.normalizeHttpsUrl(mediaUrl).orEmpty() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var lastAppliedSeq by remember { mutableLongStateOf(-1L) }
    var localSuppressUntilMs by remember { mutableLongStateOf(0L) }
    val latestOnTick by rememberUpdatedState(onPositionTick)
    val latestOnToggle by rememberUpdatedState(onUserStateToggle)
    val latestOnSeek by rememberUpdatedState(onUserSeek)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    val html = remember(safeUrl) {
        val escaped = escapeJsString(safeUrl)
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0">
          <style>
            html, body { margin:0; padding:0; width:100%; height:100%; background:#0B0810; display:flex; align-items:center; justify-content:center; }
            video { width:100%; height:100%; object-fit:contain; }
          </style>
        </head>
        <body>
          <video id="vid" src="$escaped" playsinline controls></video>
          <script>
            var v = document.getElementById('vid');
            var suppressEvent = false;
            v.addEventListener('error', function() {
              if (window.JustUsVid) window.JustUsVid.onError();
            });
            v.addEventListener('play', function() {
              if (suppressEvent || !window.JustUsVid) return;
              window.JustUsVid.onState(true, Math.round((v.currentTime || 0) * 1000));
            });
            v.addEventListener('pause', function() {
              if (suppressEvent || !window.JustUsVid) return;
              window.JustUsVid.onState(false, Math.round((v.currentTime || 0) * 1000));
            });
            v.addEventListener('seeked', function() {
              if (suppressEvent || !window.JustUsVid) return;
              window.JustUsVid.onSeek(Math.round((v.currentTime || 0) * 1000));
            });
            window.syncVid = function(play, posMs) {
              if (!v) return;
              suppressEvent = true;
              try {
                var target = Math.max(0, (posMs || 0) / 1000.0);
                if (Math.abs((v.currentTime || 0) - target) > 2.2) v.currentTime = target;
                if (play) { var p = v.play(); if (p && p.catch) p.catch(function(){}); }
                else v.pause();
              } catch (e) {}
              setTimeout(function() { suppressEvent = false; }, 900);
            };
            setInterval(function() {
              if (!v || !window.JustUsVid) return;
              window.JustUsVid.onTick(Math.round((v.currentTime || 0) * 1000), Math.round((v.duration || 0) * 1000));
            }, 1000);
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    LaunchedEffect(lastActionSeq, isPlaying, targetPositionMs) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (lastAppliedSeq == lastActionSeq) {
            wv.evaluateJavascript("window.syncVid($isPlaying, $targetPositionMs);", null)
            return@LaunchedEffect
        }
        lastAppliedSeq = lastActionSeq
        localSuppressUntilMs = System.currentTimeMillis() + 1200L
        wv.evaluateJavascript("window.syncVid($isPlaying, $targetPositionMs);", null)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply { stopLoading(); destroy() }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0E0A14))
    ) {
        if (loadError || safeUrl.isBlank()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Could not stream video in-app", color = Color.White, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(onClick = onOpenExternally) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open link")
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#0B0810"))
                        settings.javaScriptEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onTick(posMs: Long, durMs: Long) {
                                post { if (durMs >= 0L) latestOnTick(posMs, durMs) }
                            }
                            @JavascriptInterface
                            fun onState(playing: Boolean, posMs: Long) {
                                post {
                                    if (System.currentTimeMillis() < localSuppressUntilMs) return@post
                                    if (playing != latestIsPlaying) {
                                        localSuppressUntilMs = System.currentTimeMillis() + 900L
                                        latestOnToggle(playing, posMs)
                                    }
                                }
                            }
                            @JavascriptInterface
                            fun onSeek(posMs: Long) {
                                post {
                                    if (System.currentTimeMillis() < localSuppressUntilMs) return@post
                                    localSuppressUntilMs = System.currentTimeMillis() + 1000L
                                    latestOnSeek(posMs)
                                }
                            }
                            @JavascriptInterface
                            fun onError() {
                                post { loadError = true }
                            }
                        }, "JustUsVid")
                        loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                }
            )
        }
    }
}

@Composable
fun AudioStreamSyncPlayer(
    mediaUrl: String,
    title: String,
    artist: String,
    isPlaying: Boolean,
    targetPositionMs: Long,
    durationMs: Long,
    lastActionSeq: Long,
    onPositionTick: (positionMs: Long, durationMs: Long) -> Unit,
    onSeek: (positionMs: Long) -> Unit,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isPrepared by remember(mediaUrl) { mutableStateOf(false) }
    var streamError by remember(mediaUrl) { mutableStateOf(false) }
    var currentPosMs by remember(mediaUrl) { mutableLongStateOf(targetPositionMs) }
    var totalDurMs by remember(mediaUrl) { mutableLongStateOf(durationMs) }
    var lastAppliedSeq by remember(mediaUrl) { mutableLongStateOf(-1L) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val latestOnTick by rememberUpdatedState(onPositionTick)

    DisposableEffect(mediaUrl) {
        val safeUrl = MediaLaunchHelper.normalizeHttpsUrl(mediaUrl)
        if (safeUrl.isNullOrBlank()) {
            streamError = true
            onDispose {}
        } else {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setOnPreparedListener {
                    isPrepared = true
                    val d = it.duration.toLong().coerceAtLeast(0L)
                    if (d > 0L) totalDurMs = d
                    if (targetPositionMs > 1500L) runCatching { it.seekTo(targetPositionMs.toInt()) }
                    if (isPlaying) runCatching { it.start() }
                    latestOnTick(it.currentPosition.toLong(), totalDurMs)
                }
                setOnErrorListener { _, _, _ ->
                    streamError = true
                    true
                }
            }
            val started = runCatching {
                mp.setDataSource(safeUrl)
                mp.prepareAsync()
            }.isSuccess
            if (!started) streamError = true
            mediaPlayer = mp
            onDispose {
                runCatching { mp.stop() }
                runCatching { mp.release() }
                mediaPlayer = null
                isPrepared = false
            }
        }
    }

    LaunchedEffect(isPrepared, isPlaying, targetPositionMs, lastActionSeq) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared || isDragging) return@LaunchedEffect
        runCatching {
            val cur = mp.currentPosition.toLong()
            if (lastAppliedSeq != lastActionSeq || abs(cur - targetPositionMs) > 2500L) {
                mp.seekTo(targetPositionMs.toInt())
                currentPosMs = targetPositionMs
                lastAppliedSeq = lastActionSeq
            }
            if (isPlaying && !mp.isPlaying) mp.start()
            else if (!isPlaying && mp.isPlaying) mp.pause()
        }
    }

    LaunchedEffect(isPrepared, isPlaying) {
        while (isPrepared) {
            if (!isDragging) {
                val mp = mediaPlayer ?: break
                val p = runCatching { mp.currentPosition.toLong() }.getOrDefault(currentPosMs)
                val d = runCatching { mp.duration.toLong() }.getOrDefault(totalDurMs)
                currentPosMs = p
                if (d > 0L) totalDurMs = d
                latestOnTick(p, totalDurMs)
            }
            delay(500L)
        }
    }

    val spin = rememberInfiniteTransition(label = "vinylSpin")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
        label = "vinylAngle"
    )
    val displayFraction = if (isDragging) dragFraction
    else if (totalDurMs > 0L) (currentPosMs.toFloat() / totalDurMs.toFloat()).coerceIn(0f, 1f)
    else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF28162C), Color(0xFF1A1024), Color(0xFF331B2A))
                )
            )
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .rotate(if (isPlaying && isPrepared) angle else 0f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                Color(0xFF19121F),
                                Color(0xFF2D2136),
                                Color(0xFF140E1A)
                            )
                        )
                    )
                    .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            if (streamError) {
                Text(
                    text = "Stream unavailable in-app",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onOpenExternally) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open audio link")
                }
            } else {
                if (totalDurMs > 0L) {
                    Slider(
                        value = displayFraction,
                        onValueChange = {
                            isDragging = true
                            dragFraction = it
                        },
                        onValueChangeFinished = {
                            val targetMs = (dragFraction * totalDurMs).toLong().coerceIn(0L, totalDurMs)
                            isDragging = false
                            currentPosMs = targetMs
                            runCatching { mediaPlayer?.seekTo(targetMs.toInt()) }
                            onSeek(targetMs)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("watch_party_audio_slider")
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { 0f },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.16f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val shownMs = if (isDragging && totalDurMs > 0L) (dragFraction * totalDurMs).toLong() else currentPosMs
                    Text(
                        MediaLaunchHelper.formatTimeMs(shownMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                    Text(
                        if (!isPrepared) "Buffering…" else MediaLaunchHelper.formatTimeMs(totalDurMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
fun ExternalAppSyncStage(
    session: WatchPartySession,
    estimatedPosMs: Long,
    onOpenApp: () -> Unit,
    onCopyLink: () -> Unit,
    onSeek: (positionMs: Long) -> Unit,
    onStartVideoCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMusic = session.appName.orEmpty().contains("Spotify", ignoreCase = true) ||
        session.appName.orEmpty().contains("Music", ignoreCase = true) ||
        session.appName.orEmpty().contains("SoundCloud", ignoreCase = true) ||
        session.appName.orEmpty().contains("Deezer", ignoreCase = true) ||
        session.appName.orEmpty().contains("Anghami", ignoreCase = true)
    val isPlaying = session.parsedPlaybackState == WatchPartyPlaybackState.PLAYING
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val progress = if (isDragging) dragFraction
    else if (session.durationMs > 0L) (estimatedPosMs.toFloat() / session.durationMs.toFloat()).coerceIn(0f, 1f)
    else 0f

    val pulse = rememberInfiniteTransition(label = "extPulse")
    val vinylAngle by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "extVinylAngle"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    if (isMusic) listOf(Color(0xFF1E2B24), Color(0xFF141820), Color(0xFF2B182E))
                    else listOf(Color(0xFF2B1218), Color(0xFF18111F), Color(0xFF2D1924))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.12f)
            ) {
                Text(
                    text = "${if (isMusic) "🎧" else "🍿"} ${session.appName ?: "External App"} · Shared Remote",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .rotate(if (isMusic && isPlaying) vinylAngle else 0f)
                    .clip(if (isMusic) CircleShape else RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), if (isMusic) CircleShape else RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMusic) Icons.Default.Headphones else Icons.Default.Movie,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = session.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!session.artist.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = session.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!session.mediaUrl.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onCopyLink() }
                        .testTag("watch_party_copy_link_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy shared link", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                        Text(
                            text = session.mediaUrl.removePrefix("https://").removePrefix("http://").take(42),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Both of you can play, pause, seek, countdown & switch links. Open the app, then tap 3-2-1 Sync together!",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            if (session.durationMs > 0L) {
                Slider(
                    value = progress,
                    onValueChange = {
                        isDragging = true
                        dragFraction = it
                    },
                    onValueChangeFinished = {
                        val targetMs = (dragFraction * session.durationMs).toLong().coerceIn(0L, session.durationMs)
                        isDragging = false
                        onSeek(targetMs)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("watch_party_external_slider")
                )
            } else {
                LinearProgressIndicator(
                    progress = { 0f },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.18f)
                )
                Spacer(Modifier.height(4.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shownMs = if (isDragging && session.durationMs > 0L) (dragFraction * session.durationMs).toLong() else estimatedPosMs
                Text(
                    MediaLaunchHelper.formatTimeMs(shownMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Text(
                    if (session.durationMs > 0L) MediaLaunchHelper.formatTimeMs(session.durationMs)
                    else if (isPlaying) "PLAYING" else "PAUSED",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenApp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("watch_party_open_external_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Open in ${session.appName ?: "App"}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onStartVideoCall,
                    modifier = Modifier.testTag("watch_party_screenshare_btn")
                ) {
                    Icon(Icons.Default.ScreenShare, contentDescription = "Start call to screen share", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun FloatingPartyReactions(
    emoji: String?,
    triggerSeq: Long,
    modifier: Modifier = Modifier
) {
    val yAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(0f) }
    var activeEmoji by remember { mutableStateOf("") }

    LaunchedEffect(triggerSeq) {
        if (triggerSeq <= 0L || emoji.isNullOrBlank()) return@LaunchedEffect
        activeEmoji = emoji
        yAnim.snapTo(0f)
        alphaAnim.snapTo(1f)
        launch {
            yAnim.animateTo(-220f, tween(1350, easing = FastOutSlowInEasing))
        }
        launch {
            delay(600L)
            alphaAnim.animateTo(0f, tween(750))
        }
    }

    if (activeEmoji.isNotEmpty() && alphaAnim.value > 0.01f) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier
                    .offset { IntOffset(0, yAnim.value.roundToInt()) }
                    .alpha(alphaAnim.value)
            ) {
                Text(activeEmoji, fontSize = 28.sp)
                Text(activeEmoji, fontSize = 36.sp, modifier = Modifier.offset(y = (-18).dp))
                Text(activeEmoji, fontSize = 26.sp)
            }
        }
    }
}
