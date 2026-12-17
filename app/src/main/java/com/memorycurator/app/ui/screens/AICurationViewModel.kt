package com.memorycurator.app.ui.screens

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.memorycurator.app.core.ai.CuratedResult
import com.memorycurator.app.core.ai.ImageCurator
import com.memorycurator.app.core.ai.ImageCuratorImpl
import com.memorycurator.app.core.ai.RejectionReason
import com.memorycurator.app.data.local.UserPreferences
import com.memorycurator.app.data.media.MediaIndexer
import com.memorycurator.app.data.media.MediaPhoto
import com.memorycurator.app.data.media.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CurationProgress(
    val current: Int,
    val total: Int,
    val percentage: Float
)

class AICurationViewModel(
    private val repository: MediaRepository,
    private val mediaIndexer: MediaIndexer,
    private val appContext: android.content.Context,
    private val imageCurator: ImageCurator = ImageCuratorImpl()
) : ViewModel() {

    private val _analysisResults = MutableStateFlow<List<CuratedResult>>(emptyList())
    val analysisResults: StateFlow<List<CuratedResult>> = _analysisResults

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing

    private val _progress = MutableStateFlow<CurationProgress?>(null)
    val progress: StateFlow<CurationProgress?> = _progress

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val _permissionRequest = MutableStateFlow<IntentSenderRequest?>(null)
    val permissionRequest: StateFlow<IntentSenderRequest?> = _permissionRequest

    private val _deleteRequest = MutableStateFlow<IntentSenderRequest?>(null)
    val deleteRequest: StateFlow<IntentSenderRequest?> = _deleteRequest

    private val _favoriteRequest = MutableStateFlow<IntentSenderRequest?>(null)
    val favoriteRequest: StateFlow<IntentSenderRequest?> = _favoriteRequest

    private val _syncStatus = MutableStateFlow<String?>(null)
    val syncStatus: StateFlow<String?> = _syncStatus

    private val _isDirty = MutableStateFlow(false)
    val isDirty: StateFlow<Boolean> = _isDirty

    private var allPhotosFromSession: List<MediaPhoto> = emptyList()
    private var observationJob: Job? = null

    fun setSessionPhotos(photos: List<MediaPhoto>) {
        allPhotosFromSession = photos
        observationJob?.cancel()
        observationJob = viewModelScope.launch {
            // Priority Restore: Check for EXIF metadata immediately for this session
            try {
                _isSyncing.value = true
                mediaIndexer.restoreMetadataForIds(photos.map { it.id })
                // After restoration, what's in DB matches what's in EXIF
                _isDirty.value = false
            } finally {
                _isSyncing.value = false
            }

            repository.getMediaEntitiesFlow(photos.map { it.id }).collect { entities ->
                _analysisResults.value = entities
                    .filter { !it.isArchived }
                    .mapNotNull { entity ->
                        val photo = allPhotosFromSession.find { it.id == entity.id }
                        if (photo != null) {
                            CuratedResult(
                                photo = photo.copy(dateModified = entity.dateModified), // Sync modified date
                                score = entity.aiScore,
                                isBestTake = entity.isBestTake,
                                rejectionReason = runCatching { 
                                    RejectionReason.valueOf(entity.rejectionReason ?: "NONE")
                                }.getOrDefault(RejectionReason.NONE),
                                clusterId = entity.clusterId,
                                aiDescription = entity.aiDescription ?: "",
                                semanticContextJson = entity.semanticContextJson,
                                mainFaceCount = entity.mainFaceCount
                            )
                        } else null
                    }
            }
        }
    }

    fun toggleSelectionMode(enabled: Boolean) {
        _isSelectionMode.value = enabled
        if (!enabled) {
            _selectedIds.value = emptySet()
        }
    }

    fun togglePhotoSelection(photoId: Long) {
        val current = _selectedIds.value
        if (current.contains(photoId)) {
            _selectedIds.value = current - photoId
            if (_selectedIds.value.isEmpty()) {
                _isSelectionMode.value = false
            }
        } else {
            if (!_isSelectionMode.value) {
                _isSelectionMode.value = true
            }
            _selectedIds.value = current + photoId
        }
    }

    fun selectAll() {
        // Select from analysis results if active, otherwise from all photos in session
        val idsToSelect = if (_analysisResults.value.isNotEmpty()) {
            _analysisResults.value.map { it.photo.id }
        } else {
            allPhotosFromSession.map { it.id }
        }.toSet()

        if (_selectedIds.value.size == idsToSelect.size) {
            _selectedIds.value = emptySet()
            _isSelectionMode.value = false
        } else {
            _selectedIds.value = idsToSelect
            _isSelectionMode.value = true
        }
    }

    fun selectSectionIds(ids: List<Long>) {
        val current = _selectedIds.value
        _selectedIds.value = current + ids.toSet()
        _isSelectionMode.value = true
    }

    fun toggleSectionSelection(ids: List<Long>) {
        val current = _selectedIds.value
        val allInSectionSelected = ids.all { current.contains(it) }

        if (allInSectionSelected) {
            _selectedIds.value = current - ids.toSet()
        } else {
            _selectedIds.value = current + ids.toSet()
            _isSelectionMode.value = true
        }

        if (_selectedIds.value.isEmpty()) {
            _isSelectionMode.value = false
        }
    }

    fun deleteSelected() {
        val idsToDelete = _selectedIds.value.toList()
        if (idsToDelete.isNotEmpty()) deletePhotos(idsToDelete, appContext)
    }

    fun archiveSelected() {
        val idsToArchive = _selectedIds.value.toList()
        if (idsToArchive.isNotEmpty()) {
            viewModelScope.launch {
                _isSyncing.value = true
                withContext(Dispatchers.IO) {
                    repository.archiveMedia(idsToArchive)
                }
                // Small delay to allow UI to feel responsive
                delay(300)
                toggleSelectionMode(false)
                _isSyncing.value = false
            }
        }
    }

    fun filterBestTakes(context: Context, photos: List<MediaPhoto>, forceReAnalysis: Boolean = false) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            try {
                // 1. Try to load from DB first
                val savedEntities = withContext(Dispatchers.IO) {
                    photos.forEach { mediaIndexer.indexUri(it.contentUri) }
                    repository.getMediaEntities(photos.map { it.id })
                }

                // Populate current state from DB so we don't start from an empty grid
                _analysisResults.value = savedEntities.mapNotNull { entity ->
                    val photo = allPhotosFromSession.find { it.id == entity.id }
                    if (photo != null) {
                        CuratedResult(
                            photo = photo.copy(dateModified = entity.dateModified),
                            score = entity.aiScore,
                            isBestTake = entity.isBestTake,
                            rejectionReason = runCatching {
                                RejectionReason.valueOf(entity.rejectionReason ?: "NONE")
                            }.getOrDefault(RejectionReason.NONE),
                            clusterId = entity.clusterId,
                            aiDescription = entity.aiDescription ?: "",
                            semanticContextJson = entity.semanticContextJson,
                            mainFaceCount = entity.mainFaceCount
                        )
                    } else null
                }

                val isDeep = UserPreferences(context).isDeepAnalysisEnabled
                val needsAi = forceReAnalysis ||
                              savedEntities.size < photos.size ||
                              savedEntities.any { it.aiScore == -1f } ||
                              (isDeep && savedEntities.any { it.semanticContextJson == null })

                if (!needsAi) {
                    return@launch // finally block resets _isAnalyzing
                }

                // 2. Run AI Analysis with real-time updates (images only)
                val photosToAnalyze = photos.filter { !it.isVideo }
                val fullAnalysis = withContext(Dispatchers.Default) {
                    imageCurator.analyzePhotos(
                        context = context,
                        photos = photosToAnalyze,
                        isDeepAnalysis = isDeep,
                        onProgress = { current, total ->
                            _progress.value = CurationProgress(current, total, current.toFloat() / total)
                        },
                        onResult = { partialResult ->
                            // Update UI immediately with the newly analyzed result
                            _analysisResults.update { currentResults ->
                                val existingIndex = currentResults.indexOfFirst { it.photo.id == partialResult.photo.id }
                                if (existingIndex >= 0) currentResults.toMutableList().also {
                                    it[existingIndex] = partialResult
                                } else currentResults + partialResult
                            }
                        }
                    )
                }

                // 3. Save to DB and EXIF
                withContext(Dispatchers.IO) {
                    val updatedEntities = savedEntities.map { entity ->
                        val aiResult = fullAnalysis.find { it.photo.id == entity.id }
                        if (aiResult != null && !entity.isManuallyModified) {
                            entity.copy(
                                aiScore = aiResult.score,
                                isBestTake = aiResult.isBestTake,
                                rejectionReason = aiResult.rejectionReason.name,
                                clusterId = aiResult.clusterId,
                                aiDescription = aiResult.aiDescription,
                                mainFaceCount = aiResult.mainFaceCount,
                                semanticContextJson = aiResult.semanticContextJson
                            )
                        } else {
                            entity
                        }
                    }
                    val syncResult = repository.saveAiResults(updatedEntities)
                    handleSecurityExceptions(context, syncResult)

                    // If analysis finished, we are "dirty" until manual Save
                    _isDirty.value = true
                }

                _progress.value = null
            } finally {
                // Always reset — even if imageCurator or saveAiResults throws
                _isAnalyzing.value = false
            }
        }
    }

    fun toggleBestTake(photoId: Long) {
        viewModelScope.launch {
            val currentList = _analysisResults.value.toMutableList()
            val index = currentList.indexOfFirst { it.photo.id == photoId }
            if (index != -1) {
                val item = currentList[index]
                val newState = !item.isBestTake

                // Manual selection is not an AI quality score. Preserve -1f for unanalyzed photos.
                val newScore = item.score
                val newReason = if (!newState || item.score == -1f) {
                    RejectionReason.MANUAL
                } else {
                    item.rejectionReason
                }

                currentList[index] = item.copy(
                    isBestTake = newState,
                    score = newScore,
                    rejectionReason = newReason
                )
                _analysisResults.value = currentList

                withContext(Dispatchers.IO) {
                    val error = repository.updateBestTakeStatus(photoId, newState)
                    if (error != null) {
                        handleSecurityExceptions(null, MediaRepository.SyncResult(0, listOf(item.photo.contentUri), listOf(error)))
                    }
                    // Mark as dirty when user manually changes a rating
                    _isDirty.value = true
                }
            }
        }
    }

    private fun handleSecurityExceptions(context: Context?, result: MediaRepository.SyncResult) {
        val errors = result.securityExceptions
        if (errors.isEmpty()) return

        val securityExceptions = errors.filterIsInstance<RecoverableSecurityException>()
        if (securityExceptions.isNotEmpty()) {
            if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && result.failedUris.size > 1) {
                // Batch request for Android 11+
                val pendingIntent = MediaStore.createWriteRequest(
                    context.contentResolver, 
                    result.failedUris
                )
                _permissionRequest.value = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            } else {
                // Fallback to individual request (Standard Android 10 or single file)
                val first = securityExceptions.first()
                _permissionRequest.value = IntentSenderRequest.Builder(first.userAction.actionIntent.intentSender).build()
            }
        }
    }

    fun consumePermissionRequest() {
        _permissionRequest.value = null
    }

    fun syncAllToExif(context: Context) {
        viewModelScope.launch {
            val ids = _analysisResults.value.map { it.photo.id }
            if (ids.isNotEmpty()) {
                _isSyncing.value = true
                withContext(Dispatchers.IO) {
                    val result = repository.syncToExif(ids)
                    handleSecurityExceptions(context, result)
                    if (result.successCount > 0) {
                        _syncStatus.value = "Saved ${result.successCount} photos to files"
                    } else if (result.failedUris.isEmpty()) {
                        _syncStatus.value = "All photos already synced"
                    }
                    
                    // If no failures, we are no longer dirty
                    if (result.failedUris.isEmpty()) {
                        _isDirty.value = false
                    }
                }
                _isSyncing.value = false
            }
        }
    }

    fun consumeSyncStatus() {
        _syncStatus.value = null
    }

    fun toggleFavorite(context: Context, photos: List<MediaPhoto>, favorite: Boolean) {
        val uris = photos.map { it.contentUri }
        if (uris.isEmpty()) return
        
        val pendingIntent = MediaStore.createFavoriteRequest(context.contentResolver, uris, favorite)
        _favoriteRequest.value = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
    }

    fun consumeFavoriteRequest() {
        _favoriteRequest.value = null
    }

    fun resetCuration(photos: List<MediaPhoto>) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            withContext(Dispatchers.IO) {
                repository.resetAiMetadata(photos.map { it.id })
            }
            _isDirty.value = false
            _analysisResults.value = emptySet<CuratedResult>().toList() // Trigger empty
            _isAnalyzing.value = false
        }
    }

    fun deleteAllUnderReview() {
        viewModelScope.launch {
            val toDelete = _analysisResults.value.filter { !it.isBestTake }.map { it.photo.id }
            if (toDelete.isNotEmpty()) {
                deletePhotos(toDelete, appContext)
            }
        }
    }

    enum class MediaOperationType {
        TRASH,
        DELETE,
        RESTORE
    }

    private var pendingIds: List<Long> = emptyList()
    private var pendingOperationType: MediaOperationType? = null

    fun deletePhoto(photoId: Long, context: Context, isPermanent: Boolean = false) {
        deletePhotos(listOf(photoId), context, isPermanent)
    }

    fun deletePhotos(photoIds: List<Long>, context: Context, isPermanent: Boolean = false) {
        if (photoIds.isEmpty() || _deleteRequest.value != null) return
        val ids = photoIds.distinct()
        val opType = if (isPermanent) MediaOperationType.DELETE else MediaOperationType.TRASH

        viewModelScope.launch {
            val uris = resolveUrisForIds(ids)
            if (uris.isEmpty()) return@launch

            pendingIds = ids
            pendingOperationType = opType

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    if (isPermanent) {
                        MediaStore.createDeleteRequest(context.contentResolver, uris)
                    } else {
                        MediaStore.createTrashRequest(context.contentResolver, uris, true)
                    }
                }.onSuccess { pendingIntent ->
                    _deleteRequest.value = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                }.onFailure { e ->
                    pendingIds = emptyList()
                    pendingOperationType = null
                    _syncStatus.value = "Could not request operation: ${e.localizedMessage}"
                }
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                withContext(Dispatchers.IO) {
                    var securityIntent: android.app.PendingIntent? = null
                    val failedIds = mutableListOf<Long>()
                    
                    for (i in uris.indices) {
                        val uri = uris[i]
                        val id = ids.getOrNull(i) ?: continue
                        try {
                            context.contentResolver.delete(uri, null, null)
                        } catch (e: SecurityException) {
                            if (e is RecoverableSecurityException) {
                                securityIntent = e.userAction.actionIntent
                                break
                            } else {
                                failedIds.add(id)
                            }
                        }
                    }

                    if (securityIntent != null) {
                        _deleteRequest.value = IntentSenderRequest.Builder(securityIntent.intentSender).build()
                    } else {
                        val successfulIds = ids - failedIds.toSet()
                        if (successfulIds.isNotEmpty()) {
                            pendingIds = successfulIds
                            onDeleteRequestResult(true)
                        } else {
                            pendingIds = emptyList()
                            pendingOperationType = null
                            _syncStatus.value = "Failed to process selected photos."
                        }
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    for (uri in uris) {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                    }
                    onDeleteRequestResult(true)
                }
            }
        }
    }

    private suspend fun resolveUrisForIds(ids: List<Long>): List<Uri> = withContext(Dispatchers.IO) {
        val resultMap = _analysisResults.value.associate { it.photo.id to Pair(it.photo.contentUri, it.photo.isVideo) }
        val sessionMap = allPhotosFromSession.associate { it.id to Pair(it.contentUri, it.isVideo) }
        val entitiesMap = repository.getMediaEntities(ids).associate { it.id to Pair(Uri.parse(it.uri), it.mimeType?.startsWith("video") == true) }

        ids.mapNotNull { id ->
            val resultPair = resultMap[id]
            if (resultPair != null) return@mapNotNull resultPair.first

            val sessionPair = sessionMap[id]
            if (sessionPair != null) return@mapNotNull sessionPair.first

            val entityPair = entitiesMap[id]
            if (entityPair != null) return@mapNotNull entityPair.first

            // Query MediaStore to verify if it is video or image
            val projection = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE)
            val fileUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)
            var isVideo = false
            runCatching {
                appContext.contentResolver.query(fileUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                        if (mediaTypeCol != -1) {
                            isVideo = cursor.getInt(mediaTypeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                        }
                    }
                }
            }

            val baseUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            ContentUris.withAppendedId(baseUri, id)
        }.distinct()
    }

    fun restorePhotos(photoIds: List<Long>, context: Context) {
        if (photoIds.isEmpty() || _deleteRequest.value != null) return
        val ids = photoIds.distinct()

        viewModelScope.launch {
            val uris = resolveUrisForIds(ids)
            if (uris.isEmpty()) return@launch

            pendingIds = ids
            pendingOperationType = MediaOperationType.RESTORE

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    MediaStore.createTrashRequest(context.contentResolver, uris, false)
                }.onSuccess { pendingIntent ->
                    _deleteRequest.value = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                }.onFailure { e ->
                    pendingIds = emptyList()
                    pendingOperationType = null
                    _syncStatus.value = "Could not request restore: ${e.localizedMessage}"
                }
            } else {
                withContext(Dispatchers.IO) {
                    repository.restoreMedia(ids)
                    for (uri in uris) {
                        mediaIndexer.indexUri(uri)
                    }
                }
                onDeleteRequestResult(true)
            }
        }
    }

    fun consumeDeleteRequest() {
        _deleteRequest.value = null
    }

    fun onDeleteRequestResult(confirmed: Boolean) {
        val ids = pendingIds
        val opType = pendingOperationType
        pendingIds = emptyList()
        pendingOperationType = null
        _deleteRequest.value = null

        if (!confirmed || ids.isEmpty() || opType == null) {
            // User cancelled prompt or no active operation.
            // Do NOT modify database records.
            // Do NOT display success messages.
            // Preserve the photo's previous state.
            return
        }

        viewModelScope.launch {
            _isSyncing.value = true
            try {
                when (opType) {
                    MediaOperationType.TRASH -> {
                        withContext(Dispatchers.IO) {
                            repository.deleteMediaFromDb(ids)
                        }
                        _analysisResults.update { currentList ->
                            currentList.filter { it.photo.id !in ids }
                        }
                        _selectedIds.value = _selectedIds.value - ids.toSet()
                        if (_selectedIds.value.isEmpty()) {
                            toggleSelectionMode(false)
                        }
                        _syncStatus.value = "Moved to system trash"
                        withContext(Dispatchers.IO) {
                            delay(300)
                            mediaIndexer.indexMedia()
                        }
                    }

                    MediaOperationType.DELETE -> {
                        withContext(Dispatchers.IO) {
                            repository.deleteMediaFromDb(ids)
                        }
                        _analysisResults.update { currentList ->
                            currentList.filter { it.photo.id !in ids }
                        }
                        _selectedIds.value = _selectedIds.value - ids.toSet()
                        if (_selectedIds.value.isEmpty()) {
                            toggleSelectionMode(false)
                        }
                        _syncStatus.value = "Permanently deleted"
                        withContext(Dispatchers.IO) {
                            delay(300)
                            mediaIndexer.indexMedia()
                        }
                    }

                    MediaOperationType.RESTORE -> {
                        withContext(Dispatchers.IO) {
                            repository.restoreMedia(ids)
                            val uris = resolveUrisForIds(ids)
                            for (uri in uris) {
                                mediaIndexer.indexUri(uri)
                            }
                        }

                        val restoredPhotos = allPhotosFromSession.filter { it.id in ids }
                        if (restoredPhotos.isNotEmpty()) {
                            _analysisResults.update { currentList ->
                                val currentIds = currentList.map { it.photo.id }.toSet()
                                val newItems = restoredPhotos.filter { it.id !in currentIds }.map { photo ->
                                    CuratedResult(
                                        photo = photo,
                                        score = 1.0f,
                                        isBestTake = false,
                                        rejectionReason = RejectionReason.NONE
                                    )
                                }
                                currentList + newItems
                            }
                        }

                        _selectedIds.value = _selectedIds.value - ids.toSet()
                        if (_selectedIds.value.isEmpty()) {
                            toggleSelectionMode(false)
                        }
                        _syncStatus.value = "Restored from system trash"
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    override fun onCleared() {
        imageCurator.close()
        super.onCleared()
    }

    fun refresh(photo: MediaPhoto? = null) {
        viewModelScope.launch {
            _isSyncing.value = true
            withContext(Dispatchers.IO) {
                if (photo != null) {
                    mediaIndexer.indexUri(photo.contentUri)
                } else {
                    mediaIndexer.indexMedia()
                }
            }
            _isSyncing.value = false
        }
    }
}

class AICurationViewModelFactory(
    private val repository: MediaRepository,
    private val mediaIndexer: MediaIndexer,
    private val appContext: android.content.Context
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AICurationViewModel(repository, mediaIndexer, appContext.applicationContext) as T
    }
}
