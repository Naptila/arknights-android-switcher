package me.naptila.arkswitch.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.formatBytes

@Composable
fun DeduplicateConfirmDialog(
    keepTarget: ServerTarget,
    keepBytes: Long,
    dropBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val drop = keepTarget.opposite()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("确认清理${drop.shortName}重复资源？") },
        text = {
            Text(
                "将保留${keepTarget.shortName}的完整资源（${formatBytes(keepBytes)}），" +
                    "仅删除${drop.shortName}的重复资源包（约释放 ${formatBytes(dropBytes)}）。\n\n" +
                    "不会卸载游戏，双方账号登录态均不受影响，清理后即可立即共享切换。",
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("确认清理")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
fun CleanJunkConfirmDialog(
    target: ServerTarget,
    junkBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("发现${target.shortName}未完成下载残留") },
        text = {
            Text(
                "${target.shortName}目录中存在约 ${formatBytes(junkBytes)} 的未完成 Bundles 残留" +
                    "（通常是误打开未激活端时自动生成的）。\n\n清理该残留不会影响另一端的完整资源，是否清理并继续切换？",
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("清理并切换")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
