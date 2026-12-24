package com.victorious.launch.test

import android.app.Application
import android.os.Build
import android.os.StrictMode
import android.util.Log
import androidx.test.runner.AndroidJUnitRunner
import leakcanary.AppWatcher
import java.util.concurrent.Executors

/**
 * Runs the device tests with StrictMode and LeakCanary switched on inside the test process.
 *
 * Both live only here (androidTest), so the debug APK that goes to phones is unchanged.
 * StrictMode violations are written to `test-artifacts/strictmode.txt` in VictorLaunch's
 * external files folder; CI pulls the folder and puts a count in the job summary.
 */
class VictorLaunchTestRunner : AndroidJUnitRunner() {
    override fun callApplicationOnCreate(app: Application) {
        installStrictMode()
        super.callApplicationOnCreate(app)
        // LeakCanary's own installer is a ContentProvider in the test APK, which does not run in
        // VictorLaunch's process, so install the watchers by hand.
        if (!AppWatcher.isInstalled) {
            runCatching { AppWatcher.manualInstall(app) }
                .onFailure { Log.w(TAG, "LeakCanary watchers not installed", it) }
        }
        TestArtifacts.init(app)
    }

    private fun installStrictMode() {
        val thread =
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
        val vm =
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .detectFileUriExposure()
                .detectContentUriWithoutPermission()
                .penaltyLog()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vm.detectUnsafeIntentLaunch()
            vm.detectIncorrectContextUse()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val executor = Executors.newSingleThreadExecutor()
            thread.penaltyListener(executor) { v -> StrictModeLog.record("thread", v) }
            vm.penaltyListener(executor) { v -> StrictModeLog.record("vm", v) }
        }
        StrictMode.setThreadPolicy(thread.build())
        StrictMode.setVmPolicy(vm.build())
    }

    private companion object {
        const val TAG = "VictorLaunchTest"
    }
}
