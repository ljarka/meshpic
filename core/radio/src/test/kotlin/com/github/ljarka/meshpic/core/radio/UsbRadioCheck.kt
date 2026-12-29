package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.meshtastic.sdk.transport.serial.JvmSerialPorts

/**
 * The real repository against a real radio on USB, read only. Skipped unless asked for:
 * `MESHPIC_USB_RADIO=/dev/cu.usbmodemXXXX ./gradlew :core:radio:testDebugUnitTest --tests '*UsbRadioCheck' -i`
 */
class UsbRadioCheck {
    @Test
    fun readsChannelsAndNodes() {
        val port = System.getenv("MESHPIC_USB_RADIO")
        assumeTrue(port != null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val repository =
            MeshtasticRadioRepository(scope, InMemoryMessageStore(), InMemoryRadioMemory(), {
                error("read only")
            }) { JvmSerialPorts.open(it) }
        runBlocking {
            repository.connect(port!!)
            withTimeout(45_000) { repository.state.first { it is RadioState.Connected || it is RadioState.Failed } }
            delay(1_000)
            val state = repository.state.value
            assertTrue("$state", state is RadioState.Connected)
            val details = (state as RadioState.Connected).details
            println(
                "USB: firmware ${details.firmware}, battery ${details.batteryPercent}, plugged ${details.pluggedIn}",
            )
            println("USB: channels ${details.channels.map { "${it.index} ${it.security} primary=${it.isPrimary}" }}")
            println("USB: nodes ${details.nodes.size}, direct ${details.nodes.count { it.hopsAway == 0 }}")
            assertTrue(details.channels.isNotEmpty())
            repository.disconnect()
            withTimeout(10_000) { repository.state.first { it == RadioState.Disconnected } }
        }
        scope.cancel()
    }
}
