package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SampleData
import com.example.model.Question
import com.example.model.Subject
import com.example.util.FirebaseSyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class SyllabusUiState {
    object Loading : SyllabusUiState()
    data class Success(val subjects: List<Subject>) : SyllabusUiState()
    data class Error(val message: String) : SyllabusUiState()
}

class SyllabusViewModel(private val repository: com.example.repository.AppRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<SyllabusUiState>(SyllabusUiState.Loading)
    val uiState: StateFlow<SyllabusUiState> = _uiState.asStateFlow()

    private val _questionsState = MutableStateFlow<List<Question>>(emptyList())
    val questionsState: StateFlow<List<Question>> = _questionsState.asStateFlow()

    private var subjectsJob: Job? = null
    private var questionsJob: Job? = null
    private var lastSyncedAppId: String? = null
    private var lastCachedSubjects: List<Subject>? = null
    private var remotelySyncedAppId: String? = null
    private var lastCachedQuestionSignature: Int = 0

    fun loadSubjects(appId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && lastSyncedAppId == appId && subjectsJob?.isActive == true) {
            return
        }
        if (lastSyncedAppId != appId) {
            lastCachedSubjects = null
            remotelySyncedAppId = null
        }
        lastSyncedAppId = appId
        subjectsJob?.cancel()

        // Emit immediate in-memory subjects if already present so UI never blocks waiting on DB/network
        val existingInMemory = SampleData.getSubjectsForApp(appId)
        if (existingInMemory.isNotEmpty()) {
            _uiState.value = SyllabusUiState.Success(existingInMemory)
        } else {
            _uiState.value = SyllabusUiState.Loading
        }

        subjectsJob = viewModelScope.launch {
            // 1. Local Room Cache Observer (independent sibling coroutine - never nests Firestore collector)
            launch(Dispatchers.IO) {
                try {
                    repository.cachedSubjectsFlow
                        .collect { cachedSubjects ->
                            val appSubjects = cachedSubjects.filter { it.appId == appId }.distinctBy { it.id }
                            if (appSubjects.isNotEmpty() && remotelySyncedAppId != appId) {
                                mergeAppSubjectsIntoMemory(appId, appSubjects)
                                if (_uiState.value !is SyllabusUiState.Success || SampleData.getSubjectsForApp(appId).isEmpty()) {
                                    _uiState.value = SyllabusUiState.Success(appSubjects)
                                }
                            }
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (error: Exception) {
                    android.util.Log.w("SyllabusViewModel", "Local Room subjects error: ${error.message}")
                }
            }

            // 2. Remote Firestore Observer (single real-time listener per appId)
            launch(Dispatchers.IO) {
                FirebaseSyncManager.observeSyllabusForApp(appId)
                    .catch { error ->
                        android.util.Log.w("SyllabusViewModel", "Firestore subjects error: ${error.message}")
                        if (SampleData.getSubjectsForApp(appId).isEmpty()) {
                            _uiState.value = SyllabusUiState.Error(error.message ?: "Unable to load syllabus.")
                        }
                    }
                    .collect { remoteSubjects ->
                        val deduped = remoteSubjects.distinctBy { it.id }
                        remotelySyncedAppId = appId
                        mergeAppSubjectsIntoMemory(appId, deduped)
                        val mergedForApp = SampleData.getSubjectsForApp(appId)
                        _uiState.value = SyllabusUiState.Success(mergedForApp)
                        if (mergedForApp != lastCachedSubjects) {
                            lastCachedSubjects = mergedForApp
                            repository.replaceCachedSubjectsForApp(mergedForApp)
                        }
                    }
            }
        }
    }

    private suspend fun mergeAppSubjectsIntoMemory(appId: String, updatedSubjects: List<Subject>) {
        withContext(Dispatchers.Main.immediate) {
            SampleData.mergeRemoteSubjectsForApp(appId, updatedSubjects, preserveLocalDirty = true)
        }
    }

    fun loadQuestions(topicId: String, appId: String = "appsc-group2") {
        questionsJob?.cancel()
        val hasRemoteQuestionSnapshot = java.util.concurrent.atomic.AtomicBoolean(false)
        questionsJob = viewModelScope.launch {
            // 1. Immediate Local Fetch from Room Cache
            launch(Dispatchers.IO) {
                repository.getQuestionsByTopic(topicId)
                    .catch { error ->
                        android.util.Log.w("SyllabusViewModel", "Local questions notice: ${error.message}")
                    }
                    .collect { localQuestions ->
                        if (
                            !hasRemoteQuestionSnapshot.get() &&
                            localQuestions.isNotEmpty() &&
                            _questionsState.value.isEmpty()
                        ) {
                            _questionsState.value = localQuestions
                        }
                    }
            }

            // 2. Single Firestore Observer for Real-time Updates
            launch(Dispatchers.IO) {
                FirebaseSyncManager.observeQuestionsForApp(appId)
                    .catch { error ->
                        android.util.Log.w("SyllabusViewModel", "Firestore questions notice: ${error.message}")
                    }
                    .collect { remoteQuestions ->
                        hasRemoteQuestionSnapshot.set(true)
                        val filtered = remoteQuestions.filter { it.topicId == topicId && it.isActive }.distinctBy { it.id }
                        _questionsState.value = filtered
                        val signature = filtered.hashCode()
                        if (signature != lastCachedQuestionSignature && filtered.isNotEmpty()) {
                            lastCachedQuestionSignature = signature
                            repository.saveQuestions(filtered)
                        }
                    }
            }
        }
    }
}

