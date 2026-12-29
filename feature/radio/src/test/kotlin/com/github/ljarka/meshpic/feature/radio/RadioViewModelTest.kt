package com.github.ljarka.meshpic.feature.radio

import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadioViewModelTest {
    private class FakeRadio : RadioRepository {
        override val state = MutableStateFlow<RadioState>(RadioState.Disconnected)
        val found = MutableStateFlow<List<FoundRadio>>(emptyList())
        var scanError: Exception? = null
        var scans = 0
        var connectedTo: String? = null

        override fun scan(): Flow<List<FoundRadio>> = flow {
            scans++
            scanError?.let { throw it }
            found.collect { emit(it) }
        }

        override fun connect(address: String) {
            connectedTo = address
        }

        override suspend fun send(channelId: String, text: String) = Unit

        override fun disconnect() {
            state.value = RadioState.Disconnected
        }
    }

    private val now = LocalDateTime.of(2026, 1, 1, 12, 0)
    private val radio = FakeRadio()
    private val viewModel by lazy { RadioViewModel(radio) { now } }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.show() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun doesNotSearchWithoutPermission() = runTest {
        show()
        assertEquals(RadioUiState.PermissionNeeded, viewModel.uiState.value)
        assertEquals(0, radio.scans)
    }

    @Test
    fun showsFoundRadiosAndConnectsToTheChosenOne() = runTest {
        show()
        viewModel.onPermissionResult(true)
        val found = listOf(FoundRadio("AA", "M1", -50))
        radio.found.value = found
        assertEquals(RadioUiState.Searching(found), viewModel.uiState.value)
        viewModel.onRadioClick("AA")
        assertEquals("AA", radio.connectedTo)
    }

    @Test
    fun aFailedSearchCanBeRepeated() = runTest {
        show()
        radio.scanError = IllegalStateException("off")
        viewModel.onPermissionResult(true)
        assertEquals(RadioUiState.SearchFailed, viewModel.uiState.value)
        radio.scanError = null
        viewModel.onSearchAgain()
        assertEquals(RadioUiState.Searching(emptyList()), viewModel.uiState.value)
    }

    @Test
    fun aFailedConnectionGoesBackToSearchingWithTheReason() = runTest {
        show()
        viewModel.onPermissionResult(true)
        radio.state.value = RadioState.Failed(RadioFailure.NOT_REACHABLE)
        assertEquals(RadioUiState.Searching(emptyList(), RadioFailure.NOT_REACHABLE), viewModel.uiState.value)
    }

    @Test
    fun connectedShowsHowLongAgoNodesWereHeard() = runTest {
        show()
        viewModel.onPermissionResult(true)
        val epoch = now.atZone(ZoneId.systemDefault()).toEpochSecond()
        val nodes = listOf(
            MeshNode("a", "a", epoch - 125, 0),
            MeshNode("ahead", "clock ahead", epoch + 500, 1),
            MeshNode("never", "never", null, null),
        )
        radio.state.value = RadioState.Connected(RadioDetails("Me", null, null, false, emptyList(), nodes))
        val state = viewModel.uiState.value
        assertTrue(state is RadioUiState.Connected)
        assertEquals(listOf(2L, 0L, null), (state as RadioUiState.Connected).nodes.map { it.minutesAgo })
    }
}
