package gr.corolla.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

enum class UpdateChannel(val key: String, val label: String) {
    DEBUG("debug", "Debug"),
    RELEASE("release", "Release")
}

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val publishedAt: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val isPrerelease: Boolean,
    val prereleaseTag: String,
    val prereleaseNum: Int
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (isPrerelease != other.isPrerelease) return if (isPrerelease) -1 else 1
        if (isPrerelease) {
            val numCmp = prereleaseNum.compareTo(other.prereleaseNum)
            if (numCmp != 0) return numCmp
            return prereleaseTag.compareTo(other.prereleaseTag)
        }
        return 0
    }
}

object AppUpdater {

    private const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_APK_BYTES = 60L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5
    private const val REQUEST_CODE_INSTALL = 7001

    private val VERSION_CODE_REGEX = Regex("""versionCode\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val SEMVER_REGEX = Regex(
        """^v?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?$"""
    )
    private val TRAILING_NUM_REGEX = Regex("""(\d+)$""")
    private val GREEK_LOCALE = Locale("el", "GR")

    fun currentChannel(): UpdateChannel =
        if (BuildConfig.UPDATE_CHANNEL == "debug") UpdateChannel.DEBUG else UpdateChannel.RELEASE

    fun parseVersionCodeFromBody(body: String): Int? {
        val match = VERSION_CODE_REGEX.find(body) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    fun parseSemVer(raw: String): SemVer? {
        val trimmed = raw.trim()
        val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].ifBlank { "0" }.toIntOrNull() ?: 0
        val pre = match.groupValues[4]
        val isPre = pre.isNotEmpty()
        val preNum = if (isPre) {
            TRAILING_NUM_REGEX.find(pre)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        } else {
            0
        }
        return SemVer(
            major = major,
            minor = minor,
            patch = patch,
            isPrerelease = isPre,
            prereleaseTag = pre.lowercase(Locale.ROOT),
            prereleaseNum = preNum
        )
    }

    fun isRemoteNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        remoteTag: String,
        remoteBody: String
    ): Boolean {
        val remoteCode = parseVersionCodeFromBody(remoteBody)
        if (remoteCode != null) {
            return remoteCode > currentVersionCode
        }
        val curr = parseSemVer(currentVersionName) ?: return false
        val remote = parseSemVer(remoteTag) ?: return false
        return remote > curr
    }

    fun selectLatestReleaseForChannel(
        releasesJson: String,
        channel: UpdateChannel
    ): GitHubReleaseInfo? {
        return try {
            val arr = JSONArray(releasesJson)
            var bestRelease: GitHubReleaseInfo? = null
            var bestCode: Int? = null
            var bestSemVer: SemVer? = null

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val isPrerelease = obj.optBoolean("prerelease", false)
                if (channel == UpdateChannel.RELEASE && isPrerelease) continue

                val tag = obj.optString("tag_name", "").trim()
                if (tag.isEmpty()) continue
                val htmlUrl = obj.optString("html_url", "").trim()
                val body = obj.optString("body", "")
                val title = obj.optString("name", tag).ifBlank { tag }
                val publishedAt = obj.optString("published_at", "")

                val assets = obj.optJSONArray("assets") ?: continue
                val chosenAsset = pickApkAsset(assets, channel) ?: continue

                val candidate = GitHubReleaseInfo(
                    tagName = tag,
                    title = title,
                    notes = body,
                    htmlUrl = htmlUrl,
                    isPrerelease = isPrerelease,
                    apkName = chosenAsset.first,
                    apkDownloadUrl = chosenAsset.second,
                    apkSizeBytes = chosenAsset.third,
                    publishedAt = publishedAt
                )
                val candCode = parseVersionCodeFromBody(body)
                val candSemVer = parseSemVer(tag)

                if (bestRelease == null) {
                    bestRelease = candidate
                    bestCode = candCode
                    bestSemVer = candSemVer
                } else {
                    val isBetter = when {
                        candCode != null && bestCode != null -> candCode > bestCode
                        candSemVer != null && bestSemVer != null -> candSemVer > bestSemVer
                        else -> publishedAt > bestRelease.publishedAt
                    }
                    if (isBetter) {
                        bestRelease = candidate
                        bestCode = candCode
                        bestSemVer = candSemVer
                    }
                }
            }
            bestRelease
        } catch (_: Exception) {
            null
        }
    }

    private fun pickApkAsset(assets: JSONArray, channel: UpdateChannel): Triple<String, String, Long>? {
        var fallback: Triple<String, String, Long>? = null
        for (j in 0 until assets.length()) {
            val asset = assets.optJSONObject(j) ?: continue
            val name = asset.optString("name", "").trim()
            val url = asset.optString("browser_download_url", "").trim()
            val size = asset.optLong("size", 0L)
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            if (!url.startsWith("https://")) continue
            if (size <= 0L || size > MAX_APK_BYTES) continue

            val isDebugAsset = name.contains("debug", ignoreCase = true)
            val isReleaseAsset = name.contains("release", ignoreCase = true)

            when (channel) {
                UpdateChannel.DEBUG -> {
                    if (isDebugAsset) {
                        return Triple(name, url, size)
                    }
                }
                UpdateChannel.RELEASE -> {
                    if (isDebugAsset) continue
                    if (isReleaseAsset) {
                        return Triple(name, url, size)
                    }
                    if (fallback == null) {
                        fallback = Triple(name, url, size)
                    }
                }
            }
        }
        return if (channel == UpdateChannel.RELEASE) fallback else null
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe < 1024L) return "$safe B"
        val fmt = NumberFormat.getNumberInstance(GREEK_LOCALE).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
        if (safe < 1024L * 1024L) {
            return "${fmt.format(safe / 1024.0)} KB"
        }
        return "${fmt.format(safe / (1024.0 * 1024.0))} MB"
    }

    fun checkForUpdateAsync(
        context: Context,
        force: Boolean,
        onResult: (UpdateCheckResult) -> Unit
    ) {
        val appCtx = context.applicationContext
        val prefs = PrefsRepository(appCtx)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLastUpdateCheckMs() < AUTO_CHECK_INTERVAL_MS) {
            return
        }

        AppExecutors.io.execute {
            val result = try {
                val url = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases?per_page=15"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "CarMonitor-Android/${BuildConfig.VERSION_NAME}")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        UpdateCheckResult.Error("Σφάλμα GitHub API (HTTP $code).")
                    } else {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        prefs.setLastUpdateCheckMs(System.currentTimeMillis())
                        val channel = currentChannel()
                        val latest = selectLatestReleaseForChannel(body, channel)
                        if (latest == null) {
                            UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                        } else {
                            val newer = isRemoteNewer(
                                currentVersionName = BuildConfig.VERSION_NAME,
                                currentVersionCode = BuildConfig.VERSION_CODE,
                                remoteTag = latest.tagName,
                                remoteBody = latest.notes
                            )
                            val skipped = !force && prefs.getSkippedUpdateTag() == latest.tagName
                            if (newer && !skipped) {
                                UpdateCheckResult.UpdateAvailable(latest)
                            } else {
                                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                UpdateCheckResult.Error("Αδυναμία σύνδεσης με το GitHub για έλεγχο ενημερώσεων.")
            }

            AppExecutors.runOnMain { onResult(result) }
        }
    }

    fun downloadAndInstallApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val appCtx = context.applicationContext
        AppExecutors.io.execute {
            var session: PackageInstaller.Session? = null
            var sessionId = -1
            var committed = false
            val installer = appCtx.packageManager.packageInstaller
            try {
                if (!release.apkDownloadUrl.startsWith("https://")) {
                    throw IOException("Μη ασφαλής σύνδεσμος λήψης.")
                }

                val conn = openHttpsWithRedirects(release.apkDownloadUrl)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IOException("Αποτυχία λήψης (HTTP $code).")
                    }
                    val reportedLen = conn.contentLengthLong
                    val totalBytes = when {
                        reportedLen > 0L -> reportedLen
                        release.apkSizeBytes > 0L -> release.apkSizeBytes
                        else -> -1L
                    }
                    if (totalBytes > MAX_APK_BYTES) {
                        throw IOException("Το αρχείο ενημέρωσης υπερβαίνει το επιτρεπτό όριο μεγέθους.")
                    }

                    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                    params.setAppPackageName(appCtx.packageName)
                    if (totalBytes > 0L) {
                        params.setSize(totalBytes)
                    }
                    sessionId = installer.createSession(params)
                    val activeSession = installer.openSession(sessionId)
                    session = activeSession

                    val outStream = activeSession.openWrite("update.apk", 0L, totalBytes)
                    var bytesCopied = 0L
                    var lastReportedPct = -1
                    val buffer = ByteArray(16 * 1024)
                    val magic = ByteArray(4)
                    var magicRead = 0

                    conn.inputStream.use { input ->
                        outStream.use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (magicRead < 4) {
                                    val copy = minOf(4 - magicRead, read)
                                    System.arraycopy(buffer, 0, magic, magicRead, copy)
                                    magicRead += copy
                                    if (magicRead == 4 &&
                                        !(magic[0] == 0x50.toByte() &&
                                            magic[1] == 0x4B.toByte() &&
                                            magic[2] == 0x03.toByte() &&
                                            magic[3] == 0x04.toByte())
                                    ) {
                                        throw IOException("Το αρχείο που κατέβηκε δεν είναι έγκυρο APK.")
                                    }
                                }
                                bytesCopied += read
                                if (bytesCopied > MAX_APK_BYTES) {
                                    throw IOException("Το αρχείο ενημέρωσης υπερβαίνει το επιτρεπτό όριο μεγέθους.")
                                }
                                output.write(buffer, 0, read)
                                if (totalBytes > 0L) {
                                    val pct = ((bytesCopied * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastReportedPct) {
                                        lastReportedPct = pct
                                        AppExecutors.runOnMain { onProgress(pct) }
                                    }
                                }
                            }
                            activeSession.fsync(output)
                        }
                    }

                    if (magicRead < 4) {
                        throw IOException("Ελλιπές αρχείο ενημέρωσης.")
                    }

                    val intent = Intent(appCtx, UpdateInstallReceiver::class.java)
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val statusPi = PendingIntent.getBroadcast(appCtx, REQUEST_CODE_INSTALL, intent, flags)
                    activeSession.commit(statusPi.intentSender)
                    committed = true
                    activeSession.close()
                    AppExecutors.runOnMain { onComplete(true, null) }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                if (!committed) {
                    try {
                        session?.abandon()
                        if (sessionId >= 0 && session == null) {
                            installer.abandonSession(sessionId)
                        }
                    } catch (_: Throwable) {
                    }
                }
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Αποτυχία λήψης ή προετοιμασίας ενημέρωσης."
                AppExecutors.runOnMain { onComplete(false, msg) }
            }
        }
    }

    private fun openHttpsWithRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!currentUrl.startsWith("https://")) {
                throw IOException("Απορρίφθηκε μη ασφαλής ανακατεύθυνση HTTP.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "CarMonitor-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Μη έγκυρη ανακατεύθυνση λήψης.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Πάρα πολλές ανακατευθύνσεις κατά τη λήψη.")
    }
}
