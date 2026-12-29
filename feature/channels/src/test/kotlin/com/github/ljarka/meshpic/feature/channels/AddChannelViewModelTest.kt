package com.github.ljarka.meshpic.feature.channels

import com.github.ljarka.meshpic.core.model.AddChannelResult
import com.github.ljarka.meshpic.core.model.ChannelManager
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddChannelViewModelTest {
    private class FakeRadio : RadioRepository {
        override val state = MutableStateFlow<RadioState>(RadioState.Connecting)
        override val hasKnownRadio = MutableStateFlow(true)
        override val isPaused = false
        override val newMessages = MutableSharedFlow<IncomingMessage>()

        override fun reconnect() = true

        override fun scan(): Flow<List<FoundRadio>> = emptyFlow()

        override fun connect(address: String) = Unit

        override suspend fun send(conversationId: String, text: String) = Unit

        override fun disconnect() = Unit
    }

    private class FakeChannels : ChannelManager {
        val created = mutableListOf<String>()
        var result = CompletableDeferred<AddChannelResult>()

        override suspend fun create(name: String): AddChannelResult {
            created += name
            return result.await()
        }

        override suspend fun join(link: String): AddChannelResult = result.await()

        override fun readInvite(link: String) = emptyList<String>()

        override fun inviteLink(conversationId: String): String? = null
    }

    private val channels = FakeChannels()
    private val viewModel by lazy { AddChannelViewModel(channels, FakeRadio()) }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aDoubleTapCreatesOneChannel() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onCreate("Lake")
        viewModel.onCreate("Lake")
        assertEquals(listOf("Lake"), channels.created)
        assertTrue(viewModel.uiState.value.isWorking)
        channels.result.complete(AddChannelResult.Added("id", "Lake"))
        assertEquals(AddChannelUiState.Done("id", "Lake", isNew = true), viewModel.uiState.value.done)
        viewModel.onDoneHandled()
        assertNull(viewModel.uiState.value.done)
    }

    @Test
    fun aProblemIsShownAndCanBeRetried() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        channels.result.complete(AddChannelResult.NoRoom)
        viewModel.onCreate("Lake")
        assertEquals(AddChannelProblem.NO_ROOM, viewModel.uiState.value.problem)
        assertFalse(viewModel.uiState.value.isWorking)
        viewModel.onCreate("Lake")
        assertEquals(2, channels.created.size)
    }

    @Test
    fun theNameLimitCountsBytes() {
        assertTrue(nameFits("elevenchars"))
        assertFalse(nameFits("twelve chars"))
        assertFalse(nameFits("żółwżółw"))
    }
}
