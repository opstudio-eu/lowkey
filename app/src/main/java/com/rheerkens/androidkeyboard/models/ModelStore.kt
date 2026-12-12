package com.rheerkens.androidkeyboard.models

import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Snapshot of installed models, running downloads (0f..1f), the active model, and the last
 * download error per model (cleared when a new download starts).
 */
data class ModelStoreState(
    val installed: Set<String> = emptySet(),
    val downloads: Map<String, Float> = emptyMap(),
    val activeId: String? = null,
    val errors: Map<String, TransferFailure> = emptyMap(),
) {
    val activeModel: ModelInfo? get() = ModelCatalog.byId(activeId)
    val usedMb: Int get() = installed.sumOf { ModelCatalog.byId(it)?.sizeMb ?: 0 }
}

sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data object NotInstalled : DeleteResult
    /** A delete request for an inactive model must not silently remove a newly active one. */
    data object ActiveModelProtected : DeleteResult
    data object InUse : DeleteResult
    data object Failed : DeleteResult
}

/** Speech-model management: download, verify, select, and delete model packages. */
interface ModelStore {
    val state: StateFlow<ModelStoreState>

    /**
     * Starts a cancellable download. No-op if installed or already downloading.
     * When the download completes and verifies, the model becomes the active model.
     */
    fun download(id: String)

    /** Cancels a running download and deletes its partial files. Never installs afterwards. */
    fun cancelDownload(id: String)

    /** Makes an installed model active for dictation. Returns false if not installed. */
    fun setActive(id: String): Boolean

    /** Called on the recognizer thread, when idle. Removing the active model needs explicit consent. */
    fun delete(id: String, confirmActive: Boolean = false): DeleteResult

    /** Directory holding an installed model's files, or null if it isn't installed. */
    fun modelDir(id: String): File?
}
