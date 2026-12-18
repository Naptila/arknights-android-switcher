package me.naptila.arkswitch

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.naptila.arkswitch.core.AppPrefs
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.ShizukuStatus
import me.naptila.arkswitch.core.ShizukuSwitcherClient
import me.naptila.arkswitch.core.ShortcutHelper
import me.naptila.arkswitch.core.SwitchResult
import me.naptila.arkswitch.ui.ShortcutOverlay
import me.naptila.arkswitch.ui.ShortcutUiMode
import me.naptila.arkswitch.ui.theme.ArkSwitchTheme
import rikka.shizuku.Shizuku

class ShortcutLaunchActivity : ComponentActivity() {

    private lateinit var prefs: AppPrefs
    private var targetServer: ServerTarget = ServerTarget.OFFICIAL

    private var uiMode by mutableStateOf<ShortcutUiMode>(ShortcutUiMode.Silent)
    private var progressStage by mutableStateOf("正在切换...")
    private var progressDone by mutableIntStateOf(0)
    private var progressTotal by mutableIntStateOf(0)

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuSwitcherClient.SHIZUKU_PERMISSION_REQUEST_CODE &&
            grantResult == PackageManager.PERMISSION_GRANTED
        ) {
            startSwitchFlow(cleanPartialJunk = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppPrefs(this)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        val requested = ServerTarget.fromId(intent?.getStringExtra(ShortcutHelper.EXTRA_SERVER))
        if (requested == null) {
            finish()
            return
        }
        targetServer = requested

        setContent {
            ArkSwitchTheme {
                ShortcutOverlay(
                    target = targetServer,
                    mode = uiMode,
                    stage = progressStage,
                    done = progressDone,
                    total = progressTotal,
                    onConfirmClean = { startSwitchFlow(cleanPartialJunk = true) },
                    onOpenShizuku = {
                        if (!ShizukuSwitcherClient.openShizukuApp(this)) {
                            Toast.makeText(this, "未找到 Shizuku，请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRequestShizukuPerm = { ShizukuSwitcherClient.requestPermission() },
                    onRetry = { startSwitchFlow(cleanPartialJunk = false) },
                    onOpenMain = {
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }

        startSwitchFlow(cleanPartialJunk = false)
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun startSwitchFlow(cleanPartialJunk: Boolean) {
        if (!ShizukuSwitcherClient.isPackageInstalled(this, targetServer.packageName)) {
            uiMode = ShortcutUiMode.Error("未安装${targetServer.displayName}（${targetServer.packageName}）")
            return
        }

        val shizukuStatus = ShizukuSwitcherClient.getShizukuStatus(this)
        if (shizukuStatus != ShizukuStatus.READY) {
            if (prefs.lastKnownActive == targetServer) {
                if (ShizukuSwitcherClient.launchPackage(this, targetServer.packageName)) {
                    finish()
                    return
                }
            }
            uiMode = ShortcutUiMode.NeedShizuku(shizukuStatus)
            return
        }

        lifecycleScope.launch {
            val showSpinnerJob = launch {
                delay(160L)
                if (uiMode is ShortcutUiMode.Silent) {
                    uiMode = ShortcutUiMode.Working
                }
            }

            try {
                val result = ShizukuSwitcherClient.switchServer(
                    target = targetServer,
                    cleanPartialJunk = cleanPartialJunk,
                    suspendInactive = prefs.suspendInactive,
                    onProgress = { stage, done, total ->
                        runOnUiThread {
                            progressStage = stage
                            progressDone = done
                            progressTotal = total
                            if (total > 0) {
                                uiMode = ShortcutUiMode.Working
                            }
                        }
                    },
                )
                showSpinnerJob.cancel()

                if (result.ok) {
                    prefs.lastKnownActive = targetServer
                    if (!result.alreadyActive) {
                        val toastText = if (result.normalizedFiles > 0) {
                            "已切至${targetServer.shortName}（同步${result.normalizedFiles}个热更文件）"
                        } else {
                            "已切至${targetServer.shortName}"
                        }
                        Toast.makeText(this@ShortcutLaunchActivity, toastText, Toast.LENGTH_SHORT).show()
                    }
                    if (!ShizukuSwitcherClient.launchPackage(this@ShortcutLaunchActivity, targetServer.packageName)) {
                        uiMode = ShortcutUiMode.Error("切换完成，但启动${targetServer.shortName}失败，请手动打开。")
                    } else {
                        finish()
                    }
                } else {
                    uiMode = when (result.code) {
                        SwitchResult.CODE_NEED_CONFIRM_CLEAN_JUNK ->
                            ShortcutUiMode.ConfirmCleanJunk(result.partialJunkBytes)
                        else ->
                            ShortcutUiMode.Error(result.message.ifBlank { "切换失败 (${result.code})" })
                    }
                }
            } catch (t: Throwable) {
                showSpinnerJob.cancel()
                uiMode = ShortcutUiMode.Error("调用 Shizuku 服务失败: ${t.message}")
            }
        }
    }
}
