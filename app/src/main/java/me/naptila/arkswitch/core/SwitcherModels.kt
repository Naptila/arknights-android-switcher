package me.naptila.arkswitch.core

import org.json.JSONObject

data class PackageDataStatus(
    val dirExists: Boolean = false,
    val bundlesExists: Boolean = false,
    val bundlesBytes: Long = -1L,
    val persistentListBytes: Long = 0L,
    val subdirCount: Int = 0,
    val isFull: Boolean = false,
    val hasPartialJunk: Boolean = false,
    val il2cppExists: Boolean = false,
    val il2cppOfficialExists: Boolean = false,
    val il2cppBilibiliExists: Boolean = false,
    val suspended: Boolean = false,
)

enum class ActiveResourceState(val wireValue: String) {
    OFFICIAL("official"),
    BILIBILI("bilibili"),
    BOTH_FULL("both_full"),
    NEITHER("neither"),
    SWAP_RESIDUE("swap_residue");

    companion object {
        fun fromWire(value: String?): ActiveResourceState =
            entries.firstOrNull { it.wireValue == value } ?: NEITHER
    }
}

data class SwitcherState(
    val serviceUid: Int = -1,
    val official: PackageDataStatus = PackageDataStatus(),
    val bilibili: PackageDataStatus = PackageDataStatus(),
    val swapResidueExists: Boolean = false,
    val active: ActiveResourceState = ActiveResourceState.NEITHER,
) {
    fun statusOf(target: ServerTarget): PackageDataStatus = when (target) {
        ServerTarget.OFFICIAL -> official
        ServerTarget.BILIBILI -> bilibili
    }

    companion object {
        fun fromJson(raw: String): SwitcherState {
            val root = JSONObject(raw)
            return SwitcherState(
                serviceUid = root.optInt("uid", -1),
                official = parsePkg(root.optJSONObject("official")),
                bilibili = parsePkg(root.optJSONObject("bilibili")),
                swapResidueExists = root.optBoolean("swapResidueExists", false),
                active = ActiveResourceState.fromWire(root.optString("active", "neither")),
            )
        }

        private fun parsePkg(obj: JSONObject?): PackageDataStatus {
            if (obj == null) return PackageDataStatus()
            return PackageDataStatus(
                dirExists = obj.optBoolean("dirExists", false),
                bundlesExists = obj.optBoolean("bundlesExists", false),
                bundlesBytes = obj.optLong("bundlesBytes", -1L),
                persistentListBytes = obj.optLong("persistentListBytes", 0L),
                subdirCount = obj.optInt("subdirCount", 0),
                isFull = obj.optBoolean("isFull", false),
                hasPartialJunk = obj.optBoolean("hasPartialJunk", false),
                il2cppExists = obj.optBoolean("il2cppExists", false),
                il2cppOfficialExists = obj.optBoolean("il2cppOfficialExists", false),
                il2cppBilibiliExists = obj.optBoolean("il2cppBilibiliExists", false),
                suspended = obj.optBoolean("suspended", false),
            )
        }
    }
}

data class SwitchResult(
    val ok: Boolean,
    val code: String,
    val message: String,
    val elapsedMs: Long = 0L,
    val normalizedFiles: Int = 0,
    val normalizedDirs: Int = 0,
    val alreadyActive: Boolean = false,
    val partialJunkBytes: Long = 0L,
) {
    companion object {
        const val CODE_OK = "OK"
        const val CODE_ALREADY_ACTIVE = "ALREADY_ACTIVE"
        const val CODE_NEED_CONFIRM_CLEAN_JUNK = "NEED_CONFIRM_CLEAN_JUNK"
        const val CODE_BOTH_FULL = "BOTH_FULL"
        const val CODE_NEITHER_READY = "NEITHER_READY"
        const val CODE_SWAP_RESIDUE = "SWAP_RESIDUE"
        const val CODE_ERROR = "ERROR"

        fun fromJson(raw: String): SwitchResult {
            val obj = JSONObject(raw)
            return SwitchResult(
                ok = obj.optBoolean("ok", false),
                code = obj.optString("code", CODE_ERROR),
                message = obj.optString("message", ""),
                elapsedMs = obj.optLong("elapsedMs", 0L),
                normalizedFiles = obj.optInt("normalizedFiles", 0),
                normalizedDirs = obj.optInt("normalizedDirs", 0),
                alreadyActive = obj.optBoolean("alreadyActive", false),
                partialJunkBytes = obj.optLong("partialJunkBytes", 0L),
            )
        }
    }
}

data class InstalledAppInfo(
    val installed: Boolean = false,
    val versionName: String = "",
    val versionCode: Long = 0L,
)

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "--"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format("%.2f GB", bytes / gb)
        bytes >= mb -> String.format("%.1f MB", bytes / mb)
        bytes >= kb -> String.format("%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}
