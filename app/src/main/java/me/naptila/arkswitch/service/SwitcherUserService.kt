package me.naptila.arkswitch.service

import android.os.Process
import android.system.Os
import android.util.Log
import androidx.annotation.Keep
import me.naptila.arkswitch.IProgressCallback
import me.naptila.arkswitch.ISwitcherService
import me.naptila.arkswitch.core.ActiveResourceState
import me.naptila.arkswitch.core.ServerTarget
import me.naptila.arkswitch.core.SwitchResult
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.system.exitProcess

@Keep
class SwitcherUserService @Keep constructor() : ISwitcherService.Stub() {

    companion object {
        private const val MODE_FILE_ALL_RW = 0x1B6 // 0666
        private const val MODE_DIR_ALL_RWX = 0x5FF // 2777
        private const val MASK_OTHER_RW = 0x0006   // 0006
        private const val MASK_OTHER_RWX = 0x0007  // 0007
        private const val MASK_GROUP_WRITE = 0x0010 // 0020
        private const val MASK_STICKY = 0x0200      // 1000
        private const val MASK_PERMS = 0x0FFF      // 7777
        private const val MAX_COPY_FALLBACK_BYTES = 256L * 1024L * 1024L // 256 MB safety cap for copy-swap
        private const val FULL_PERSISTENT_LIST_MIN_BYTES = 100_000L // ~2.8MB when full, ~1KB when empty
        private const val FULL_SUBDIR_MIN_COUNT = 8
        private const val FULL_BUNDLES_MIN_BYTES = 1_000_000_000L // 1 GB
    }

    override fun destroy() {
        exitProcess(0)
    }

    override fun inspectStateJson(includeDiskUsage: Boolean): String {
        val officialObj = inspectPackage(ServerTarget.OFFICIAL, includeDiskUsage)
        val bilibiliObj = inspectPackage(ServerTarget.BILIBILI, includeDiskUsage)
        val swapResidue = File(ServerTarget.ANDROID_DATA_ROOT, ServerTarget.SWAP_TEMP_DIR_NAME).exists()

        val offFull = officialObj.optBoolean("isFull", false)
        val biliFull = bilibiliObj.optBoolean("isFull", false)

        val active = when {
            swapResidue -> ActiveResourceState.SWAP_RESIDUE
            offFull && biliFull -> ActiveResourceState.BOTH_FULL
            offFull -> ActiveResourceState.OFFICIAL
            biliFull -> ActiveResourceState.BILIBILI
            else -> ActiveResourceState.NEITHER
        }

        // Mark partial junk on the non-full side if the other side is full
        if (active == ActiveResourceState.OFFICIAL && bilibiliObj.optBoolean("bundlesExists", false)) {
            bilibiliObj.put("hasPartialJunk", true)
        } else if (active == ActiveResourceState.BILIBILI && officialObj.optBoolean("bundlesExists", false)) {
            officialObj.put("hasPartialJunk", true)
        }

        return JSONObject().apply {
            put("uid", Process.myUid())
            put("official", officialObj)
            put("bilibili", bilibiliObj)
            put("swapResidueExists", swapResidue)
            put("active", active.wireValue)
        }.toString()
    }

