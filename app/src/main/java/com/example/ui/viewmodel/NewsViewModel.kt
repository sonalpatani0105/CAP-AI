package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.NewsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

enum class TimePeriodFilter(val label: String, val apiValue: String) {
    TODAY("Today", "today"),
    YESTERDAY("Yesterday", "yesterday"),
    LAST_2_DAYS("Last 2 Days", "last2days"),
    LAST_7_DAYS("Last 7 Days", "last7days"),
    CUSTOM_DATE("Custom Range", "custom")
}

class NewsViewModel(
    private val newsRepo: NewsRepository,
    private val bookmarkRepo: BookmarkRepository
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow("All News")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _selectedTimePeriod = MutableStateFlow(TimePeriodFilter.TODAY)
    val selectedTimePeriod: StateFlow<TimePeriodFilter> = _selectedTimePeriod.asStateFlow()

    private val _customDateStr = MutableStateFlow<String?>(null)
    val customDateStr: StateFlow<String?> = _customDateStr.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filteredArticles = MutableStateFlow<List<Article>>(emptyList())
    val filteredArticles: StateFlow<List<Article>> = _filteredArticles.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var currentPage = 1
    private var hasMorePages = true

    val categories = listOf(
        "All News",
        "National",
        "Economy",
        "Banking",
        "Sports",
        "Defence",
        "Government Schemes",
        "Environment"
    )

    private var searchJob: Job? = null

    init {
        fetchFilteredNews()
    }

    fun setCategory(category: String) {
        if (_selectedCategory.value != category) {
            _selectedCategory.value = category
            fetchFilteredNews()
        }
    }

    fun setTimePeriod(period: TimePeriodFilter, customDate: String? = null) {
        _selectedTimePeriod.value = period
        _customDateStr.value = customDate
        fetchFilteredNews()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500) // Debounce
            fetchFilteredNews()
        }
    }

    fun refreshNews() {
        fetchFilteredNews()
    }

    private fun fetchFilteredNews() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            currentPage = 1
            hasMorePages = true
            try {
                val cat = if (_selectedCategory.value == "All News") "All" else _selectedCategory.value

                val result = newsRepo.fetchNewsFromServer(
                    category = cat,
                    search = _searchQuery.value.takeIf { it.isNotBlank() },
                    dateFilter = _selectedTimePeriod.value.apiValue,
                    startDate = null,
                    endDate = null,
                    page = currentPage
                )
                
                if (result.isSuccess) {
                    val articles = result.getOrNull() ?: emptyList()
                    _filteredArticles.value = articles
                    hasMorePages = articles.size >= 50
                } else {
                    _error.value = result.exceptionOrNull()?.message ?: "Failed to fetch news"
                }
            } catch (e: Exception) {
                _error.value = "Network error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadMoreNews() {
        if (_isLoading.value || _isLoadingMore.value || !hasMorePages) return

        viewModelScope.launch {
            _isLoadingMore.value = true
            try {
                currentPage++
                val cat = if (_selectedCategory.value == "All News") "All" else _selectedCategory.value

                val result = newsRepo.fetchNewsFromServer(
                    category = cat,
                    search = _searchQuery.value.takeIf { it.isNotBlank() },
                    dateFilter = _selectedTimePeriod.value.apiValue,
                    startDate = null,
                    endDate = null,
                    page = currentPage
                )

                if (result.isSuccess) {
                    val newArticles = result.getOrNull() ?: emptyList()
                    if (newArticles.isEmpty()) {
                        hasMorePages = false
                    } else {
                        val currentList = _filteredArticles.value.toMutableList()
                        // Ensure no duplicates
                        val existingIds = currentList.map { it.id }.toSet()
                        val uniqueNewArticles = newArticles.filter { it.id !in existingIds }
                        currentList.addAll(uniqueNewArticles)
                        _filteredArticles.value = currentList
                        hasMorePages = newArticles.size >= 50
                    }
                }
            } catch (e: Exception) {
                // Silently fail load more and try again later
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun toggleBookmark(article: Article) {
        viewModelScope.launch {
            val newStatus = !article.isBookmarked
            newsRepo.toggleBookmark(article.id, article.isBookmarked)
            if (newStatus) {
                bookmarkRepo.addBookmark(
                    contentType = "NEWS",
                    contentId = article.id,
                    title = article.title,
                    summary = article.description,
                    category = article.category
                )
            } else {
                bookmarkRepo.removeBookmark(article.id)
            }
            
            // Update local state to reflect UI change immediately
            _filteredArticles.value = _filteredArticles.value.map {
                if (it.id == article.id) it.copy(isBookmarked = newStatus) else it
            }
        }
    }

    fun markAsRead(articleId: String) {
        viewModelScope.launch {
            val article = _filteredArticles.value.find { it.id == articleId }
                ?: newsRepo.getArticleById(articleId)
            val title = article?.title ?: ""
            val category = article?.category ?: "General"
            
            newsRepo.recordArticleView(articleId, title, category)
            
            // Update local state
            _filteredArticles.value = _filteredArticles.value.map {
                if (it.id == articleId) it.copy(isRead = true) else it
            }
        }
    }
}
