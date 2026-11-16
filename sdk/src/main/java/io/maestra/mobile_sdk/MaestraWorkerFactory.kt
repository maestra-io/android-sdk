package io.maestra.mobile_sdk

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import io.maestra.mobile_sdk.services.MaestraOneTimeEventWorker

internal object MaestraWorkerFactory : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = workerClassName
        .takeIf { it == MaestraOneTimeEventWorker::class.java.name }
        ?.let { MaestraOneTimeEventWorker(appContext, workerParameters) }
}
