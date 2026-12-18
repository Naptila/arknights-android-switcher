package me.naptila.arkswitch.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.formatBytes
import me.naptila.arkswitch.ui.theme.StatusErrorContainerDark
import me.naptila.arkswitch.ui.theme.StatusErrorContainerLight
import me.naptila.arkswitch.ui.theme.StatusErrorDark
import me.naptila.arkswitch.ui.theme.StatusErrorLight
import me.naptila.arkswitch.ui.theme.StatusWarningContainerDark
import me.naptila.arkswitch.ui.theme.StatusWarningContainerLight
import me.naptila.arkswitch.ui.theme.StatusWarningDark
import me.naptila.arkswitch.ui.theme.StatusWarningLight

@Composable
fun SettingsCard(
    autoLaunch: Boolean,
    suspendInactive: Boolean,
    onAutoLaunchChanged: (Boolean) -> Unit,
    onSuspendInactiveChanged: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "偏好设置",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            SettingSwitchRow(
                title = "切换后自动启动游戏",
                subtitle = "关闭后点击仅切换资源目录",
                checked = autoLaunch,
                onCheckedChange = onAutoLaunchChanged,
            )
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            SettingSwitchRow(
                title = "冻结未激活端防误触",
                subtitle = "通过 pm suspend 暂停另一端图标，防止误点重下 18 GB",
                checked = suspendInactive,
                onCheckedChange = onSuspendInactiveChanged,
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun BusyProgressCard(stage: String, done: Int, total: Int) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stage.ifBlank { "正在处理..." },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onPrimaryContainer,
            )
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp)),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp)),
                )
            }
        }
    }
}

@Composable
fun SwapResidueRecoveryCard(
    dark: Boolean,
    onRecover: (ServerTarget) -> Unit,
) {
    val bg = if (dark) StatusErrorContainerDark else StatusErrorContainerLight
    val fg = if (dark) StatusErrorDark else StatusErrorLight
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "检测到异常中断遗留目录",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
            )
            Text(
                text = "上次切换可能被意外中断，${ServerTarget.SWAP_TEMP_DIR_NAME} 仍存在。请选择恢复目标：",
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.9f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onRecover(ServerTarget.OFFICIAL) }) { Text("恢复至官服") }
                Button(onClick = { onRecover(ServerTarget.BILIBILI) }) { Text("恢复至B服") }
            }
        }
    }
}

@Composable
fun BothFullDeduplicateCard(
    dark: Boolean,
    officialBytes: Long,
    bilibiliBytes: Long,
    enabled: Boolean,
    onKeep: (ServerTarget) -> Unit,
) {
    val bg = if (dark) StatusWarningContainerDark else StatusWarningContainerLight
    val fg = if (dark) StatusWarningDark else StatusWarningLight
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "双端均已下载完整资源",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
            )
            Text(
                text = "官服（${formatBytes(officialBytes)}）与 B服（${formatBytes(bilibiliBytes)}）目前各存有一份资源。可选择保留其中一份并清理另一份重复资源以释放空间（不影响双方账号登录）：",
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.92f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { onKeep(ServerTarget.OFFICIAL) },
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保留官服", style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = { onKeep(ServerTarget.BILIBILI) },
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保留B服", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun AlertBanner(dark: Boolean, title: String, body: String) {
    val bg = if (dark) StatusWarningContainerDark else StatusWarningContainerLight
    val fg = if (dark) StatusWarningDark else StatusWarningLight
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.9f),
            )
        }
    }
}
