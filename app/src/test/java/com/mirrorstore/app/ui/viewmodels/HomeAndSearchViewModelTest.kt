package com.mirrorstore.app.ui.viewmodels

import app.cash.turbine.test
import com.mirrorstore.app.data.repository.StoreUserDataRepository
import com.mirrorstore.app.data.source.catalog.FallbackSeedCatalog
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.AppVersion
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.ResolvedDownload
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreFeed
import com.mirrorstore.app.domain.model.StoreSection
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.ui.screens.home.HomeViewModel
import com.mirrorstore.app.ui.screens.search.SearchViewModel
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

/**
 * Deterministic test double implementing [ApkSource] so Kotlin `Result<T>` inline value classes
 * never encounter JVM bytecode unboxing issues with dynamic proxy mocking.
 */
private class FakeApkSource : ApkSource {
    override val sourceId: String = "fake"
    override val displayName: String = "Fake Source"
    override val baseUrl: String = "https://example.com"

    var feedResponse: Result<StoreFeed> =
        Result.success(FallbackSeedCatalog.feedFor(StoreContentType.APPS))
    var searchResponse: Result<List<AppSummary>> =
        Result.success(FallbackSeedCatalog.apps.take(2))

    override suspend fun getStoreFeed(
        contentType: StoreContentType,
        section: StoreSection,
        forceRefresh: Boolean
    ): Result<StoreFeed> = feedResponse

    override suspend fun searchApps(query: String, page: Int): Result<List<AppSummary>> =
        searchResponse

    override suspend fun getAppDetail(
        appPageUrl: String,
        fallbackSummary: AppSummary?
    ): Result<AppDetail> = Result.success(FallbackSeedCatalog.buildDetailFor(FallbackSeedCatalog.apps.first()))

    override suspend fun getVersionVariants(versionPageUrl: String): Result<List<ApkVariant>> =
        Result.success(emptyList())

    override suspend fun resolveDownload(variant: ApkVariant): Result<ResolvedDownload> =
        Result.failure(IOException("Not used"))

    override suspend fun checkLatestVersion(
        packageName: String,
        appName: String,
        includeBetaAlpha: Boolean
    ): Result<AppVersion?> = Result.success(null)
}

class HomeAndSearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeSource: FakeApkSource
    private lateinit var userDataRepository: StoreUserDataRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeSource = FakeApkSource()
        userDataRepository = mockk(relaxed = true)
        every { userDataRepository.observeSearchHistory() } returns flowOf(listOf("Firefox", "Signal"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `HomeViewModel loads feed and switches section cleanly`() = runTest(testDispatcher) {
        val vm = HomeViewModel(fakeSource)
        vm.loadFeed(StoreContentType.APPS)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.feed)
        assertEquals(StoreSection.FOR_YOU, state.selectedSection)

        vm.selectSection(StoreSection.TOP_CHARTS)
        advanceUntilIdle()
        assertEquals(StoreSection.TOP_CHARTS, vm.uiState.value.selectedSection)
    }

    @Test
    fun `HomeViewModel exposes error message on network failure`() = runTest(testDispatcher) {
        fakeSource.feedResponse = Result.failure(IOException("Rate limit active"))

        val vm = HomeViewModel(fakeSource)
        vm.loadFeed(StoreContentType.APPS)
        advanceUntilIdle()

        assertEquals("Rate limit active", vm.uiState.value.errorMessage)
    }

    @Test
    fun `SearchViewModel debounces input, records search history, and emits results`() = runTest(testDispatcher) {
        val vm = SearchViewModel(fakeSource, userDataRepository)
        vm.uiState.test {
            val initial = awaitItem()
            assertEquals("", initial.query)

            vm.submitSearch("firefox")
            advanceUntilIdle()

            val finalState = expectMostRecentItem()
            assertEquals(2, finalState.results.size)
            assertFalse(finalState.isSearching)
            coVerify { userDataRepository.recordSearch("firefox") }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
