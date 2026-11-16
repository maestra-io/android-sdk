package io.maestra.mobile_sdk.di.modules

import androidx.room.Room
import io.maestra.mobile_sdk.monitoring.MonitoringInteractorImpl
import io.maestra.mobile_sdk.monitoring.data.checkers.LogStoringDataCheckerImpl
import io.maestra.mobile_sdk.monitoring.data.mappers.MonitoringMapper
import io.maestra.mobile_sdk.monitoring.data.repositories.MonitoringRepositoryImpl
import io.maestra.mobile_sdk.monitoring.data.room.MonitoringDatabase
import io.maestra.mobile_sdk.monitoring.data.room.dao.MonitoringDao
import io.maestra.mobile_sdk.monitoring.domain.interfaces.*
import io.maestra.mobile_sdk.monitoring.domain.managers.LogRequestDataManagerImpl
import io.maestra.mobile_sdk.monitoring.domain.managers.LogResponseDataManagerImpl
import java.io.File

internal const val MONITORING_DATABASE_NAME = "MonitoringDatabase"

internal fun MonitoringModule(
    appContextModule: AppContextModule,
    apiModule: ApiModule,
    dataModule: DataModule,
): MonitoringModule = object : MonitoringModule,
    AppContextModule by appContextModule,
    ApiModule by apiModule,
    DataModule by dataModule {

    override val monitoringMapper: MonitoringMapper by lazy { MonitoringMapper() }

    override val monitoringRepository: MonitoringRepository by lazy {
        MonitoringRepositoryImpl(
            monitoringDao = monitoringDao,
            monitoringMapper = monitoringMapper,
            gson = gson,
            logStoringDataChecker = logStoringDataChecker,
            monitoringValidator = monitoringValidator,
            gatewayManager = gatewayManager
        )
    }

    override val logResponseDataManager: LogResponseDataManager by lazy {
        LogResponseDataManagerImpl()
    }

    override val logRequestDataManager: LogRequestDataManager by lazy {
        LogRequestDataManagerImpl()
    }

    override val logStoringDataChecker: LogStoringDataChecker by lazy {
        LogStoringDataCheckerImpl(
            File(
                "${
                    appContext.filesDir.absolutePath.replace(
                        "files",
                        "databases"
                    )
                }/$MONITORING_DATABASE_NAME"
            )
        )
    }
    override val monitoringInteractor: MonitoringInteractor by lazy {
        MonitoringInteractorImpl(
            mobileConfigRepository = mobileConfigRepository,
            monitoringRepository = monitoringRepository,
            logResponseDataManager = logResponseDataManager,
            logRequestDataManager = logRequestDataManager
        )
    }
    override val monitoringDatabase: MonitoringDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            MonitoringDatabase::class.java,
            MONITORING_DATABASE_NAME
        )
            .fallbackToDestructiveMigration()
            .addMigrations(MonitoringDatabase.MIGRATION_1_2)
            .build()
    }

    override val monitoringDao: MonitoringDao by lazy {
        monitoringDatabase.monitoringDao()
    }
}
