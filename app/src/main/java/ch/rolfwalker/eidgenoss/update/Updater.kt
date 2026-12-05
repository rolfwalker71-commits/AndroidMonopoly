package ch.rolfwalker.eidgenoss.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.eidgenoss.BuildConfig
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * App-Update über GitHub-Releases (ohne Play Store): neuestes Release → APK mit höherem versionCode
 * → herunterladen → PackageInstaller. Installiert wird nur über eine APK mit demselben Signierschlüssel.
 * Der versionCode steht im Dateinamen: Eidgenoss-<Version>-<versionCode>.apk.
 */
object Updater {
    data class Release(val tag: String, val name: String, val notes: String, val apkUrl: String, val versionCode: Long, val size: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Installing(val release: Release) : State
        data class Failed(val message: String, val release: Release? = null) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    val currentVersion get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val available get() = (state as? State.Available)?.release

    /** "Eidgenoss-1.1.0-2026120501.apk" → 2026120501 */
    private fun codeOf(s: String) = Regex("(\\d{10})").findAll(s).lastOrNull()?.value?.toLongOrNull()

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "eidgenoss-updater")
        setRequestProperty("Accept", "application/vnd.github+json")
    }

    /** Prüft höchstens alle 6 Stunden, ausser mit [force]. */
    suspend fun check(ctx: Context, force: Boolean = false) {
        if (state is State.Downloading || state is State.Installing) return
        val prefs = SoundEngine.prefs(ctx)
        val last = prefs.getLong("updateChecked", 0)
        if (!force && System.currentTimeMillis() - last < 6 * 3600_000 && state !is State.Idle) return
        state = State.Checking
        state = try {
            val r = latest()
            prefs.edit().putLong("updateChecked", System.currentTimeMillis()).apply()
            if (r != null && r.versionCode > BuildConfig.VERSION_CODE) State.Available(r) else State.UpToDate
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            State.Failed("Update-Prüfung nicht möglich. Bitte prüfe deine Internetverbindung.")
        }
    }

    private suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val c = open(BuildConfig.UPDATE_API)
        try {
            if (c.responseCode == 404) return@withContext null
            if (c.responseCode !in 200..299) throw IllegalStateException("GitHub antwortet mit Fehler ${c.responseCode}.")
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = o.optString("tag_name").ifBlank { return@withContext null }
            val assets = o.optJSONArray("assets") ?: return@withContext null
            val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return@withContext null
            Release(
                tag = tag,
                name = o.optString("name").ifBlank { tag },
                notes = o.optString("body"),
                apkUrl = asset.getString("browser_download_url"),
                versionCode = codeOf(asset.optString("name")) ?: codeOf(tag) ?: return@withContext null,
                size = asset.optLong("size"),
            )
        } finally {
            c.disconnect()
        }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun downloadAndInstall(ctx: Context, release: Release) {
        try {
            state = State.Downloading(release, 0f)
            val file = download(ctx, release)
            state = State.Installing(release)
            install(ctx, file)
        } catch (e: CancellationException) {
            state = State.Available(release)
            throw e
        } catch (e: Exception) {
            state = State.Failed(e.message ?: "Download fehlgeschlagen.", release)
        }
    }

    private suspend fun download(ctx: Context, release: Release): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "update-${release.versionCode}.apk")
        val c = open(release.apkUrl).apply { setRequestProperty("Accept", "application/octet-stream") }
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Download fehlgeschlagen (${c.responseCode}).")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: release.size
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) state = State.Downloading(release, (done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        file
    }

    private suspend fun install(ctx: Context, apk: File) = withContext(Dispatchers.IO) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (android.os.Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            val intent = Intent(ctx, InstallReceiver::class.java).setAction(InstallReceiver.ACTION)
            val pi = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            session.commit(pi.intentSender)
        }
    }

    internal fun onInstallResult(status: Int, message: String?) {
        val release = (state as? State.Installing)?.release
        state = when (status) {
            PackageInstaller.STATUS_SUCCESS -> State.UpToDate
            PackageInstaller.STATUS_FAILURE_ABORTED -> release?.let { State.Available(it) } ?: State.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                State.Failed("Installation nicht möglich: Die APK ist anders signiert oder passt nicht zu diesem Gerät.", release)
            else -> State.Failed("Installation fehlgeschlagen" + (message?.let { ": $it" } ?: "."), release)
        }
    }
}

/** Empfängt den Status des PackageInstallers und fragt nach, wenn Android eine Bestätigung verlangt. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        Updater.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }

    companion object {
        const val ACTION = "ch.rolfwalker.eidgenoss.INSTALL_RESULT"
    }
}
