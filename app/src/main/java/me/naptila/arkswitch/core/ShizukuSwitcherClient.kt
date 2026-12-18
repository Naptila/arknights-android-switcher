package me.naptila.arkswitch.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.naptila.arkswitch.BuildConfig
import me.naptila.arkswitch.IProgressCallback
import me.naptila.arkswitch.ISwitcherService
import me.naptila.arkswitch.service.SwitcherUserService
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    UNAUTHORIZED,
    READY,
}

object ShizukuSwitcherClient {
    const val SHIZUKU_PERMISSION_REQUEST_CODE = 1001

    private val bindMutex = Mutex()
    @Volatile
    private var service: ISwitcherService? = null
    private var activeConnection: ServiceConnection? = null

    private fun userServiceArgs(): Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, SwitcherUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("switcher")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

    fun getShizukuStatus(context: Context): ShizukuStatus {
        val shizukuInstalled = isPackageInstalled(context, ServerTarget.SHIZUKU_PACKAGE)
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return if (shizukuInstalled) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }
        val granted = runCatching {
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.UNAUTHORIZED
    }

    fun requestPermission() {
        runCatching {
            if (!Shizuku.isPreV11() && Shizuku.pingBinder()) {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        }
    }

    fun getInstalledInfo(context: Context, packageName: String): InstalledAppInfo {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            InstalledAppInfo(
                installed = true,
                versionName = info.versionName.orEmpty(),
                versionCode = code,
            )
        } catch (_: Throwable) {
            InstalledAppInfo(installed = false)
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean =
        getInstalledInfo(context, packageName).installed

    fun launchPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openShizukuApp(context: Context): Boolean =
        launchPackage(context, ServerTarget.SHIZUKU_PACKAGE)

    private suspend fun ensureService(): ISwitcherService {
        service?.takeIf { it.asBinder().isBinderAlive }?.let { return it }

        return bindMutex.withLock {
            service?.takeIf { it.asBinder().isBinderAlive }?.let { return@withLock it }

            val deferred = CompletableDeferred<ISwitcherService>()
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    val iface = ISwitcherService.Stub.asInterface(binder)
                    if (iface != null) {
                        service = iface
                        if (!deferred.isCompleted) deferred.complete(iface)
                    } else if (!deferred.isCompleted) {
                        deferred.completeExceptionally(IllegalStateException("Shizuku UserService binder 为空"))
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    service = null
                    activeConnection = null
                }
            }
            activeConnection = conn
            withContext(Dispatchers.Main) {
                Shizuku.bindUserService(userServiceArgs(), conn)
            }
            withTimeout(8_000L) { deferred.await() }
        }
    }

    fun unbindIfNeeded() {
        val conn = activeConnection ?: return
        activeConnection = null
        service = null
        runCatching { Shizuku.unbindUserService(userServiceArgs(), conn, true) }
    }

    suspend fun inspectState(includeDiskUsage: Boolean): SwitcherState = withContext(Dispatchers.IO) {
        val svc = ensureService()
        val raw = svc.inspectStateJson(includeDiskUsage)
        SwitcherState.fromJson(raw)
    }

    suspend fun switchServer(
        target: ServerTarget,
        cleanPartialJunk: Boolean,
        suspendInactive: Boolean,
        onProgress: (stage: String, done: Int, total: Int) -> Unit,
    ): SwitchResult = withContext(Dispatchers.IO) {
        val svc = ensureService()
        val cb = object : IProgressCallback.Stub() {
            override fun onProgress(stage: String?, done: Int, total: Int) {
                onProgress(stage.orEmpty(), done, total)
            }
        }
        val raw = svc.switchServerJson(target.id, cleanPartialJunk, suspendInactive, cb)
        SwitchResult.fromJson(raw)
    }

    suspend fun recoverSwapResidue(target: ServerTarget): SwitchResult = withContext(Dispatchers.IO) {
        val svc = ensureService()
        SwitchResult.fromJson(svc.recoverSwapResidueJson(target.id))
    }

    suspend fun setSuspend(target: ServerTarget, suspend: Boolean): SwitchResult = withContext(Dispatchers.IO) {
        val svc = ensureService()
        SwitchResult.fromJson(svc.setSuspendStateJson(target.packageName, suspend))
    }

    suspend fun deduplicateResources(keep: ServerTarget): SwitchResult = withContext(Dispatchers.IO) {
        val svc = ensureService()
        SwitchResult.fromJson(svc.deduplicateResourcesJson(keep.id))
    }
}
