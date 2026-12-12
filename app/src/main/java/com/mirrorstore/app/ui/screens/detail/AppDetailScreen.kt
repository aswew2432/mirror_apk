package com.mirrorstore.app.ui.screens.detail

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.mirrorstore.app.R
import com.mirrorstore.app.core.util.DeviceSpecProvider
import com.mirrorstore.app.data.preferences.SettingsDataStore
import com.mirrorstore.app.data.repository.InstalledAppsRepository
import com.mirrorstore.app.data.repository.StoreUserDataRepository
import com.mirrorstore.app.download.MirrorDownloadManager
import com.mirrorstore.app.domain.model.ApkVariant
import com.mirrorstore.app.domain.model.AppDetail
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.AppVersion
import com.mirrorstore.app.domain.model.DownloadStatus
import com.mirrorstore.app.domain.model.DownloadTask
import com.mirrorstore.app.domain.model.InstallOutcome
import com.mirrorstore.app.domain.model.InstalledApp
import com.mirrorstore.app.domain.source.ApkSource
import com.mirrorstore.app.domain.usecase.ScoredVariant
import com.mirrorstore.app.domain.usecase.VariantSelector
import com.mirrorstore.app.installer.MirrorPackageInstaller
import com.mirrorstore.app.ui.components.ErrorStateCard
import com.mirrorstore.app.ui.components.InteractiveWebDownloadSheet
import com.mirrorstore.app.ui.components.RoundedAppIcon
import com.mirrorstore.app.ui.components.ShimmerFeedPlaceholder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import javax.inject.Inject

