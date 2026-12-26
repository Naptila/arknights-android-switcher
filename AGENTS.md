# AGENTS.md

Guidelines for AI coding agents working on `arknights-android-switcher` (**方舟双服助手**).

## Project Overview

`arknights-android-switcher` is a non-root Android utility (**Kotlin + Jetpack Compose, Material 3**) that allows unmodified official Arknights Android clients — **Official** (`com.hypergryph.arknights`) and **Bilibili** (`com.hypergryph.arknights.bilibili`) — to share a single ~18 GB hot-update resource pack via **Shizuku** (`uid=2000`), without repacking APKs or triggering anti-cheat.

- **Display Name**: `方舟双服助手` (shortcut labels: `方舟官服` / `方舟B服`)
- **Application ID / Namespace**: `me.naptila.arkswitch`
- **SDK**: `minSdk = 28`, `compileSdk = 37`, `targetSdk = 37`
- **Toolchain**: AGP `9.5.1`, Gradle `9.6.0` (Daemon JVM `25`), Kotlin `2.2.10`, Compose BOM `2026.02.01`, Shizuku `13.1.5` (`dev.rikka.shizuku:api` + `provider`)
- **Tests**: Unit and instrumented test suites are intentionally omitted. Do not add `app/src/test`, `app/src/androidTest`, or test dependencies unless explicitly requested.
- **Icon Policy**: Do not add `material-icons-extended` (bloats APK size); use lightweight custom vector drawables in `app/src/main/res/drawable/`.

## Source Layout

