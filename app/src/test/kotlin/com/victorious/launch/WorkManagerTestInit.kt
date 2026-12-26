package com.victorious.launch

import android.content.Context
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Test-only: WorkManager's startup initializer is disabled in the app manifest. */
@Implements(com.victorious.launch.github.GitHubRefresh::class)
class ShadowGitHubRefreshNoWorkManager {
    companion object {
        @Implementation
        @JvmStatic
        fun schedule(context: Context) {
            // no-op in unit tests
        }
    }
}
