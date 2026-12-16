package com.ghostlock.app

import android.content.Context
import com.ghostlock.app.domain.model.ShizukuStatus
import com.ghostlock.app.domain.repository.GhostlockRepository
import com.ghostlock.app.data.AndroidGhostlockRepository
import com.ghostlock.app.domain.model.CpuPair
import com.ghostlock.app.domain.usecase.RunExploitUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Process-scoped runtime. The UI gets the full repository, while startup
 * broadcasts receive only the narrow validation capability below.
 */
internal class GhostlockRuntime(context: Context) {
    private val repository: GhostlockRepository = AndroidGhostlockRepository(context.applicationContext)
    private val runActionUseCase = RunExploitUseCase(repository)
    private val validationMutex = Mutex()

    val startupValidationData: StartupValidationData = object : StartupValidationData {
        override suspend fun validate(): Boolean = validationMutex.withLock {
            withContext(Dispatchers.IO) {
                val snapshot = repository.snapshot()
                val pair = snapshot.cpuPairs.getOrNull(snapshot.selectedCpuPair)
                    ?: return@withContext false
                val profile = repository.profileController().load(snapshot.kernelRelease, pair)

                snapshot.kernelSupported &&
                    profile.hasProfile &&
                    profile.invalidPaths.isEmpty() &&
                    (!snapshot.shizukuEnabled || snapshot.shizukuStatus == ShizukuStatus.READY)
            }
        }

        override suspend fun runAction(
            onLog: (String) -> Unit
        ): Int {
            return withContext(Dispatchers.IO) {
                val snapshot = repository.snapshot()

                val pair = snapshot.cpuPairs.getOrNull(snapshot.selectedCpuPair)
                    ?: return@withContext -1

                runActionUseCase(
                    pair = pair,
                    useShizuku = false,
                    onLog = onLog
                )
            }
        }

    }

    fun repositoryForUi(): GhostlockRepository = repository
}

/**
 * Intentionally exposes no repository, runner, or execution method.
 * This is the only runtime capability available to StartupValidationReceiver.
 */
interface StartupValidationData {
    suspend fun validate(): Boolean

    suspend fun runAction(onLog: (String) -> Unit): Int
}
