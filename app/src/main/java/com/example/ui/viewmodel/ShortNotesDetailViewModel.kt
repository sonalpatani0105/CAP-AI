package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CapDao
import com.example.data.local.ShortNotesCacheEntity
import com.example.data.model.AiStudyNotes
import com.example.data.model.Article
import com.example.data.remote.GroqAiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ShortNotesDetailUiState {
    data object Idle : ShortNotesDetailUiState
    data object Loading : ShortNotesDetailUiState
    data class Success(val notes: AiStudyNotes, val isCached: Boolean) : ShortNotesDetailUiState
    data class Error(val message: String) : ShortNotesDetailUiState
}

class ShortNotesDetailViewModel(
    private val dao: CapDao,
    private val aiService: GroqAiService
) : ViewModel() {

    private val _uiState = MutableStateFlow<ShortNotesDetailUiState>(ShortNotesDetailUiState.Idle)
    val uiState: StateFlow<ShortNotesDetailUiState> = _uiState.asStateFlow()

    private val _article = MutableStateFlow<Article?>(null)
    val article: StateFlow<Article?> = _article.asStateFlow()

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(AiStudyNotes::class.java)

    fun loadArticleAndCheckCache(articleId: String) {
        // Prevent showing the previous article's notes if the ViewModel is shared
        if (_article.value?.id != articleId) {
            _article.value = null
            _uiState.value = ShortNotesDetailUiState.Loading
        }

        viewModelScope.launch {

            // 1. Check short notes cache first
            val cached = dao.getShortNotesCache(articleId)
            if (cached != null) {
                try {
                    val notes = adapter.fromJson(cached.rawJson)
                    // Invalidate old caches that had the "insufficient information" bug
                    val isOldBuggyCache = notes?.easyExplanation?.contains("not contain enough information", ignoreCase = true) == true ||
                                          notes?.source?.contains("not contain enough information", ignoreCase = true) == true
                    
                    if (notes != null && !isOldBuggyCache) {
                        _article.value = Article(
                            id = articleId,
                            title = notes.title,
                            description = notes.easyExplanation,
                            content = notes.easyExplanation,
                            category = notes.category,
                            source = notes.source,
                            publishedDate = notes.publishedDate
                        )
                        _uiState.value = ShortNotesDetailUiState.Success(notes.copy(isCached = true), isCached = true)
                        return@launch
                    }
                } catch (_: Exception) {}
            }

            // 2. Check Room articles table
            val articleEntity = dao.getArticleById(articleId)
            if (articleEntity != null) {
                val art = Article(
                    id = articleEntity.id,
                    title = articleEntity.title,
                    description = articleEntity.description,
                    content = articleEntity.content,
                    category = articleEntity.category,
                    source = articleEntity.source,
                    publishedDate = articleEntity.publishedDate,
                    url = articleEntity.url,
                    imageUrl = articleEntity.imageUrl,
                    examRelevance = articleEntity.examRelevance
                )
                _article.value = art
                _uiState.value = ShortNotesDetailUiState.Idle
                return@launch
            }

            // 3. Fetch from backend API if missing locally
            val fetchResult = aiService.fetchArticleById(articleId)
            if (fetchResult.isSuccess) {
                val art = fetchResult.getOrThrow()
                _article.value = art
                _uiState.value = ShortNotesDetailUiState.Idle
            } else {
                _uiState.value = ShortNotesDetailUiState.Error(
                    fetchResult.exceptionOrNull()?.localizedMessage ?: "Article content is unavailable. Please check your network connection."
                )
            }
        }
    }

    fun generateAiNotes() {
        val art = _article.value ?: return
        viewModelScope.launch {
            _uiState.value = ShortNotesDetailUiState.Loading
            val result = aiService.generateShortNotesDetail(art)
            if (result.isSuccess) {
                val notes = result.getOrThrow()
                try {
                    val json = adapter.toJson(notes)
                    dao.insertShortNotesCache(
                        ShortNotesCacheEntity(
                            articleId = art.id,
                            articleUrl = art.url,
                            rawJson = json,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                } catch (_: Exception) {}
                _uiState.value = ShortNotesDetailUiState.Success(notes.copy(isCached = false), isCached = false)
            } else {
                _uiState.value = ShortNotesDetailUiState.Error(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to generate AI Study Notes. Please try again."
                )
            }
        }
    }
}
