package com.mirrorstore.app.ui.screens.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mirrorstore.app.R
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.domain.model.StoreFeed
import com.mirrorstore.app.domain.model.StoreSection
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.ui.components.CarouselAppCard
import com.mirrorstore.app.ui.components.ErrorStateCard
import com.mirrorstore.app.ui.components.PlayTopSearchBar
import com.mirrorstore.app.ui.components.RankedAppRow
import com.mirrorstore.app.ui.components.ShimmerFeedPlaceholder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val contentType: StoreContentType = StoreContentType.APPS,
    val selectedSection: StoreSection = StoreSection.FOR_YOU,
    val selectedCategoryFilter: String? = null,
    val feed: StoreFeed? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val apkSource: ApkSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun loadFeed(
        contentType: StoreContentType = _uiState.value.contentType,
        section: StoreSection = _uiState.value.selectedSection,
        forceRefresh: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    contentType = contentType,
                    selectedSection = section,
                    errorMessage = null
                )
            }
            val result = apkSource.getStoreFeed(contentType, section, forceRefresh)
            result.fold(
                onSuccess = { feed ->
                    _uiState.update {
                        it.copy(isLoading = false, feed = feed, errorMessage = null)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed loading store feed."
                        )
                    }
                }
            )
        }
    }

    fun selectSection(section: StoreSection) {
        if (section == _uiState.value.selectedSection) return
        loadFeed(section = section)
    }

    fun selectCategoryFilter(category: String?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }
}

@Composable
fun HomeScreen(
    contentType: StoreContentType,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAppClick: (AppSummary) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(contentType) {
        viewModel.loadFeed(contentType = contentType)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PlayTopSearchBar(
            onSearchClick = onSearchClick,
            onAvatarClick = onSettingsClick
        )

        // Category & Section Chips (For you, Top charts, Categories, New)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StoreSection.entries) { section ->
                FilterChip(
                    selected = state.selectedSection == section,
                    onClick = { viewModel.selectSection(section) },
                    label = { Text(section.label) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
            }
        }

        when {
            state.isLoading -> {
                ShimmerFeedPlaceholder(modifier = Modifier.weight(1f))
            }
            state.errorMessage != null && state.feed == null -> {
                ErrorStateCard(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.loadFeed(forceRefresh = true) },
                    modifier = Modifier.weight(1f)
                )
            }
            state.feed != null -> {
                val feed = state.feed!!
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    when (state.selectedSection) {
                        StoreSection.FOR_YOU -> {
                            item {
                                CarouselSectionHeader(
                                    title = if (contentType == StoreContentType.GAMES) {
                                        stringResource(R.string.section_recommended_games)
                                    } else {
                                        stringResource(R.string.section_trending)
                                    }
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(feed.trending, key = { it.packageName }) { app ->
                                        CarouselAppCard(
                                            app = app,
                                            onClick = { onAppClick(app) },
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(12.dp))
                                CarouselSectionHeader(
                                    title = stringResource(R.string.section_recently_updated)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(feed.recentlyUpdated, key = { "recent_${it.packageName}" }) { app ->
                                        CarouselAppCard(
                                            app = app,
                                            onClick = { onAppClick(app) }
                                        )
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(12.dp))
                                CarouselSectionHeader(
                                    title = stringResource(R.string.section_top_free)
                                )
                            }

                            itemsIndexed(
                                feed.topFree,
                                key = { _, app -> "top_${app.packageName}" }
                            ) { index, app ->
                                RankedAppRow(
                                    rank = index + 1,
                                    app = app,
                                    onClick = { onAppClick(app) }
                                )
                            }
                        }

                        StoreSection.TOP_CHARTS -> {
                            itemsIndexed(feed.topFree, key = { _, app -> app.packageName }) { idx, app ->
                                RankedAppRow(
                                    rank = idx + 1,
                                    app = app,
                                    onClick = { onAppClick(app) }
                                )
                            }
                        }

                        StoreSection.CATEGORIES -> {
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(feed.categories) { cat ->
                                        AssistChip(
                                            onClick = {
                                                val next = if (state.selectedCategoryFilter == cat) null else cat
                                                viewModel.selectCategoryFilter(next)
                                            },
                                            label = { Text(cat) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        )
                                    }
                                }
                            }

                            val filtered = feed.trending.filter { app ->
                                state.selectedCategoryFilter == null ||
                                    app.category.equals(state.selectedCategoryFilter, ignoreCase = true)
                            }.ifEmpty { feed.trending }

                            itemsIndexed(filtered, key = { _, app -> app.packageName }) { _, app ->
                                RankedAppRow(
                                    rank = null,
                                    app = app,
                                    onClick = { onAppClick(app) }
                                )
                            }
                        }

                        StoreSection.NEW_RELEASES -> {
                            itemsIndexed(feed.recentlyUpdated, key = { _, app -> app.packageName }) { _, app ->
                                RankedAppRow(
                                    rank = null,
                                    app = app,
                                    onClick = { onAppClick(app) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarouselSectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
