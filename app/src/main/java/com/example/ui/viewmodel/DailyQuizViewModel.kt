package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.api.*
import com.example.data.repository.DailyQuizRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DailyQuizViewModel(private val repository: DailyQuizRepository) : ViewModel() {

    private val _status = MutableStateFlow<DailyQuizStatusResponse?>(null)
    val status: StateFlow<DailyQuizStatusResponse?> = _status.asStateFlow()

    private val _isLoadingStatus = MutableStateFlow(false)
    val isLoadingStatus: StateFlow<Boolean> = _isLoadingStatus.asStateFlow()

    private val _quizData = MutableStateFlow<DailyQuizStartResponse?>(null)
    val quizData: StateFlow<DailyQuizStartResponse?> = _quizData.asStateFlow()

    private val _isLoadingQuiz = MutableStateFlow(false)
    val isLoadingQuiz: StateFlow<Boolean> = _isLoadingQuiz.asStateFlow()

    private val _quizError = MutableStateFlow<String?>(null)
    val quizError: StateFlow<String?> = _quizError.asStateFlow()

    private val _quizResult = MutableStateFlow<DailyQuizResultResponse?>(null)
    val quizResult: StateFlow<DailyQuizResultResponse?> = _quizResult.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    fun fetchStatus() {
        viewModelScope.launch {
            _isLoadingStatus.value = true
            val res = repository.getStatus()
            _status.value = res.getOrNull()
            _isLoadingStatus.value = false
        }
    }

    fun startQuiz() {
        viewModelScope.launch {
            _isLoadingQuiz.value = true
            _quizError.value = null
            val res = repository.startQuiz()
            if (res.isSuccess) {
                _quizData.value = res.getOrNull()
            } else {
                _quizError.value = res.exceptionOrNull()?.message ?: "Failed to start quiz. Not enough news generated?"
            }
            _isLoadingQuiz.value = false
        }
    }

    fun saveProgress(answers: Map<String, Int>, currentIndex: Int) {
        viewModelScope.launch {
            repository.saveProgress(answers, currentIndex)
        }
    }

    fun submitQuiz(answers: Map<String, Int>, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.submitQuiz(answers)
            if (res.isSuccess) {
                // Fetch the result straight away to display it
                _status.value?.date?.let { dateStr ->
                    fetchResult(dateStr)
                }
                onDone(true)
                // Refresh status
                fetchStatus()
            } else {
                _quizError.value = res.exceptionOrNull()?.message
                onDone(false)
            }
            _isSubmitting.value = false
        }
    }

    fun fetchResult(dateStr: String) {
        viewModelScope.launch {
            _isLoadingStatus.value = true
            val res = repository.getResult(dateStr)
            _quizResult.value = res.getOrNull()
            _isLoadingStatus.value = false
        }
    }
}
