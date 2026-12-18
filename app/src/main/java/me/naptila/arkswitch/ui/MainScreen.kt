package me.naptila.arkswitch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.naptila.arkswitch.core.ActiveResourceState
import me.naptila.arkswitch.core.InstalledAppInfo
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.ShizukuStatus
import me.naptila.arkswitch.core.SwitcherState
import me.naptila.arkswitch.ui.components.AlertBanner
import me.naptila.arkswitch.ui.components.BothFullDeduplicateCard
import me.naptila.arkswitch.ui.components.BusyProgressCard
import me.naptila.arkswitch.ui.components.HeroHeaderCard
import me.naptila.arkswitch.ui.components.ServerCard
import me.naptila.arkswitch.ui.components.SettingsCard
import me.naptila.arkswitch.ui.components.SwapResidueRecoveryCard
import me.naptila.arkswitch.ui.components.SwitchBridgeDivider
import me.naptila.arkswitch.ui.theme.BilibiliAccentDark
import me.naptila.arkswitch.ui.theme.BilibiliAccentLight
import me.naptila.arkswitch.ui.theme.BilibiliTintDark
import me.naptila.arkswitch.ui.theme.BilibiliTintLight
import me.naptila.arkswitch.ui.theme.OfficialAccentDark
import me.naptila.arkswitch.ui.theme.OfficialAccentLight
import me.naptila.arkswitch.ui.theme.OfficialTintDark
import me.naptila.arkswitch.ui.theme.OfficialTintLight

@Composable
fun MainScreen(
    snackbarHostState: SnackbarHostState,
    shizukuStatus: ShizukuStatus,
    officialApp: InstalledAppInfo,
    bilibiliApp: InstalledAppInfo,
    switcherState: SwitcherState?,
    isBusy: Boolean,
    busyStage: String,
    busyDone: Int,
    busyTotal: Int,
    autoLaunch: Boolean,
    suspendInactive: Boolean,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
    onSelectServer: (ServerTarget, Boolean) -> Unit,
    onRecoverResidue: (ServerTarget) -> Unit,
    onRequestDeduplicate: (ServerTarget) -> Unit,
    onPinShortcut: (ServerTarget) -> Unit,
    onAutoLaunchChanged: (Boolean) -> Unit,
    onSuspendInactiveChanged: (Boolean) -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = scheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AmbientBackdrop(dark = dark)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    HeroHeaderCard(
                        dark = dark,
                        shizukuStatus = shizukuStatus,
                        switcherState = switcherState,
                        isBusy = isBusy,
                        onRefresh = onRefresh,
                        onOpenShizuku = onOpenShizuku,
                        onRequestShizuku = onRequestShizuku,
                    )

                    if (isBusy) {
                        BusyProgressCard(stage = busyStage, done = busyDone, total = busyTotal)
                    }

                    if (switcherState?.active == ActiveResourceState.SWAP_RESIDUE) {
                        SwapResidueRecoveryCard(dark = dark, onRecover = onRecoverResidue)
                    }

                    if (officialApp.installed && bilibiliApp.installed &&
                        officialApp.versionName.isNotBlank() &&
                        bilibiliApp.versionName.isNotBlank() &&
                        officialApp.versionName != bilibiliApp.versionName
                    ) {
                        AlertBanner(
                            dark = dark,
                            title = "双端版本号不一致",
                            body = "官服 v${officialApp.versionName} 与 B服 v${bilibiliApp.versionName} 不同，大版本更新时请先同步更新两边客户端。",
                        )
                    }

                    if (switcherState?.active == ActiveResourceState.BOTH_FULL) {
                        BothFullDeduplicateCard(
                            dark = dark,
                            officialBytes = switcherState.official.bundlesBytes,
                            bilibiliBytes = switcherState.bilibili.bundlesBytes,
                            enabled = !isBusy,
                            onKeep = onRequestDeduplicate,
                        )
                    } else if (switcherState?.active == ActiveResourceState.NEITHER) {
                        AlertBanner(
                            dark = dark,
                            title = "未检测到完整资源包",
                            body = "请先在官服或 B 服任意一端下载完游戏资源，随后即可在此共享切换。",
                        )
                    }

                    val canSwitchGlobal = !isBusy && shizukuStatus == ShizukuStatus.READY &&
                        (switcherState?.active == ActiveResourceState.OFFICIAL ||
                            switcherState?.active == ActiveResourceState.BILIBILI)

                    ServerCard(
                        target = ServerTarget.OFFICIAL,
                        appInfo = officialApp,
                        dataStatus = switcherState?.official,
                        isActiveHolder = switcherState?.active == ActiveResourceState.OFFICIAL,
                        canSwitch = canSwitchGlobal && officialApp.installed,
                        autoLaunch = autoLaunch,
                        accent = if (dark) OfficialAccentDark else OfficialAccentLight,
                        activeTint = if (dark) OfficialTintDark else OfficialTintLight,
                        dark = dark,
                        onPrimaryClick = {
                            val isActive = switcherState?.active == ActiveResourceState.OFFICIAL
                            onSelectServer(ServerTarget.OFFICIAL, isActive || autoLaunch)
                        },
                        onSwitchOnlyClick = { onSelectServer(ServerTarget.OFFICIAL, false) },
                        onPinShortcut = { onPinShortcut(ServerTarget.OFFICIAL) },
                    )

                    SwitchBridgeDivider(dark = dark)

                    ServerCard(
                        target = ServerTarget.BILIBILI,
                        appInfo = bilibiliApp,
                        dataStatus = switcherState?.bilibili,
                        isActiveHolder = switcherState?.active == ActiveResourceState.BILIBILI,
                        canSwitch = canSwitchGlobal && bilibiliApp.installed,
                        autoLaunch = autoLaunch,
                        accent = if (dark) BilibiliAccentDark else BilibiliAccentLight,
                        activeTint = if (dark) BilibiliTintDark else BilibiliTintLight,
                        dark = dark,
                        onPrimaryClick = {
                            val isActive = switcherState?.active == ActiveResourceState.BILIBILI
                            onSelectServer(ServerTarget.BILIBILI, isActive || autoLaunch)
                        },
                        onSwitchOnlyClick = { onSelectServer(ServerTarget.BILIBILI, false) },
                        onPinShortcut = { onPinShortcut(ServerTarget.BILIBILI) },
                    )

                    SettingsCard(
                        autoLaunch = autoLaunch,
                        suspendInactive = suspendInactive,
                        onAutoLaunchChanged = onAutoLaunchChanged,
                        onSuspendInactiveChanged = onSuspendInactiveChanged,
                    )

                    Text(
                        text = "本工具免费开源，不修改游戏安装包，与鹰角网络及哔哩哔哩无任何关联。",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                        color = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AmbientBackdrop(dark: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val topOrb = if (dark) Color(0xFF1D4E89).copy(alpha = 0.28f) else Color(0xFF38BDF8).copy(alpha = 0.13f)
        val bottomOrb = if (dark) Color(0xFF7D2450).copy(alpha = 0.22f) else Color(0xFFFB7299).copy(alpha = 0.10f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(topOrb, Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.06f),
                radius = size.width * 0.85f,
            ),
            radius = size.width * 0.85f,
            center = Offset(size.width * 0.12f, size.height * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(bottomOrb, Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.82f),
                radius = size.width * 0.80f,
            ),
            radius = size.width * 0.80f,
            center = Offset(size.width * 0.92f, size.height * 0.82f),
        )
    }
}