    override fun switchServerJson(
        targetId: String?,
        cleanPartialJunk: Boolean,
        suspendInactive: Boolean,
        callback: IProgressCallback?,
    ): String {
        val startTime = System.currentTimeMillis()
        val target = ServerTarget.fromId(targetId)
            ?: return resultJson(false, SwitchResult.CODE_ERROR, "未知的目标服务器: $targetId")
        val source = target.opposite()

        try {
            val swapTempDir = File(ServerTarget.ANDROID_DATA_ROOT, ServerTarget.SWAP_TEMP_DIR_NAME)
            if (swapTempDir.exists()) {
                return resultJson(
                    ok = false,
                    code = SwitchResult.CODE_SWAP_RESIDUE,
                    message = "检测到上次中断遗留的临时目录 ${ServerTarget.SWAP_TEMP_DIR_NAME}，请先点击「恢复目录」处理。",
                )
            }

            report(callback, "正在检查双端资源状态...", 0, 0)
            val offInfo = inspectPackage(ServerTarget.OFFICIAL, includeDiskUsage = false)
            val biliInfo = inspectPackage(ServerTarget.BILIBILI, includeDiskUsage = false)
            val offFull = offInfo.optBoolean("isFull", false)
            val biliFull = biliInfo.optBoolean("isFull", false)

            if (offFull && biliFull) {
                return resultJson(
                    ok = false,
                    code = SwitchResult.CODE_BOTH_FULL,
                    message = "官服和 B 服目前都有完整资源包，为防止误删已拦截切换。如需共享，请手动删掉其中一份后再切换。",
                )
            }
            if (!offFull && !biliFull) {
                return resultJson(
                    ok = false,
                    code = SwitchResult.CODE_NEITHER_READY,
                    message = "官服和 B 服都尚未下载完整资源（未检测到完整的 Bundles 目录）。请先在任意一端完成资源下载。",
                )
            }

            val currentHolder = if (offFull) ServerTarget.OFFICIAL else ServerTarget.BILIBILI
            if (currentHolder == target) {
                if (suspendInactive) {
                    runCommand("/system/bin/pm", "unsuspend", "--user", "0", target.packageName)
                    runCommand("/system/bin/pm", "suspend", "--user", "0", source.packageName)
                } else {
                    runCommand("/system/bin/pm", "unsuspend", "--user", "0", target.packageName)
                }
                val elapsed = System.currentTimeMillis() - startTime
                return resultJson(
                    ok = true,
                    code = SwitchResult.CODE_ALREADY_ACTIVE,
                    message = "资源已在${target.shortName}，直接启动",
                    elapsedMs = elapsed,
                    alreadyActive = true,
                )
            }

            // Check if target side has accidental partial Bundles download
            val srcPkgDir = File(ServerTarget.ANDROID_DATA_ROOT, source.packageName)
            val dstPkgDir = File(ServerTarget.ANDROID_DATA_ROOT, target.packageName)
            val dstBundlesDir = File(dstPkgDir, "files/Bundles")
            if (dstBundlesDir.exists()) {
                val junkBytes = measureDirBytes(dstBundlesDir)
                if (!cleanPartialJunk) {
                    return resultJson(
                        ok = false,
                        code = SwitchResult.CODE_NEED_CONFIRM_CLEAN_JUNK,
                        message = "${target.shortName}目录中存在误触产生的未完成资源残留，确认清理后再切换？",
                        partialJunkBytes = junkBytes,
                    )
                }
            }

            // 1. Force-stop both games before touching directories
            report(callback, "正在停止游戏进程...", 0, 0)
            runCommand("/system/bin/am", "force-stop", ServerTarget.OFFICIAL.packageName)
            runCommand("/system/bin/am", "force-stop", ServerTarget.BILIBILI.packageName)

            // 2. Clean target partial junk if present (already confirmed)
            if (dstBundlesDir.exists()) {
                report(callback, "正在清理${target.shortName}残留目录...", 0, 0)
                if (!deleteRecursivelyForce(dstBundlesDir)) {
                    return resultJson(
                        ok = false,
                        code = SwitchResult.CODE_ERROR,
                        message = "清理${target.shortName}残留 Bundles 失败，为保护数据已中止切换。",
                    )
                }
            }

            // 3. Ensure target base directory exists for 3-way O(1) swap
            if (!dstPkgDir.exists()) {
                File(dstPkgDir, "files").mkdirs()
                File(dstPkgDir, "cache").mkdirs()
            }

            // 4. Incremental permission normalization for hot-update sync (all files/* + cache/*)
            // Clear transient updater state on source side so target client starts hot-update with its own clean staging dir
            runCatching { clearSmallTransientDir(File(srcPkgDir, "files/HGGameUpdate")) }
            val normStats = NormalizeStats()
            normalizeSharedData(srcPkgDir, normStats, callback)
            // Best-effort normalize placeholder's il2cpp and clear tiny stale placeholder metadata so neither side throws EACCES if opened while inactive
            runCatching { ensureSharedCopyableDir(File(dstPkgDir, "files/il2cpp"), normStats) }
            runCatching { deleteRecursivelyForce(File(dstPkgDir, "files/HGGameUpdate")) }
            runCatching { deleteRecursivelyForce(File(dstPkgDir, "files/Cookies")) }
            runCatching { deleteRecursivelyForce(File(dstPkgDir, "files/BattleLog")) }
            runCatching { deleteRecursivelyForce(File(dstPkgDir, "files/res_cache")) }
            runCatching { File(dstPkgDir, "files/Library").delete() }

            // 5. Atomic 3-way O(1) top-level swap at /storage/emulated/0/Android/data/
            report(callback, "正在切换游戏资源目录...", 0, 0)
            Os.rename(srcPkgDir.path, swapTempDir.path)
            try {
                Os.rename(dstPkgDir.path, srcPkgDir.path)
            } catch (e: Throwable) {
                runCatching { Os.rename(swapTempDir.path, srcPkgDir.path) }
                throw e
            }
            try {
                Os.rename(swapTempDir.path, dstPkgDir.path)
            } catch (e: Throwable) {
                runCatching { Os.rename(srcPkgDir.path, dstPkgDir.path) }
                runCatching { Os.rename(swapTempDir.path, srcPkgDir.path) }
                throw e
            }

            // 6. Suspend / Unsuspend according to preference
            runCommand("/system/bin/pm", "unsuspend", "--user", "0", target.packageName)
            if (suspendInactive) {
                runCommand("/system/bin/pm", "suspend", "--user", "0", source.packageName)
            }

            val elapsed = System.currentTimeMillis() - startTime
            val syncNote = when {
                normStats.filesFixed > 0 && normStats.dirsFixed > 0 ->
                    "（已同步 ${normStats.filesFixed} 个文件、${normStats.dirsFixed} 个目录权限）"
                normStats.filesFixed > 0 ->
                    "（已同步 ${normStats.filesFixed} 个增量文件权限）"
                normStats.dirsFixed > 0 ->
                    "（已同步 ${normStats.dirsFixed} 个目录权限）"
                else -> ""
            }
            return resultJson(
                ok = true,
                code = SwitchResult.CODE_OK,
                message = "已切换至${target.shortName}$syncNote",
                elapsedMs = elapsed,
                normalizedFiles = normStats.filesFixed,
                normalizedDirs = normStats.dirsFixed,
                alreadyActive = false,
            )
        } catch (t: Throwable) {
            Log.e("ArkSwitch", "switchServerJson failed", t)
            return resultJson(
                ok = false,
                code = SwitchResult.CODE_ERROR,
                message = "切换失败: ${t.javaClass.simpleName}: ${t.message}",
                elapsedMs = System.currentTimeMillis() - startTime,
            )
        }
    }

