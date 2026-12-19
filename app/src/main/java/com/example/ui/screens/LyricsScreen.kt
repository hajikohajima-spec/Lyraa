package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LyricLine
import com.example.data.model.LyricTextAlign
import com.example.data.model.LyricsContent
import com.example.data.model.LyricsUiState
import com.example.data.model.TrackInfo
import com.example.data.model.UserPreferences
import com.example.data.parser.LrcParser
import com.example.ui.components.QuickTypographySheet
import com.example.ui.components.StatusPill
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.LyricFontStyle
import com.example.ui.theme.OfflineAmber
import com.example.ui.theme.SyncGreen
import kotlinx.coroutines.launch

@Composable
fun LyricsScreen(
    lyricsState: LyricsUiState,
    preferences: UserPreferences,
    isLiveMode: Boolean,
    hasLiveSession: Boolean,
    sourceAppName: String,
    accessGranted: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    activeLineIndex: Int,
    liveArtwork: Bitmap?,
    onOpenNotificationSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSearch: () -> Unit,
    onQuickSearch: (String) -> Unit,
    onReturnToLive: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onFontStyleChange: (LyricFontStyle) -> Unit,
    onAlignChange: (LyricTextAlign) -> Unit,
    onShowTimestampsChange: (Boolean) -> Unit,
    onShowRomanizationChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTypographySheet by remember { mutableStateOf(false) }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        // Subtle ambient atmospheric glow behind lyrics
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = if (lyricsState is LyricsUiState.Success) 0.18f else 0.12f),
                            secondaryGlow.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        radius = 780f,
                    )
                )
        )

        // Subtle wave texture on idle/loading
        if (lyricsState is LyricsUiState.Idle) {
            Image(
                painter = painterResource(id = R.drawable.img_ambient_wave),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .align(Alignment.TopCenter)
                    .alpha(0.35f)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White,
                                0.55f to Color.White.copy(alpha = 0.4f),
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center),
        ) {
            // Live Detection prompt banner when access isn't granted and user is viewing lyrics
            if (!accessGranted && lyricsState !is LyricsUiState.Idle) {
                LiveAccessBanner(
                    onClick = onOpenNotificationSettings,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // Return to live song pill when exploring a searched/cached track while music plays
            if (!isLiveMode && hasLiveSession) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Surface(
                        onClick = onReturnToLive,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.testTag("return_to_live_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Return to currently playing",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            when (lyricsState) {
                LyricsUiState.Idle -> {
                    IdleLyricsView(
                        accessGranted = accessGranted,
                        onEnableLiveDetection = onOpenNotificationSettings,
                        onSyncNow = onSyncNow,
                        onOpenSearch = onOpenSearch,
                        onQuickSearch = onQuickSearch,
                        modifier = Modifier.weight(1f),
                    )
                }

                is LyricsUiState.Loading -> {
                    NowPlayingHeader(
                        track = lyricsState.track,
                        artworkBitmap = if (isLiveMode) liveArtwork else null,
                        isLive = isLiveMode && hasLiveSession,
                        sourceAppName = if (isLiveMode) sourceAppName else "",
                        isSynced = false,
                        isCached = false,
                        isOffline = false,
                        isFavorite = lyricsState.track.isFavorite,
                        onToggleFavorite = {},
                        onOpenTypography = { showTypographySheet = true },
                        onRefresh = {},
                    )
                    LoadingLyricsSkeleton(modifier = Modifier.weight(1f))
                }

                is LyricsUiState.Empty -> {
                    NowPlayingHeader(
                        track = lyricsState.track,
                        artworkBitmap = if (isLiveMode) liveArtwork else null,
                        isLive = isLiveMode && hasLiveSession,
                        sourceAppName = if (isLiveMode) sourceAppName else "",
                        isSynced = false,
                        isCached = false,
                        isOffline = lyricsState.isOffline,
                        isFavorite = false,
                        onToggleFavorite = {},
                        onOpenTypography = { showTypographySheet = true },
                        onRefresh = onRefresh,
                    )
                    EmptyLyricsFoundView(
                        message = lyricsState.message,
                        onSearchManually = { onQuickSearch(lyricsState.track.title) },
                        onRetry = onRefresh,
                        modifier = Modifier.weight(1f),
                    )
                }

                is LyricsUiState.Success -> {
                    val content = lyricsState.content
                    NowPlayingHeader(
                        track = content.track,
                        artworkBitmap = if (isLiveMode) liveArtwork else null,
                        isLive = isLiveMode && hasLiveSession,
                        sourceAppName = if (isLiveMode) sourceAppName else "",
                        isSynced = content.isSynced,
                        isCached = content.isFromCache,
                        isOffline = content.isOfflineFallback,
                        isFavorite = content.isFavorite,
                        onToggleFavorite = onToggleFavorite,
                        onOpenTypography = { showTypographySheet = true },
                        onRefresh = onRefresh,
                    )

                    LyricsContentArea(
                        content = content,
                        preferences = preferences,
                        activeLineIndex = activeLineIndex,
                        isPlaying = isPlaying,
                        onSeekToLine = { line -> onSeekTo(line.timeMs) },
                        modifier = Modifier.weight(1f),
                    )

                    PlaybackControlDeck(
                        isPlaying = isPlaying,
                        isLive = isLiveMode && hasLiveSession,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSeekTo = onSeekTo,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    if (showTypographySheet) {
        QuickTypographySheet(
            preferences = preferences,
            onDismiss = { showTypographySheet = false },
            onFontSizeChange = onFontSizeChange,
            onFontStyleChange = onFontStyleChange,
            onAlignChange = onAlignChange,
            onShowTimestampsChange = onShowTimestampsChange,
            onShowRomanizationChange = onShowRomanizationChange,
        )
    }
}

@Composable
private fun NowPlayingHeader(
    track: TrackInfo,
    artworkBitmap: Bitmap?,
    isLive: Boolean,
    sourceAppName: String,
    isSynced: Boolean,
    isCached: Boolean,
    isOffline: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenTypography: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            artworkUrl = track.artworkUrl,
            artworkBitmap = artworkBitmap,
            size = 52.dp,
            cornerRadius = 14.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist.ifBlank { "Unknown Artist" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp),
            ) {
                if (isLive) {
                    val liveLabel = if (sourceAppName.isNotBlank()) {
                        "${stringResource(R.string.badge_live)} · $sourceAppName"
                    } else {
                        stringResource(R.string.badge_live)
                    }
                    StatusPill(
                        label = liveLabel,
                        containerColor = SyncGreen.copy(alpha = 0.16f),
                        contentColor = SyncGreen,
                        showDot = true,
                    )
                }
                if (isSynced) {
                    StatusPill(
                        label = stringResource(R.string.badge_synced),
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (isOffline) {
                    StatusPill(
                        label = "OFFLINE",
                        containerColor = OfflineAmber.copy(alpha = 0.18f),
                        contentColor = OfflineAmber,
                    )
                } else if (isCached) {
                    StatusPill(
                        label = stringResource(R.string.badge_cached),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("favorite_track_button"),
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(R.string.cd_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onOpenTypography,
            modifier = Modifier.testTag("quick_font_size_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.FormatSize,
                contentDescription = stringResource(R.string.cd_font_size),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("refresh_lyrics_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.cd_refresh),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LyricsContentArea(
    content: LyricsContent,
    preferences: UserPreferences,
    activeLineIndex: Int,
    isPlaying: Boolean,
    onSeekToLine: (LyricLine) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (content.isInstrumental && !content.isSynced && content.plainLines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
                Text(
                    text = "Instrumental Track",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Sit back and enjoy the music",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    if (!content.isSynced) {
        val scrollState = rememberScrollState()
        Column(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.06f to Color.Black,
                            0.92f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Plain lyrics — time-synced version isn't available yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            content.plainLines.forEachIndexed { idx, line ->
                if (line.isBlank()) {
                    Spacer(Modifier.height(10.dp))
                } else {
                    val roman = if (preferences.showRomanization) content.plainRomanizedLines.getOrNull(idx) else null
                    val align = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) TextAlign.Center else TextAlign.Start
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = line,
                            fontFamily = preferences.lyricFontStyle.fontFamily,
                            fontSize = preferences.lyricFontSizeSp.sp,
                            lineHeight = (preferences.lyricFontSizeSp * 1.38f).sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                            textAlign = align,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!roman.isNullOrBlank()) {
                            Text(
                                text = roman,
                                fontFamily = com.example.ui.theme.PlusJakartaSansFontFamily,
                                fontSize = (preferences.lyricFontSizeSp * 0.60f).coerceAtLeast(12f).sp,
                                lineHeight = (preferences.lyricFontSizeSp * 0.80f).coerceAtLeast(16f).sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                textAlign = align,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
        return
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var userPausedAutoScroll by remember(content.track.cacheKey) { mutableStateOf(false) }

    // Reset scroll position cleanly when switching tracks
    LaunchedEffect(content.track.cacheKey) {
        if (activeLineIndex <= 0) {
            listState.scrollToItem(0)
        }
    }

    // Pause auto-scroll ONLY on real user touch drags (never on programmatic animateScrollToItem!)
    LaunchedEffect(listState, preferences.autoScroll) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start && preferences.autoScroll) {
                userPausedAutoScroll = true
            }
        }
    }

    // Smoothly auto-scroll to keep the active line comfortably centered
    LaunchedEffect(activeLineIndex, preferences.autoScroll, userPausedAutoScroll) {
        if (!preferences.autoScroll || userPausedAutoScroll) return@LaunchedEffect
        if (activeLineIndex !in content.syncedLines.indices) return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height
        val targetOffset = -(viewportHeight * 0.34f).toInt()
        listState.animateScrollToItem(
            index = activeLineIndex,
            scrollOffset = targetOffset.coerceAtMost(0),
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = 96.dp,
                bottom = 180.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.10f to Color.Black,
                            0.84f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .testTag("synced_lyrics_list"),
        ) {
            itemsIndexed(
                items = content.syncedLines,
                key = { index, line -> "${line.timeMs}_$index" },
            ) { index, line ->
                val isActive = index == activeLineIndex
                val isPast = activeLineIndex >= 0 && index < activeLineIndex
                val distance = if (activeLineIndex >= 0) kotlin.math.abs(index - activeLineIndex) else 1

                SyncedLyricRow(
                    line = line,
                    isActive = isActive,
                    isPast = isPast,
                    distance = distance,
                    isPlaying = isPlaying,
                    preferences = preferences,
                    onClick = {
                        userPausedAutoScroll = false
                        onSeekToLine(line)
                    },
                )
            }
        }

        // Floating Resume Sync pill when user manually scrolls
        AnimatedVisibility(
            visible = userPausedAutoScroll && preferences.autoScroll,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        ) {
            Surface(
                onClick = {
                    userPausedAutoScroll = false
                    if (activeLineIndex in content.syncedLines.indices) {
                        scope.launch {
                            val viewportHeight = listState.layoutInfo.viewportSize.height
                            listState.animateScrollToItem(
                                index = activeLineIndex,
                                scrollOffset = -(viewportHeight * 0.34f).toInt().coerceAtMost(0),
                            )
                        }
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("resume_sync_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.resume_sync),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricRow(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distance: Int,
    isPlaying: Boolean,
    preferences: UserPreferences,
    onClick: () -> Unit,
) {
    val targetScale = if (isActive) 1.04f else 0.96f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "lyric_scale",
    )

    val targetAlpha = when {
        isActive -> 1f
        isPast -> (0.34f - (distance - 1) * 0.04f).coerceAtLeast(0.20f)
        else -> (0.58f - (distance - 1) * 0.06f).coerceAtLeast(0.26f)
    }
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "lyric_alpha",
    )

    val targetColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 260),
        label = "lyric_color",
    )

    val textAlign = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) TextAlign.Center else TextAlign.Start
    val originX = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) 0.5f else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) {
            Arrangement.Center
        } else {
            Arrangement.Start
        },
    ) {
        if (preferences.lyricTextAlign == LyricTextAlign.LEFT) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(if (isActive) 28.dp else 0.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive && isPlaying) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
            )
            Spacer(Modifier.width(if (isActive) 10.dp else 0.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = preferences.lyricTextAlign == LyricTextAlign.LEFT)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = animatedAlpha
                    transformOrigin = TransformOrigin(originX, 0.5f)
                },
            horizontalAlignment = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) {
                Alignment.CenterHorizontally
            } else {
                Alignment.Start
            },
        ) {
            if (preferences.showTimestamps) {
                Text(
                    text = LrcParser.formatDuration(line.timeMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            Text(
                text = line.text,
                fontFamily = preferences.lyricFontStyle.fontFamily,
                fontSize = preferences.lyricFontSizeSp.sp,
                lineHeight = (preferences.lyricFontSizeSp * 1.28f).sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                color = targetColor,
                textAlign = textAlign,
            )
            if (preferences.showRomanization && !line.romanizedText.isNullOrBlank()) {
                Text(
                    text = line.romanizedText,
                    fontFamily = com.example.ui.theme.PlusJakartaSansFontFamily,
                    fontSize = (preferences.lyricFontSizeSp * 0.58f).coerceAtLeast(12f).sp,
                    lineHeight = (preferences.lyricFontSizeSp * 0.78f).coerceAtLeast(16f).sp,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaybackControlDeck(
    isPlaying: Boolean,
    isLive: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasDuration = durationMs > 0L
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val progressFraction = when {
        !hasDuration -> 0f
        isDragging -> dragFraction
        else -> (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val displayedMs = if (isDragging && hasDuration) (dragFraction * safeDuration).toLong() else positionMs

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(24.dp),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Slider(
                value = progressFraction,
                enabled = hasDuration,
                onValueChange = { fraction ->
                    isDragging = true
                    dragFraction = fraction
                },
                onValueChangeFinished = {
                    isDragging = false
                    if (hasDuration) onSeekTo((dragFraction * safeDuration).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag("playback_progress_slider"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = LrcParser.formatDuration(displayedMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier.testTag("skip_previous_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onTogglePlayPause,
                        colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.testTag("skip_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Text(
                    text = if (durationMs > 0L) LrcParser.formatDuration(durationMs) else if (isLive) "LIVE" else "--:--",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LiveAccessBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_access_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enable live song detection",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Auto-sync lyrics from Spotify, YouTube Music & more",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            Text(
                text = "Allow",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleLyricsView(
    accessGranted: Boolean,
    onEnableLiveDetection: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSearch: () -> Unit,
    onQuickSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val quickSamples = listOf("Blinding Lights", "Bohemian Rhapsody", "Starboy", "Hotel California")

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_vinyl),
            contentDescription = stringResource(R.string.cd_album_art),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(188.dp)
                .clip(RoundedCornerShape(36.dp))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(36.dp),
                ),
        )

        Spacer(Modifier.height(24.dp))

        Text(
            text = if (accessGranted) "Listening for music" else "Real-time synced lyrics",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = if (accessGranted) {
                "Play any song in Spotify, YouTube Music, Apple Music, VLC, or your browser and lyrics will sync automatically."
            } else {
                "Connect notification access to sync automatically with any music app, or search any song right now."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )

        Spacer(Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!accessGranted) {
                Button(
                    onClick = onEnableLiveDetection,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("enable_live_detection_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.enable_live_detection))
                }
            } else {
                Button(
                    onClick = onSyncNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("sync_now_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Now")
                }
            }
            OutlinedButton(
                onClick = onOpenSearch,
                modifier = Modifier.testTag("idle_search_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Search Songs")
            }
        }

        Spacer(Modifier.height(30.dp))

        Text(
            text = "Try a synced track",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            quickSamples.forEach { sample ->
                SuggestionChip(
                    onClick = { onQuickSearch(sample) },
                    label = { Text(sample) },
                )
            }
        }
    }
}

@Composable
private fun LoadingLyricsSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        val widths = listOf(0.72f, 0.90f, 0.58f, 0.84f, 0.66f, 0.80f, 0.48f)
        widths.forEach { frac ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = pulse))
            )
        }
    }
}

@Composable
private fun EmptyLyricsFoundView(
    message: String,
    onSearchManually: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(R.string.error_lyrics_not_found),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onSearchManually) {
                    Text("Search Manually")
                }
                TextButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}
