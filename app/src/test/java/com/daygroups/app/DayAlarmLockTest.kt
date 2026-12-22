package com.daygroups.app

import com.daygroups.app.alarm.DayAlarmRunner
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test

class DayAlarmLockTest {
    /** A save holds the lock from the main thread while a ring blocks that thread waiting for it. */
    @Test fun blockingTheCallersThreadForTheLockDoesNotDeadlock() {
        val main = Executors.newSingleThreadExecutor()
        val scope = CoroutineScope(main.asCoroutineDispatcher())
        val held = CompletableFuture<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            scope.launch {
                DayAlarmRunner.locked {
                    held.complete(Unit)
                    release.await()
                }
            }
            held.get(5, TimeUnit.SECONDS)
            // A second save queued behind the first must not need the blocked thread either.
            scope.launch { DayAlarmRunner.locked { } }
            val ring = main.submit {
                runBlocking(Dispatchers.IO) {
                    release.complete(Unit)
                    DayAlarmRunner.locked { }
                }
            }
            ring.get(5, TimeUnit.SECONDS)
        } finally {
            main.shutdownNow()
        }
    }
}
