package com.example.data.model

data class ShortNewsItem(
    val id: String,
    val headline: String,
    val category: String,
    val publishedDate: String,
    val shortSummary: String,
    val originalUrl: String = "",
    val imageUrl: String = ""
)

data class ShortNotesFeedResponse(
    val success: Boolean,
    val filter: String,
    val count: Int,
    val data: List<ShortNewsItem> = emptyList(),
    val message: String? = null
)

data class AiStudyNotes(
    val articleId: String = "",
    val title: String,
    val category: String = "Current Affairs",
    val source: String = "Press Information Bureau (PIB)",
    val publishedDate: String = "",
    val easyExplanation: String,
    val whyInNews: String,
    val backgroundAndContext: String,
    val importantHighlights: List<String> = emptyList(),
    val keyTakeaways: List<String> = emptyList(),
    val importantKeywords: List<KeywordDefinition> = emptyList(),
    val relatedConcepts: List<String> = emptyList(),
    val examRelevance: String,
    val practiceQuestions: List<ExamQuestion> = emptyList(),
    val descriptiveQuestions: List<String> = emptyList(),
    val quickRevision: List<String> = emptyList(),
    val isCached: Boolean = false
)

data class ShortNotesDetailResponse(
    val success: Boolean,
    val data: AiStudyNotes? = null,
    val message: String? = null
)

data class ShortNotesRequest(
    val topic: String,
    val contextText: String,
    val article: Article? = null
)
