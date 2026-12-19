package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LyricTextAlign
import com.example.data.model.UserPreferences
import com.example.ui.components.StatusPill
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.LyricFontStyle
import com.example.ui.theme.SyncGreen
import com.example.ui.theme.ThemeMode
import com.example.widget.LyraLyricsWidgetProvider
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    accessGranted: Boolean,
    cachedCount: Int,
    cachedBytes: Long,
    previewTitle: String,
    previewArtist: String,
    previewLine: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onFontStyleChange: (LyricFontStyle) -> Unit,
    onAlignChange: (LyricTextAlign) -> Unit,
    onShowTimestampsChange: (Boolean) -> Unit,
    onShowRomanizationChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onClearCache: (keepFavorites: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Appearance Section
        item {
            SettingsCard(
                title = "Appearance & Theme",
                icon = Icons.Rounded.Palette,
            ) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                SettingsSwitchRow(
                    title = "AMOLED True Black",
                    subtitle = "Pure #000000 surfaces in dark mode to save OLED battery",
                    checked = preferences.amoledBlack,
                    onCheckedChange = onAmoledChange,
                    testTag = "amoled_toggle",
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsSwitchRow(
                        title = "Dynamic Color",
                        subtitle = "Match accent colors to your Material You wallpaper",
                        checked = preferences.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        testTag = "dynamic_color_toggle",
                    )
                }

                val showCustomAccents = !preferences.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                if (showCustomAccents) {
                    Text(
                        text = "Accent Palette",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = preferences.accentPalette == palette
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onAccentPaletteChange(palette) }
                                    .testTag("accent_${palette.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(palette.darkPrimary, palette.darkSecondary)
                                            )
                                        )
                                        .border(
                                            width = if (selected) 2.5.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.Transparent,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = palette.displayName,
                                            tint = palette.darkOnPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Typography Section
        item {
            SettingsCard(
                title = "Lyrics Typography",
                icon = Icons.Rounded.TextFields,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "밤하늘의 별처럼",
                            fontFamily = preferences.lyricFontStyle.fontFamily,
                            fontSize = preferences.lyricFontSizeSp.sp,
                            lineHeight = (preferences.lyricFontSizeSp * 1.28f).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (preferences.showRomanization) {
                            Text(
                                text = "bamhaneurui byeolcheoreom",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = (preferences.lyricFontSizeSp * 0.58f).coerceAtLeast(12f).sp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                textAlign = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Every beat slows down in time",
                            fontFamily = preferences.lyricFontStyle.fontFamily,
                            fontSize = (preferences.lyricFontSizeSp * 0.84f).sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            textAlign = if (preferences.lyricTextAlign == LyricTextAlign.CENTER) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Font Size",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${preferences.lyricFontSizeSp.roundToInt()} sp",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = preferences.lyricFontSizeSp,
                        onValueChange = onFontSizeChange,
                        valueRange = 16f..36f,
                        steps = 19,
                        modifier = Modifier.testTag("settings_font_size_slider"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LyricFontStyle.entries.forEach { style ->
                        FilterChip(
                            selected = preferences.lyricFontStyle == style,
                            onClick = { onFontStyleChange(style) },
                            label = { Text(style.displayName, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Alignment",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LyricTextAlign.entries.forEach { align ->
                            FilterChip(
                                selected = preferences.lyricTextAlign == align,
                                onClick = { onAlignChange(align) },
                                label = { Text(align.displayName) },
                            )
                        }
                    }
                }

                SettingsSwitchRow(
                    title = "Romanization",
                    subtitle = "Show Latin reading for Korean, Japanese, Chinese, Cyrillic, Arabic & more",
                    checked = preferences.showRomanization,
                    onCheckedChange = onShowRomanizationChange,
                    testTag = "settings_romanization_toggle",
                )

                SettingsSwitchRow(
                    title = "Show LRC Timestamps",
                    subtitle = "Display sync time markers beside each lyric line",
                    checked = preferences.showTimestamps,
                    onCheckedChange = onShowTimestampsChange,
                )
            }
        }

        // Playback & Sync Section
        item {
            SettingsCard(
                title = "Live Detection & Sync",
                icon = Icons.Rounded.Tune,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notification Access",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (accessGranted) "Connected to active media players" else "Required to detect currently playing songs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (accessGranted) {
                        StatusPill(
                            label = "ACTIVE",
                            containerColor = SyncGreen.copy(alpha = 0.16f),
                            contentColor = SyncGreen,
                            showDot = true,
                        )
                    } else {
                        Button(onClick = onOpenNotificationSettings) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Enable")
                        }
                    }
                }

                if (accessGranted) {
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Manage System Access")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                SettingsSwitchRow(
                    title = "Smooth Auto-Scroll",
                    subtitle = "Automatically center the active lyric line",
                    checked = preferences.autoScroll,
                    onCheckedChange = onAutoScrollChange,
                )

                SettingsSwitchRow(
                    title = "Keep Screen On",
                    subtitle = "Prevent sleep while reading lyrics",
                    checked = preferences.keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange,
                )
            }
        }

        // Home Screen Widget Section
        item {
            SettingsCard(
                title = "Home Screen Widget",
                icon = Icons.Rounded.Widgets,
            ) {
                // Live widget miniature preview
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(22.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = previewTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = previewArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            StatusPill(
                                label = "LIVE SYNC",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = previewLine,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Button(
                    onClick = {
                        val manager = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, LyraLyricsWidgetProvider::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                            val requested = manager.requestPinAppWidget(provider, null, null)
                            if (!requested) {
                                Toast.makeText(
                                    context,
                                    "Long-press your home screen and add the Lyra widget.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        } else {
                            Toast.makeText(
                                context,
                                "Long-press your home screen → Widgets → Lyra.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_widget_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Add Widget to Home Screen")
                }
            }
        }

        // Offline Cache Section
        item {
            SettingsCard(
                title = "Offline Cache",
                icon = Icons.Rounded.Storage,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$cachedCount cached songs",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${formatStorageSize(cachedBytes)} stored locally for offline playback",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        enabled = cachedCount > 0,
                        modifier = Modifier.testTag("clear_cache_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear offline cache?") },
            text = { Text("Choose whether to keep your favorited lyrics or remove all $cachedCount cached songs.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearCache(true)
                    }
                ) {
                    Text("Keep Favorites")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearCache(false)
                    }
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 0.6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(22.dp),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}
