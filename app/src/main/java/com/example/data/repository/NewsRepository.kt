package com.example.data.repository

import android.util.Log
import com.example.data.local.ArticleEntity
import com.example.data.local.CapDao
import com.example.data.model.Article
import com.example.data.remote.api.CapApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import com.example.data.local.NewsViewEntity
import java.util.Locale
import java.util.TimeZone

class NewsRepository(
    private val dao: CapDao,
    private val api: CapApiService
) {

    val articles: Flow<List<Article>> = dao.getAllArticles().map { entities ->
        entities.map { it.toArticle() }
    }

    val allNewsViews: Flow<List<NewsViewEntity>> = dao.getAllNewsViews()

    suspend fun getArticleById(id: String): Article? =
        withContext(Dispatchers.IO) {
            dao.getArticleById(id)?.toArticle()
        }

    suspend fun toggleBookmark(
        articleId: String,
        currentStatus: Boolean
    ) = withContext(Dispatchers.IO) {
        dao.updateBookmarkStatus(articleId, !currentStatus)
    }

    suspend fun markAsRead(articleId: String) =
        withContext(Dispatchers.IO) {
            dao.updateReadStatus(articleId, true)
        }

    suspend fun recordArticleView(
        articleId: String,
        title: String = "",
        category: String = "General"
    ) = withContext(Dispatchers.IO) {
        dao.updateReadStatus(articleId, true)
        val fiveMinsAgo = System.currentTimeMillis() - (5 * 60 * 1000L)
        val recentCount = dao.getRecentViewsForArticle(articleId, fiveMinsAgo)
        if (recentCount == 0) {
            val viewEntity = NewsViewEntity(
                id = java.util.UUID.randomUUID().toString(),
                articleId = articleId,
                title = title,
                category = category,
                timestamp = System.currentTimeMillis()
            )
            dao.insertNewsView(viewEntity)
            try {
                api.recordNewsView(
                    com.example.data.remote.api.NewsViewRequest(
                        articleId = articleId,
                        title = title,
                        category = category
                    )
                )
            } catch (e: Exception) {
                Log.w("NewsRepository", "Backend news view sync notice: ${e.message}")
            }
        }
    }

    suspend fun fetchNewsFromServer(
        category: String,
        search: String?,
        dateFilter: String?,
        startDate: String?,
        endDate: String?,
        page: Int
    ): Result<List<Article>> = withContext(Dispatchers.IO) {
        try {
            val response = api.getNews(
                category = category,
                page = page,
                limit = 15,
                search = search,
                dateFilter = dateFilter,
                startDate = startDate,
                endDate = endDate
            )

            if (response.isSuccessful) {
                val news = response.body()?.data.orEmpty()
                
                val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val isoFormatWithoutMillis = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val isoFormatNoZ = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
                val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

                val todayCalendar = Calendar.getInstance()
                val yesterdayCalendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }

                val articles = news.map { item ->
                    val existing = dao.getArticleById(item.id)
                    
                    val publishedAt: Date? = runCatching { isoFormat.parse(item.date) }.getOrNull()
                            ?: runCatching { isoFormatWithoutMillis.parse(item.date) }.getOrNull()
                            ?: runCatching { isoFormatNoZ.parse(item.date) }.getOrNull()
                            ?: runCatching { Date(item.date.toLong()) }.getOrNull()

                    val displayDate = publishedAt?.let { date ->
                        val articleCalendar = Calendar.getInstance().apply { time = date }
                        when {
                            articleCalendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR) &&
                                    articleCalendar.get(Calendar.DAY_OF_YEAR) == todayCalendar.get(Calendar.DAY_OF_YEAR) ->
                                "Today, ${timeFormat.format(date)}"
                            articleCalendar.get(Calendar.YEAR) == yesterdayCalendar.get(Calendar.YEAR) &&
                                    articleCalendar.get(Calendar.DAY_OF_YEAR) == yesterdayCalendar.get(Calendar.DAY_OF_YEAR) ->
                                "Yesterday"
                            else -> dateFormat.format(date)
                        }
                    } ?: "Recently"
                    
                    val facts = if (item.keyFacts.isNotEmpty()) item.keyFacts else emptyList()

                    Article(
                        id = item.id,
                        title = item.title,
                        description = item.summary,
                        content = item.content.ifBlank { item.summary },
                        hindiTitle = item.hindiTitle.ifBlank { "[हिंदी] ${item.title}" },
                        hindiSummary = item.hindiSummary.ifBlank { "[हिंदी] ${item.summary}" },
                        hindiContent = item.hindiContent.ifBlank { "[हिंदी] ${item.content.ifBlank { item.summary }}" },
                        category = item.category,
                        source = item.source,
                        publishedDate = displayDate,
                        url = item.url,
                        imageUrl = item.imageUrl,
                        keyFacts = facts,
                        examRelevance = item.examRelevance,
                        isBookmarked = existing?.isBookmarked ?: false,
                        isRead = existing?.isRead ?: false
                    )
                }
                
                // Keep local DB somewhat in sync for offline cache if needed, but not strictly deleting unbookmarked right now
                Result.success(articles)
            } else {
                Result.failure(Exception("API Error: ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshDailyNews(): Boolean = withContext(Dispatchers.IO) {
        try {
            val response = api.getNews(
                category = "All",
                page = 1,
                limit = 50
            )

            if (!response.isSuccessful) {
                Log.e(
                    "NewsRepository",
                    "News API failed: ${response.code()} ${response.message()}"
                )
                return@withContext false
            }

            val news = response.body()?.data.orEmpty()

            if (news.isEmpty()) {
                Log.e("NewsRepository", "API returned an empty news list")
                return@withContext false
            }

            val isoFormat = SimpleDateFormat(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                Locale.US
            ).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            val isoFormatWithoutMillis = SimpleDateFormat(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                Locale.US
            ).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            val timeFormat = SimpleDateFormat(
                "hh:mm a",
                Locale.getDefault()
            )

            val dateFormat = SimpleDateFormat(
                "dd MMM yyyy, hh:mm a",
                Locale.getDefault()
            )

            val todayCalendar = Calendar.getInstance()

            val yesterdayCalendar = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -1)
            }

            val entities = mutableListOf<ArticleEntity>()

            for (item in news) {

                val existing = dao.getArticleById(item.id)

                val publishedAt =
                    runCatching { isoFormat.parse(item.date) }.getOrNull()
                        ?: runCatching {
                            isoFormatWithoutMillis.parse(item.date)
                        }.getOrNull()

                val displayDate = publishedAt?.let { date ->

                    val articleCalendar = Calendar.getInstance().apply {
                        time = date
                    }

                    when {
                        articleCalendar.get(Calendar.YEAR) ==
                                todayCalendar.get(Calendar.YEAR) &&
                                articleCalendar.get(Calendar.DAY_OF_YEAR) ==
                                todayCalendar.get(Calendar.DAY_OF_YEAR) ->
                            "Today, ${timeFormat.format(date)}"

                        articleCalendar.get(Calendar.YEAR) ==
                                yesterdayCalendar.get(Calendar.YEAR) &&
                                articleCalendar.get(Calendar.DAY_OF_YEAR) ==
                                yesterdayCalendar.get(Calendar.DAY_OF_YEAR) ->
                            "Yesterday"

                        else -> dateFormat.format(date)
                    }

                } ?: "Recently"

                entities += ArticleEntity(
                    id = item.id,
                    title = item.title,
                    description = item.summary,
                    content = item.content.ifBlank { item.summary },
                    hindiTitle = item.hindiTitle.ifBlank { "[हिंदी] ${item.title}" },
                    hindiSummary = item.hindiSummary.ifBlank { "[हिंदी] ${item.summary}" },
                    hindiContent = item.hindiContent.ifBlank { "[हिंदी] ${item.content.ifBlank { item.summary }}" },
                    category = item.category,
                    source = item.source,
                    publishedDate = displayDate,
                    url = item.url,
                    imageUrl = item.imageUrl,
                    keyFactsJson = JSONArray(item.keyFacts).toString(),
                    examRelevance = item.examRelevance,
                    isBookmarked = existing?.isBookmarked ?: false,
                    isRead = existing?.isRead ?: false,
                    fetchTimestamp = publishedAt?.time
                        ?: System.currentTimeMillis()
                )
            }

            dao.deleteUnbookmarkedArticles()
            dao.insertArticles(entities)

            true

        } catch (error: Exception) {
            Log.e("NewsRepository", "Daily news refresh failed", error)
            false
        }
    }

    private fun ArticleEntity.toArticle(): Article {

        val facts = if (keyFactsJson.isNotBlank()) {
            try {
                val arr = JSONArray(keyFactsJson)
                (0 until arr.length()).map {
                    arr.getString(it)
                }
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        return Article(
            id = id,
            title = title,
            description = description,
            content = content,
            hindiTitle = hindiTitle,
            hindiSummary = hindiSummary,
            hindiContent = hindiContent,
            category = category,
            source = source,
            publishedDate = publishedDate,
            url = url,
            imageUrl = imageUrl,
            keyFacts = facts,
            examRelevance = examRelevance,
            isBookmarked = isBookmarked,
            isRead = isRead
        )
    }
}
