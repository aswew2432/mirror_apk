package com.mirrorstore.app.ui.screens.library

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mirrorstore.app.R
import com.mirrorstore.app.data.repository.InstalledAppsRepository
import com.mirrorstore.app.data.repository.StoreUserDataRepository
import com.mirrorstore.app.download.MirrorDownloadManager
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.DownloadStatus
import com.mirrorstore.app.domain.model.DownloadTask
import com.mirrorstore.app.domain.model.InstalledApp
import com.mirrorstore.app.ui.components.RankedAppRow
import com.mirrorstore.app.ui.components.RoundedAppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val installedAppsRepository: InstalledAppsRepository,
    private val downloadManager: MirrorDownloadManager,
    userDataRepository: StoreUserDataRepository
) : ViewModel() {

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    val installedApps: StateFlow<List<InstalledApp>> =
        installedAppsRepository.observeInstalledApps()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val updatableApps: StateFlow<List<InstalledApp>> =
        installedAppsRepository.observeUpdatableApps()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<DownloadTask>> =
        downloadManager.observeAllDownloads()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<AppSummary>> =
        userDataRepository.observeFavorites()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun syncInstalled() {
        viewModelScope.launch { installedAppsRepository.syncInstalledApps() }
    }

    fun checkForUpdates() {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            try {
                installedAppsRepository.checkForUpdates()
            } finally {
                _isCheckingUpdates.value = false
            }
        }
    }

    fun pauseDownload(id: String) {
        viewModelScope.launch { downloadManager.pauseDownload(id) }
    }

    fun resumeDownload(id: String) {
        viewModelScope.launch { downloadManager.resumeDownload(id) }
    }

    fun cancelDownload(id: String) {
        viewModelScope.launch { downloadManager.cancelDownload(id) }
    }

    fun removeDownload(id: String) {
        viewModelScope.launch { downloadManager.deleteDownloadRecord(id) }
    }
}

@Composable
fun LibraryScreen(
    onOpenAppDetail: (AppSummary) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val updatableApps by viewModel.updatableApps.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.syncInstalled()
    }

    val tabs = listOf(
        stringResource(R.string.library_tab_updates),
        stringResource(R.string.library_tab_downloads),
        stringResource(R.string.library_tab_installed),
        stringResource(R.string.library_tab_favorites)
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nav_library),
                style = MaterialTheme.typography.headlineMedium
            )
            FilledTonalButton(
                onClick = viewModel::checkForUpdates,
                enabled = !isCheckingUpdates,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                if (isCheckingUpdates) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .width(18.dp)
                            .height(18.dp)
                    )
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.library_check_updates))
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
            }
        }

        when (selectedTab) {
            0 -> UpdatesListSection(
                updatableApps = updatableApps,
                onSelect = { app ->
                    app.availableUpdatePageUrl?.let { url ->
                        onOpenAppDetail(
                            AppSummary(
                                id = app.packageName,
                                packageName = app.packageName,
                                name = app.appName,
                                developer = "Installed package",
                                iconUrl = "",
                                versionName = app.availableUpdateVersion ?: app.versionName,
                                sizeLabel = "Update",
                                rating = 4.6f,
                                pageUrl = url
                            )
                        )
                    }
                }
            )
            1 -> DownloadsListSection(
                downloads = downloads,
                onPause = viewModel::pauseDownload,
                onResume = viewModel::resumeDownload,
                onCancel = viewModel::cancelDownload,
                onRemove = viewModel::removeDownload
            )
            2 -> InstalledListSection(installedApps = installedApps)
            3 -> FavoritesListSection(favorites = favorites, onAppClick = onOpenAppDetail)
        }
    }
}

@Composable
private fun UpdatesListSection(
    updatableApps: List<InstalledApp>,
    onSelect: (InstalledApp) -> Unit
) {
    if (updatableApps.isEmpty()) {
        EmptyLibraryMessage(stringResource(R.string.library_no_updates))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(updatableApps, key = { it.packageName }) { app ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(app) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundedAppIcon(name = app.appName, iconUrl = "", size = 52.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${app.versionName} → ${app.availableUpdateVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(onClick = { onSelect(app) }) {
                        Text(stringResource(R.string.action_update))
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsListSection(
    downloads: List<DownloadTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    if (downloads.isEmpty()) {
        EmptyLibraryMessage(stringResource(R.string.library_no_downloads))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(downloads, key = { it.downloadId }) { task ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundedAppIcon(name = task.appName, iconUrl = task.iconUrl, size = 48.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.appName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "v${task.versionName} • ${task.variantArchitecture} • ${task.status.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRemove(task.downloadId) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove download")
                        }
                    }

                    if (task.status in listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED, DownloadStatus.QUEUED)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { task.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (task.status == DownloadStatus.DOWNLOADING) {
                                TextButton(onClick = { onPause(task.downloadId) }) {
                                    Text(stringResource(R.string.action_pause))
                                }
                            } else if (task.status == DownloadStatus.PAUSED) {
                                TextButton(onClick = { onResume(task.downloadId) }) {
                                    Text(stringResource(R.string.action_resume))
                                }
                            }
                            TextButton(onClick = { onCancel(task.downloadId) }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    }

                    if (!task.failureReason.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = task.failureReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledListSection(installedApps: List<InstalledApp>) {
    if (installedApps.isEmpty()) {
        EmptyLibraryMessage("Scanning installed user apps…")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(installedApps, key = { it.packageName }) { app ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundedAppIcon(name = app.appName, iconUrl = "", size = 48.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${app.packageName} • v${app.versionName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesListSection(
    favorites: List<AppSummary>,
    onAppClick: (AppSummary) -> Unit
) {
    if (favorites.isEmpty()) {
        EmptyLibraryMessage("Tap the heart icon on any app page to bookmark it here.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        items(favorites, key = { it.packageName }) { app ->
            RankedAppRow(rank = null, app = app, onClick = { onAppClick(app) })
        }
    }
}

@Composable
private fun EmptyLibraryMessage(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
