package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ShortNewsItem
import com.example.data.remote.GroqAiService
import com.example.data.repository.BookmarkRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ShortNotesUiState {
    data object Loading : ShortNotesUiState
    data class Success(val items: List<ShortNewsItem>, val activeFilter: String) : ShortNotesUiState
    data class Error(val message: String) : ShortNotesUiState
}

class ShortNotesViewModel(
    private val aiService: GroqAiService,
    private val bookmarkRepo: BookmarkRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ShortNotesUiState>(ShortNotesUiState.Loading)
    val uiState: StateFlow<ShortNotesUiState> = _uiState.asStateFlow()

    init {
        loadShortNotes()
    }

    fun loadShortNotes() {
        viewModelScope.launch {
            _uiState.value = ShortNotesUiState.Loading
            val result = aiService.getShortNotesFeed("all", null)
            if (result.isSuccess) {
                val items = result.getOrThrow()
                _uiState.value = ShortNotesUiState.Success(items, "Short Notes")
            } else {
                _uiState.value = ShortNotesUiState.Error(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to load current news short notes."
                )
            }
        }
    }

    fun refreshShortNotes() {
        loadShortNotes()
    }

    fun fetchShortNotes(filter: String = "all", filterLabel: String = "Short Notes", customDate: String? = null) {
        loadShortNotes()
    }

    fun saveBookmark(item: ShortNewsItem) {
        viewModelScope.launch {
            bookmarkRepo.addBookmark(
                contentType = "SHORT_NOTES",
                contentId = item.id,
                title = item.headline,
                summary = item.shortSummary,
                category = item.category
            )
        }
    }
}