    override fun recoverSwapResidueJson(targetId: String?): String {
        val target = ServerTarget.fromId(targetId)
            ?: return resultJson(false, SwitchResult.CODE_ERROR, "无效目标: $targetId")
        val swapTempDir = File(ServerTarget.ANDROID_DATA_ROOT, ServerTarget.SWAP_TEMP_DIR_NAME)
        if (!swapTempDir.exists()) {
            return resultJson(true, SwitchResult.CODE_OK, "未发现残留临时目录")
        }
        return try {
            runCommand("/system/bin/am", "force-stop", ServerTarget.OFFICIAL.packageName)
            runCommand("/system/bin/am", "force-stop", ServerTarget.BILIBILI.packageName)

            val dstDir = File(ServerTarget.ANDROID_DATA_ROOT, target.packageName)
            if (!dstDir.exists()) {
                Os.rename(swapTempDir.path, dstDir.path)
            } else {
                val otherDir = File(ServerTarget.ANDROID_DATA_ROOT, target.opposite().packageName)
                if (!otherDir.exists()) {
                    Os.rename(dstDir.path, otherDir.path)
                    Os.rename(swapTempDir.path, dstDir.path)
                } else {
                    return resultJson(
                        false,
                        SwitchResult.CODE_ERROR,
                        "官服、B服与临时目录三者同时存在，请使用文件管理器手动核对后再操作。",
                    )
                }
            }
            resultJson(true, SwitchResult.CODE_OK, "已将临时目录恢复至${target.shortName}")
        } catch (t: Throwable) {
            resultJson(false, SwitchResult.CODE_ERROR, "恢复失败: ${t.message}")
        }
    }

    override fun setSuspendStateJson(packageName: String?, suspend: Boolean): String {
        if (packageName != ServerTarget.OFFICIAL.packageName && packageName != ServerTarget.BILIBILI.packageName) {
            return resultJson(false, SwitchResult.CODE_ERROR, "不支持的包名")
        }
        val cmd = if (suspend) "suspend" else "unsuspend"
        val res = runCommand("/system/bin/pm", cmd, "--user", "0", packageName)
        return if (res.exitCode == 0) {
            resultJson(true, SwitchResult.CODE_OK, if (suspend) "已冻结 $packageName" else "已解冻 $packageName")
        } else {
            resultJson(false, SwitchResult.CODE_ERROR, "pm $cmd 失败: ${res.output}")
        }
    }

