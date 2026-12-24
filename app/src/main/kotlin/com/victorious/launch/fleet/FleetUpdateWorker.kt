package com.victorious.launch.fleet

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.dev.ShellQuote
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.fleet.FleetInstallRoute
import com.victorious.launch.core.fleet.FleetPlanner
import com.victorious.launch.core.fleet.FleetRouteInputs
import com.victorious.launch.core.fleet.FleetUpdateFailure
import com.victorious.launch.core.fleet.FleetUpdateRules
import com.victorious.launch.core.fleet.FleetUpdateState
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.shizuku.PrivilegedResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads, checks and installs one fleet app in the background. Its only input is the app's
 * package name: the row, the download link, the checksum and the signer pin are read again from
 * the saved feed and the pins built into VictorLaunch, so nothing handed to the job can widen what
 * it installs.
 */
class FleetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val appId: String get() = inputData.getString(FleetUpdates.KEY_APP).orEmpty()
    private val appName: String get() = inputData.getString(FleetUpdates.KEY_NAME).orEmpty().ifBlank { appId }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        FleetUpdates.foregroundInfo(applicationContext, appId, appName, FleetUpdateState.Queued, id)

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (appId.isBlank()) return Result.failure()
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            // Android 12+ can refuse a foreground start from the background; the job still runs.
            Log.i(LOG, "foreground refused: ${e.message}")
        }
        var file: File? = null
        try {
            report(FleetUpdateState.Queued)
            val settings = VictorLaunchApp.instance.settings
            val manifest = FleetApps.loadManifest(settings)
                ?: return fail(FleetUpdateFailure.NOT_IN_FEED, "The saved fleet feed is missing. Open Install / Update to read it again.")
            val row =
                FleetPlanner.plan(manifest, FleetApps.installedMap(ctx.packageManager), FleetApps.extraPins(settings))
                    .firstOrNull { it.app.applicationId == appId }
                    ?: return fail(FleetUpdateFailure.NOT_IN_FEED, "The fleet feed no longer lists this app.")
            val abis = Build.SUPPORTED_ABIS.toList()
            FleetDirectInstall.blocker(row, abis)?.let { return fail(FleetUpdateFailure.NOT_IN_FEED, it) }
            val asset = FleetDirectInstall.pickAsset(row.app, abis)
                ?: return fail(FleetUpdateFailure.NOT_IN_FEED, "No download for this phone in the feed")

            report(FleetUpdateState.Downloading(0, asset.sizeBytes))
            val (apk, digest) =
                try {
                    runInterruptible(Dispatchers.IO) {
                        FleetDownloader.download(ctx, asset, fileName = "fleet-update-$appId.apk") { done ->
                            report(FleetUpdateState.Downloading(done, asset.sizeBytes))
                        }
                    }
                } catch (e: IOException) {
                    if (isStopped) throw CancellationException("stopped")
                    return networkFailure(e.message ?: "download failed")
                }
            file = apk

            report(FleetUpdateState.Verifying)
            val archive = readArchive(ctx, apk.absolutePath)
            if (!FleetDirectInstall.downloadMatches(row, asset, archive.certs, digest)) {
                return fail(FleetUpdateFailure.REFUSED, "Refused: the download's checksum or signer doesn't match. The feed may be out of date. Nothing was installed.")
            }
            if (!FleetPlanner.packageMatchesRow(row, archive.packageName)) {
                return fail(FleetUpdateFailure.REFUSED, "Refused: the download is ${archive.packageName ?: "not a readable app"}, not $appId. Nothing was installed.")
            }

            val app = VictorLaunchApp.instance
            val inputs =
                FleetRouteInputs(
                    sdkInt = Build.VERSION.SDK_INT,
                    isUpdate = row.installedVersionCode != null,
                    weAreInstaller = FleetUpdates.installerOf(ctx, appId) == ctx.packageName,
                    silentAllowed = FleetUpdates.silentAllowed(ctx),
                    shizukuReady = app.privileged.isReady(),
                    rootAllowed = settings.isRootShellAllowed(),
                )
            var lastError: String? = null
            for (route in FleetUpdateRules.routes(inputs)) {
                report(FleetUpdateState.Installing(route))
                when (route) {
                    FleetInstallRoute.SHIZUKU, FleetInstallRoute.ROOT -> {
                        val result = runInterruptible(Dispatchers.IO) {
                            if (route == FleetInstallRoute.SHIZUKU) app.privileged.installApk(apk) else rootInstall(settings, apk, ctx.packageName)
                        }
                        Log.i(LOG, "$appId via ${route.name}: ${result.detail}")
                        if (result.ok) {
                            FleetUpdates.finished(ctx, appId, appName, route)
                            return Result.success()
                        }
                        lastError = "${route.label}: ${result.detail.removePrefix("error: ")}"
                    }
                    FleetInstallRoute.SESSION_NO_PROMPT, FleetInstallRoute.SESSION_PROMPT -> {
                        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                            val why = "Allow installs from VictorLaunch (Install / Update shows the button), then tap Update again."
                            return fail(FleetUpdateFailure.INSTALL, lastError?.let { "$why ($it)" } ?: why)
                        }
                        runInterruptible(Dispatchers.IO) { commitSession(ctx, apk, route) }
                        // Android answers in FleetInstallResultReceiver: done, failed, or a tap to confirm.
                        return Result.success()
                    }
                }
            }
            return fail(FleetUpdateFailure.INSTALL, lastError ?: "No way to install")
        } catch (e: CancellationException) {
            FleetUpdates.clear(appId)
            throw e
        } catch (e: Exception) {
            return fail(FleetUpdateFailure.INSTALL, e.message ?: "install failed")
        } finally {
            file?.delete()
        }
    }

    private var lastProgressAt = 0L

    private fun report(state: FleetUpdateState) {
        FleetUpdates.set(appId, state)
        val now = System.currentTimeMillis()
        if (state is FleetUpdateState.Downloading && now - lastProgressAt < 700 && state.doneBytes < state.totalBytes) return
        lastProgressAt = now
        FleetUpdates.showProgress(applicationContext, appId, appName, state, id)
    }

    private fun fail(reason: FleetUpdateFailure, message: String): Result {
        FleetUpdates.failed(applicationContext, appId, appName, FleetUpdateState.Failed(reason, message))
        return Result.failure()
    }

    private fun networkFailure(message: String): Result {
        if (FleetUpdateRules.shouldRetry(FleetUpdateFailure.NETWORK, runAttemptCount)) {
            report(FleetUpdateState.Queued)
            return Result.retry()
        }
        return fail(FleetUpdateFailure.NETWORK, "Download failed after ${FleetUpdateRules.MAX_ATTEMPTS} tries: $message")
    }

    /** PackageInstaller session; asks Android to skip the prompt where it allows (Android 12+). */
    private fun commitSession(ctx: Context, apk: File, route: FleetInstallRoute) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(appId)
        if (FleetUpdateRules.requestNoPrompt(Build.VERSION.SDK_INT) && Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val callback =
                    Intent(ctx, FleetInstallResultReceiver::class.java)
                        .putExtra(FleetUpdates.KEY_APP, appId)
                        .putExtra(FleetUpdates.KEY_NAME, appName)
                        .putExtra(FleetUpdates.KEY_ROUTE, route.name)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(ctx, sessionId, callback, flags).intentSender)
            }
        } catch (e: Exception) {
            try {
                installer.abandonSession(sessionId)
            } catch (_: Exception) {
            }
            throw e
        }
    }

    /** `su -c "pm install -r -S <size> …"` with the APK on stdin. Only after Dev panel → Allow root. */
    private fun rootInstall(settings: AppSettings, apk: File, installer: String): PrivilegedResult {
        if (!settings.isRootShellAllowed()) return PrivilegedResult(false, "Root is not allowed (Dev panel → Allow root)")
        return try {
            val argv = FleetUpdateRules.pmInstallArgv(apk.length(), installer)
            val p = ProcessBuilder("su", "-c", ShellQuote.join(argv)).redirectErrorStream(true).start()
            val out = StringBuilder()
            val reader = Thread { out.append(p.inputStream.bufferedReader().readText()) }.also { it.start() }
            apk.inputStream().use { input -> p.outputStream.use { input.copyTo(it) } }
            if (!p.waitFor(180, TimeUnit.SECONDS)) {
                p.destroy()
                return PrivilegedResult(false, "timed out")
            }
            reader.join(5_000)
            val text = out.toString()
            if (FleetUpdateRules.pmSucceeded(text)) PrivilegedResult(true, "ok") else PrivilegedResult(false, FleetUpdateRules.pmFailureReason(text))
        } catch (e: Exception) {
            PrivilegedResult(false, e.message ?: "su unavailable")
        }
    }

    private companion object {
        const val LOG = "VictorLaunch/Update"
    }
}
