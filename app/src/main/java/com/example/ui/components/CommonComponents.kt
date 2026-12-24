package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AvatarSwatches
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

fun avatarInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase(Locale.getDefault())
        else -> "${parts[parts.size - 2].first()}${parts.last().first()}".uppercase(Locale.getDefault())
    }
}

fun avatarColor(name: String): Color {
    val index = abs(name.hashCode()) % AvatarSwatches.size
    return AvatarSwatches[index]
}

@Composable
fun MemberAvatar(
    name: String,
    size: Dp = 44.dp,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val baseColor = avatarColor(name)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (dimmed) baseColor.copy(alpha = 0.35f) else baseColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = avatarInitials(name),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp
            ),
            maxLines = 1
        )
    }
}

@Composable
fun DutyCountBadge(
    count: Long,
    modifier: Modifier = Modifier
) {
    val isZero = count == 0L
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (isZero) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = if (isZero) "Chưa trực" else "$count lượt",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isZero) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun ErrorCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Thử lại",
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

fun formatVietnameseDateTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "Vừa xong"
    val date = timestamp.toDate()
    val nowCal = Calendar.getInstance()
    val targetCal = Calendar.getInstance().apply { time = date }
    val timeFmt = SimpleDateFormat("HH:mm", Locale("vi", "VN"))
    val fullFmt = SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("vi", "VN"))

    val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)

    return when {
        sameYear && dayDiff == 0 -> "Hôm nay, ${timeFmt.format(date)}"
        sameYear && dayDiff == 1 -> "Hôm qua, ${timeFmt.format(date)}"
        else -> fullFmt.format(date)
    }
}

fun formatShortDate(timestamp: Timestamp?): String {
    if (timestamp == null) return "Chưa trực"
    return SimpleDateFormat("dd/MM", Locale("vi", "VN")).format(timestamp.toDate())
}