    override fun deduplicateResourcesJson(keepTargetId: String?): String {
        val startTime = System.currentTimeMillis()
        val keep = ServerTarget.fromId(keepTargetId)
            ?: return resultJson(false, SwitchResult.CODE_ERROR, "未知的保留目标: $keepTargetId")
        val drop = keep.opposite()

        return try {
            val swapTempDir = File(ServerTarget.ANDROID_DATA_ROOT, ServerTarget.SWAP_TEMP_DIR_NAME)
            if (swapTempDir.exists()) {
                return resultJson(false, SwitchResult.CODE_SWAP_RESIDUE, "存在异常遗留临时目录，请先恢复目录。")
            }

            // Double-check both sides before deleting anything so we NEVER delete the only copy
            val keepInfo = inspectPackage(keep, includeDiskUsage = false)
            val dropInfo = inspectPackage(drop, includeDiskUsage = false)
            if (!keepInfo.optBoolean("isFull", false)) {
                return resultJson(
                    false,
                    SwitchResult.CODE_ERROR,
                    "安全拦截：${keep.shortName}未检测到完整资源，已取消清理。",
                )
            }
            if (!dropInfo.optBoolean("bundlesExists", false)) {
                return resultJson(true, SwitchResult.CODE_OK, "${drop.shortName}已无重复资源")
            }

            runCommand("/system/bin/am", "force-stop", ServerTarget.OFFICIAL.packageName)
            runCommand("/system/bin/am", "force-stop", ServerTarget.BILIBILI.packageName)

            val dropPkgDir = File(ServerTarget.ANDROID_DATA_ROOT, drop.packageName)
            val dropBundlesDir = File(dropPkgDir, "files/Bundles")
            val freedBytes = measureDirBytes(dropBundlesDir)

            if (!deleteRecursivelyForce(dropBundlesDir)) {
                return resultJson(
                    false,
                    SwitchResult.CODE_ERROR,
                    "清理${drop.shortName}重复 Bundles 失败，请重试或检查权限。",
                )
            }
            runCatching { deleteRecursivelyForce(File(dropPkgDir, "files/HGGameUpdate")) }
            runCatching { deleteRecursivelyForce(File(dropPkgDir, "files/Cookies")) }
            runCatching { File(dropPkgDir, "files/Library").delete() }

            val elapsed = System.currentTimeMillis() - startTime
            resultJson(
                ok = true,
                code = SwitchResult.CODE_OK,
                message = "已保留${keep.shortName}资源并清理${drop.shortName}重复资源",
                elapsedMs = elapsed,
                partialJunkBytes = freedBytes,
            )
        } catch (t: Throwable) {
            Log.e("ArkSwitch", "deduplicateResourcesJson failed", t)
            resultJson(false, SwitchResult.CODE_ERROR, "清理失败: ${t.message}")
        }
    }

    private fun inspectPackage(target: ServerTarget, includeDiskUsage: Boolean): JSONObject {
        val pkgDir = File(ServerTarget.ANDROID_DATA_ROOT, target.packageName)
        val filesDir = File(pkgDir, "files")
        val bundlesDir = File(filesDir, "Bundles")
        val persistentList = File(bundlesDir, "persistent_res_list.json")

        val dirExists = pkgDir.isDirectory
        val bundlesExists = bundlesDir.isDirectory
        val persistentBytes = if (persistentList.isFile) persistentList.length() else 0L
        val subdirCount = if (bundlesExists) {
            bundlesDir.listFiles()?.count { it.isDirectory } ?: 0
        } else {
            0
        }
        val bundlesBytes = if (includeDiskUsage && bundlesExists) {
            measureDirBytes(bundlesDir)
        } else {
            -1L
        }

        val isFull = bundlesExists && (
            persistentBytes >= FULL_PERSISTENT_LIST_MIN_BYTES ||
                subdirCount >= FULL_SUBDIR_MIN_COUNT ||
                bundlesBytes >= FULL_BUNDLES_MIN_BYTES
            )

        val suspended = if (includeDiskUsage) {
            isPackageSuspended(target.packageName)
        } else {
            false
        }

        return JSONObject().apply {
            put("dirExists", dirExists)
            put("bundlesExists", bundlesExists)
            put("bundlesBytes", bundlesBytes)
            put("persistentListBytes", persistentBytes)
            put("subdirCount", subdirCount)
            put("isFull", isFull)
            put("hasPartialJunk", false)
            put("il2cppExists", File(filesDir, "il2cpp").isDirectory)
            put("il2cppOfficialExists", File(filesDir, "il2cpp_official").isDirectory)
            put("il2cppBilibiliExists", File(filesDir, "il2cpp_bilibili").isDirectory)
            put("suspended", suspended)
        }
    }

    private data class NormalizeStats(
        var filesFixed: Int = 0,
        var dirsFixed: Int = 0,
    )

    private fun normalizeSharedData(
        pkgDir: File,
        stats: NormalizeStats,
        callback: IProgressCallback?,
    ) {
        val filesDir = File(pkgDir, "files")
        val cacheDir = File(pkgDir, "cache")

        // Step A: Scan all children under files/ and cache/ (excluding UnityShaderCache) for anything missing o+rw / o+rwx
        report(callback, "正在扫描新增热更与运行目录...", 0, 0)
        val dirsNeedingFix = ArrayList<File>()
        val filesNeedingFix = ArrayList<File>()
        val copyableSpecialDirs = ArrayList<File>()

        collectTopLevelSharedRoot(filesDir, skipPrefixes = emptySet(), dirsNeedingFix, filesNeedingFix, copyableSpecialDirs)
        // Never touch cache/UnityShaderCache* (drwxr-s--- / mixed projid on F2FS; Unity handles shader cache natively)
        collectTopLevelSharedRoot(cacheDir, skipPrefixes = setOf("UnityShaderCache"), dirsNeedingFix, filesNeedingFix, copyableSpecialDirs)

        // Handle drwxr-s--- (non-group-writable) native dirs such as il2cpp first
        for (specialDir in copyableSpecialDirs) {
            runCatching { ensureSharedCopyableDir(specialDir, stats) }
                .onFailure { Log.w("ArkSwitch", "ensureSharedCopyableDir failed for ${specialDir.path}", it) }
        }

        val totalWork = dirsNeedingFix.size + filesNeedingFix.size
        if (totalWork == 0) {
            return
        }

        // Step B: Fix directories top-down (shallowest first) so parent dirs are writable
        dirsNeedingFix.sortBy { it.path.count { ch -> ch == '/' } }
        var done = 0
        for (dir in dirsNeedingFix) {
            done++
            if (done == 1 || done % 20 == 0 || done == totalWork) {
                report(callback, "正在同步目录权限 ($done/$totalWork)...", done, totalWork)
            }
            if (fixDirectoryPermission(dir, stats)) {
                stats.dirsFixed++
            }
        }

        // Step C: Fix files (chmod first; if EPERM because app-owned, stream-copy + chmod 666 + atomic rename)
        val buffer = ByteArray(256 * 1024)
        for (file in filesNeedingFix) {
            done++
            if (done == 1 || done % 25 == 0 || done == totalWork) {
                val label = if (totalWork > 200) {
                    "首次初始化共享权限 ($done/$totalWork)..."
                } else {
                    "正在同步增量热更权限 ($done/$totalWork)..."
                }
                report(callback, label, done, totalWork)
            }
            if (fixFilePermission(file, buffer)) {
                stats.filesFixed++
            }
        }
    }

