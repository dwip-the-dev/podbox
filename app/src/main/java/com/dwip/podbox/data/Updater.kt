package com.dwip.podbox.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dwip.podbox.BuildConfig
import org.json.JSONObject
import java.io.File

/** Info about the newest GitHub release build. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

/**
 * In-app updater backed by the project's GitHub Releases (`latest` tag).
 * The CI workflow publishes each successful main build as an APK release with `versionCode=N`
 * in the body, so no Play Store or server is needed.
 */
object Updater {

    private const val REPO = "dwip-the-dev/podbox"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/tags/latest"

    val currentVersionName: String get() = BuildConfig.VERSION_NAME
    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE

    /** Returns the latest release when it is newer than the installed build, else null. */
    suspend fun check(): UpdateInfo? {
        // Try the rolling "latest" release first, then the normal latest release endpoint.
        val body = Net.getText(LATEST_URL, 15_000)
            ?: Net.getText("https://api.github.com/repos/$REPO/releases/latest", 15_000)
            ?: return null
        val info = parse(body) ?: return null
        return if (info.versionCode > BuildConfig.VERSION_CODE) info else null
    }

    /** Also exposes the newest release even when up to date, for diagnostics. */
    suspend fun latest(): UpdateInfo? {
        val body = Net.getText(LATEST_URL, 15_000)
            ?: Net.getText("https://api.github.com/repos/$REPO/releases/latest", 15_000)
            ?: return null
        return parse(body)
    }

    fun parse(body: String): UpdateInfo? = runCatching {
        val root = JSONObject(body)
        val assets = root.optJSONArray("assets") ?: return@runCatching null
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (url.isNotBlank() && name.endsWith(".apk", ignoreCase = true)) {
                // Prefer the release APK over debug when both are attached.
                if (apkUrl == null || name.contains("release", ignoreCase = true)) apkUrl = url
            }
        }
        val url = apkUrl ?: return@runCatching null
        val notes = root.optString("body")
        val versionCode = Regex("versionCode\\s*=\\s*(\\d+)").find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("build-(\\d+)").find(root.optString("tag_name"))?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 0
        val versionName = Regex("versionName\\s*=\\s*([^\\s]+)").find(notes)?.groupValues?.getOrNull(1)
            ?: root.optString("tag_name").ifBlank { "latest" }
        UpdateInfo(versionCode = versionCode, versionName = versionName, apkUrl = url, notes = notes)
    }.getOrNull()

    /** Downloads the update APK into cache; safe to resume if partially present. */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit = {},
    ): File? {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "podbox-${info.versionCode}.apk")
        if (target.exists() && target.length() > 1_000_000L) {
            File(dir, target.name + ".part").delete()
            onProgress(1f)
            return target
        }
        val ok = Net.downloadToFile(info.apkUrl, target, onProgress)
        return if (ok && target.length() > 1_000_000L) target else null
    }

    /** True when Android allows this app to hand an APK to the system package installer. */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** Opens the system "install unknown apps" screen for PodBox. */
    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Launches the system APK installer via FileProvider. */
    fun install(context: Context, apk: File): Boolean {
        if (!canInstall(context)) return false
        if (!apk.exists() || apk.length() <= 0L) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
