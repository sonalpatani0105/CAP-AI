package com.example.data.remote.api

data class NewsFeedResponse(
    val success: Boolean,
    val data: List<NewsArticleDto> = emptyList()
)

data class SingleArticleResponse(
    val success: Boolean,
    val data: NewsArticleDto? = null,
    val message: String? = null
)

data class NewsArticleDto(
    val id: String,
    val title: String,
    val summary: String = "",
    val content: String = "",
    val hindiTitle: String = "",
    val hindiSummary: String = "",
    val hindiContent: String = "",
    val category: String = "National",
    val source: String = "Press Information Bureau (PIB)",
    val date: String = "",
    val url: String = "",
    val imageUrl: String = "",
    val examRelevance: String = "",
    val keyFacts: List<String> = emptyList(),
    val tags: List<String> = emptyList()
)
