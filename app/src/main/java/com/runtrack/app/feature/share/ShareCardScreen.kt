package com.runtrack.app.feature.share

import android.content.ClipData
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runtrack.app.R
import com.runtrack.app.export.ShareCardBackground
import kotlinx.coroutines.launch

private const val PNG_MIME_TYPE = "image/png"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareCardScreen(
    runId: Long,
    viewModel: ShareCardViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(runId) {
        viewModel.bindRun(runId = runId, context = context)
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.cleanupShareCache(context) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { photoUri ->
        if (photoUri != null) {
            viewModel.selectBackgroundPhoto(context, photoUri) { err ->
                val unknown = resources.getString(R.string.backup_error_unknown)
                showMessage(resources.getString(R.string.share_card_photo_error, err.message ?: unknown))
            }
        }
    }

    val safSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(PNG_MIME_TYPE)
    ) { outputUri ->
        if (outputUri != null) {
            viewModel.saveToSafUri(context, outputUri) { result ->
                val unknown = resources.getString(R.string.backup_error_unknown)
                showMessage(
                    result.fold(
                        onSuccess = { name -> resources.getString(R.string.share_card_saved_saf, name) },
                        onFailure = { err -> resources.getString(R.string.share_card_save_error, err.message ?: unknown) }
                    )
                )
            }
        }
    }

    val shareSheetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Hapus file cache PNG sementara begitu kembali dari share sheet sistem (ATURAN.md 18.8)
        viewModel.cleanupShareCache(context)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.share_card_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (uiState.data != null) {
                ShareCardBottomActionBar(
                    isExporting = uiState.isExporting,
                    onSaveClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            viewModel.saveToGallery(context) { result ->
                                val unknown = resources.getString(R.string.backup_error_unknown)
                                showMessage(
                                    result.fold(
                                        onSuccess = { name ->
                                            resources.getString(R.string.share_card_saved_gallery, name)
                                        },
                                        onFailure = { err ->
                                            resources.getString(R.string.share_card_save_error, err.message ?: unknown)
                                        }
                                    )
                                )
                            }
                        } else {
                            safSaveLauncher.launch(viewModel.suggestedFileName())
                        }
                    },
                    onShareClick = {
                        viewModel.prepareShareUri(context) { result ->
                            val unknown = resources.getString(R.string.backup_error_unknown)
                            result.fold(
                                onSuccess = { contentUri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = PNG_MIME_TYPE
                                        putExtra(Intent.EXTRA_STREAM, contentUri)
                                        clipData = ClipData.newRawUri(null, contentUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    val chooser = Intent.createChooser(
                                        shareIntent,
                                        resources.getString(R.string.share_card_chooser_title)
                                    )
                                    shareSheetLauncher.launch(chooser)
                                },
                                onFailure = { err ->
                                    showMessage(
                                        resources.getString(R.string.share_card_share_error, err.message ?: unknown)
                                    )
                                }
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (!uiState.isLoading && uiState.data == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(id = R.string.detail_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(id = R.string.share_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ShareCardPreviewFrame(
                previewImage = uiState.previewImage,
                aspect = uiState.config.aspect,
                showCheckerboard = uiState.config.background == ShareCardBackground.TRANSPARENT,
                isRendering = uiState.isRenderingPreview
            )

            ShareCardControlsSection(
                config = uiState.config,
                hasDrawableRoute = uiState.hasDrawableRoute,
                hasCalories = uiState.hasCalories,
                hasCustomPhoto = uiState.hasCustomPhoto,
                onSelectAspect = { aspect -> viewModel.updateConfig(context) { it.copy(aspect = aspect) } },
                onSelectBackground = { bg -> viewModel.updateConfig(context) { it.copy(background = bg) } },
                onPickPhotoClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onSelectTextColor = { color -> viewModel.updateConfig(context) { it.copy(textColor = color) } },
                onSelectRouteColor = { color -> viewModel.updateConfig(context) { it.copy(routeColor = color) } },
                onToggleElement = { transform -> viewModel.updateConfig(context, transform) }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
