package me.naptila.arkswitch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.ShizukuStatus
import me.naptila.arkswitch.core.formatBytes

sealed interface ShortcutUiMode {
    data object Silent : ShortcutUiMode
    data object Working : ShortcutUiMode
    data class ConfirmCleanJunk(val junkBytes: Long) : ShortcutUiMode
    data class NeedShizuku(val status: ShizukuStatus) : ShortcutUiMode
    data class Error(val message: String) : ShortcutUiMode
}

@Composable
fun ShortcutOverlay(
    target: ServerTarget,
    mode: ShortcutUiMode,
    stage: String,
    done: Int,
    total: Int,
    onConfirmClean: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRequestShizukuPerm: () -> Unit,
    onRetry: () -> Unit,
    onOpenMain: () -> Unit,
    onCancel: () -> Unit,
) {
    if (mode is ShortcutUiMode.Silent) {
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (mode) {
                    is ShortcutUiMode.Silent -> Unit

                    is ShortcutUiMode.Working -> {
                        Text(
                            text = "正在切换至 ${target.shortName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is ShortcutUiMode.ConfirmCleanJunk -> {
                        Text(
                            text = "检测到未完成资源残留",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${target.shortName}目录中存在约 ${formatBytes(mode.junkBytes)} 的未完成下载残留（通常是之前误点未激活端所致）。是否清理该残留并切换完整资源过来？",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            OutlinedButton(onClick = onCancel) { Text("取消") }
                            Button(onClick = onConfirmClean) { Text("清理并启动") }
                        }
                    }

                    is ShortcutUiMode.NeedShizuku -> {
                        Text(
                            text = "需要 Shizuku 完成切换",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val desc = when (mode.status) {
                            ShizukuStatus.NOT_INSTALLED -> "当前资源不在${target.shortName}，请先安装并启动 Shizuku。"
                            ShizukuStatus.NOT_RUNNING -> "当前资源不在${target.shortName}，请先启动 Shizuku 后台服务后再点重试。"
                            ShizukuStatus.UNAUTHORIZED -> "请先授予「方舟双服助手」Shizuku 权限。"
                            ShizukuStatus.READY -> ""
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            OutlinedButton(onClick = onCancel) { Text("取消") }
                            if (mode.status == ShizukuStatus.UNAUTHORIZED) {
                                Button(onClick = onRequestShizukuPerm) { Text("立即授权") }
                            } else {
                                OutlinedButton(onClick = onRetry) { Text("重试") }
                                Button(onClick = onOpenShizuku) { Text("打开 Shizuku") }
                            }
                        }
                    }

                    is ShortcutUiMode.Error -> {
                        Text(
                            text = "无法切换至 ${target.shortName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = mode.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            OutlinedButton(onClick = onCancel) { Text("关闭") }
                            Button(onClick = onOpenMain) { Text("打开主界面") }
                        }
                    }
                }
            }
        }
    }
}
