package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateConfig {
    const val GITHUB_OWNER = "nguyenthanhan12062001"
    const val GITHUB_REPO = "NexoMusic"
    const val RELEASES_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=15"
    const val RELEASES_PAGE_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 6
    private const val UPDATES_DIR = "updates"

    fun buildDownloadHeaders(): Map<String, String> = mapOf(
        "User-Agent" to "NexoMusic-Android/${BuildConfig.VERSION_NAME}",
        "Accept" to "application/vnd.github+json",
    )

    internal const val API_CONNECT_TIMEOUT_MS = CONNECT_TIMEOUT_MS
    internal const val API_READ_TIMEOUT_MS = READ_TIMEOUT_MS
    internal const val API_MAX_REDIRECTS = MAX_REDIRECTS
    internal const val CACHE_SUBDIR = UPDATES_DIR
}

@Immutable
data class GitHubApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

@Immutable
data class GitHubReleaseUpdate(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val publishedAt: String,
    val apkAsset: GitHubApkAsset,
)

data class UpdateSemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<UpdateSemVer> {

    override fun compareTo(other: UpdateSemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val aPre = preRelease
        val bPre = other.preRelease
        if (aPre == null && bPre == null) return 0
        if (aPre == null) return 1 // Stable > pre-release
        if (bPre == null) return -1

        val aParts = aPre.split('.', '-', '_').filter { it.isNotEmpty() }
        val bParts = bPre.split('.', '-', '_').filter { it.isNotEmpty() }
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            if (i >= aParts.size) return -1
            if (i >= bParts.size) return 1
            val segA = aParts[i]
            val segB = bParts[i]
            val numA = segA.toIntOrNull()
            val numB = segB.toIntOrNull()
            val cmp = when {
                numA != null && numB != null -> numA.compareTo(numB)
                numA != null -> -1 // Numeric identifiers always have lower precedence than non-numeric
                numB != null -> 1
                else -> segA.lowercase().compareTo(segB.lowercase())
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    companion object {
        private val VERSION_REGEX = Regex(
            """^\s*[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z._-]+))?(?:\+.*)?\s*$"""
        )

        fun parse(raw: String?): UpdateSemVer? {
            if (raw.isNullOrBlank()) return null
            val match = VERSION_REGEX.matchEntire(raw) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotBlank() }
            return UpdateSemVer(major, minor, patch, pre)
        }

        fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
            val remote = parse(remoteVersion) ?: return false
            val current = parse(currentVersion) ?: return false
            return remote > current
        }
    }
}

internal object GitHubReleaseParser {

    fun selectBestApkAsset(assets: List<GitHubApkAsset>): GitHubApkAsset? {
        val apkAssets = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) &&
                it.downloadUrl.startsWith("https://", ignoreCase = true)
        }
        if (apkAssets.isEmpty()) return null
        return apkAssets.maxByOrNull { asset ->
            val lower = asset.name.lowercase()
            var score = 0
            if (!lower.contains("debug")) score += 100
            if (lower.contains("release")) score += 40
            if (lower.contains("universal") || !lower.contains("arm")) score += 20
            if (lower.contains("nexo")) score += 10
            if (lower.contains("unsigned")) score -= 30
            score
        }
    }

    fun parseReleasesJson(
        jsonText: String,
        currentVersionName: String,
        includePrerelease: Boolean,
    ): GitHubReleaseUpdate? {
        val array = JSONArray(jsonText)
        val candidates = mutableListOf<Pair<UpdateSemVer, GitHubReleaseUpdate>>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val isPre = obj.optBoolean("prerelease", false)
            if (isPre && !includePrerelease) continue

            val tagName = obj.optString("tag_name", "").trim()
            if (tagName.isEmpty()) continue

            val parsedVer = UpdateSemVer.parse(tagName) ?: continue
            if (!UpdateSemVer.isNewer(tagName, currentVersionName)) continue

            val assetsJson = obj.optJSONArray("assets") ?: continue
            val assets = buildList {
                for (a in 0 until assetsJson.length()) {
                    val assetObj = assetsJson.optJSONObject(a) ?: continue
                    val assetName = assetObj.optString("name", "").trim()
                    val url = assetObj.optString("browser_download_url", "").trim()
                    val size = assetObj.optLong("size", -1L)
                    if (assetName.isNotEmpty() && url.isNotEmpty()) {
                        add(GitHubApkAsset(name = assetName, downloadUrl = url, sizeBytes = size))
                    }
                }
            }
            val bestApk = selectBestApkAsset(assets) ?: continue

            val title = obj.optString("name", "").trim().ifEmpty { "Nexo Music $tagName" }
            val notes = obj.optString("body", "").trim()
            val htmlUrl = obj.optString("html_url", "").trim()
                .ifEmpty { AppUpdateConfig.RELEASES_PAGE_URL }
            val publishedAt = obj.optString("published_at", "").trim()

            candidates += parsedVer to GitHubReleaseUpdate(
                tagName = tagName,
                title = title,
                releaseNotes = notes,
                htmlUrl = htmlUrl,
                isPrerelease = isPre,
                publishedAt = publishedAt,
                apkAsset = bestApk,
            )
        }

        return candidates.maxByOrNull { it.first }?.second
    }
}

