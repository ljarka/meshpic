package com.github.ljarka.meshpic.feature.channels

import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import org.junit.Rule
import org.junit.Test

class ChannelsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val connected = AddChannelUiState(link = RadioLink.CONNECTED)

    private fun add(state: AddChannelUiState, link: String = "", invitedTo: List<String> = emptyList()) =
        paparazzi.snap { AddChannelContent(state, link, invitedTo, {}, {}, {}, {}, {}) }

    private fun invite(link: String?, dark: Boolean = false) =
        paparazzi.snap(dark = dark) { InviteContent(InviteUiState("Lake", link), {}, {}) }

    @Test
    fun addChannel() = add(connected)

    @Test
    fun invited() = add(connected, "https://meshtastic.org/e/?add=true#example", listOf("Lake"))

    @Test
    fun noRoom() = add(connected.copy(problem = AddChannelProblem.NO_ROOM), "hello")

    @Test
    fun invitation() = invite("https://meshtastic.org/e/?add=true#example-not-a-real-key")

    @Test
    fun invitationDark() = invite("https://meshtastic.org/e/?add=true#example-not-a-real-key", dark = true)

    @Test
    fun invitationWithoutRadio() = invite(null)
}
