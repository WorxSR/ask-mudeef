package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RealtimeStatus
import com.example.data.model.SyncOverview
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.DateFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupabaseStatusSheet(
    overview: SyncOverview,
    isConfigured: Boolean,
    onDismiss: () -> Unit,
    onRefreshNow: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sheet_sync_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                SyncStatusPill(status = overview.status, onClick = {})
            }

            Text(
                text = stringResource(R.string.sheet_sync_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!isConfigured) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = semanticColors.priorityHighContainer,
                    border = BorderStroke(1.dp, semanticColors.priorityHigh.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = semanticColors.priorityHigh,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.setup_banner_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = semanticColors.priorityHigh,
                            )
                            Text(
                                text = stringResource(R.string.setup_banner_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OverviewMetricTile(
                    label = stringResource(R.string.stat_restaurants),
                    value = overview.storeCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                OverviewMetricTile(
                    label = stringResource(R.string.stat_meals),
                    value = overview.itemCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                OverviewMetricTile(
                    label = stringResource(R.string.stat_services),
                    value = overview.categoryCount.toString(),
                    modifier = Modifier.weight(1f),
                )
            }

            OverviewMetricTile(
                label = stringResource(R.string.stat_last_sync),
                value = DateFormatters.formatSyncTime(overview.lastSyncedAt),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!overview.statusMessage.isNullOrBlank() && overview.status == RealtimeStatus.ERROR) {
                Text(
                    text = overview.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = semanticColors.priorityHigh,
                )
            }

            HorizontalDivider(color = semanticColors.hairline)

            Button(
                onClick = onRefreshNow,
                enabled = isConfigured && overview.status != RealtimeStatus.SYNCING,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sync_now_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.action_refresh_now))
            }
        }
    }
}

@Composable
private fun OverviewMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
