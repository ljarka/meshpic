package com.github.ljarka.meshpic.feature.conversations

import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test

class ConversationsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val today = LocalDate.of(2026, 1, 10)

    private fun message(text: String, sender: String?, daysAgo: Long = 0) = ChatMessage(
        1,
        text,
        sender,
        today.minusDays(daysAgo).atTime(12, 0).atZone(ZoneId.systemDefault()).toEpochSecond(),
        MessageStatus.RECEIVED,
    )

    private val state = ConversationsUiState(
        today = today,
        link = RadioLink.CONNECTED,
        isLoading = false,
        private = listOf(
            Conversation("!00000005", "Anna", true, true, false, 0, message("Are you coming to the lake?", "Anna"), 2),
            Conversation("family", "Family", false, true, false, 3, message("Back at six", null, 1), 0),
            Conversation("!0000beef", "!0000beef", true, true, false, 0, message("Hello!", "!0000beef", 5), 0),
        ),
        open = listOf(
            Conversation("near", "MediumFast", false, false, true, 0, message("Good morning", "Hilltop"), 120),
            Conversation("city", "City", false, false, false, 2, null, 0),
        ),
    )

    private fun shot(state: ConversationsUiState, ask: Boolean = false, dark: Boolean = false) =
        paparazzi.snap(dark = dark) { ConversationsContent(state, ask, { _, _ -> }, {}, {}, {}) }

    @Test
    fun list() = shot(state)

    @Test
    fun listDark() = shot(state, dark = true)

    @Test
    fun offline() = shot(state.copy(link = RadioLink.OFFLINE))

    @Test
    fun firstTime() = shot(state.copy(private = emptyList()), ask = true)
}
