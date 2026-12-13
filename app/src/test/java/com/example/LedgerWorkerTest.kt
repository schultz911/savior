package com.example

import android.database.sqlite.SQLiteDatabaseLockedException
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.work.ListenableWorker.Result
import androidx.work.Operation
import com.example.service.SmsCatchUpWorker
import com.example.service.logCompletion
import com.example.service.runLedgerWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerWorkerTest {
    @Test fun failedMaintenanceLeavesLaterTasksRunnable() = runBlocking {
        val calls = mutableListOf<String>()
        runAppTask("repair") { throw SQLiteDatabaseLockedException() }
        runAppTask("schedule") { calls.add("schedule") }
        runAppTask("conversion") { error("bad row") }
        runAppTask("refresh") { calls.add("refresh") }
        assertEquals(listOf("schedule", "refresh"), calls)
        assertEquals(listOf("repair failed", "conversion failed"),
            ShadowLog.getLogsForTag("SpendTrackerApp").map { it.msg }
                .filter { it == "repair failed" || it == "conversion failed" })
    }

    @Test(expected = CancellationException::class)
    fun appMaintenancePropagatesCancellation() {
        runBlocking { runAppTask("repair") { throw CancellationException() } }
    }

    @Test fun schedulingLogsOnlyTerminalOutcomes() {
        fun pending(action: String): CallbackToFutureAdapter.Completer<Operation.State.SUCCESS> {
            lateinit var handle: CallbackToFutureAdapter.Completer<Operation.State.SUCCESS>
            val future = CallbackToFutureAdapter.getFuture<Operation.State.SUCCESS> { handle = it; action }
            val operation = object : Operation {
                override fun getState() = error("No lifecycle owner")
                override fun getResult() = future
            }
            operation.logCompletion(action)
            return handle
        }
        fun messages() = ShadowLog.getLogsForTag("LedgerWorker").map { it.msg }
            .filter { it.startsWith("test ") }

        val success = pending("test schedule")
        val failure = pending("test enqueue")
        val cancelled = pending("test cancellation")
        assertEquals(emptyList<String>(), messages())
        failure.setException(SQLiteDatabaseLockedException())
        success.set(Operation.SUCCESS)
        cancelled.setCancelled()
        assertEquals(listOf("test enqueue failed", "test schedule completed", "test cancellation failed"), messages())
    }

    @Test fun retriesAreBoundedAndInvalidRequestsArePermanent() = runBlocking {
        assertEquals(Result.success(), runLedgerWork(0) {})
        assertEquals(Result.retry(), runLedgerWork(0) { throw SQLiteDatabaseLockedException() })
        assertEquals(Result.retry(), runLedgerWork(2) { throw java.util.concurrent.ExecutionException(Exception()) })
        assertEquals(Result.failure(), runLedgerWork(3) { throw SQLiteDatabaseLockedException() })
        assertEquals(Result.failure(), runLedgerWork(0) { throw IllegalArgumentException() })
    }

    @Test fun catchUpRefreshesIndependentlyAndReportsFailure() = runBlocking {
        var calls = 0
        val locked: suspend () -> Unit = { throw SQLiteDatabaseLockedException() }
        val ok: suspend () -> Unit = { calls++ }
        assertEquals(Result.retry(), SmsCatchUpWorker.runCatchUp(0, {}, locked, ok))
        assertEquals(1, calls)
        assertEquals(Result.retry(), SmsCatchUpWorker.runCatchUp(0, locked, ok, ok))
        assertEquals(3, calls)
        assertEquals(Result.failure(), SmsCatchUpWorker.runCatchUp(3, locked, ok, ok))
        assertEquals(5, calls)
        assertEquals(Result.retry(), SmsCatchUpWorker.runCatchUp(1, {}, ok, locked))
        assertEquals(Result.failure(), SmsCatchUpWorker.runCatchUp(3, {}, locked, locked))
        assertEquals(Result.failure(), SmsCatchUpWorker.runCatchUp(0, {}, ok) { throw SecurityException() })
        assertEquals(Result.success(), SmsCatchUpWorker.runCatchUp(0, {}, ok, ok))
    }

    @Test(expected = CancellationException::class)
    fun cancelledRefreshDoesNotStartAnotherStep() {
        runBlocking {
            SmsCatchUpWorker.runCatchUp(0, {}, { throw CancellationException() }, { error("Unexpected refresh") })
        }
    }

    @Test(expected = CancellationException::class)
    fun preservesCancellation() {
        runBlocking { runLedgerWork(0) { throw CancellationException() } }
    }
}
