package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RealtimeStatus
import com.example.ui.theme.LocalMudeefColors

@Composable
fun SyncStatusPill(
    status: RealtimeStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val semanticColors = LocalMudeefColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "realtime_breathe")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    val dotColor by animateColorAsState(
        targetValue = when (status) {
            RealtimeStatus.LIVE -> semanticColors.syncActive
            RealtimeStatus.CONNECTING, RealtimeStatus.SYNCING -> semanticColors.priorityMedium
            RealtimeStatus.SETUP_REQUIRED, RealtimeStatus.ERROR -> semanticColors.priorityHigh
        },
        label = "dot_color",
    )

    val labelRes = when (status) {
        RealtimeStatus.LIVE -> R.string.status_live
        RealtimeStatus.CONNECTING, RealtimeStatus.SYNCING -> R.string.status_syncing
        RealtimeStatus.SETUP_REQUIRED -> R.string.status_setup_needed
        RealtimeStatus.ERROR -> R.string.status_error
    }

    val cdText = stringResource(R.string.cd_sync_pill)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 36.dp else 40.dp)
            .semantics { contentDescription = cdText }
            .testTag("sync_status_pill"),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 12.dp,
                vertical = if (compact) 6.dp else 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 7.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (status == RealtimeStatus.LIVE || status == RealtimeStatus.SYNCING) {
                            dotColor.copy(alpha = pulseAlpha)
                        } else {
                            dotColor
                        },
                    ),
            )
            Text(
                text = stringResource(labelRes),
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
