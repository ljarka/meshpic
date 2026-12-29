package com.github.ljarka.meshpic.feature.people

import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import org.junit.Rule
import org.junit.Test

class PeopleScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val state = PeopleUiState(
        link = RadioLink.CONNECTED,
        recent = listOf(
            PersonRow(MeshNode("!00000001", "Anna", 1, 0, "ANN", canReceiveDirect = true), 0),
            PersonRow(MeshNode("!00000002", "Hilltop relay", 1, 1, "HILL"), 12),
            PersonRow(MeshNode("!0000beef", "!0000beef", 1, 3), 190),
        ),
        earlier = listOf(PersonRow(MeshNode("!00000004", "Old mill", 1, 4, "MILL", canReceiveDirect = true), 4_000)),
    )

    private fun shot(state: PeopleUiState, dark: Boolean = false) =
        paparazzi.snap(dark = dark) { PeopleContent(state, { _, _ -> }, {}) }

    @Test
    fun list() = shot(state)

    @Test
    fun listDark() = shot(state, dark = true)

    @Test
    fun empty() = shot(PeopleUiState(RadioLink.CONNECTED))
}