data class AppDetailUiState(
    val isLoading: Boolean = true,
    val detail: AppDetail? = null,
    val selectedVersion: AppVersion? = null,
    val scoredVariants: List<ScoredVariant> = emptyList(),
    val recommendedVariant: ApkVariant? = null,
    val installedApp: InstalledApp? = null,
    val activeDownload: DownloadTask? = null,
    val isFavorite: Boolean = false,
    val showUnknownSourcesDialog: Boolean = false,
    val interactiveWebDownloadUrl: String? = null,
    val pendingInteractiveVariant: ApkVariant? = null,
    val signatureWarningMessage: String? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class AppDetailViewModel @Inject constructor(
    private val apkSource: ApkSource,
    private val variantSelector: VariantSelector,
    private val deviceSpecProvider: DeviceSpecProvider,
    private val settingsDataStore: SettingsDataStore,
    private val downloadManager: MirrorDownloadManager,
    private val packageInstaller: MirrorPackageInstaller,
    private val installedAppsRepository: InstalledAppsRepository,
    private val userDataRepository: StoreUserDataRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppDetailUiState())
    val uiState: StateFlow<AppDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            packageInstaller.installEvents.collectLatest { event ->
                val currentPkg = _uiState.value.detail?.packageName
                if (currentPkg == null || event.packageName == currentPkg) {
                    installedAppsRepository.syncInstalledApps()
                    val refreshedInstalled = currentPkg?.let {
                        installedAppsRepository.getInstalledApp(it)
                    }
                    _uiState.update {
                        it.copy(
                            installedApp = refreshedInstalled,
                            snackbarMessage = event.readableMessage
                        )
                    }
                }
            }
        }
    }

    fun loadDetail(pageUrl: String, fallbackSummary: AppSummary? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val prefs = settingsDataStore.preferencesFlow.first()
            val spec = deviceSpecProvider.currentSpec(prefs.preferredAbi)

            val result = apkSource.getAppDetail(pageUrl, fallbackSummary)
            result.fold(
                onSuccess = { detail ->
                    val filteredVersions = detail.versions.filter {
                        prefs.allowBetaAlphaVersions || !it.isBetaOrAlpha
                    }.ifEmpty { detail.versions }

                    val initialVer = filteredVersions.firstOrNull()
                    val variants = initialVer?.variants.orEmpty().ifEmpty {
                        initialVer?.versionPageUrl?.let {
                            apkSource.getVersionVariants(it).getOrNull().orEmpty()
                        }.orEmpty()
                    }

                    val ranked = variantSelector.rankVariants(variants, spec)
                    val best = variantSelector.selectBestVariant(variants, spec)
                    val installed = installedAppsRepository.getInstalledApp(detail.packageName)

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = detail.copy(versions = filteredVersions),
                            selectedVersion = initialVer,
                            scoredVariants = ranked,
                            recommendedVariant = best,
                            installedApp = installed
                        )
                    }
                    observePackageStreams(detail.packageName)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Could not load app details."
                        )
                    }
                }
            )
        }
    }

    private fun observePackageStreams(packageName: String) {
        viewModelScope.launch {
            downloadManager.observeLatestForPackage(packageName).collectLatest { task ->
                val autoVerifyUrl = if (task?.status == DownloadStatus.NEEDS_VERIFICATION) {
                    task.failureReason?.takeIf { it.startsWith("http") } ?: task.sourcePageUrl
                } else {
                    _uiState.value.interactiveWebDownloadUrl
                }
                _uiState.update {
                    it.copy(
                        activeDownload = task,
                        interactiveWebDownloadUrl = autoVerifyUrl
                    )
                }
            }
        }
        viewModelScope.launch {
            userDataRepository.observeIsFavorite(packageName).collectLatest { fav ->
                _uiState.update { it.copy(isFavorite = fav) }
            }
        }
    }

    fun selectVersion(version: AppVersion) {
        viewModelScope.launch {
            val prefs = settingsDataStore.preferencesFlow.first()
            val spec = deviceSpecProvider.currentSpec(prefs.preferredAbi)
            val variants = version.variants.ifEmpty {
                apkSource.getVersionVariants(version.versionPageUrl).getOrNull().orEmpty()
            }
            val ranked = variantSelector.rankVariants(variants, spec)
            val best = variantSelector.selectBestVariant(variants, spec)
            _uiState.update {
                it.copy(
                    selectedVersion = version,
                    scoredVariants = ranked,
                    recommendedVariant = best
                )
            }
        }
    }

    fun startDownloadOrInstall(chosenVariant: ApkVariant? = _uiState.value.recommendedVariant) {
        val detail = _uiState.value.detail ?: return
        val variant = chosenVariant ?: return

        if (!packageInstaller.canRequestPackageInstalls()) {
            _uiState.update { it.copy(showUnknownSourcesDialog = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(pendingInteractiveVariant = variant) }
            val active = _uiState.value.activeDownload
            val readyFile = active?.localFilePath?.let { File(it) }
            if (active?.status == DownloadStatus.COMPLETED && readyFile?.exists() == true &&
                active.sourcePageUrl == variant.variantPageUrl && active.versionName == variant.versionName &&
                active.packageType == variant.packageType) {
                val outcome = packageInstaller.installPackage(
                    archiveFile = readyFile,
                    packageName = detail.packageName,
                    versionName = variant.versionName,
                    packageType = variant.packageType,
                    expectedSizeBytes = variant.sizeBytes,
                    expectedSha256 = variant.sha256,
                    expectedMd5 = variant.md5
                )
                handleInstallOutcome(outcome)
            } else {
                downloadManager.enqueueDownload(detail, variant)
                _uiState.update {
                    it.copy(snackbarMessage = "Downloading ${detail.name} (${variant.architecture})…")
                }
            }
        }
    }

    /**
     * Opens the visible interactive in-app WebView sheet directly so the user can view/verify
     * the page and have MirrorStore automatically capture and install the APK binary.
     */
    fun openInteractiveBrowserAutoDownload(variant: ApkVariant? = _uiState.value.recommendedVariant) {
        val target = variant ?: return
        _uiState.update {
            it.copy(
                pendingInteractiveVariant = target,
                interactiveWebDownloadUrl = target.variantPageUrl
            )
        }
    }

    /**
     * Triggered automatically by [InteractiveWebDownloadSheet]'s `DownloadListener` as soon as
     * the upstream page serves the `.apk` / `.apkm` / `download.php` stream.
     */
    fun onDirectDownloadCapturedFromWebView(directUrl: String) {
        val detail = _uiState.value.detail ?: return
        val variant = _uiState.value.pendingInteractiveVariant
            ?: _uiState.value.recommendedVariant
            ?: return

        _uiState.update { it.copy(interactiveWebDownloadUrl = null) }

        viewModelScope.launch {
            val existing = _uiState.value.activeDownload
            if (existing != null && existing.status == DownloadStatus.NEEDS_VERIFICATION &&
                existing.sourcePageUrl == variant.variantPageUrl) {
                downloadManager.resumeWithDirectUrl(existing.downloadId, directUrl)
            } else {
                downloadManager.enqueueDownload(
                    app = detail,
                    variant = variant,
                    preResolvedDirectUrl = directUrl
                )
            }
            _uiState.update {
                it.copy(snackbarMessage = "Verified! Auto-downloading & installing ${detail.name}…")
            }
        }
    }

    fun dismissInteractiveWebSheet() {
        _uiState.update { it.copy(interactiveWebDownloadUrl = null) }
    }

    private fun handleInstallOutcome(outcome: InstallOutcome) {
        when (outcome) {
            is InstallOutcome.PermissionRequired -> {
                _uiState.update { it.copy(showUnknownSourcesDialog = true) }
            }
            is InstallOutcome.SignatureConflictWarning -> {
                _uiState.update { it.copy(signatureWarningMessage = outcome.archiveCertSha256) }
            }
            is InstallOutcome.Failure -> {
                _uiState.update { it.copy(snackbarMessage = outcome.readableMessage) }
            }
            is InstallOutcome.PendingUserConfirmation -> {
                _uiState.update { it.copy(snackbarMessage = "Confirm installation in system dialog…") }
            }
            is InstallOutcome.Success -> {
                _uiState.update {
                    it.copy(snackbarMessage = "Installed ${outcome.packageName} (${outcome.versionName})")
                }
            }
        }
    }

    fun pauseActiveDownload() {
        val id = _uiState.value.activeDownload?.downloadId ?: return
        viewModelScope.launch { downloadManager.pauseDownload(id) }
    }

    fun resumeActiveDownload() {
        val id = _uiState.value.activeDownload?.downloadId ?: return
        viewModelScope.launch { downloadManager.resumeDownload(id) }
    }

    fun cancelActiveDownload() {
        val id = _uiState.value.activeDownload?.downloadId ?: return
        viewModelScope.launch { downloadManager.cancelDownload(id) }
    }

    fun toggleFavorite() {
        val detail = _uiState.value.detail ?: return
        val summary = AppSummary(
            id = detail.id,
            packageName = detail.packageName,
            name = detail.name,
            developer = detail.developer,
            iconUrl = detail.iconUrl,
            versionName = detail.latestVersionName,
            sizeLabel = detail.sizeLabel,
            rating = detail.rating,
            pageUrl = detail.pageUrl
        )
        viewModelScope.launch {
            userDataRepository.toggleFavorite(summary, _uiState.value.isFavorite)
        }
    }

    fun dismissUnknownSourcesDialog() {
        _uiState.update { it.copy(showUnknownSourcesDialog = false) }
    }

    fun dismissSignatureWarning() {
        _uiState.update { it.copy(signatureWarningMessage = null) }
    }

    fun buildUnknownSourcesIntent(): Intent = packageInstaller.buildManageUnknownAppsIntent()

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    pageUrl: String,
    fallbackSummary: AppSummary?,
    onBack: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: AppDetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showVariantSheet by remember { mutableStateOf(false) }

    LaunchedEffect(pageUrl) {
        viewModel.loadDetail(pageUrl, fallbackSummary)
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (state.showUnknownSourcesDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissUnknownSourcesDialog,
            title = { Text(stringResource(R.string.perm_install_unknown_title)) },
            text = { Text(stringResource(R.string.perm_install_unknown_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUnknownSourcesDialog()
                        context.startActivity(viewModel.buildUnknownSourcesIntent())
                    }
                ) {
                    Text(stringResource(R.string.perm_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUnknownSourcesDialog) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (state.signatureWarningMessage != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSignatureWarning,
            title = { Text(stringResource(R.string.detail_signature_mismatch_title)) },
            text = {
                Text(
                    stringResource(R.string.detail_signature_mismatch_body) +
                        "\n\nDetails: ${state.signatureWarningMessage}"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissSignatureWarning) {
                    Text("Understood")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.name ?: fallbackSummary?.name.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (state.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Toggle Favorite",
                            tint = if (state.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        when {
            state.isLoading -> {
                ShimmerFeedPlaceholder(modifier = Modifier.padding(innerPadding))
            }
            state.errorMessage != null && state.detail == null -> {
                ErrorStateCard(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.loadDetail(pageUrl, fallbackSummary) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            state.detail != null -> {
                val detail = state.detail!!
                val iconModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                    with(sharedTransitionScope) {
                        Modifier.sharedElement(
                            state = rememberSharedContentState(key = "app-icon-${detail.packageName}"),
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                } else {
                    Modifier
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // 1. Header: Large rounded icon, Name, Developer, Package ID
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoundedAppIcon(
                                name = detail.name,
                                iconUrl = detail.iconUrl,
                                accentHex = fallbackSummary?.accentColorHex ?: 0xFF0B57D0,
                                size = 80.dp,
                                cornerRadius = 20.dp,
                                modifier = iconModifier
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = detail.name,
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    text = detail.developer,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = detail.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 2. Metrics Bar: Rating, Size, Version, Downloads
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MetricColumn(
                                    topText = if (detail.rating > 0f) "${String.format(Locale.US, "%.1f", detail.rating)} ★" else "—",
                                    bottomText = detail.ratingCountLabel
                                )
                                MetricColumn(
                                    topText = state.recommendedVariant?.sizeLabel ?: detail.sizeLabel,
                                    bottomText = state.recommendedVariant?.packageType?.displayLabel ?: "APK"
                                )
                                MetricColumn(
                                    topText = "v${state.selectedVersion?.versionName ?: detail.latestVersionName}",
                                    bottomText = state.recommendedVariant?.architecture ?: "Universal"
                                )
                                MetricColumn(
                                    topText = detail.downloadsLabel,
                                    bottomText = "Downloads"
                                )
                            }
                        }
                    }

                    // 3. Install / Update / Open + Download Progress Controls
                    item {
                        PrimaryActionSection(
                            context = context,
                            detail = detail,
                            installed = state.installedApp,
                            activeDownload = state.activeDownload,
                            hasCompatibleVariant = state.recommendedVariant != null,
                            onPrimaryInstallOrUpdate = { viewModel.startDownloadOrInstall() },
                            onVerifyInWebView = { viewModel.openInteractiveBrowserAutoDownload() },
                            onPickVariants = { showVariantSheet = true },
                            onPause = viewModel::pauseActiveDownload,
                            onResume = viewModel::resumeActiveDownload,
                            onCancel = viewModel::cancelActiveDownload
                        )
                    }

                    // 4. Cryptographic Signature Badge
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Signature check before installation",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = detail.sha256CertFingerprint?.let {
                                            "Cert SHA-256: ${it.take(24)}…"
                                        } ?: "When enabled, the installer compares the package with an installed app.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 5. Screenshots Carousel
                    item {
                        Text(
                            text = stringResource(R.string.detail_screenshots),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (detail.screenshots.isNotEmpty()) {
                                items(detail.screenshots) { shotUrl ->
                                    AsyncImage(
                                        model = shotUrl,
                                        contentDescription = "${detail.name} screenshot",
                                        modifier = Modifier
                                            .width(168.dp)
                                            .height(296.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                }
                            } else {
                                item {
                                    Text("No screenshots available.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // 6. What's New
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.detail_whats_new),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = detail.whatsNew,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 7. About this app
                    item {
                        Text(
                            text = stringResource(R.string.detail_about_app),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = detail.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 8. Version History (pick an older version or variant)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.detail_version_history),
                                style = MaterialTheme.typography.titleLarge
                            )
                            TextButton(onClick = { showVariantSheet = true }) {
                                Text("All variants (${state.scoredVariants.size})")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            detail.versions.forEach { ver ->
                                val isSelected = state.selectedVersion?.versionName == ver.versionName
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            viewModel.selectVersion(ver)
                                            showVariantSheet = true
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "v${ver.versionName}",
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                if (ver.isBetaOrAlpha) {
                                                    AssistChip(
                                                        onClick = {},
                                                        label = { Text("BETA") }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${ver.releaseDateLabel} • ${ver.minAndroidLabel} • ${ver.variantsCount} variants",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "Select",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 9. Permissions & App Info
                    item {
                        Text(
                            text = stringResource(R.string.detail_permissions_info),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InfoKeyValueRow("Package Name", detail.packageName)
                                InfoKeyValueRow("Minimum SDK", "${detail.minAndroidLabel} (API ${detail.minSdkInt})")
                                InfoKeyValueRow("Target SDK", if (detail.targetSdkInt > 0) "API ${detail.targetSdkInt}" else "Unknown")
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                detail.permissions.forEach { perm ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Security,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = perm,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // Bottom sheet for picking specific CPU ABI / APKM / DPI variant
    if (showVariantSheet) {
        ModalBottomSheet(onDismissRequest = { showVariantSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_pick_older_version),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Version ${state.selectedVersion?.versionName.orEmpty()} — automatically ranked for your device's ABI & DPI",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                state.scoredVariants.forEach { scored ->
                    val v = scored.variant
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (scored.isCompatible) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = scored.isCompatible) {
                                showVariantSheet = false
                                viewModel.startDownloadOrInstall(v)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${v.architecture} • ${v.packageType.displayLabel}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${v.minAndroidLabel} • ${v.dpiLabel} • ${v.sizeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = scored.reasonBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (scored.isCompatible) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            if (scored.isCompatible) {
                                FilledTonalButton(
                                    onClick = {
                                        showVariantSheet = false
                                        viewModel.startDownloadOrInstall(v)
                                    }
                                ) {
                                    Text(stringResource(R.string.action_install))
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Visible interactive WebView sheet: opens automatically when upstream requires human
    // page verification, then auto-captures the APK binary stream via DownloadListener!
    val verifyWebUrl = state.interactiveWebDownloadUrl
    if (!verifyWebUrl.isNullOrBlank()) {
        InteractiveWebDownloadSheet(
            initialUrl = verifyWebUrl,
            appName = state.detail?.name ?: fallbackSummary?.name ?: "Package",
            onDirectApkCaptured = viewModel::onDirectDownloadCapturedFromWebView,
            onDismiss = viewModel::dismissInteractiveWebSheet
        )
    }
}

@Composable
private fun PrimaryActionSection(
    context: Context,
    detail: AppDetail,
    installed: InstalledApp?,
    activeDownload: DownloadTask?,
    hasCompatibleVariant: Boolean,
    onPrimaryInstallOrUpdate: () -> Unit,
    onVerifyInWebView: () -> Unit,
    onPickVariants: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    if (activeDownload?.status == DownloadStatus.NEEDS_VERIFICATION) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onVerifyInWebView,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text("Verify Page & Auto-Download")
            }
            Text(
                text = "Upstream requested human page verification. Complete any requested steps in the in-app view. Android may still ask you to confirm installation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val isDownloading = activeDownload?.status in listOf(
        DownloadStatus.QUEUED,
        DownloadStatus.DOWNLOADING,
        DownloadStatus.VERIFYING,
        DownloadStatus.INSTALLING
    )

    if (isDownloading && activeDownload != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(
                progress = { activeDownload.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${activeDownload.status.name} • ${(activeDownload.progressFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPause) {
                        Text(stringResource(R.string.action_pause))
                    }
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        }
        return
    }

    if (activeDownload?.status == DownloadStatus.PAUSED) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onResume,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.action_resume))
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
        return
    }

    val isInstalled = installed != null
    val hasNewerVersion = installed != null && installed.versionName != detail.latestVersionName

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isInstalled && !hasNewerVersion) {
            OutlinedButton(
                onClick = onPickVariants,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Variants")
            }
            Button(
                onClick = {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(detail.packageName)
                    if (launchIntent != null) {
                        context.startActivity(launchIntent)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.action_open))
            }
        } else {
            Button(
                onClick = onPrimaryInstallOrUpdate,
                enabled = hasCompatibleVariant,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = if (hasNewerVersion) {
                        stringResource(R.string.action_update)
                    } else {
                        stringResource(R.string.action_install)
                    }
                )
            }
            FilledTonalButton(
                onClick = onPickVariants,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text("Variants")
            }
        }
    }
    if (!hasCompatibleVariant && !isInstalled) {
        Text("No compatible variant is available. Check the release or try again later.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricColumn(topText: String, bottomText: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = topText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = bottomText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PreviewMockScreenshotCard(appName: String, caption: String) {
    Box(
        modifier = Modifier
            .width(168.dp)
            .height(296.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            )
            .padding(16.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Column {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = appName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
