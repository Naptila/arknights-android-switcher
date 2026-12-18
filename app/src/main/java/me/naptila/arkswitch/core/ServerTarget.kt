package me.naptila.arkswitch.core

enum class ServerTarget(
    val id: String,
    val displayName: String,
    val shortName: String,
    val packageName: String,
) {
    OFFICIAL(
        id = "official",
        displayName = "明日方舟 官服",
        shortName = "官服",
        packageName = "com.hypergryph.arknights",
    ),
    BILIBILI(
        id = "bilibili",
        displayName = "明日方舟 B服",
        shortName = "B服",
        packageName = "com.hypergryph.arknights.bilibili",
    );

    fun opposite(): ServerTarget = when (this) {
        OFFICIAL -> BILIBILI
        BILIBILI -> OFFICIAL
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val ANDROID_DATA_ROOT = "/storage/emulated/0/Android/data"
        const val SWAP_TEMP_DIR_NAME = "com.hypergryph.arknights._ak_swap"

        fun fromId(id: String?): ServerTarget? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}
