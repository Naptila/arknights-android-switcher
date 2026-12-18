package me.naptila.arkswitch.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.naptila.arkswitch.R
import me.naptila.arkswitch.core.InstalledAppInfo
import me.naptila.arkswitch.core.PackageDataStatus
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.formatBytes
import me.naptila.arkswitch.ui.theme.StatusWarningContainerDark
import me.naptila.arkswitch.ui.theme.StatusWarningContainerLight
import me.naptila.arkswitch.ui.theme.StatusWarningDark
import me.naptila.arkswitch.ui.theme.StatusWarningLight

@Composable
fun ServerCard(
    target: ServerTarget,
    appInfo: InstalledAppInfo,
    dataStatus: PackageDataStatus?,
    isActiveHolder: Boolean,
    canSwitch: Boolean,
    autoLaunch: Boolean,
    accent: Color,
    activeTint: Color,
    dark: Boolean,
    onPrimaryClick: () -> Unit,
    onSwitchOnlyClick: () -> Unit,
    onPinShortcut: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (isActiveHolder) activeTint else scheme.surface,
        animationSpec = tween(220),
        label = "cardContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActiveHolder) accent.copy(alpha = if (dark) 0.72f else 0.55f) else scheme.outlineVariant,
        animationSpec = tween(220),
        label = "cardBorder",
    )
    val appIconBitmap = rememberAppIconBitmap(target.packageName, appInfo.installed)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isActiveHolder) 1.5.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (dark || isActiveHolder) 0.dp else 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = scheme.surfaceVariant,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isActiveHolder) accent.copy(alpha = 0.5f) else scheme.outlineVariant,
                    ),
                    modifier = Modifier.size(52.dp),
                ) {
                    if (appIconBitmap != null) {
                        Image(
                            bitmap = appIconBitmap,
                            contentDescription = target.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = target.shortName.take(1),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                    }
                }

                Spacer(Modifier.width(13.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = "明日方舟",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = accent.copy(alpha = if (dark) 0.22f else 0.13f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (target == ServerTarget.OFFICIAL) {
                                            R.drawable.ic_brand_official
                                        } else {
                                            R.drawable.ic_brand_bilibili
                                        },
                                    ),
                                    contentDescription = target.shortName,
                                    tint = accent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = target.shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent,
                                )
                            }
                        }
                        if (appInfo.installed && appInfo.versionName.isNotBlank()) {
                            Text(
                                text = "v${appInfo.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isActiveHolder && dataStatus != null) {
                            Icon(
                                painter = painterResource(R.drawable.ic_storage),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatBytes(dataStatus.bundlesBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = accent,
                                fontWeight = FontWeight.Medium,
                            )
                        } else {
                            val subText = when {
                                !appInfo.installed -> "尚未安装"
                                dataStatus?.hasPartialJunk == true ->
                                    "检测到 ${formatBytes(dataStatus.bundlesBytes)} 残留"
                                dataStatus?.suspended == true -> "已冻结，切换时自动解冻"
                                else -> "点击切换并启动"
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                ServerStatusBadge(
                    installed = appInfo.installed,
                    isActiveHolder = isActiveHolder,
                    dataStatus = dataStatus,
                    accent = accent,
                    dark = dark,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val primaryLabel = when {
                    !appInfo.installed -> "未安装"
                    isActiveHolder -> "启动${target.shortName}"
                    autoLaunch -> "切换并启动"
                    else -> "切换至${target.shortName}"
                }
                val buttonColors = if (isActiveHolder) {
                    ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.White,
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    )
                }

                Button(
                    onClick = onPrimaryClick,
                    enabled = appInfo.installed && (canSwitch || isActiveHolder),
                    colors = buttonColors,
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(if (isActiveHolder) R.drawable.ic_launch else R.drawable.ic_swap),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (!isActiveHolder && autoLaunch && canSwitch) {
                    FilledTonalButton(
                        onClick = onSwitchOnlyClick,
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "仅切换",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPinShortcut,
                    enabled = appInfo.installed,
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add_shortcut),
                        contentDescription = "添加到桌面",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "桌面",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerStatusBadge(
    installed: Boolean,
    isActiveHolder: Boolean,
    dataStatus: PackageDataStatus?,
    accent: Color,
    dark: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    when {
        !installed -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = scheme.surfaceVariant,
            ) {
                Text(
                    text = "未安装",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        isActiveHolder -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "当前",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
        dataStatus?.hasPartialJunk == true -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (dark) StatusWarningContainerDark else StatusWarningContainerLight,
            ) {
                Text(
                    text = "有残留",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dark) StatusWarningDark else StatusWarningLight,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        dataStatus?.suspended == true -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = scheme.surfaceVariant,
            ) {
                Text(
                    text = "已冻结",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
    }
}
