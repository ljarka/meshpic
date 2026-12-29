package com.github.ljarka.meshpic.feature.chat

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    private class FakeRadio : RadioRepository {
        override val state = MutableStateFlow<RadioState>(RadioState.Disconnected)
        val sent = mutableListOf<Pair<String, String>>()

        override fun scan(): Flow<List<FoundRadio>> = emptyFlow()

        override fun connect(address: String) = Unit

        override suspend fun send(channelId: String, text: String) {
            sent += channelId to text
        }

        override fun disconnect() = Unit
    }

    private class FakeStore : MessageStore {
        val stored = MutableStateFlow<List<ChatMessage>>(emptyList())

        override fun messages(channelId: String) = stored

        override suspend fun addIncoming(message: IncomingMessage) = Unit

        override suspend fun addOutgoing(channelId: String, text: String, timeEpochSeconds: Long) = 0L

        override suspend fun setStatus(key: Long, status: MessageStatus) = Unit
    }

    private val radio = FakeRadio()
    private val viewModel by lazy { ChatViewModel(ChatRoute("home-id", "Home"), radio, FakeStore()) }
    private val home = MeshChannel(3, "Home", isPrimary = false, security = ChannelSecurity.PRIVATE, id = "home-id")

    private fun connectedWith(vararg channels: MeshChannel) =
        RadioState.Connected(RadioDetails("Me", null, null, false, channels.toList(), emptyList()))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun sendingIsOnOnlyWhileTheRadioHasThisChannel() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(null, viewModel.uiState.value.security)
        radio.state.value = connectedWith(home)
        assertEquals(ChannelSecurity.PRIVATE, viewModel.uiState.value.security)
        radio.state.value = connectedWith(home).copy(reconnecting = true)
        assertEquals(null, viewModel.uiState.value.security)
        radio.state.value = connectedWith(home.copy(id = "other"))
        assertEquals(null, viewModel.uiState.value.security)
    }

    @Test
    fun sendsTrimmedTextToThisChannelAndSkipsEmptyOrTooLong() = runTest {
        viewModel.onSend("  hi ")
        viewModel.onSend("   ")
        viewModel.onSend("x".repeat(201))
        assertEquals(listOf("home-id" to "hi"), radio.sent)
    }

    @Test
    fun theLimitCountsBytesNotLetters() {
        assertTrue(fits("a".repeat(200)))
        assertFalse(fits("ż".repeat(101)))
    }
}
