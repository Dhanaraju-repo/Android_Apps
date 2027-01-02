package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.LeaderboardCandidate
import com.example.model.LeaderboardTab
import com.example.repository.LeaderboardRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

sealed class LeaderboardUiState {
    object Loading : LeaderboardUiState()
    data class Success(val candidates: List<LeaderboardCandidate>) : LeaderboardUiState()
    data class Error(val message: String) : LeaderboardUiState()
}

class LeaderboardViewModel(context: Context) : ViewModel() {
    private val repository = LeaderboardRepository.getInstance(context)

    private val _uiState = MutableStateFlow<LeaderboardUiState>(LeaderboardUiState.Loading)
    val uiState: StateFlow<LeaderboardUiState> = _uiState.asStateFlow()

    fun fetchLeaderboard(appId: String, tab: LeaderboardTab = LeaderboardTab.OVERALL) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = LeaderboardUiState.Loading
            repository.allCandidates.collect { candidates ->
                val ranked = repository.getRankedCandidates(tab = tab, activeAppId = appId)
                if (ranked.isNotEmpty()) {
                    _uiState.value = LeaderboardUiState.Success(ranked)
                } else {
                    _uiState.value = LeaderboardUiState.Error("No rankings available yet.")
                }
            }
        }
    }

    fun syncCandidate(candidate: LeaderboardCandidate) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.processVerifiedTestResult(
                testId = "practice_${System.currentTimeMillis()}",
                testTitle = "Practice Session",
                totalQuestions = candidate.questionsAttempted,
                correctAnswers = candidate.correctAnswers,
                percentage = candidate.accuracyPercentage,
                timeSeconds = 300
            )
        }
    }
}
