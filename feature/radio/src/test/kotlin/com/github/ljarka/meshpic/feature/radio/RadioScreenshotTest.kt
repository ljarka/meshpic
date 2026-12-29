package com.github.ljarka.meshpic.feature.radio

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import org.junit.Rule
import org.junit.Test

class RadioScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val connected = RadioUiState.Connected(
        details = RadioDetails(
            name = "Kitchen window",
            firmware = "2.7.26",
            batteryPercent = 84,
            pluggedIn = false,
            channels = listOf(
                MeshChannel(0, "MediumFast", isPrimary = true, security = ChannelSecurity.PUBLIC_KEY),
                MeshChannel(1, "family", isPrimary = false, security = ChannelSecurity.PRIVATE),
                MeshChannel(2, "test", isPrimary = false, security = ChannelSecurity.OPEN),
            ),
            nodes = emptyList(),
        ),
        nodes = listOf(
            NodeRow(MeshNode("!00000001", "Hilltop relay", 1, 0), 0),
            NodeRow(MeshNode("!00000002", "Anna", 1, 1), 12),
            NodeRow(MeshNode("!00000003", "Old mill", 1, 4), 190),
            NodeRow(MeshNode("!00000004", "!00000004", null, null), null),
        ),
        reconnecting = false,
    )

    private fun shot(state: RadioUiState, dark: Boolean = false) =
        paparazzi.snap(dark = dark) { RadioContent(state, {}, {}, {}, {}, {}) }

    @Test
    fun permission() = shot(RadioUiState.PermissionNeeded)

    @Test
    fun searchingEmpty() = shot(RadioUiState.Searching(emptyList()))

    @Test
    fun searchingAfterFailure() = shot(
        RadioUiState.Searching(listOf(FoundRadio("AA:BB", "M1_1234", -61)), RadioFailure.NOT_REACHABLE),
    )

    @Test
    fun connected() = shot(connected)

    @Test
    fun connectedDark() = shot(connected, dark = true)

    @Test
    fun reconnecting() = shot(connected.copy(reconnecting = true))
}
