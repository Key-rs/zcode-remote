package uk.shigure.zcode.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import uk.shigure.zcode.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String,
)

object UpdateManager {
    private const val REPO = "Key-rs/zcode-remote"
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO/releases/latest"

    private fun open(url: String, accept: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "ZCode-Android-Updater")
        connection.setRequestProperty("Accept", accept)
        return connection
    }

    private fun readText(connection: HttpURLConnection): String {
        return try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            connection.disconnect()
        }
    }

    fun checkForUpdate(): UpdateInfo? {
        val release = JSONObject(readText(open(LATEST_RELEASE_URL, "application/vnd.github+json")))
        val latest = release.optString("tag_name").removePrefix("v")
        if (!isNewer(latest, BuildConfig.VERSION_NAME)) {
            return null
        }

        val assets = release.optJSONArray("assets") ?: return null
        var apkName: String? = null
        var apkUrl: String? = null
        var shaUrl: String? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkName = name
                apkUrl = url
            }
        }
        if (apkName == null || apkUrl == null) {
            return null
        }
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            if (asset.optString("name") == "$apkName.sha256") {
                shaUrl = asset.optString("browser_download_url")
                break
            }
        }
        val sha = shaUrl?.let { url ->
            readText(open(url, "application/octet-stream"))
                .trim()
                .split(Regex("\\s+"))
                .firstOrNull()
                ?.lowercase()
        }
        if (sha == null || !sha.matches(Regex("^[0-9a-f]{64}$"))) {
            throw IllegalStateException("Release 缺少有效的 APK sha256")
        }

        return UpdateInfo(
            versionName = latest,
            apkUrl = apkUrl,
            sha256 = sha,
            notes = release.optString("body").take(800),
        )
    }

    fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "zcode-${info.versionName}.apk")
        if (target.exists() && sha256(target) == info.sha256) {
            return target
        }

        val connection = open(info.apkUrl, "application/octet-stream")
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("下载 APK HTTP ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            var received = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        received += count
                        if (total > 0) {
                            onProgress((received.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }

        val actual = sha256(target)
        if (!actual.equals(info.sha256, ignoreCase = true)) {
            target.delete()
            throw IllegalStateException("APK 校验失败，请重试")
        }
        return target
    }

    fun install(context: Context, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            throw IllegalStateException("请允许 ZCode 安装未知应用，然后重试")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val latestParts = versionParts(latest)
        val currentParts = versionParts(current)
        for (index in 0 until maxOf(latestParts.size, currentParts.size)) {
            val left = latestParts.getOrElse(index) { 0 }
            val right = currentParts.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    private fun versionParts(value: String): List<Int> {
        val match = Regex("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").find(value.removePrefix("v")) ?: return emptyList()
        return listOfNotNull(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            .filter { it.isNotEmpty() }
            .map { it.toIntOrNull() ?: 0 }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
