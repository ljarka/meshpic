package com.github.ljarka.meshpic.feature.people

import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import java.time.LocalDateTime
import java.time.ZoneId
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
class PeopleViewModelTest {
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

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun separatesPeopleHeardInTheLastDay() = runTest {
        val now = LocalDateTime.of(2026, 1, 1, 12, 0)
        val epoch = now.atZone(ZoneId.systemDefault()).toEpochSecond()
        val radio = FakeRadio()
        val viewModel = PeopleViewModel(radio) { now }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val nodes = listOf(
            MeshNode("ahead", "clock ahead", epoch + 500, 1),
            MeshNode("a", "a", epoch - 125, 0),
            MeshNode("old", "old", epoch - 24 * 3600, 0),
            MeshNode("never", "never", null, null),
        )
        radio.state.value = RadioState.Connected(RadioDetails("Me", null, null, false, emptyList(), nodes))
        val state = viewModel.uiState.value
        assertEquals(listOf("ahead" to 0L, "a" to 2L), state.recent.map { it.node.id to it.minutesAgo })
        assertEquals(listOf("old", "never"), state.earlier.map { it.node.id })
    }
}