    private fun collectTopLevelSharedRoot(
        rootDir: File,
        skipPrefixes: Set<String>,
        dirsOut: MutableList<File>,
        filesOut: MutableList<File>,
        copyableSpecialDirsOut: MutableList<File>,
    ) {
        if (!rootDir.isDirectory) return
        // Best-effort chmod root itself if shell-owned; never delete/recreate system-managed files/ or cache/ roots
        runCatching {
            val st = Os.lstat(rootDir.path)
            if ((st.st_mode and MASK_OTHER_RWX) != MASK_OTHER_RWX) {
                Os.chmod(rootDir.path, (st.st_mode and MASK_PERMS) or MASK_OTHER_RWX)
            }
        }
        val children = rootDir.listFiles() ?: return
        // First pass: self-heal any temp dir left by an interrupted previous run before scanning
        for (child in children) {
            val name = child.name
            if (name.endsWith(".__ak_dir_tmp") || name.endsWith(".__ak_shared")) {
                recoverInterruptedDirTemp(child)
            }
        }
        val refreshedChildren = rootDir.listFiles() ?: return
        for (child in refreshedChildren) {
            val name = child.name
            if (isInternalBackupName(name) || skipPrefixes.any { name.startsWith(it) }) continue
            if (name.endsWith(".__ak_tmp")) {
                if (child.isFile) runCatching { child.delete() }
                continue
            }
            if (name.endsWith(".__ak_dir_tmp") || name.endsWith(".__ak_shared")) {
                continue
            }
            if (child.isDirectory) {
                val isSpecialNonWritable = (name == "il2cpp") ||
                    (name != "Bundles" && needsDirNormalize(child) && !isGroupWritable(child))
                if (isSpecialNonWritable) {
                    copyableSpecialDirsOut.add(child)
                } else {
                    // Always attempt normalizing Bundles root too (O(1) chmod or O(1) child rename when projid matches;
                    // safely rolls back and skips without copying 18 GB if F2FS projid currently differs).
                    collectNeedingNormalize(child, includeRoot = true, dirsOut, filesOut)
                }
            } else if (child.isFile) {
                if (needsFileNormalize(child)) {
                    filesOut.add(child)
                }
            }
        }
    }

    private fun collectNeedingNormalize(
        dir: File,
        includeRoot: Boolean,
        dirsOut: MutableList<File>,
        filesOut: MutableList<File>,
    ) {
        if (includeRoot && needsDirNormalize(dir)) {
            dirsOut.add(dir)
        }
        val initialChildren = dir.listFiles() ?: return
        // First pass: self-heal any temp dir left by an interrupted previous run
        var hadTempDir = false
        for (child in initialChildren) {
            val name = child.name
            if (name.endsWith(".__ak_dir_tmp") || name.endsWith(".__ak_shared")) {
                hadTempDir = true
                recoverInterruptedDirTemp(child)
            }
        }
        val children = if (hadTempDir) (dir.listFiles() ?: return) else initialChildren
        for (child in children) {
            val name = child.name
            if (isInternalBackupName(name)) continue
            if (name.endsWith(".__ak_tmp")) {
                if (child.isFile) runCatching { child.delete() }
                continue
            }
            if (name.endsWith(".__ak_dir_tmp") || name.endsWith(".__ak_shared")) {
                continue
            }
            if (child.isDirectory) {
                if (needsDirNormalize(child)) {
                    dirsOut.add(child)
                }
                collectNeedingNormalize(child, includeRoot = false, dirsOut, filesOut)
            } else if (child.isFile) {
                if (needsFileNormalize(child)) {
                    filesOut.add(child)
                }
            }
        }
    }

