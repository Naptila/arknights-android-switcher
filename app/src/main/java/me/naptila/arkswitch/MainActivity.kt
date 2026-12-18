package me.naptila.arkswitch

import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import me.naptila.arkswitch.core.ActiveResourceState
import me.naptila.arkswitch.core.AppPrefs
import me.naptila.arkswitch.core.InstalledAppInfo
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.ShizukuStatus
import me.naptila.arkswitch.core.ShizukuSwitcherClient
import me.naptila.arkswitch.core.ShortcutHelper
import me.naptila.arkswitch.core.SwitchResult
import me.naptila.arkswitch.core.SwitcherState
import me.naptila.arkswitch.core.formatBytes
import me.naptila.arkswitch.ui.MainScreen
import me.naptila.arkswitch.ui.components.CleanJunkConfirmDialog
import me.naptila.arkswitch.ui.components.DeduplicateConfirmDialog
import me.naptila.arkswitch.ui.theme.ArkSwitchTheme
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private lateinit var prefs: AppPrefs

    private var shizukuStatus by mutableStateOf(ShizukuStatus.NOT_RUNNING)
    private var officialApp by mutableStateOf(InstalledAppInfo())
    private var bilibiliApp by mutableStateOf(InstalledAppInfo())
    private var switcherState by mutableStateOf<SwitcherState?>(null)

    private var isBusy by mutableStateOf(false)
    private var busyStage by mutableStateOf("")
    private var busyDone by mutableIntStateOf(0)
    private var busyTotal by mutableIntStateOf(0)

    private var autoLaunch by mutableStateOf(true)
    private var suspendInactive by mutableStateOf(false)

    private var pendingJunkDialog by mutableStateOf<Pair<ServerTarget, Long>?>(null)
    private var pendingDedupKeepTarget by mutableStateOf<ServerTarget?>(null)
    private var snackbarMessage by mutableStateOf<String?>(null)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshAll()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shizukuStatus = ShizukuSwitcherClient.getShizukuStatus(this)
        switcherState = null
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuSwitcherClient.SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                refreshAll()
            } else {
                shizukuStatus = ShizukuSwitcherClient.getShizukuStatus(this)
                showMessage("未授予 Shizuku 权限")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = AppPrefs(this)
        autoLaunch = prefs.autoLaunchAfterSwitch
        suspendInactive = prefs.suspendInactive

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)

        setContent {
            ArkSwitchTheme {
                val snackbarHostState = remember { SnackbarHostState() }
                val pendingMsg = snackbarMessage
                LaunchedEffect(pendingMsg) {
                    if (pendingMsg != null) {
                        snackbarMessage = null
                        snackbarHostState.showSnackbar(pendingMsg)
                    }
                }

                MainScreen(
                    snackbarHostState = snackbarHostState,
                    shizukuStatus = shizukuStatus,
                    officialApp = officialApp,
                    bilibiliApp = bilibiliApp,
                    switcherState = switcherState,
                    isBusy = isBusy,
                    busyStage = busyStage,
                    busyDone = busyDone,
                    busyTotal = busyTotal,
                    autoLaunch = autoLaunch,
                    suspendInactive = suspendInactive,
                    onRefresh = { refreshAll() },
                    onOpenShizuku = {
                        if (!ShizukuSwitcherClient.openShizukuApp(this)) {
                            showMessage("未安装 Shizuku，请先安装 Shizuku App")
                        }
                    },
                    onRequestShizuku = { ShizukuSwitcherClient.requestPermission() },
                    onSelectServer = { target, launchAfter ->
                        handleServerAction(target, launchAfter = launchAfter, cleanPartialJunk = false)
                    },
                    onRecoverResidue = { target -> handleRecoverResidue(target) },
                    onRequestDeduplicate = { keepTarget -> pendingDedupKeepTarget = keepTarget },
                    onPinShortcut = { target ->
                        val ok = ShortcutHelper.requestPinShortcut(this, target)
                        if (ok) {
                            showMessage("已请求添加「${target.shortName}」到桌面")
                        } else {
                            showMessage("当前桌面不支持直接创建快捷方式，可长按应用图标使用")
                        }
                    },
                    onAutoLaunchChanged = {
                        autoLaunch = it
                        prefs.autoLaunchAfterSwitch = it
                    },
                    onSuspendInactiveChanged = {
                        suspendInactive = it
                        prefs.suspendInactive = it
                        if (shizukuStatus == ShizukuStatus.READY) {
                            if (it) handleSuspendCurrentInactive() else handleUnsuspendAll()
                        }
                    },
                )

                pendingDedupKeepTarget?.let { keep ->
                    val drop = keep.opposite()
                    DeduplicateConfirmDialog(
                        keepTarget = keep,
                        keepBytes = switcherState?.statusOf(keep)?.bundlesBytes ?: -1L,
                        dropBytes = switcherState?.statusOf(drop)?.bundlesBytes ?: -1L,
                        onConfirm = {
                            pendingDedupKeepTarget = null
                            handleDeduplicate(keep)
                        },
                        onDismiss = { pendingDedupKeepTarget = null },
                    )
                }

                pendingJunkDialog?.let { (target, junkBytes) ->
                    CleanJunkConfirmDialog(
                        target = target,
                        junkBytes = junkBytes,
                        onConfirm = {
                            pendingJunkDialog = null
                            handleServerAction(target, launchAfter = autoLaunch, cleanPartialJunk = true)
                        },
                        onDismiss = { pendingJunkDialog = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        super.onDestroy()
    }

    private fun refreshAll() {
        officialApp = ShizukuSwitcherClient.getInstalledInfo(this, ServerTarget.OFFICIAL.packageName)
        bilibiliApp = ShizukuSwitcherClient.getInstalledInfo(this, ServerTarget.BILIBILI.packageName)
        shizukuStatus = ShizukuSwitcherClient.getShizukuStatus(this)

        if (shizukuStatus != ShizukuStatus.READY) {
            switcherState = null
            return
        }

        lifecycleScope.launch {
            try {
                val state = ShizukuSwitcherClient.inspectState(includeDiskUsage = true)
                switcherState = state
                when (state.active) {
                    ActiveResourceState.OFFICIAL -> prefs.lastKnownActive = ServerTarget.OFFICIAL
                    ActiveResourceState.BILIBILI -> prefs.lastKnownActive = ServerTarget.BILIBILI
                    else -> Unit
                }
            } catch (t: Throwable) {
                showMessage("读取目录状态失败: ${t.message}")
            }
        }
    }

    private fun handleServerAction(
        target: ServerTarget,
        launchAfter: Boolean,
        cleanPartialJunk: Boolean,
    ) {
        if (isBusy) return
        val appInfo = if (target == ServerTarget.OFFICIAL) officialApp else bilibiliApp
        if (!appInfo.installed) {
            showMessage("尚未安装${target.displayName}")
            return
        }

        if (shizukuStatus != ShizukuStatus.READY) {
            if (launchAfter && prefs.lastKnownActive == target) {
                if (!ShizukuSwitcherClient.launchPackage(this, target.packageName)) {
                    showMessage("启动${target.shortName}失败")
                }
            } else {
                showMessage("请先启动并授权 Shizuku 后再切换")
            }
            return
        }

        isBusy = true
        busyStage = "准备切换至${target.shortName}..."
        busyDone = 0
        busyTotal = 0

        lifecycleScope.launch {
            try {
                val res = ShizukuSwitcherClient.switchServer(
                    target = target,
                    cleanPartialJunk = cleanPartialJunk,
                    suspendInactive = suspendInactive,
                    onProgress = { stage, done, total ->
                        runOnUiThread {
                            busyStage = stage
                            busyDone = done
                            busyTotal = total
                        }
                    },
                )
                isBusy = false

                if (res.ok) {
                    prefs.lastKnownActive = target
                    refreshAll()
                    if (launchAfter) {
                        if (!res.alreadyActive) {
                            Toast.makeText(this@MainActivity, res.message, Toast.LENGTH_SHORT).show()
                        }
                        if (!ShizukuSwitcherClient.launchPackage(this@MainActivity, target.packageName)) {
                            showMessage("已切换完成，但启动${target.shortName}失败")
                        }
                    } else {
                        showMessage(res.message)
                    }
                } else {
                    when (res.code) {
                        SwitchResult.CODE_NEED_CONFIRM_CLEAN_JUNK -> {
                            pendingJunkDialog = target to res.partialJunkBytes
                        }
                        else -> showMessage(res.message.ifBlank { "切换失败 (${res.code})" })
                    }
                }
            } catch (t: Throwable) {
                isBusy = false
                showMessage("切换异常: ${t.message}")
            }
        }
    }

    private fun handleDeduplicate(keep: ServerTarget) {
        if (isBusy || shizukuStatus != ShizukuStatus.READY) return
        val drop = keep.opposite()
        isBusy = true
        busyStage = "正在清理${drop.shortName}重复资源..."
        busyDone = 0
        busyTotal = 0
        lifecycleScope.launch {
            try {
                val res = ShizukuSwitcherClient.deduplicateResources(keep)
                isBusy = false
                if (res.ok) {
                    prefs.lastKnownActive = keep
                    val freed = if (res.partialJunkBytes > 0L) "（已释放 ${formatBytes(res.partialJunkBytes)}）" else ""
                    showMessage("${res.message}$freed")
                } else {
                    showMessage(res.message.ifBlank { "清理失败" })
                }
                refreshAll()
            } catch (t: Throwable) {
                isBusy = false
                showMessage("清理异常: ${t.message}")
            }
        }
    }

    private fun handleRecoverResidue(target: ServerTarget) {
        if (isBusy) return
        isBusy = true
        busyStage = "正在恢复目录至${target.shortName}..."
        busyDone = 0
        busyTotal = 0
        lifecycleScope.launch {
            try {
                val res = ShizukuSwitcherClient.recoverSwapResidue(target)
                isBusy = false
                showMessage(res.message)
                refreshAll()
            } catch (t: Throwable) {
                isBusy = false
                showMessage("恢复失败: ${t.message}")
            }
        }
    }

    private fun handleSuspendCurrentInactive() {
        if (shizukuStatus != ShizukuStatus.READY) return
        val inactive = when (switcherState?.active) {
            ActiveResourceState.OFFICIAL -> ServerTarget.BILIBILI
            ActiveResourceState.BILIBILI -> ServerTarget.OFFICIAL
            else -> return
        }
        val active = inactive.opposite()
        lifecycleScope.launch {
            val res = runCatching {
                ShizukuSwitcherClient.setSuspend(active, false)
                ShizukuSwitcherClient.setSuspend(inactive, true)
            }.getOrNull()
            if (res?.ok == true) {
                showMessage("已冻结${inactive.shortName}")
            } else {
                showMessage(res?.message ?: "冻结${inactive.shortName}失败")
            }
            refreshAll()
        }
    }

    private fun handleUnsuspendAll() {
        if (shizukuStatus != ShizukuStatus.READY) return
        lifecycleScope.launch {
            runCatching {
                ShizukuSwitcherClient.setSuspend(ServerTarget.OFFICIAL, false)
                ShizukuSwitcherClient.setSuspend(ServerTarget.BILIBILI, false)
            }
            showMessage("已解除双端冻结状态")
            refreshAll()
        }
    }

    private fun showMessage(msg: String) {
        snackbarMessage = msg
    }
}
