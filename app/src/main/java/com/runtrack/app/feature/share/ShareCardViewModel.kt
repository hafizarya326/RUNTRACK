package com.runtrack.app.feature.share

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.runtrack.app.domain.repository.RunRepository
import com.runtrack.app.export.ShareCardBackground
import com.runtrack.app.export.ShareCardConfig
import com.runtrack.app.export.ShareCardData
import com.runtrack.app.export.ShareCardRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShareCardUiState(
    val isLoading: Boolean = true,
    val data: ShareCardData? = null,
    val config: ShareCardConfig = ShareCardConfig(),
    val previewImage: ImageBitmap? = null,
    val isRenderingPreview: Boolean = false,
    val isExporting: Boolean = false,
    val hasCustomPhoto: Boolean = false
) {
    val hasDrawableRoute: Boolean get() = data?.hasDrawableRoute == true
    val hasCalories: Boolean get() = data?.hasCalories == true
}

class ShareCardViewModel(
    private val runRepository: RunRepository,
    private val renderer: ShareCardRenderer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareCardUiState())
    val uiState: StateFlow<ShareCardUiState> = _uiState.asStateFlow()

    private var activeRunId: Long = -1L
    private var observeJob: Job? = null
    private var previewJob: Job? = null
    private var loadedPhotoBitmap: Bitmap? = null

    fun bindRun(runId: Long, context: Context) {
        if (activeRunId == runId && observeJob != null) return
        activeRunId = runId
        observeJob?.cancel()
        previewJob?.cancel()
        clearLoadedPhoto()
        _uiState.value = ShareCardUiState(isLoading = true)

        val appContext = context.applicationContext
        observeJob = viewModelScope.launch {
            combine(
                runRepository.observeRunById(runId),
                runRepository.observeTrackPoints(runId)
            ) { run, points ->
                run?.let { ShareCardData.from(it, points) }
            }.collect { cardData ->
                _uiState.update { current ->
                    val adjustedConfig = if (cardData != null) {
                        current.config.copy(
                            showRoute = current.config.showRoute && cardData.hasDrawableRoute,
                            showCalories = current.config.showCalories && cardData.hasCalories
                        )
                    } else {
                        current.config
                    }
                    current.copy(
                        isLoading = false,
                        data = cardData,
                        config = adjustedConfig
                    )
                }
                if (cardData != null) {
                    requestPreviewRender(appContext)
                }
            }
        }
    }

    fun updateConfig(context: Context, transform: (ShareCardConfig) -> ShareCardConfig) {
        val data = _uiState.value.data ?: return
        _uiState.update { current ->
            val updated = transform(current.config).let { raw ->
                raw.copy(
                    showRoute = raw.showRoute && data.hasDrawableRoute,
                    showCalories = raw.showCalories && data.hasCalories
                )
            }
            current.copy(config = updated)
        }
        requestPreviewRender(context.applicationContext)
    }

    fun selectBackgroundPhoto(
        context: Context,
        photoUri: Uri,
        onError: (Throwable) -> Unit
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isRenderingPreview = true) }
            val result = renderer.loadDownsampledPhoto(appContext, photoUri)
            result.fold(
                onSuccess = { photo ->
                    val previous = loadedPhotoBitmap
                    loadedPhotoBitmap = photo
                    _uiState.update { state ->
                        state.copy(
                            hasCustomPhoto = true,
                            config = state.config.copy(background = ShareCardBackground.PHOTO)
                        )
                    }
                    requestPreviewRender(appContext)
                    if (previous != null && previous !== photo && !previous.isRecycled) {
                        previous.recycle()
                    }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isRenderingPreview = false) }
                    onError(error)
                }
            )
        }
    }

    fun suggestedFileName(): String {
        val data = _uiState.value.data
        return if (data != null) {
            renderer.suggestedFileName(data.runId, data.startTimeMillis)
        } else {
            renderer.suggestedFileName(0L, System.currentTimeMillis())
        }
    }

    fun saveToGallery(
        context: Context,
        onResult: (Result<String>) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val data = _uiState.value.data ?: return
        if (_uiState.value.isExporting) return

        val appContext = context.applicationContext
        val config = _uiState.value.config
        val fileName = renderer.suggestedFileName(data.runId, data.startTimeMillis)

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            var fullBitmap: Bitmap? = null
            try {
                val rendered = renderer.renderBitmap(
                    context = appContext,
                    data = data,
                    config = config,
                    backgroundPhoto = loadedPhotoBitmap,
                    scaleFactor = FULL_EXPORT_SCALE
                )
                val bitmap = rendered.getOrElse { error ->
                    onResult(Result.failure(error))
                    return@launch
                }
                fullBitmap = bitmap
                val saved = renderer.saveToGalleryApi29Plus(appContext, bitmap, fileName)
                onResult(saved.map { fileName })
            } finally {
                fullBitmap?.recycle()
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    fun saveToSafUri(
        context: Context,
        outputUri: Uri,
        onResult: (Result<String>) -> Unit
    ) {
        val data = _uiState.value.data ?: return
        if (_uiState.value.isExporting) return

        val appContext = context.applicationContext
        val config = _uiState.value.config
        val fileName = renderer.suggestedFileName(data.runId, data.startTimeMillis)

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            var fullBitmap: Bitmap? = null
            try {
                val rendered = renderer.renderBitmap(
                    context = appContext,
                    data = data,
                    config = config,
                    backgroundPhoto = loadedPhotoBitmap,
                    scaleFactor = FULL_EXPORT_SCALE
                )
                val bitmap = rendered.getOrElse { error ->
                    onResult(Result.failure(error))
                    return@launch
                }
                fullBitmap = bitmap
                val saved = renderer.saveToSafUri(appContext, outputUri, bitmap)
                onResult(saved.map { fileName })
            } finally {
                fullBitmap?.recycle()
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    fun prepareShareUri(
        context: Context,
        onResult: (Result<Uri>) -> Unit
    ) {
        val data = _uiState.value.data ?: return
        if (_uiState.value.isExporting) return

        val appContext = context.applicationContext
        val config = _uiState.value.config
        val fileName = renderer.suggestedFileName(data.runId, data.startTimeMillis)

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            var fullBitmap: Bitmap? = null
            try {
                val rendered = renderer.renderBitmap(
                    context = appContext,
                    data = data,
                    config = config,
                    backgroundPhoto = loadedPhotoBitmap,
                    scaleFactor = FULL_EXPORT_SCALE
                )
                val bitmap = rendered.getOrElse { error ->
                    onResult(Result.failure(error))
                    return@launch
                }
                fullBitmap = bitmap
                val uriResult = renderer.writeShareCacheAndGetUri(appContext, bitmap, fileName)
                onResult(uriResult)
            } finally {
                fullBitmap?.recycle()
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    fun cleanupShareCache(context: Context) {
        renderer.cleanupShareCache(context.applicationContext)
    }

    private fun requestPreviewRender(appContext: Context) {
        val state = _uiState.value
        val data = state.data ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(isRenderingPreview = true) }
            val result = renderer.renderBitmap(
                context = appContext,
                data = data,
                config = state.config,
                backgroundPhoto = loadedPhotoBitmap,
                scaleFactor = PREVIEW_RENDER_SCALE
            )
            result.fold(
                onSuccess = { bitmap ->
                    _uiState.update {
                        it.copy(
                            previewImage = bitmap.asImageBitmap(),
                            isRenderingPreview = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isRenderingPreview = false) }
                }
            )
        }
    }

    private fun clearLoadedPhoto() {
        loadedPhotoBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        loadedPhotoBitmap = null
    }

    override fun onCleared() {
        super.onCleared()
        clearLoadedPhoto()
    }

    companion object {
        private const val PREVIEW_RENDER_SCALE = 0.5f
        private const val FULL_EXPORT_SCALE = 1.0f

        fun factory(
            runRepository: RunRepository,
            renderer: ShareCardRenderer
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ShareCardViewModel(runRepository = runRepository, renderer = renderer) as T
            }
    }
}
