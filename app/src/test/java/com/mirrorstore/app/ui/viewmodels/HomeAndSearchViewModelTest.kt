package com.mirrorstore.app.ui.viewmodels

import app.cash.turbine.test
import com.mirrorstore.app.data.repository.StoreUserDataRepository
import com.mirrorstore.app.data.source.catalog.FallbackSeedCatalog
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreSection
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.ui.screens.home.HomeViewModel
import com.mirrorstore.app.ui.screens.search.SearchViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

class HomeAndSearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var apkSource: ApkSource
    private lateinit var userDataRepository: StoreUserDataRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        apkSource = mockk(relaxed = true)
        userDataRepository = mockk(relaxed = true)
        every { userDataRepository.observeSearchHistory() } returns flowOf(listOf("Firefox", "Signal"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `HomeViewModel loads feed and switches section cleanly`() = runTest {
        val sampleFeed = FallbackSeedCatalog.feedFor(StoreContentType.APPS)
        coEvery {
            apkSource.getStoreFeed(StoreContentType.APPS, any(), any())
        } returns Result.success(sampleFeed)

        val vm = HomeViewModel(apkSource)
        vm.loadFeed(StoreContentType.APPS)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.feed)
        assertEquals(StoreSection.FOR_YOU, state.selectedSection)

        vm.selectSection(StoreSection.TOP_CHARTS)
        advanceUntilIdle()
        assertEquals(StoreSection.TOP_CHARTS, vm.selectedSectionOrCurrent())
    }

    @Test
    fun `HomeViewModel exposes error message on network failure`() = runTest {
        coEvery {
            apkSource.getStoreFeed(any(), any(), any())
        } returns Result.failure(IOException("Rate limit active"))

        val vm = HomeViewModel(apkSource)
        vm.loadFeed(StoreContentType.APPS)
        advanceUntilIdle()

        assertEquals("Rate limit active", vm.uiState.value.errorMessage)
    }

    @Test
    fun `SearchViewModel debounces input, records search history, and emits results`() = runTest {
        val expected = FallbackSeedCatalog.apps.take(2)
        coEvery { apkSource.searchApps("firefox", any()) } returns Result.success(expected)

        val vm = SearchViewModel(apkSource, userDataRepository)
        vm.uiState.test {
            val initial = awaitItem()
            assertEquals("", initial.query)

            vm.submitSearch("firefox")
            advanceUntilIdle()

            val finalState = expectMostRecentItem()
            assertEquals(2, finalState.results.size)
            assertFalse(finalState.isSearching)
            coVerify { userDataRepository.recordSearch("firefox") }
        }
    }

    private fun HomeViewModel.selectedSectionOrCurrent(): StoreSection = uiState.value.selectedSection
}
