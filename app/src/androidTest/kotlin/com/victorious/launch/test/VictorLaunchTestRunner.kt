package com.victorious.launch.test

import android.app.Application
import android.os.Build
import android.os.StrictMode
import androidx.test.runner.AndroidJUnitRunner
import java.util.concurrent.Executors

/**
 * Runs the device tests with StrictMode switched on inside the test process.
 *
 * It lives only here (androidTest), so the debug APK that goes to phones is unchanged.
 * (LeakCanary was tried and dropped: its heap-dump code reads string resources that exist in the
 * test APK but not in VictorLaunch, and crashed the process. Leaked Activities are counted from
 * `dumpsys meminfo` instead, see [Device.activityCount].)
 * StrictMode violations are written to `test-artifacts/strictmode.txt` in VictorLaunch's
 * external files folder; CI pulls the folder and puts a count in the job summary.
 */
class VictorLaunchTestRunner : AndroidJUnitRunner() {
    override fun callApplicationOnCreate(app: Application) {
        installStrictMode()
        super.callApplicationOnCreate(app)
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
}
