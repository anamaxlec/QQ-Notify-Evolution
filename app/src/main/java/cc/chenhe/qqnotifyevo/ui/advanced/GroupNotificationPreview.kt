package cc.chenhe.qqnotifyevo.ui.advanced

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.chenhe.qqnotifyevo.R
import cc.chenhe.qqnotifyevo.utils.GroupNotificationStyle
import cc.chenhe.qqnotifyevo.utils.GroupUnreadPosition
import java.util.Calendar

@Composable
internal fun GroupNotificationPreview(style: GroupNotificationStyle, unreadPosition: GroupUnreadPosition) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val time = remember(context) {
        val sample = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 41)
        }
        DateFormat.getTimeFormat(context).format(sample.time)
    }
    val messages = listOf(
        stringResource(R.string.notification_preview_sender_one) to
            stringResource(R.string.notification_preview_message_one),
        stringResource(R.string.notification_preview_sender_two) to
            stringResource(R.string.notification_preview_message_two),
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_notify_qq), contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(R.string.nevo_name),
                    modifier = Modifier.weight(1f),
                    style = typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                if (!style.usesCustomLayout) {
                    Text(time, style = typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.notification_preview_group),
                    modifier = Modifier.weight(1f),
                    style = typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (style.usesCustomLayout) {
                    if (unreadPosition == GroupUnreadPosition.BeforeTime) PreviewUnreadBadge(messages.size)
                    Text(time, style = typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                    if (unreadPosition == GroupUnreadPosition.AfterTime) PreviewUnreadBadge(messages.size)
                }
            }
            messages.forEach { (sender, message) ->
                if (style == GroupNotificationStyle.Compact) {
                    Text(
                        stringResource(R.string.notify_sender_message, sender, message),
                        style = typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (style == GroupNotificationStyle.Native) {
                            Surface(shape = CircleShape, color = colors.secondaryContainer) {
                                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                                    Text(sender.take(1), style = typography.labelSmall)
                                }
                            }
                        }
                        Column {
                            Text(sender, style = typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(message, style = typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewUnreadBadge(count: Int) {
    Surface(
        shape = CircleShape,
        color = colorResource(R.color.notification_count_badge_background),
        contentColor = colorResource(R.color.notification_count_badge_text),
    ) {
        Text(count.toString(), Modifier.padding(horizontal = 5.dp), style = MaterialTheme.typography.labelSmall)
    }
}
