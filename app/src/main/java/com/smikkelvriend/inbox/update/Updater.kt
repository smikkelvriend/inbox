package com.smikkelvriend.inbox.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.smikkelvriend.inbox.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Release(val version: String, val apkUrl: String, val sha256: String?, val notes: String)

sealed interface CheckResult {
    data class Available(val release: Release) : CheckResult
    data object UpToDate : CheckResult
    data class Failed(val reason: String) : CheckResult
}

/**
 * Zoekt updates in de releases van de GitHub-repository. Dit is de enige internetverbinding van de app:
 * er gaat alleen een verzoek naar api.github.com en een download van het APK-bestand; er worden geen berichten
 * of andere gegevens meegestuurd.
 */
object Updater {
    private val api get() = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"

    suspend fun check(): CheckResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Inbox-Android")
            }
            when (val code = conn.responseCode) {
                200 -> {}
                404 -> return@withContext CheckResult.Failed(
                    "Geen release gevonden. Staat de GitHub-repository op openbaar en is er al een release?"
                )
                403, 429 -> return@withContext CheckResult.Failed("GitHub vraagt even te wachten. Probeer het later opnieuw.")
                else -> return@withContext CheckResult.Failed("GitHub antwoordde met code $code.")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val assets = json.optJSONArray("assets")
            var url: String? = null
            var sha: String? = null
            for (i in 0 until (assets?.length() ?: 0)) {
                val a = assets!!.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url")
                    sha = a.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
                    break
                }
            }
            if (url.isNullOrEmpty()) return@withContext CheckResult.Failed("De nieuwste release heeft geen APK.")
            if (Versions.isNewer(tag, BuildConfig.VERSION_NAME.removeSuffix("-debug"))) {
                CheckResult.Available(Release(tag.removePrefix("v"), url, sha, json.optString("body")))
            } else CheckResult.UpToDate
        } catch (e: IOException) {
            CheckResult.Failed("Geen verbinding met GitHub.")
        } catch (e: Exception) {
            CheckResult.Failed("Kon de update-informatie niet lezen.")
        }
    }

    /** Downloadt de APK en controleert de vingerafdruk en dat hij van dezelfde maker is als deze app. */
    suspend fun download(context: Context, release: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "update.apk")
        file.delete()
        val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 60_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Inbox-Android")
        }
        if (conn.responseCode != 200) throw IOException("Download mislukt (code ${conn.responseCode}).")
        val total = conn.contentLengthLong
        val digest = MessageDigest.getInstance("SHA-256")
        conn.inputStream.use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n); digest.update(buf, 0, n); done += n
                    if (total > 0) progress(done.toFloat() / total)
                }
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && !hex.equals(release.sha256, ignoreCase = true)) {
            file.delete(); throw IOException("De download is beschadigd. Probeer het opnieuw.")
        }
        verifySameApp(context, file)
        file
    }

    private fun verifySameApp(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(apk.path, flags) ?: run { apk.delete(); throw IOException("De download is geen geldige app.") }
        if (info.packageName != context.packageName) {
            apk.delete(); throw IOException("Deze update is voor een andere app (${info.packageName}).")
        }
        fun sigs(p: android.content.pm.PackageInfo): Set<String> =
            if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
            else @Suppress("DEPRECATION") p.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
        val mine = sigs(pm.getPackageInfo(context.packageName, flags))
        val theirs = sigs(info)
        if (theirs.isEmpty() || mine != theirs) {
            apk.delete(); throw IOException("De update is niet ondertekend met de sleutel van deze app en wordt niet geïnstalleerd.")
        }
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Geeft de APK aan Android; je ziet daarna het gewone installatievenster en tikt op "Bijwerken". */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("inbox.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }
}
