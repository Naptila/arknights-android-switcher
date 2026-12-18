package me.naptila.arkswitch.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.naptila.arkswitch.R
import me.naptila.arkswitch.core.ActiveResourceState
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.ShizukuStatus
import me.naptila.arkswitch.core.SwitcherState
import me.naptila.arkswitch.core.formatBytes
import me.naptila.arkswitch.ui.theme.StatusErrorContainerDark
import me.naptila.arkswitch.ui.theme.StatusErrorContainerLight
import me.naptila.arkswitch.ui.theme.StatusErrorDark
import me.naptila.arkswitch.ui.theme.StatusErrorLight
import me.naptila.arkswitch.ui.theme.StatusSuccessContainerDark
import me.naptila.arkswitch.ui.theme.StatusSuccessContainerLight
import me.naptila.arkswitch.ui.theme.StatusSuccessDark
import me.naptila.arkswitch.ui.theme.StatusSuccessLight
import me.naptila.arkswitch.ui.theme.StatusWarningContainerDark
import me.naptila.arkswitch.ui.theme.StatusWarningContainerLight
import me.naptila.arkswitch.ui.theme.StatusWarningDark
import me.naptila.arkswitch.ui.theme.StatusWarningLight

@Composable
fun HeroHeaderCard(
    dark: Boolean,
    shizukuStatus: ShizukuStatus,
    switcherState: SwitcherState?,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val activeBytes = when (switcherState?.active) {
        ActiveResourceState.OFFICIAL -> switcherState.official.bundlesBytes
        ActiveResourceState.BILIBILI -> switcherState.bilibili.bundlesBytes
        else -> -1L
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = if (dark) 0.dp else 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = "方舟双服助手",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "方舟双服助手",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = if (activeBytes > 0L) {
                            "共享 ${formatBytes(activeBytes)} 资源，节省一半存储"
                        } else {
                            "明日方舟官服 / B服 共享游戏资源"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = "刷新状态",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            ShizukuStatusStrip(
                dark = dark,
                shizukuStatus = shizukuStatus,
                onOpenShizuku = onOpenShizuku,
                onRequestShizuku = onRequestShizuku,
            )
        }
    }
}

@Composable
private fun ShizukuStatusStrip(
    dark: Boolean,
    shizukuStatus: ShizukuStatus,
    onOpenShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
) {
    val (bg, fg, label, actionText, actionClick) = when (shizukuStatus) {
        ShizukuStatus.READY -> StatusSpec(
            if (dark) StatusSuccessContainerDark else StatusSuccessContainerLight,
            if (dark) StatusSuccessDark else StatusSuccessLight,
            "Shizuku 已连接",
            null,
            null,
        )
        ShizukuStatus.UNAUTHORIZED -> StatusSpec(
            if (dark) StatusWarningContainerDark else StatusWarningContainerLight,
            if (dark) StatusWarningDark else StatusWarningLight,
            "Shizuku 需要授权",
            "授权",
            onRequestShizuku,
        )
        ShizukuStatus.NOT_RUNNING -> StatusSpec(
            if (dark) StatusErrorContainerDark else StatusErrorContainerLight,
            if (dark) StatusErrorDark else StatusErrorLight,
            "Shizuku 未启动",
            "打开 Shizuku",
            onOpenShizuku,
        )
        ShizukuStatus.NOT_INSTALLED -> StatusSpec(
            if (dark) StatusErrorContainerDark else StatusErrorContainerLight,
            if (dark) StatusErrorDark else StatusErrorLight,
            "未安装 Shizuku",
            "打开",
            onOpenShizuku,
        )
    }

    val shizukuIcon = rememberAppIconBitmap(
        packageName = ServerTarget.SHIZUKU_PACKAGE,
        installed = shizukuStatus != ShizukuStatus.NOT_INSTALLED,
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shizukuIcon != null) {
                Image(
                    bitmap = shizukuIcon,
                    contentDescription = "Shizuku",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_swap),
                    contentDescription = "Shizuku",
                    tint = fg,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = fg,
                modifier = Modifier.weight(1f),
            )
            if (actionText != null && actionClick != null) {
                TextButton(
                    onClick = actionClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = actionText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                    )
                }
            } else if (shizukuStatus == ShizukuStatus.READY) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = "已连接",
                    tint = fg,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

private data class StatusSpec(
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val label: String,
    val actionText: String?,
    val actionClick: (() -> Unit)?,
)

@Composable
fun SwitchBridgeDivider(dark: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = scheme.outlineVariant.copy(alpha = if (dark) 0.55f else 0.85f),
        )
        Surface(
            shape = CircleShape,
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.size(30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_swap),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = scheme.outlineVariant.copy(alpha = if (dark) 0.55f else 0.85f),
        )
    }
}