sealed class UpdateDownloadResult {
    data class Success(val apkFile: File) : UpdateDownloadResult()
    data class Failure(val message: String) : UpdateDownloadResult()
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data class Checking(val manual: Boolean) : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class UpdateAvailable(val release: GitHubReleaseUpdate) : AppUpdateUiState
    data class Downloading(
        val release: GitHubReleaseUpdate,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: GitHubReleaseUpdate,
        val apkFile: File,
        val needsUnknownSourcePermission: Boolean,
        val autoInstallLaunched: Boolean,
    ) : AppUpdateUiState

    data class Error(
        val message: String,
        val manual: Boolean,
        val release: GitHubReleaseUpdate? = null,
    ) : AppUpdateUiState
}

class AppUpdateManager(private val context: Context) {

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun canInstallUnknownApps(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun buildInstallApkIntent(apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        return runCatching {
            val intent = buildInstallApkIntent(apkFile)
            context.startActivity(intent)
            true
        }.getOrElse { false }
    }

    fun openReleasesPageIntent(url: String = AppUpdateConfig.RELEASES_PAGE_URL): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        includePrerelease: Boolean = false,
    ): Result<GitHubReleaseUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            val json = fetchStringWithRedirects(AppUpdateConfig.RELEASES_API_URL)
            GitHubReleaseParser.parseReleasesJson(
                jsonText = json,
                currentVersionName = currentVersionName,
                includePrerelease = includePrerelease,
            )
        }
    }

    fun getCachedValidApkIfReady(release: GitHubReleaseUpdate): File? {
        val updatesDir = File(context.cacheDir, AppUpdateConfig.CACHE_SUBDIR)
        if (!updatesDir.exists()) return null
        val safeName = sanitizeApkFileName(release.tagName, release.apkAsset.name)
        val file = File(updatesDir, safeName)
        if (!file.exists() || file.length() <= 0L) return null
        val expectedSize = release.apkAsset.sizeBytes
        if (expectedSize > 0L && file.length() != expectedSize) return null
        return if (isValidApkArchive(file)) file else null
    }

    suspend fun downloadApk(
        release: GitHubReleaseUpdate,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        val cached = getCachedValidApkIfReady(release)
        if (cached != null) {
            val size = cached.length()
            onProgress(1f, size, size)
            return@withContext UpdateDownloadResult.Success(cached)
        }

        val updatesDir = File(context.cacheDir, AppUpdateConfig.CACHE_SUBDIR).apply { mkdirs() }
        // Clean stale APK/temp files before downloading a new version
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.isFile) existing.delete()
        }

        val safeName = sanitizeApkFileName(release.tagName, release.apkAsset.name)
        val finalFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(
                url = release.apkAsset.downloadUrl,
                headers = mapOf(
                    "User-Agent" to "NexoMusic-Android/${BuildConfig.VERSION_NAME}",
                    "Accept" to "application/octet-stream",
                ),
            )

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext UpdateDownloadResult.Failure("HTTP $responseCode")
            }

            val headerLen = connection.contentLengthLong
            val totalBytes = if (headerLen > 0L) headerLen else release.apkAsset.sizeBytes
            var downloaded = 0L
            var lastReportedBytes = -1L

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReportedBytes >= 48 * 1024L || (totalBytes > 0 && downloaded >= totalBytes)) {
                            lastReportedBytes = downloaded
                            val progress = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            onProgress(progress, downloaded, totalBytes)
                        }
                    }
                    output.fd.sync()
                }
            }

            if (tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext UpdateDownloadResult.Failure("Downloaded file is empty")
            }

            if (!isValidApkArchive(tempFile)) {
                tempFile.delete()
                return@withContext UpdateDownloadResult.Failure("Invalid or mismatched APK package")
            }

            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(1f, finalFile.length(), finalFile.length())
            UpdateDownloadResult.Success(finalFile)
        } catch (t: Throwable) {
            tempFile.delete()
            UpdateDownloadResult.Failure(t.localizedMessage ?: "Download failed")
        } finally {
            connection?.disconnect()
        }
    }

    private fun isValidApkArchive(apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info != null && info.packageName == context.packageName
        }.getOrElse { false }
    }

    private fun sanitizeApkFileName(tagName: String, assetName: String): String {
        val cleanTag = tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val cleanAsset = assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (cleanAsset.endsWith(".apk", ignoreCase = true)) {
            "${cleanTag}_$cleanAsset"
        } else {
            "${cleanTag}_nexo_update.apk"
        }
    }

    private fun fetchStringWithRedirects(url: String): String {
        val conn = openFollowingRedirects(url, AppUpdateConfig.buildDownloadHeaders())
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("GitHub API HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openFollowingRedirects(
        url: String,
        headers: Map<String, String>,
    ): HttpURLConnection {
        var currentUrl = url
        repeat(AppUpdateConfig.API_MAX_REDIRECTS + 1) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("Refusing non-HTTPS update URL")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = AppUpdateConfig.API_CONNECT_TIMEOUT_MS
                readTimeout = AppUpdateConfig.API_READ_TIMEOUT_MS
                requestMethod = "GET"
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308,
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while contacting GitHub")
    }
}
