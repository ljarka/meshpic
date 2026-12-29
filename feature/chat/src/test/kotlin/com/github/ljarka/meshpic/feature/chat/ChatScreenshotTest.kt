package com.github.ljarka.meshpic.feature.chat

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test

class ChatScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val time = LocalDateTime.of(2026, 1, 1, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private val messages = listOf(
        ChatMessage(1, "Anyone at the lake?", "Anna", time, MessageStatus.RECEIVED),
        ChatMessage(
            2,
            "Yes, by the boathouse. The path from the car park is flooded.",
            null,
            time,
            MessageStatus.CONFIRMED,
        ),
        ChatMessage(3, "Bringing coffee", null, time, MessageStatus.UNCONFIRMED),
        ChatMessage(4, "Still there?", null, time, MessageStatus.NOT_SENT),
        ChatMessage(5, "On my way", null, time, MessageStatus.SENDING),
    )

    private fun shot(state: ChatUiState, dark: Boolean = false) = paparazzi.snap(dark = dark) {
        ChatContent(state, {}, {})
    }

    @Test
    fun conversation() = shot(ChatUiState("family", messages, ChannelSecurity.PRIVATE))

    @Test
    fun conversationDark() = shot(ChatUiState("family", messages, ChannelSecurity.PRIVATE), dark = true)

    @Test
    fun emptyPublicChannel() = shot(ChatUiState("MediumFast", emptyList(), ChannelSecurity.PUBLIC_KEY))

    @Test
    fun disconnected() = shot(ChatUiState("family", messages.take(1), null))
}
