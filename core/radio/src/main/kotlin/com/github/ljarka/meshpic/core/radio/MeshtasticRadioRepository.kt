package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.meshtastic.sdk.ConnectionState
import org.meshtastic.sdk.InMemoryStorageProvider
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.nodeMap
import org.meshtastic.sdk.transport.ble.BleAdapterUnavailableException
import org.meshtastic.sdk.transport.ble.BleScanner

/**
 * One connection to a Meshtastic radio at a time. Reads only: the SDK's clock sync on connect,
 * which is a write, is switched off.
 */
internal class MeshtasticRadioRepository(
    private val scope: CoroutineScope,
    private val openTransport: (address: String) -> RadioTransport,
) : RadioRepository {
    private val mutableState = MutableStateFlow<RadioState>(RadioState.Disconnected)
    override val state: StateFlow<RadioState> = mutableState.asStateFlow()

    private var session: Job? = null

    override fun scan(): Flow<List<FoundRadio>> = BleScanner.scan()
        .runningFold(emptyMap<String, FoundRadio>()) { found, radio ->
            // An advertisement can come without the name; keep the one already seen.
            val name = radio.name ?: found[radio.address]?.name
            found + (radio.address to FoundRadio(radio.address, name, radio.rssi))
        }
        .map { found -> found.values.sortedByDescending { it.rssi ?: Int.MIN_VALUE } }

    @Synchronized
    override fun connect(address: String) {
        val previous = session
        mutableState.value = RadioState.Connecting
        session = scope.launch {
            previous?.cancelAndJoin()
            mutableState.value = RadioState.Connecting
            run(address)
        }
    }

    @Synchronized
    override fun disconnect() {
        val previous = session ?: return
        session = scope.launch {
            previous.cancelAndJoin()
            mutableState.value = RadioState.Disconnected
        }
    }

    private suspend fun run(address: String) {
        var client: RadioClient? = null
        try {
            client = RadioClient.Builder()
                .transport(openTransport(address))
                .storage(InMemoryStorageProvider())
                .autoSyncTimeOnConnect(false)
                .build()
            client.connect()
            client.publishState()
        } catch (e: MeshtasticException) {
            mutableState.value = RadioState.Failed(e.toFailure())
        } finally {
            withContext(NonCancellable) { client?.disconnect() }
        }
    }

    private suspend fun RadioClient.publishState() {
        combine(connection, ownNode, configBundle, channels, nodeMap()) { connection, own, config, channels, nodes ->
            when (connection) {
                is ConnectionState.Failed -> RadioState.Failed(connection.cause.toFailure())

                else -> RadioState.Connected(
                    details = radioDetails(own, config, channels.orEmpty(), nodes),
                    reconnecting = connection !is ConnectionState.Connected &&
                        connection !is ConnectionState.DeviceSleeping,
                )
            }
        }.collect { mutableState.value = it }
    }
}

internal fun Throwable.toFailure(): RadioFailure = when {
    generateSequence(this) { it.cause }.any { it is BleAdapterUnavailableException } -> RadioFailure.BLUETOOTH_OFF
    this is MeshtasticException.FirmwareTooOld -> RadioFailure.UNSUPPORTED_FIRMWARE
    else -> RadioFailure.NOT_REACHABLE
}
