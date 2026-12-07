package com.example.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadQuality
import com.example.data.local.DownloadStatus
import com.example.data.model.DefaultDownloadQuality
import com.example.data.model.FormatUtils
import com.example.ui.components.rememberSizedImageRequest
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusSuccess

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingDeleteEntity by remember { mutableStateOf<DownloadEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Шапка менеджера завантажень із загальною швидкістю
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if (state.totalSpeedBytesPerSec > 0L) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = FormatUtils.formatSpeed(state.totalSpeedBytesPerSec),
                        style = MonoMetricStyle,
                        color = if (state.totalSpeedBytesPerSec > 0L) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = "• Movies/RedGifs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.selectedTab == DownloadFilterTab.ACTIVE && state.activeCount > 0) {
                    if (state.pausedCount == state.activeCount) {
                        TextButton(
                            onClick = { viewModel.resumeAll() },
                            modifier = Modifier.testTag("downloads_resume_all")
                        ) {
                            Text(text = stringResource(R.string.downloads_resume_all))
                        }
                    } else {
                        TextButton(
                            onClick = { viewModel.pauseAll() },
                            modifier = Modifier.testTag("downloads_pause_all")
                        ) {
                            Text(text = stringResource(R.string.downloads_pause_all))
                        }
                    }
                } else if (state.selectedTab == DownloadFilterTab.COMPLETED && state.completedCount > 0) {
                    TextButton(
                        onClick = { viewModel.clearCompleted() },
                        modifier = Modifier.testTag("downloads_clear_completed")
                    ) {
                        Text(text = stringResource(R.string.downloads_clear_completed))
                    }
                }
            }
        }

        // Панель контролю черги (ліміт потоків 1..5 + якість за замовчуванням)
        QueueSettingsCard(
            maxConcurrent = state.preferences.maxConcurrentDownloads,
            defaultQuality = state.preferences.defaultDownloadQuality,
            onLimitChange = { viewModel.setMaxConcurrentDownloads(it) },
            onQualityChange = { viewModel.setDefaultDownloadQuality(it) },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Фільтри статусів
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            FilterTabPill(
                title = stringResource(R.string.downloads_filter_active),
                count = state.activeCount,
                selected = state.selectedTab == DownloadFilterTab.ACTIVE,
                testTag = "downloads_tab_active",
                onClick = { viewModel.selectTab(DownloadFilterTab.ACTIVE) },
                modifier = Modifier.weight(1f)
            )
            FilterTabPill(
                title = stringResource(R.string.downloads_filter_completed),
                count = state.completedCount,
                selected = state.selectedTab == DownloadFilterTab.COMPLETED,
                testTag = "downloads_tab_completed",
                onClick = { viewModel.selectTab(DownloadFilterTab.COMPLETED) },
                modifier = Modifier.weight(1f)
            )
            FilterTabPill(
                title = stringResource(R.string.downloads_filter_failed),
                count = state.failedCount,
                selected = state.selectedTab == DownloadFilterTab.FAILED,
                testTag = "downloads_tab_failed",
                onClick = { viewModel.selectTab(DownloadFilterTab.FAILED) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.filteredItems.isEmpty()) {
            DownloadsEmptyState(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("downloads_list")
            ) {
                items(
                    items = state.filteredItems,
                    key = { it.id }
                ) { item ->
                    DownloadTaskCard(
                        entity = item,
                        onPause = { viewModel.pause(item.id) },
                        onResume = { viewModel.resume(item.id) },
                        onRetry = { viewModel.retry(item.id) },
                        onCancel = { viewModel.cancel(item.id) },
                        onOpen = { openSavedMedia(context, item) },
                        onShare = { shareSavedMedia(context, item) },
                        onDeleteRequest = { pendingDeleteEntity = item }
                    )
                }
            }
        }
    }

    pendingDeleteEntity?.let { entity ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntity = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(text = stringResource(R.string.downloads_delete_dialog_title)) },
            text = {
                Text(
                    text = entity.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteItem(entity, deleteFromGallery = true)
                        pendingDeleteEntity = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.downloads_delete_with_file),
                        color = StatusError
                    )
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingDeleteEntity = null }) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            viewModel.deleteItem(entity, deleteFromGallery = false)
                            pendingDeleteEntity = null
                        }
                    ) {
                        Text(text = stringResource(R.string.downloads_delete_list_only))
                    }
                }
            }
        )
    }
}