- `gradle.properties` - Holds `app.version` as the single source of truth for the semantic version.
- `CHANGELOG.md` - Per-version release history (`## vX.Y.Z` sections), automatically parsed by `.github/workflows/release.yml` as GitHub Release notes.
- `.github/workflows/release.yml` - Tag-triggered (`*`) Release APK build + `.sha256` + GitHub Release publishing (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` optional secrets).
- `docs/icon.svg` - Rounded squircle SVG icon displayed in `README.md`.
- `app/src/main/aidl/me/naptila/arkswitch/`
  - `ISwitcherService.aidl` - Shizuku `UserService` IPC interface (`inspectStateJson`, `switchServerJson`, `recoverSwapResidueJson`, `setSuspendStateJson`, `deduplicateResourcesJson`, plus Shizuku standard `destroy() = 16777114`).
  - `IProgressCallback.aidl` - `oneway` progress callback for first-time initialization and incremental hot-update permission sync.
- `app/src/main/java/me/naptila/arkswitch/`
  - `MainActivity.kt` - Thin lifecycle shell managing Shizuku binder/permission listeners, `AppPrefs`, action dispatchers (`handleServerAction`, `handleDeduplicate`, `handleRecoverResidue`, `handleSuspendCurrentInactive`, `handleUnsuspendAll`), and wiring `MainScreen` + modal dialogs.
  - `ShortcutLaunchActivity.kt` - Translucent, recents-excluded launcher activity for pinned & static desktop shortcuts (`ACTION_LAUNCH_SERVER`, extra `server = official|bilibili`). Launches directly without Shizuku if `lastKnownActive == target`; delays overlay by 160 ms so fast switches appear seamless.
  - `core/`
    - `ServerTarget.kt` - `OFFICIAL` / `BILIBILI` metadata, package constants, `ANDROID_DATA_ROOT`, `SWAP_TEMP_DIR_NAME` (`com.hypergryph.arknights._ak_swap`).
    - `SwitcherModels.kt` - `PackageDataStatus`, `ActiveResourceState`, `SwitcherState`, `SwitchResult`, `InstalledAppInfo`, and `formatBytes`.
    - `ShizukuSwitcherClient.kt` - Singleton binding `SwitcherUserService` via `Shizuku.bindUserService` with mutex-guarded `ServiceConnection`, package version queries, and app launch helpers.
    - `ShortcutHelper.kt` - Pinned desktop shortcut creation (`ShortcutManagerCompat.requestPinShortcut`) rendering the real installed game icon with a `官` / `B` corner badge.
    - `AppPrefs.kt` - Typed `SharedPreferences` wrapper (`suspend_inactive`, `auto_launch`, `last_active`).
  - `service/`
    - `SwitcherUserService.kt` - `@Keep` Shizuku `UserService` (`uid=2000`, `gid=1078(ext_data_rw)`) performing state inspection, incremental permission normalization, atomic 3-way top-level directory swap, crash residue recovery, `pm suspend`/`unsuspend`, and safe deduplication.
  - `ui/`
    - `MainScreen.kt` - Main Compose scaffold, `AmbientBackdrop`, layout composition, and disclaimer footer.
    - `ShortcutOverlay.kt` - `ShortcutUiMode` and translucent floating card for shortcut switch progress, Shizuku prompts, junk confirmation, and errors.
    - `components/`
      - `HeaderCard.kt` - `HeroHeaderCard` (app logo, storage summary, refresh button, real-icon Shizuku status strip) and `SwitchBridgeDivider`.
      - `ServerCard.kt` - Official / Bilibili cards with real installed game icons, brand icon chips (`ic_brand_official` / `ic_brand_bilibili`), status pills, and launch / switch-only / pin-shortcut actions.
      - `SettingsAndBanners.kt` - `SettingsCard`, `BusyProgressCard`, `BothFullDeduplicateCard`, `SwapResidueRecoveryCard`, and `AlertBanner`.
      - `MainDialogs.kt` - `DeduplicateConfirmDialog` and `CleanJunkConfirmDialog`.
      - `AppIconLoader.kt` - Asynchronous `PackageManager.getApplicationIcon` -> `ImageBitmap` loader (`rememberAppIconBitmap`).
    - `theme/Theme.kt` - Dawn Mist (light) & Starlight Night (dark) Material 3 palette with Official cyan and Bilibili pink brand tokens.

## Android / F2FS / Shizuku Invariants (Do Not Break)

1. **Top-Level 3-Way Rename Only (`O(1)` ~30 ms)**:
   - On Android 11–16 F2FS with `FS_XFLAG_PROJINHERIT`, each `/storage/emulated/0/Android/data/<pkg>` carries a distinct per-app `projid`. Renaming a subdirectory (e.g., `files/Bundles`) directly across two package directories fails with `EXDEV` (cross-device link).
   - Renaming the **package directories themselves** inside `/storage/emulated/0/Android/data/` (whose parent has `projid = 0`) succeeds atomically via `Os.rename` with preserved inodes and zero disk writes:
     `srcPkg -> com.hypergryph.arknights._ak_swap`, `dstPkg -> srcPkg`, `_ak_swap -> dstPkg` (with automatic rollback on partial failure).
2. **POSIX World Permissions (`0666` / `2777`) on Shared Data**:
   - Arknights app processes only hold `gids=[3003]` (not `1078 ext_data_rw`). On app launch, Android only auto-chowns the top 2 directory levels (`<pkg>/`, `files/`, and direct children of `files/`), leaving deeper files unreadable (`EACCES`) if owned by the other app UID or `shell` with mode `0660`.
   - Before swapping, `normalizeSharedData` clears tiny transient `files/HGGameUpdate` task state (`<= 64 MB`) and recursively scans **all** subdirectories and files under `files/` (including `Bundles/` root itself, `Bundles` children, `BattleLog`, `res_cache`, `HGDownload`, `Download`, `Cookies`, `Library`, etc.) and `cache/` (explicitly skipping `UnityShaderCache*`) for entries lacking `o+rw` (`0x0006`) / `o+rwx` (`0x0007`) or carrying sticky bit (`0x0200`).
   - For `shell`-owned entries, `Os.chmod` succeeds instantly. For app-owned entries (`EPERM`), files are atomically stream-copied to `*.__ak_tmp` with byte-size verification -> `Os.chmod(0x1B6)` -> `Os.rename` (needing only single-file free space), and group-writable directories are recreated as `shell`-owned `0x5FF` (`2777`) with O(1) same-package child `Os.rename`, transactional rollback on failure (`EXDEV` on `Bundles` root skips safely without copying 18 GB; all other small dirs `<= 256 MB` fall back to `ensureSharedCopyableDir` with per-file byte-size verification), and self-healing `.__ak_dir_tmp` recovery on interrupted runs (never delete non-empty `.__ak_dir_tmp`).
   - This makes both one-time first initialization and ongoing incremental hot-update sync work automatically while normal switches scan 0 changed files.
3. **`files/il2cpp` Sharing & Do Not Touch `cache/UnityShaderCache`**:
   - Both `files/il2cpp/Metadata/global-metadata.dat` and `files/il2cpp/unity.ver` are byte-for-byte identical between Official and Bilibili Android APKs of the same version. Converting `files/il2cpp` once to `shell`-owned `2777`/`0666` lets both clients share it directly without re-extraction.
   - Never attempt to rename or normalize `cache/UnityShaderCache`: Unity creates it as `drwxr-s---` (no group write), and when its `projid` differs from `cache/`, neither in-place rename (`EXDEV`) nor moving out to another parent (`EACCES` updating `..`) is permitted by `uid=2000`. Unity handles shader cache gracefully without touching it.
4. **Placeholder Cleanup**:
   - During a switch, best-effort normalize `dstPkgDir/files/il2cpp` and delete tiny stale placeholder metadata (`HGGameUpdate`, `Cookies`, `BattleLog`, `res_cache`, `Library`) inside `dstPkgDir` (wrapped in `runCatching` so placeholder cleanup can never abort a switch). This prevents misleading Unity "insufficient storage" or "resource loading error" dialogs if the user opens the inactive client.
5. **Explicit `ShizukuProvider` Declaration**:
   - `AndroidManifest.xml` MUST explicitly declare `<provider android:name="rikka.shizuku.ShizukuProvider" android:authorities="${applicationId}.shizuku" android:enabled="true" android:exported="true" android:multiprocess="false" android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />` and `<queries>` for both game packages + `moe.shizuku.privileged.api`. `dev.rikka.shizuku:provider:13.1.5` does not auto-merge this entry.
6. **Desktop Shortcut Labels (OriginOS / OEM Launchers)**:
   - OEM launchers (e.g., vivo OriginOS) display `longLabel` instead of `shortLabel` for pinned shortcuts. Always keep `shortLabel` and `longLabel` identical and concise (`方舟官服` / `方舟B服`).
7. **Safety & UI Interaction Rules**:
   - `BOTH_FULL` (`offFull && biliFull`): Never auto-delete on switch. Only delete via explicit `deduplicateResourcesJson(keep)` after user confirmation dialog, and re-verify inside `SwitcherUserService` that `keep` has full resources before deleting `drop/files/Bundles`.
   - `autoLaunch == false`: Tapping the primary button on the **already-active** server card (`启动官服` / `启动B服`) must still pass `launchAfter = true` and launch the game.
   - `suspendInactive` toggle: Toggling ON must immediately suspend the currently inactive server; toggling OFF must immediately unsuspend both servers.
   - Keep UI copy free of internal filesystem jargon (`空壳`, `原子`, `毫秒级`, `uid=2000`, etc.).

## Build & Verification

```bash
./gradlew assembleDebug
./gradlew assembleRelease --no-daemon
```

- Always verify both `assembleDebug` and `assembleRelease` (which runs `lintVitalRelease`) before committing.
- Never commit generated APKs, `.gradle/`, `build/`, or keystore files.
