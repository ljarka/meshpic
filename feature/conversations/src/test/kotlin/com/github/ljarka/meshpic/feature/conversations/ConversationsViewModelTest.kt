package com.github.ljarka.meshpic.feature.conversations

import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationsViewModelTest {
    private class FakeRadio : RadioRepository {
        override val state = MutableStateFlow<RadioState>(RadioState.Connecting)
        var reconnects = 0
        override val hasKnownRadio = MutableStateFlow(true)
        override val isPaused = false
        override val newMessages = MutableSharedFlow<IncomingMessage>()

        override fun reconnect(): Boolean {
            reconnects++
            return true
        }

        override fun scan(): Flow<List<FoundRadio>> = emptyFlow()

        override fun connect(address: String) = Unit

        override suspend fun send(conversationId: String, text: String) = Unit

        override fun disconnect() = Unit
    }

    private class FakeStore(private val all: List<Conversation>) : MessageStore {
        override fun messages(conversationId: String) = emptyFlow<List<ChatMessage>>()

        override fun conversations() = MutableStateFlow(all)

        override suspend fun markRead(conversationId: String) = Unit

        override suspend fun saveChannels(channels: List<MeshChannel>) = Unit

        override suspend fun saveDirect(nodeId: String, name: String) = Unit

        override suspend fun addIncoming(message: IncomingMessage) = true

        override suspend fun addOutgoing(conversationId: String, text: String, timeEpochSeconds: Long) = 0L

        override suspend fun setStatus(key: Long, status: MessageStatus) = Unit
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun separatesPrivateFromOpenAndOffersToConnect() = runTest {
        val family = Conversation("f", "Family", false, true, false, 1, null, 0)
        val near = Conversation("n", "MediumFast", false, false, true, 0, null, 0)
        val radio = FakeRadio()
        val viewModel =
            ConversationsViewModel(FakeStore(listOf(near, family)), radio) { LocalDateTime.of(2026, 1, 1, 9, 0) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(listOf(family), viewModel.uiState.value.private)
        assertEquals(listOf(near), viewModel.uiState.value.open)
        assertEquals(RadioLink.CONNECTING, viewModel.uiState.value.link)
        radio.state.value = RadioState.Failed(RadioFailure.NOT_REACHABLE)
        assertEquals(RadioLink.OFFLINE, viewModel.uiState.value.link)
        viewModel.onConnect()
        assertEquals(1, radio.reconnects)
    }
}
