package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.PyqQuestion
import com.example.data.remote.api.PyqPdfDto
import com.example.data.repository.PerformanceRepository
import com.example.data.repository.PyqRepository
import com.example.data.repository.QuizRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PyqMode {
    PRACTICE, // Instant explanation upon selecting answer
    MOCK_TEST  // Timed exam with submission
}

class PyqViewModel(
    private val pyqRepo: PyqRepository,
    private val quizRepo: QuizRepository,
    private val performanceRepo: PerformanceRepository
) : ViewModel() {

    // PDF States
    private val _selectedTab = MutableStateFlow("UPSC")
    val selectedTab: StateFlow<String> = _selectedTab.asStateFlow()

    private val _pdfList = MutableStateFlow<List<PyqPdfDto>>(emptyList())
    val pdfList: StateFlow<List<PyqPdfDto>> = _pdfList.asStateFlow()

    private val _isLoadingPdfs = MutableStateFlow(false)
    val isLoadingPdfs: StateFlow<Boolean> = _isLoadingPdfs.asStateFlow()

    private val _pdfError = MutableStateFlow<String?>(null)
    val pdfError: StateFlow<String?> = _pdfError.asStateFlow()

    val tabs = listOf("UPSC", "SSC", "IBPS", "SBI", "RRB")

    init {
        loadPdfsForTab(_selectedTab.value)
    }

    fun setTab(tab: String) {
        if (_selectedTab.value == tab) return
        _selectedTab.value = tab
        loadPdfsForTab(tab)
    }

    private fun loadPdfsForTab(tab: String) {
        viewModelScope.launch {
            _isLoadingPdfs.value = true
            _pdfError.value = null
            _pdfList.value = emptyList()

            val result = pyqRepo.getPyqPdfs(tab)
            result.onSuccess { pdfs ->
                _pdfList.value = pdfs
                _isLoadingPdfs.value = false
            }.onFailure { err ->
                _pdfError.value = err.message ?: "Failed to load PDFs"
                _isLoadingPdfs.value = false
            }
        }
    }
}