    private fun isInternalBackupName(name: String): Boolean {
        return name.startsWith(".") && (name.startsWith(".ak_") || name.contains("_orig_"))
    }

    private fun clearSmallTransientDir(dir: File) {
        if (!dir.isDirectory) return
        val bytes = measureDirBytes(dir)
        // Safety guard: only clear when small (HGGameUpdate is normally ~15 KB of task indexes)
        if (bytes in 0L..(64L * 1024L * 1024L)) {
            if (!deleteRecursivelyForce(dir)) {
                val aside = File(ServerTarget.ANDROID_DATA_ROOT, ".ak_orig_${dir.name}_${System.currentTimeMillis()}")
                runCatching { Os.rename(dir.path, aside.path) }
                runCatching { deleteRecursivelyForce(aside) }
            }
        }
    }

    private fun recoverInterruptedDirTemp(tmpDir: File) {
        if (!tmpDir.isDirectory) return
        val parent = tmpDir.parentFile ?: return
        val name = tmpDir.name
        val isDirTmp = name.endsWith(".__ak_dir_tmp")
        val isSharedTmp = name.endsWith(".__ak_shared")
        if (!isDirTmp && !isSharedTmp) return

        val origName = if (isDirTmp) {
            name.removeSuffix(".__ak_dir_tmp")
        } else {
            name.removeSuffix(".__ak_shared")
        }
        if (origName.isEmpty()) return
        val origDir = File(parent, origName)

        if (isSharedTmp) {
            // .__ak_shared is a clone; if origDir exists, safe to remove incomplete clone, else promote it
            if (!origDir.exists()) {
                runCatching { Os.rename(tmpDir.path, origDir.path) }
            } else {
                runCatching { deleteRecursivelyForce(tmpDir) }
            }
            return
        }

        // .__ak_dir_tmp holds moved children from origDir; NEVER delete non-empty .__ak_dir_tmp!
        if (!origDir.exists()) {
            runCatching { Os.rename(tmpDir.path, origDir.path) }
            return
        }
        if (origDir.isDirectory) {
            val stranded = tmpDir.listFiles() ?: emptyArray()
            for (item in stranded) {
                val dst = File(origDir, item.name)
                if (!dst.exists()) {
                    runCatching { Os.rename(item.path, dst.path) }
                }
            }
            if (tmpDir.listFiles()?.isEmpty() == true) {
                runCatching { tmpDir.delete() }
            }
        }
    }

    private fun needsDirNormalize(dir: File): Boolean {
        val st = runCatching { Os.lstat(dir.path) }.getOrNull() ?: return false
        return (st.st_mode and MASK_OTHER_RWX) != MASK_OTHER_RWX || (st.st_mode and MASK_STICKY) != 0
    }

    private fun isGroupWritable(dir: File): Boolean {
        val st = runCatching { Os.lstat(dir.path) }.getOrNull() ?: return true
        return (st.st_mode and MASK_GROUP_WRITE) != 0
    }

    private fun needsFileNormalize(file: File): Boolean {
        val st = runCatching { Os.lstat(file.path) }.getOrNull() ?: return false
        return (st.st_mode and MASK_OTHER_RW) != MASK_OTHER_RW
    }

