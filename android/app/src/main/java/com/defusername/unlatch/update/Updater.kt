package com.defusername.unlatch.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.defusername.unlatch.BuildConfig
import com.defusername.unlatch.MainActivity
import com.defusername.unlatch.R
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.protocol.Version
import java.io.File
import java.io.IOException
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Installs new releases from GitHub. Android itself refuses an update that is not signed with the same
 * key, so a changed download or a stolen GitHub account is not enough to replace this app.
 */
object Updater {
    /** What to do once a new version has been downloaded. */
    enum class Then { WAIT, INSTALL_BY_ITSELF, INSTALL_FOR_USER }

    val current = Version.parse(BuildConfig.VERSION_NAME) ?: Version(0, 0, 0)
    private val busy = AtomicBoolean(false)
    val state = MutableStateFlow(UpdateState(if (current.isDevelopment) Step.DEVELOPMENT else Step.IDLE))

    /** Whoever must let go of Bluetooth before Android replaces this app. */
    interface Host {
        /** Returns once it is safe to install. Never called on the main thread. */
        fun pauseForUpdate()
        fun resumeAfterUpdate()
    }

    @Volatile var host: Host? = null

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** Called right after the Mac unlocked: the moment when Unlatch is needed least. */
    fun updateIfDue(context: Context) {
        if (isDue(context)) check(context, Then.INSTALL_BY_ITSELF)
    }

    /**
     * Called when the user opens the app. Needs no connection to the Mac, so it also works when the two
     * apps no longer understand each other. Never installs: that would close the app in front of the user.
     */
    fun appOpened(context: Context) {
        if (current.isDevelopment || state.value.busy || state.value.step == Step.READY) return
        val due = isDue(context)
        if (!due && state.value.step != Step.IDLE) return
        inBackground {
            val waiting = downloaded(context) // From before this app was last closed.
            if (waiting != null && waiting > current) state.value = UpdateState(Step.READY, waiting.toString())
            else if (due) look(context, Then.WAIT)
        }
    }

    private fun isDue(context: Context) =
        System.currentTimeMillis() - Settings(context).updateCheckedAt >= TimeUnit.HOURS.toMillis(12)

    /**
     * The Mac app says which version it is. If that is newer, the next [updateIfDue] looks at GitHub
     * without waiting. Once per version, so a phone that cannot update is not kept busy.
     */
    fun macHas(context: Context, version: Version) {
        val settings = Settings(context)
        val seen = settings.macVersionSeen?.let(Version::parse) // The newest one, as computers can differ.
        if (version <= current || current.isDevelopment || (seen != null && version <= seen)) return
        settings.macVersionSeen = version.toString()
        settings.updateCheckedAt = 0
    }

    fun check(context: Context, then: Then) = inBackground { look(context, then) }

    private fun look(context: Context, then: Then) {
        if (current.isDevelopment) return
        state.value = UpdateState(Step.CHECKING)
        try {
            val newest = Version.parse(open("version.txt").use { it.readNBytesCompat(MAX_VERSION_BYTES) }.decodeToString())
                ?: throw IOException("no version")
            Settings(context).updateCheckedAt = System.currentTimeMillis()
            if (newest <= current) {
                file(context).delete()
                state.value = UpdateState(Step.NEWEST)
                return
            }
            if (downloaded(context) != newest) {
                state.value = UpdateState(Step.DOWNLOADING, newest.toString())
                open("Unlatch.apk").use { from -> file(context).outputStream().use { from.copyTo(it) } }
                if (downloaded(context) != newest) throw IOException("wrong file")
            }
            state.value = UpdateState(Step.READY, newest.toString())
            when (then) {
                Then.WAIT -> Unit
                Then.INSTALL_FOR_USER -> installNow(context, userIsHere = true)
                Then.INSTALL_BY_ITSELF ->
                    if (canInstall(context) && !Settings(context).updatesNeedTap) installNow(context, userIsHere = false)
                    else tellReady(context)
            }
        } catch (e: IOException) {
            EventLog.add(EventType.PROBLEM, "Could not check for updates: ${e.message}")
            state.value = UpdateState(Step.CHECK_FAILED)
        }
    }

    fun install(context: Context) = inBackground { installNow(context, userIsHere = true) }

    fun failed(why: String) {
        EventLog.add(EventType.PROBLEM, "Update not installed: $why")
        state.value = UpdateState(Step.INSTALL_FAILED, state.value.version)
        host?.resumeAfterUpdate()
    }

    /** Android's question was left unanswered, so the update still waits. */
    fun gaveUp() {
        if (state.value.step == Step.INSTALLING) state.value = UpdateState(Step.READY, state.value.version)
    }

    fun needsTap(context: Context) {
        Settings(context).updatesNeedTap = true
        EventLog.add(EventType.APP, "The update waits for a tap")
        state.value = UpdateState(Step.READY, state.value.version)
        host?.resumeAfterUpdate()
        tellReady(context)
    }

    /** Quiet: no sound and no pop-up. */
    private fun tellReady(context: Context) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_LOW),
        )
        val open = Intent(context, MainActivity::class.java)
        notifications.notify(
            NOTIFICATION_ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Unlatch update ready")
                .setContentText("Open Unlatch to install it.")
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun installNow(context: Context, userIsHere: Boolean) {
        state.value = UpdateState(Step.INSTALLING, state.value.version)
        host?.pauseForUpdate() // After the update, BootReceiver starts the service again.
        val installer = context.packageManager.packageInstaller
        var id = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("Unlatch.apk", 0, file(context).length()).use { to ->
                    file(context).inputStream().use { it.copyTo(to) }
                    session.fsync(to)
                }
                val result = Intent(context, InstallResult::class.java).putExtra(InstallResult.USER_IS_HERE, userIsHere)
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0 // Android adds the result.
                session.commit(
                    PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender,
                )
            }
        } catch (e: Exception) { // Not only IOException: the installer also throws unchecked ones.
            if (id != -1) runCatching { installer.abandonSession(id) }
            failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** The version of the downloaded Unlatch, if there is one. Android checks the signature later. */
    private fun downloaded(context: Context): Version? {
        val found = context.packageManager.getPackageArchiveInfo(file(context).path, 0) ?: return null
        return if (found.packageName == context.packageName) Version.parse(found.versionName.orEmpty()) else null
    }

    private fun open(name: String) = (URL("${BuildConfig.UPDATE_URL}/$name").openConnection() as HttpsURLConnection).run {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        useCaches = false
        if (responseCode != 200) throw IOException("GitHub answered $responseCode")
        inputStream
    }

    /** InputStream.readNBytes needs Android 13. */
    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val bytes = ByteArray(max)
        var n = 0
        while (n < max) n += read(bytes, n, max - n).takeIf { it > 0 } ?: break
        return bytes.copyOf(n)
    }

    private fun file(context: Context) = File(context.cacheDir, "update.apk")

    private fun inBackground(work: () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        thread(name = "updater") {
            try { work() } finally { busy.set(false) }
        }
    }

    private const val MAX_VERSION_BYTES = 64
    private const val TIMEOUT_MS = 30_000
    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 3
}
