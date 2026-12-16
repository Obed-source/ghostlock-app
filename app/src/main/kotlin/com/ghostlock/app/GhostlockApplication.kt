package com.ghostlock.app

import android.app.Application
import com.ghostlock.app.domain.repository.GhostlockRepository

/** Application composition root. Owns one repository instance for the process lifetime. */
class GhostlockApplication : Application() {
    private val runtime: GhostlockRuntime by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        GhostlockRuntime(this)
    }

    /** Narrow, read-only capability exposed to the startup broadcast receiver. */
    val startupValidationData: StartupValidationData
        get() = runtime.startupValidationData

    /** Full repository is reserved for the interactive application layer. */
    internal fun repositoryForUi(): GhostlockRepository = runtime.repositoryForUi()
}
