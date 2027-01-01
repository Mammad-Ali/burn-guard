package com.mammadali.burnguard

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

data class Update(val version: String, val notes: String, val url: String, val size: Long)

private const val RELEASES = "https://github.com/Mammad-Ali/burn-guard/releases"

// reads the small file that comes with every release. the address of the apk is not in it,
// so a wrong file can't send anybody to another place
fun parseUpdate(text: String): Update? {
    val json = JSONObject(text)
    val version = json.optString("version")
    if (!Regex("\\d+(\\.\\d+)*").matches(version)) return null
    return Update(version, json.optString("notes").trim(), "$RELEASES/download/v$version/BurnGuard.apk", json.optLong("size"))
}

fun isNewer(version: String, than: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split(".").map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val a = parts(version)
    val b = parts(than)
    for (i in 0 until maxOf(a.size, b.size)) {
        val diff = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
        if (diff != 0) return diff > 0
    }
    return false
}

// the only part of the app that uses the internet
object Updater {
    // not github's api, it allows only 60 questions an hour for everybody behind one address
    private const val LATEST = "$RELEASES/latest/download/update.json"

    var available by mutableStateOf<Update?>(null)
    // from 0 to 1 while the file is coming
    var progress by mutableStateOf<Float?>(null)
    var problem by mutableStateOf<Int?>(null)

    fun version(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    // false when github could not be reached. call it off the main thread
    fun check(context: Context): Boolean = try {
        val update = parseUpdate(open(LATEST).inputStream.bufferedReader().use { it.readText() })
        available = update?.takeIf { isNewer(it.version, version(context)) }
        Prefs(context).checkedAt = System.currentTimeMillis()
        true
    } catch (e: Exception) {
        false
    }

    fun mayInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun askToInstall(context: Context) = context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
    )

    fun downloadAndInstall(context: Context, update: Update) {
        problem = null
        progress = 0f
        val file = File(context.cacheDir, "update.apk")
        try {
            download(update, file)
            if (!isOurs(context, file)) throw IOException("signed by someone else")
            install(context, file)
        } catch (e: Exception) {
            problem = R.string.update_failed
        } finally {
            file.delete()
            progress = null
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "burn-guard")
        if (responseCode != 200) throw IOException("http $responseCode")
    }

    private fun download(update: Update, file: File) {
        val connection = open(update.url)
        val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.size
        connection.inputStream.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    if (total > 0) progress = (done.toFloat() / total).coerceAtMost(1f)
                }
            }
        }
    }

    // android checks this again, but a wrong file should not even get that far
    private fun isOurs(context: Context, file: File): Boolean {
        val pm = context.packageManager
        val flag = PackageManager.GET_SIGNING_CERTIFICATES
        val new = pm.getPackageArchiveInfo(file.path, flag) ?: return false
        val mine = pm.getPackageInfo(context.packageName, flag)
        val newKeys = new.signingInfo?.apkContentsSigners?.toSet()
        return new.packageName == context.packageName && !newKeys.isNullOrEmpty() &&
            newKeys == mine.signingInfo?.apkContentsSigners?.toSet()
    }

    private fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("burn-guard", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val answer = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(answer.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            // android wants to ask first
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            PackageInstaller.STATUS_FAILURE_BLOCKED -> Updater.problem = R.string.update_blocked
            else -> Updater.problem = R.string.update_failed
        }
    }
}