    private fun fixDirectoryPermission(dir: File, stats: NormalizeStats): Boolean {
        if (!dir.isDirectory) return false
        val st = runCatching { Os.lstat(dir.path) }.getOrNull() ?: return false
        if ((st.st_mode and MASK_OTHER_RWX) == MASK_OTHER_RWX && (st.st_mode and MASK_STICKY) == 0) return false

        // Fast path: owned by shell -> direct chmod (ensure o+rwx and clear sticky bit)
        val targetMode = ((st.st_mode and MASK_PERMS) and MASK_STICKY.inv()) or MASK_OTHER_RWX
        val chmodOk = runCatching {
            Os.chmod(dir.path, targetMode)
            true
        }.getOrDefault(false)
        if (chmodOk) return true

        // App-owned directory missing group-write (drwxr-s---): cannot unlink children in place; clone small dir safely
        if ((st.st_mode and MASK_GROUP_WRITE) == 0) {
            if (dir.name == "Bundles") {
                Log.w("ArkSwitch", "Skip cloning large Bundles root missing group-write")
                return false
            }
            return runCatching {
                ensureSharedCopyableDir(dir, stats)
                true
            }.getOrElse {
                Log.w("ArkSwitch", "Fallback ensureSharedCopyableDir failed for ${dir.path}", it)
                false
            }
        }

        // App-owned group-writable directory: recreate as shell-owned 2777 and O(1) move children inside same package
        val parent = dir.parentFile ?: return false
        val tmpDir = File(parent, "${dir.name}.__ak_dir_tmp")
        if (tmpDir.exists()) {
            if (tmpDir.isDirectory && (tmpDir.listFiles()?.isNotEmpty() == true)) {
                Log.w("ArkSwitch", "Refusing to overwrite non-empty temp dir ${tmpDir.path}")
                return false
            }
            deleteRecursivelyForce(tmpDir)
        }
        if (!tmpDir.mkdir()) return false
        Os.chmod(tmpDir.path, MODE_DIR_ALL_RWX)

        val children = dir.listFiles() ?: emptyArray()
        val movedNames = ArrayList<String>(children.size)
        try {
            for (child in children) {
                Os.rename(child.path, File(tmpDir, child.name).path)
                movedNames.add(child.name)
            }
        } catch (t: Throwable) {
            // Transactional rollback: restore every moved child back into dir before handling error
            for (name in movedNames) {
                runCatching { Os.rename(File(tmpDir, name).path, File(dir, name).path) }
            }
            if (tmpDir.listFiles()?.isEmpty() == true) {
                runCatching { tmpDir.delete() }
            }
            // On F2FS with FS_XFLAG_PROJINHERIT, renaming children across differing projids throws EXDEV.
            // Never deep-copy the multi-GB Bundles root; for all other small dirs (including top-level
            // files/HGGameUpdate, files/Download, files/res_cache, cache/web-font, and deeper small dirs),
            // fall back to copy-swap so they are converted to shell-owned 2777 with unified projid.
            val isExdev = (t is android.system.ErrnoException && t.errno == android.system.OsConstants.EXDEV)
            if (isExdev) {
                if (dir.name == "Bundles") {
                    Log.w("ArkSwitch", "Bundles root rebuild skipped on EXDEV after rollback for ${dir.path}")
                    return false
                }
                val dirBytes = measureDirBytes(dir)
                if (dirBytes < 0L || dirBytes > MAX_COPY_FALLBACK_BYTES) {
                    Log.w("ArkSwitch", "Skip copy-swap on EXDEV for oversized dir ${dir.path} (bytes=$dirBytes)")
                    return false
                }
                Log.w("ArkSwitch", "Falling back to copy-swap on EXDEV for ${dir.path}")
                return runCatching {
                    ensureSharedCopyableDir(dir, stats)
                    true
                }.getOrElse {
                    Log.w("ArkSwitch", "Copy-swap fallback failed for ${dir.path}", it)
                    false
                }
            }
            throw t
        }
        if (!dir.delete()) {
            // Roll back children if original dir could not be removed
            for (name in movedNames) {
                runCatching { Os.rename(File(tmpDir, name).path, File(dir, name).path) }
            }
            if (tmpDir.listFiles()?.isEmpty() == true) {
                runCatching { tmpDir.delete() }
            }
            return false
        }
        Os.rename(tmpDir.path, dir.path)
        return true
    }

    private fun fixFilePermission(file: File, buffer: ByteArray): Boolean {
        if (!file.isFile) return false
        val st = runCatching { Os.lstat(file.path) }.getOrNull() ?: return false
        if ((st.st_mode and MASK_OTHER_RW) == MASK_OTHER_RW) return false

        // Fast path: owned by shell -> direct chmod
        val targetMode = (st.st_mode and MASK_PERMS) or MASK_OTHER_RW
        val chmodOk = runCatching {
            Os.chmod(file.path, targetMode)
            true
        }.getOrDefault(false)
        if (chmodOk) return true

        // App-owned file: copy to shell-owned temp file, verify byte count, chmod 0666, atomic rename over original
        val parent = file.parentFile ?: return false
        val tmpFile = File(parent, "${file.name}.__ak_tmp")
        val origMtime = file.lastModified()
        val expectedSize = file.length()
        try {
            var copiedBytes = 0L
            FileInputStream(file).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    output.flush()
                }
            }
            if (copiedBytes != expectedSize || tmpFile.length() != expectedSize) {
                throw java.io.IOException("Copy size mismatch for ${file.name}: expected=$expectedSize copied=$copiedBytes")
            }
            Os.chmod(tmpFile.path, MODE_FILE_ALL_RW)
            if (origMtime > 0L) {
                tmpFile.setLastModified(origMtime)
            }
            Os.rename(tmpFile.path, file.path)
            return true
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private fun ensureSharedCopyableDir(dir: File, stats: NormalizeStats) {
        if (!dir.isDirectory) return
        val dirs = ArrayList<File>()
        val files = ArrayList<File>()
        collectNeedingNormalize(dir, includeRoot = false, dirs, files)
        if (!needsDirNormalize(dir) && dirs.isEmpty() && files.isEmpty()) {
            return
        }
        // Try in-place chmod first (instant if already shell-owned)
        var allChmodOk = true
        for (d in dirs) {
            val st = runCatching { Os.lstat(d.path) }.getOrNull() ?: continue
            val ok = runCatching {
                Os.chmod(d.path, (st.st_mode and MASK_PERMS) or MASK_OTHER_RWX)
                true
            }.getOrDefault(false)
            if (ok) stats.dirsFixed++ else allChmodOk = false
        }
        for (f in files) {
            val st = runCatching { Os.lstat(f.path) }.getOrNull() ?: continue
            val ok = runCatching {
                Os.chmod(f.path, (st.st_mode and MASK_PERMS) or MASK_OTHER_RW)
                true
            }.getOrDefault(false)
            if (ok) stats.filesFixed++ else allChmodOk = false
        }
        if (allChmodOk && (!needsDirNormalize(dir) || runCatching {
                val st = Os.lstat(dir.path)
                Os.chmod(dir.path, (st.st_mode and MASK_PERMS) or MASK_OTHER_RWX)
                true
            }.getOrDefault(false))
        ) {
            return
        }

        // App-owned drwxr-s--- dir (e.g. fresh il2cpp / UnityShaderCache): clone as shell-owned 2777/0666 and swap
        val parent = dir.parentFile ?: return
        val sharedTmp = File(parent, "${dir.name}.__ak_shared")
        deleteRecursivelyForce(sharedTmp)
        val buffer = ByteArray(256 * 1024)
        try {
            copyDirWithWorldPerms(dir, sharedTmp, buffer)
        } catch (t: Throwable) {
            runCatching { deleteRecursivelyForce(sharedTmp) }
            throw t
        }

        val oldAside = File(parent, ".${dir.name}_orig_${System.currentTimeMillis()}")
        runCatching {
            Os.rename(dir.path, oldAside.path)
        }.onFailure {
            // If projid differs from parent, move aside out to Android/data parent (always O(1))
            val fallbackAside = File(ServerTarget.ANDROID_DATA_ROOT, ".ak_orig_${dir.name}_${System.currentTimeMillis()}")
            Os.rename(dir.path, fallbackAside.path)
            runCatching { deleteRecursivelyForce(fallbackAside) }
        }
        Os.rename(sharedTmp.path, dir.path)
        runCatching { deleteRecursivelyForce(oldAside) }
        stats.dirsFixed++
    }

