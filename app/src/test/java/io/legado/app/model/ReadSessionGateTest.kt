package io.legado.app.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ReadSessionGateTest {
    @Test
    fun staleCompletionCannotApplyAfterSessionSwitch() {
        val gate = ReadSessionGate()
        val sessionA = gate.begin()
        assertTrue(gate.finish(sessionA))
        var applied = false
        val releaseA = CountDownLatch(1)
        val readyA = CountDownLatch(1)
        val completion = Thread {
            readyA.countDown()
            releaseA.await()
            gate.complete(sessionA) { applied = true }
        }.apply { start() }

        assertTrue(readyA.await(1, TimeUnit.SECONDS))
        gate.begin()
        releaseA.countDown()
        completion.join(1000)
        assertFalse(applied)
    }

    @Test
    fun currentCompletionAppliesOnce() {
        val gate = ReadSessionGate()
        val session = gate.begin()
        assertTrue(gate.finish(session))
        var applied = false

        assertTrue(gate.complete(session) { applied = true })
        assertTrue(applied)
    }

    @Test
    fun newSessionDoesNotAcceptEffectsBeforePublication() {
        val gate = ReadSessionGate()
        val session = gate.begin()
        var applied = false

        assertFalse(gate.isCurrent(session))
        assertFalse(gate.complete(session) { applied = true })
        assertFalse(applied)
        assertTrue(gate.finish(session))
        assertTrue(gate.isCurrent(session))
    }

    @Test
    fun sessionSwitchWaitsForGuardedEffects() {
        val gate = ReadSessionGate()
        val session = gate.begin()
        assertTrue(gate.finish(session))
        val effectsStarted = CountDownLatch(1)
        val releaseEffects = CountDownLatch(1)
        val sessionSwitched = CountDownLatch(1)
        val completion = Thread {
            gate.complete(session) {
                effectsStarted.countDown()
                releaseEffects.await()
            }
        }.apply { start() }

        assertTrue(effectsStarted.await(1, TimeUnit.SECONDS))
        val switch = Thread {
            gate.begin()
            sessionSwitched.countDown()
        }.apply { start() }

        assertFalse(sessionSwitched.await(100, TimeUnit.MILLISECONDS))
        releaseEffects.countDown()
        completion.join(1000)
        switch.join(1000)

        assertTrue(sessionSwitched.await(1, TimeUnit.SECONDS))
    }
}
