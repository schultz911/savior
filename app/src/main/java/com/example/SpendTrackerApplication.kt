package com.example

import android.app.Application
import com.example.data.finishPendingRestore
import com.example.data.AppDatabase
import com.example.data.ExpensePreferences
import com.example.data.ExpenseRepository
import com.example.service.LiveExpenditureNotificationService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// A failed maintenance step must not cancel the remaining recovery work.
internal suspend fun runAppTask(name: String, task: suspend () -> Unit) {
    try {
        task()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.e("SpendTrackerApp", "$name failed", e)
    }
}

class SpendTrackerApplication : Application(), androidx.work.Configuration.Provider {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    internal val exchangeRates by lazy { com.example.data.ExchangeRates(this) }

    internal fun refreshDisplayAmounts() {
        appScope.launch {
            runAppTask("Display amount conversion") {
                exchangeRates.refresh(database.expenseDao(), preferences)
            }
            refreshLiveBarIfEnabled()
        }
    }

    private suspend fun refreshLiveBarIfEnabled() {
        runAppTask("Live bar refresh") {
            if (preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(this)
            }
        }
    }

    lateinit var database: AppDatabase
        private set

    lateinit var repository: ExpenseRepository
        private set

    lateinit var preferences: ExpensePreferences
        private set

    override fun onCreate() {
        super.onCreate()

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            android.util.Log.e("SpendTrackerApp", "Uncaught exception on thread [${thread.name}]", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        database = AppDatabase.getDatabase(this)
        preferences = ExpensePreferences(this)
        if (preferences.restorePending) {
            // Only an interrupted restore needs to finish before the first reader starts.
            try {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    preferences.finishPendingRestore(database.expenseDao())
                }
            } catch (error: Exception) {
                android.util.Log.e("SpendTrackerApp", "Restore recovery pending", error)
            }
        }
        repository = ExpenseRepository(
            this,
            database.expenseDao(),
            preferences,
            database.merchantRuleDao(),
            database.instrumentRuleDao()
        )

        // Create notification channels synchronously (~1-2ms) so fresh-install SMS broadcasts never drop alerts
        LiveExpenditureNotificationService.createNotificationChannel(this)
        com.example.service.SpendAlertManager.createNotificationChannels(this)

        // Defer WorkManager SQLite scheduling and live notification sync off the cold-start main thread
        appScope.launch {
            runAppTask("Export cleanup") {
                com.example.util.ExcelExportHelper.pruneExports(this@SpendTrackerApplication)
            }
            refreshDisplayAmounts()
            runAppTask("SMS name repair") { repository.repairUnnamedSmsTransactions() }
            com.example.service.SmsCatchUpWorker.schedule(this@SpendTrackerApplication)
            com.example.service.WeeklySpendDigestWorker.schedule(this@SpendTrackerApplication)
            refreshLiveBarIfEnabled()
        }
    }
}