    private fun copyDirWithWorldPerms(src: File, dst: File, buffer: ByteArray) {
        if (!dst.exists()) {
            dst.mkdirs()
        }
        runCatching { Os.chmod(dst.path, MODE_DIR_ALL_RWX) }
        val children = src.listFiles() ?: return
        for (child in children) {
            val outChild = File(dst, child.name)
            if (child.isDirectory) {
                copyDirWithWorldPerms(child, outChild, buffer)
            } else if (child.isFile) {
                val expectedSize = child.length()
                var copiedBytes = 0L
                FileInputStream(child).use { input ->
                    FileOutputStream(outChild).use { output ->
                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            copiedBytes += n
                        }
                        output.flush()
                    }
                }
                if (copiedBytes != expectedSize || outChild.length() != expectedSize) {
                    throw java.io.IOException("Copy size mismatch for ${child.name}: expected=$expectedSize copied=$copiedBytes")
                }
                runCatching { Os.chmod(outChild.path, MODE_FILE_ALL_RW) }
                val mt = child.lastModified()
                if (mt > 0L) outChild.setLastModified(mt)
            }
        }
    }

    private fun deleteRecursivelyForce(target: File): Boolean {
        if (!target.exists()) return true
        if (target.isDirectory) {
            target.listFiles()?.forEach { child ->
                deleteRecursivelyForce(child)
            }
        }
        return target.delete()
    }

    private fun measureDirBytes(dir: File): Long {
        val res = runCommand("/system/bin/du", "-sk", dir.path)
        if (res.exitCode == 0) {
            val kb = res.output.trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull()
            if (kb != null) return kb * 1024L
        }
        return -1L
    }

    private fun isPackageSuspended(packageName: String): Boolean {
        val res = runCommand("/system/bin/dumpsys", "package", packageName)
        if (res.exitCode != 0) return false
        return res.output.contains("suspended=true")
    }

    private data class CmdResult(val exitCode: Int, val output: String)

    private fun runCommand(vararg args: String): CmdResult {
        return try {
            val proc = ProcessBuilder(*args)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()
            CmdResult(code, out)
        } catch (t: Throwable) {
            CmdResult(-1, t.message ?: "exec error")
        }
    }

    private fun report(callback: IProgressCallback?, stage: String, done: Int, total: Int) {
        if (callback == null) return
        runCatching { callback.onProgress(stage, done, total) }
    }

    private fun resultJson(
        ok: Boolean,
        code: String,
        message: String,
        elapsedMs: Long = 0L,
        normalizedFiles: Int = 0,
        normalizedDirs: Int = 0,
        alreadyActive: Boolean = false,
        partialJunkBytes: Long = 0L,
    ): String = JSONObject().apply {
        put("ok", ok)
        put("code", code)
        put("message", message)
        put("elapsedMs", elapsedMs)
        put("normalizedFiles", normalizedFiles)
        put("normalizedDirs", normalizedDirs)
        put("alreadyActive", alreadyActive)
        put("partialJunkBytes", partialJunkBytes)
    }.toString()
}