@Composable
private fun QueueSettingsCard(
    maxConcurrent: Int,
    defaultQuality: DefaultDownloadQuality,
    onLimitChange: (Int) -> Unit,
    onQualityChange: (DefaultDownloadQuality) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.downloads_limit_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..5).forEach { limit ->
                        val selected = limit == maxConcurrent
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("queue_limit_$limit")
                                .clickable { onLimitChange(limit) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = limit.toString(),
                                    style = MonoMetricStyle,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.downloads_default_quality_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DefaultDownloadQuality.entries.forEach { q ->
                        val selected = q == defaultQuality
                        val label = when (q) {
                            DefaultDownloadQuality.ASK -> stringResource(R.string.downloads_quality_ask)
                            DefaultDownloadQuality.HD -> "HD"
                            DefaultDownloadQuality.SD -> "SD"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("default_quality_${q.name.lowercase()}")
                                .clickable { onQualityChange(q) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTabPill(
    title: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (!selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 0) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = count.toString(),
                    style = MonoMetricStyle,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    entity: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val statusColor = when (entity.status) {
        DownloadStatus.DOWNLOADING -> MaterialTheme.colorScheme.primary
        DownloadStatus.QUEUED -> MaterialTheme.colorScheme.secondary
        DownloadStatus.PAUSED -> StatusPaused
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.FAILED, DownloadStatus.CANCELED -> StatusError
    }

    val statusText = when (entity.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.downloads_status_queued)
        DownloadStatus.DOWNLOADING -> "${entity.progressPercent}% • ${FormatUtils.formatSpeed(entity.speedBytesPerSec)}"
        DownloadStatus.PAUSED -> "${stringResource(R.string.downloads_status_paused)} (${entity.progressPercent}%)"
        DownloadStatus.COMPLETED -> stringResource(R.string.downloads_status_completed)
        DownloadStatus.FAILED -> entity.errorMessage ?: stringResource(R.string.downloads_status_failed)
        DownloadStatus.CANCELED -> stringResource(R.string.downloads_action_cancel)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_card_${entity.id}")
            .clickable(enabled = entity.status == DownloadStatus.COMPLETED, onClick = onOpen)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    val posterRequest = rememberSizedImageRequest(entity.posterUrl, 192, 192)
                    AsyncImage(
                        model = posterRequest ?: entity.posterUrl,
                        contentDescription = entity.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entity.quality == DownloadQuality.HD) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color(0xCC1A1721)
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = entity.quality.name,
                            style = MonoMetricStyle,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@${entity.author} • ${sizeSummary(entity)}",
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (entity.status) {
                                DownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
                                DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                                DownloadStatus.QUEUED -> Icons.Rounded.Schedule
                                DownloadStatus.PAUSED -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (entity.status == DownloadStatus.DOWNLOADING ||
                entity.status == DownloadStatus.PAUSED ||
                entity.status == DownloadStatus.QUEUED
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                if (entity.status == DownloadStatus.QUEUED || entity.totalBytes <= 0L) {
                    LinearProgressIndicator(
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { entity.progressFraction },
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (entity.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("download_pause_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.downloads_action_pause),
                                tint = StatusPaused
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_cancel_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.downloads_action_cancel),
                                tint = StatusError
                            )
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.testTag("download_resume_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.downloads_action_resume),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_cancel_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.downloads_action_cancel),
                                tint = StatusError
                            )
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("download_retry_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.downloads_action_retry),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_remove_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.downloads_action_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        IconButton(
                            onClick = onOpen,
                            modifier = Modifier.testTag("download_open_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.downloads_action_open),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("download_share_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.downloads_action_share),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onDeleteRequest,
                            modifier = Modifier.testTag("download_delete_${entity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.downloads_action_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsEmptyState(modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(28.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_vault_1795356033909),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .height(156.dp)
                .clip(MaterialTheme.shapes.large)
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.downloads_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.downloads_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun sizeSummary(entity: DownloadEntity): String {
    return when {
        entity.status == DownloadStatus.COMPLETED && entity.totalBytes > 0L ->
            FormatUtils.formatBytes(entity.totalBytes)
        entity.totalBytes > 0L ->
            "${FormatUtils.formatBytes(entity.downloadedBytes)} / ${FormatUtils.formatBytes(entity.totalBytes)}"
        entity.downloadedBytes > 0L ->
            FormatUtils.formatBytes(entity.downloadedBytes)
        else -> "підготовка"
    }
}

private fun openSavedMedia(context: Context, entity: DownloadEntity) {
    val uriStr = entity.mediaStoreUri ?: return
    val uri = Uri.parse(uriStr)
    if (uri.scheme == "file" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) return
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, entity.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
}

private fun shareSavedMedia(context: Context, entity: DownloadEntity) {
    val uriStr = entity.mediaStoreUri ?: return
    val uri = Uri.parse(uriStr)
    if (uri.scheme == "file" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = entity.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(entity.title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, entity.title))
    }
}
