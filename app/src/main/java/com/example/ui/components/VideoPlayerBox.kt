package com.example.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.RedFlowApplication
import com.example.ui.theme.GlassScrim
import kotlinx.coroutines.delay

/**
 * Створює єдиний оптимізований ExoPlayer для всього VerticalFeedPager із дисковим LRU-кешем
 * Media3 (120 МБ) та компактним буфером пам'яті — усуває фрізи при скролі та витік Activity-контексту.
 */
@OptIn(UnstableApi::class)
@Composable
fun rememberSharedFeedPlayer(
    isMuted: Boolean
): ExoPlayer {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current

    val exoPlayer = remember(appContext) {
        val cacheDataSourceFactory =
            (appContext as RedFlowApplication).container.videoDataSourceFactory

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1_500,
                /* maxBufferMs = */ 12_000,
                /* bufferForPlaybackMs = */ 450,
                /* bufferForPlaybackAfterRebufferMs = */ 900
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        var wasPlayingBeforePause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    wasPlayingBeforePause = exoPlayer.playWhenReady && exoPlayer.mediaItemCount > 0
                    exoPlayer.playWhenReady = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (wasPlayingBeforePause && exoPlayer.mediaItemCount > 0) {
                        exoPlayer.playWhenReady = true
                    }
                    wasPlayingBeforePause = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    return exoPlayer
}

/**
 * Легка відеоповерхня для сторінки VerticalPager:
 * - Неактивні сторінки відображають лише статичний постер без створення медіакодеків.
 * - Фото-сторінка при активації зупиняє попереднє відео, виключаючи фоновий звук.
 * - Активна сторінка підключає єдиний спільний ExoPlayer з ізольованою шкалою перемотування та retry.
 */
@OptIn(UnstableApi::class)
@Composable
fun SharedVideoPlayerBox(
    sharedPlayer: ExoPlayer,
    videoUrl: String?,
    posterUrl: String?,
    isImageOnly: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    showSeekBar: Boolean = true
) {
    if (isImageOnly || videoUrl.isNullOrBlank()) {
        LaunchedEffect(isActive, sharedPlayer) {
            if (isActive) {
                sharedPlayer.playWhenReady = false
                sharedPlayer.stop()
                sharedPlayer.clearMediaItems()
            }
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = posterUrl ?: videoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Неактивні сусідні сторінки — тільки легкий постер без жодного PlayerView!
    if (!isActive) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var isBuffering by remember(videoUrl) { mutableStateOf(true) }
    var isFirstFrameRendered by remember(videoUrl) { mutableStateOf(false) }
    var isUserPaused by remember(videoUrl) { mutableStateOf(false) }
    var playbackError by remember(videoUrl) { mutableStateOf(false) }
    var retryTrigger by remember(videoUrl) { mutableIntStateOf(0) }
    var durationMs by remember(videoUrl) { mutableLongStateOf(0L) }

    LaunchedEffect(videoUrl, sharedPlayer, retryTrigger) {
        isFirstFrameRendered = false
        isBuffering = true
        isUserPaused = false
        playbackError = false
        durationMs = 0L

        val currentUri = sharedPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
        if (retryTrigger > 0 || currentUri != videoUrl || sharedPlayer.playerError != null) {
            sharedPlayer.stop()
            sharedPlayer.setMediaItem(ExoMediaItem.fromUri(videoUrl))
            sharedPlayer.prepare()
        } else {
            val existingDur = sharedPlayer.duration
            if (existingDur > 0L) durationMs = existingDur
            isFirstFrameRendered = true
            isBuffering = sharedPlayer.playbackState == Player.STATE_BUFFERING
        }
        sharedPlayer.playWhenReady = isLifecycleResumed
    }

    DisposableEffect(sharedPlayer, videoUrl) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playbackError = false
                    durationMs = sharedPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
                isBuffering = false
                playbackError = false
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                isBuffering = false
            }
        }
        sharedPlayer.addListener(listener)
        onDispose {
            sharedPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(isUserPaused, playbackError) {
        if (!playbackError) {
            sharedPlayer.playWhenReady = !isUserPaused && isLifecycleResumed
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.cd_play_pause)
            ) {
                if (!playbackError) {
                    isUserPaused = !isUserPaused
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    player = sharedPlayer
                }
            },
            update = { view ->
                if (view.player !== sharedPlayer) {
                    view.player = sharedPlayer
                }
            },
            onRelease = { view ->
                if (view.player === sharedPlayer) {
                    view.player = null
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isFirstFrameRendered && !posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering && !isUserPaused && !playbackError) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(40.dp)
            )
        }

        AnimatedVisibility(
            visible = isUserPaused && !playbackError,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(GlassScrim),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_pause),
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        if (playbackError) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = GlassScrim,
                modifier = Modifier.padding(24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.video_playback_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            playbackError = false
                            isUserPaused = false
                            isBuffering = true
                            retryTrigger++
                        },
                        modifier = Modifier.testTag("video_retry_button")
                    ) {
                        Text(text = stringResource(R.string.action_retry))
                    }
                }
            }
        }

        if (showSeekBar && durationMs > 0L && !playbackError) {
            VideoSeekBarOverlay(
                sharedPlayer = sharedPlayer,
                videoUrl = videoUrl,
                durationMs = durationMs,
                isUserPaused = isUserPaused,
                isLifecycleResumed = isLifecycleResumed,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Ізольована область рекомпозиції для шкали перемотування:
 * - опитує currentPosition лише під час активного відтворення у foreground
 * - не викликає рекомпозиції батьківського контейнера відеоплеєра
 * - виконує seekTo один раз по завершенню перетягування бігунка (без фрізів декодера)
 */
@Composable
private fun VideoSeekBarOverlay(
    sharedPlayer: ExoPlayer,
    videoUrl: String,
    durationMs: Long,
    isUserPaused: Boolean,
    isLifecycleResumed: Boolean,
    modifier: Modifier = Modifier
) {
    var positionMs by remember(videoUrl) { mutableLongStateOf(0L) }
    var scrubFraction by remember(videoUrl) { mutableStateOf<Float?>(null) }

    LaunchedEffect(videoUrl, sharedPlayer, durationMs, isUserPaused, isLifecycleResumed) {
        if (durationMs <= 0L) return@LaunchedEffect
        positionMs = sharedPlayer.currentPosition.coerceIn(0L, durationMs)
        if (!isUserPaused && isLifecycleResumed) {
            while (true) {
                delay(350L)
                if (scrubFraction == null) {
                    positionMs = sharedPlayer.currentPosition.coerceIn(0L, durationMs)
                }
            }
        }
    }

    val sliderValue = scrubFraction ?: (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    Slider(
        value = sliderValue,
        onValueChange = { fraction ->
            scrubFraction = fraction.coerceIn(0f, 1f)
        },
        onValueChangeFinished = {
            val targetFraction = scrubFraction
            scrubFraction = null
            if (targetFraction != null && durationMs > 0L) {
                val targetMs = (targetFraction * durationMs).toLong().coerceIn(0L, durationMs)
                positionMs = targetMs
                sharedPlayer.seekTo(targetMs)
            }
        },
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
        ),
        modifier = modifier
    )
}
