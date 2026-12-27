package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.NewsViewEntity
import com.example.data.local.QuizAttemptEntity
import com.example.data.model.TopicPerformance
import com.example.data.repository.NewsRepository
import com.example.data.repository.PerformanceRepository
import com.example.data.repository.QuizRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.min

enum class AnalyticsDateFilter(val label: String) {
    TODAY("Today"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days"),
    ALL_TIME("All Time")
}

data class TrendPoint(
    val label: String,
    val newsCount: Int,
    val quizCount: Int,
    val totalQuestions: Int,
    val accuracy: Double
)

data class CategoryStat(
    val category: String,
    val newsReadCount: Int,
    val quizAttemptCount: Int,
    val percentageOfTotal: Int
)

data class PerformanceInsight(
    val id: String,
    val title: String,
    val description: String,
    val type: InsightType,
    val actionTopic: String? = null
)

enum class InsightType {
    WEAKNESS_ALERT,
    STREAK_MILESTONE,
    ACCURACY_BOOST,
    GENERAL_TIP
}

data class AnalyticsState(
    val dateFilter: AnalyticsDateFilter = AnalyticsDateFilter.LAST_7_DAYS,
    val totalNewsViewed: Int = 0,
    val uniqueNewsArticlesViewed: Int = 0,
    val dailyNewsCount: Int = 0,
    val weeklyNewsCount: Int = 0,
    val categoryNewsBreakdown: List<CategoryStat> = emptyList(),
    val totalTestsAttempted: Int = 0,
    val totalQuestionsAttempted: Int = 0,
    val totalCorrectAnswers: Int = 0,
    val totalIncorrectAnswers: Int = 0,
    val overallAccuracy: Double = 0.0,
    val averageScore: Double = 0.0,
    val testHistory: List<QuizAttemptEntity> = emptyList(),
    val activityTrendPoints: List<TrendPoint> = emptyList(),
    val topicPerformanceList: List<TopicPerformance> = emptyList(),
    val weakTopics: List<TopicPerformance> = emptyList(),
    val strongTopics: List<TopicPerformance> = emptyList(),
    val readinessScore: Int = 0,
    val activeStreakDays: Int = 1,
    val insights: List<PerformanceInsight> = emptyList(),
    val isEmpty: Boolean = true
)

data class PerformanceOverview(
    val totalAttempted: Long,
    val overallAccuracy: Double,
    val totalCorrect: Long,
    val totalIncorrect: Long,
    val weakTopicsCount: Int,
    val strongTopicsCount: Int,
    val weakTopics: List<TopicPerformance>,
    val allTopics: List<TopicPerformance>
)

class PerformanceViewModel(
    private val performanceRepo: PerformanceRepository,
    private val quizRepo: QuizRepository,
    private val newsRepo: NewsRepository
) : ViewModel() {

    private val _selectedDateFilter = MutableStateFlow(AnalyticsDateFilter.LAST_7_DAYS)
    val selectedDateFilter: StateFlow<AnalyticsDateFilter> = _selectedDateFilter.asStateFlow()

    val allPerformance: StateFlow<List<TopicPerformance>> = performanceRepo.performance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val analyticsState: StateFlow<AnalyticsState> = combine(
        _selectedDateFilter,
        allPerformance,
        quizRepo.attemptEntities,
        newsRepo.allNewsViews
    ) { filter, topics, quizAttempts, newsViews ->
        calculateAnalyticsState(filter, topics, quizAttempts, newsViews)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        AnalyticsState()
    )

    // Legacy / Dashboard summary compatibility
    val overview: StateFlow<PerformanceOverview> = analyticsState.map { state ->
        PerformanceOverview(
            totalAttempted = state.totalQuestionsAttempted.toLong(),
            overallAccuracy = state.overallAccuracy,
            totalCorrect = state.totalCorrectAnswers.toLong(),
            totalIncorrect = state.totalIncorrectAnswers.toLong(),
            weakTopicsCount = state.weakTopics.size,
            strongTopicsCount = state.strongTopics.size,
            weakTopics = state.weakTopics,
            allTopics = state.topicPerformanceList
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        PerformanceOverview(0, 0.0, 0, 0, 0, 0, emptyList(), emptyList())
    )

    fun setDateFilter(filter: AnalyticsDateFilter) {
        _selectedDateFilter.value = filter
    }

    private fun calculateAnalyticsState(
        filter: AnalyticsDateFilter,
        topics: List<TopicPerformance>,
        quizAttempts: List<QuizAttemptEntity>,
        newsViews: List<NewsViewEntity>
    ): AnalyticsState {
        val now = System.currentTimeMillis()
        val startOfToday = getStartOfTodayMs()

        val filterStartTimeMs = when (filter) {
            AnalyticsDateFilter.TODAY -> startOfToday
            AnalyticsDateFilter.LAST_7_DAYS -> now - (7 * 24 * 60 * 60 * 1000L)
            AnalyticsDateFilter.LAST_30_DAYS -> now - (30 * 24 * 60 * 60 * 1000L)
            AnalyticsDateFilter.ALL_TIME -> 0L
        }

        val filteredViews = newsViews.filter { it.timestamp >= filterStartTimeMs }
        val filteredQuizzes = quizAttempts.filter { it.timestamp >= filterStartTimeMs }

        val totalNewsViewed = filteredViews.size
        val uniqueNewsArticlesViewed = filteredViews.map { it.articleId }.distinct().size
        val dailyNewsCount = newsViews.count { it.timestamp >= startOfToday }
        val weeklyNewsCount = newsViews.count { it.timestamp >= (now - 7 * 24 * 60 * 60 * 1000L) }

        // Category Breakdown
        val categoryGrouped = filteredViews.groupBy { it.category.ifBlank { "General" } }
        val categoryStats = categoryGrouped.map { (cat, list) ->
            val count = list.size
            val pct = if (totalNewsViewed > 0) (count * 100) / totalNewsViewed else 0
            CategoryStat(
                category = cat,
                newsReadCount = count,
                quizAttemptCount = filteredQuizzes.count { it.topic.contains(cat, ignoreCase = true) },
                percentageOfTotal = pct
            )
        }.sortedByDescending { it.newsReadCount }

        // Mock Test Metrics
        val totalTestsAttempted = filteredQuizzes.size
        val totalQuestionsAttempted = filteredQuizzes.sumOf { it.attemptedQuestions }
        val totalCorrectAnswers = filteredQuizzes.sumOf { it.correctAnswers }
        val totalIncorrectAnswers = filteredQuizzes.sumOf { it.incorrectAnswers }

        val overallAccuracy = if (totalQuestionsAttempted > 0) {
            (totalCorrectAnswers.toDouble() / totalQuestionsAttempted.toDouble()) * 100.0
        } else {
            0.0
        }

        val averageScore = if (totalTestsAttempted > 0) {
            filteredQuizzes.sumOf { it.score } / totalTestsAttempted.toDouble()
        } else 0.0

        val testHistory = filteredQuizzes.sortedByDescending { it.timestamp }

        // Activity Trend Points
        val trendPoints = generateTrendPoints(filter, newsViews, quizAttempts)

        // Topic Breakdown
        val weakTopics = topics.filter { it.masteryLevel == "Weak" || it.accuracy < 50.0 }
        val strongTopics = topics.filter { it.masteryLevel == "Strong" || it.accuracy >= 85.0 }

        // Readiness Score
        val readinessScore = calculateReadinessScore(overallAccuracy, totalNewsViewed, totalTestsAttempted)

        // Insights
        val insights = generateInsights(weakTopics, strongTopics, dailyNewsCount, totalTestsAttempted, overallAccuracy)

        val isEmpty = totalNewsViewed == 0 && totalTestsAttempted == 0 && topics.isEmpty()

        return AnalyticsState(
            dateFilter = filter,
            totalNewsViewed = totalNewsViewed,
            uniqueNewsArticlesViewed = uniqueNewsArticlesViewed,
            dailyNewsCount = dailyNewsCount,
            weeklyNewsCount = weeklyNewsCount,
            categoryNewsBreakdown = categoryStats,
            totalTestsAttempted = totalTestsAttempted,
            totalQuestionsAttempted = totalQuestionsAttempted,
            totalCorrectAnswers = totalCorrectAnswers,
            totalIncorrectAnswers = totalIncorrectAnswers,
            overallAccuracy = overallAccuracy,
            averageScore = averageScore,
            testHistory = testHistory,
            activityTrendPoints = trendPoints,
            topicPerformanceList = topics,
            weakTopics = weakTopics,
            strongTopics = strongTopics,
            readinessScore = readinessScore,
            activeStreakDays = maxOf(1, if (dailyNewsCount > 0) 1 else 0),
            insights = insights,
            isEmpty = isEmpty
        )
    }

    private fun getStartOfTodayMs(): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun generateTrendPoints(
        filter: AnalyticsDateFilter,
        newsViews: List<NewsViewEntity>,
        quizAttempts: List<QuizAttemptEntity>
    ): List<TrendPoint> {
        val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())
        val shortDateFormat = SimpleDateFormat("d MMM", Locale.getDefault())

        return when (filter) {
            AnalyticsDateFilter.TODAY -> {
                val points = mutableListOf<TrendPoint>()
                val startOfToday = getStartOfTodayMs()
                val slots = listOf(6, 9, 12, 15, 18, 21)
                for (hour in slots) {
                    val slotStart = startOfToday + (hour * 3600 * 1000L)
                    val slotEnd = slotStart + (3 * 3600 * 1000L)
                    val label = String.format(Locale.getDefault(), "%02d:00", hour)

                    val newsInSlot = newsViews.count { it.timestamp in slotStart until slotEnd }
                    val quizzesInSlot = quizAttempts.filter { it.timestamp in slotStart until slotEnd }
                    val quizCount = quizzesInSlot.size
                    val questions = quizzesInSlot.sumOf { it.attemptedQuestions }
                    val correct = quizzesInSlot.sumOf { it.correctAnswers }
                    val acc = if (questions > 0) (correct.toDouble() / questions.toDouble()) * 100.0 else 0.0

                    points.add(TrendPoint(label, newsInSlot, quizCount, questions, acc))
                }
                points
            }

            AnalyticsDateFilter.LAST_7_DAYS, AnalyticsDateFilter.ALL_TIME -> {
                val points = mutableListOf<TrendPoint>()
                for (i in 6 downTo 0) {
                    val dayCal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, -i)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val dayStart = dayCal.timeInMillis
                    val dayEnd = dayStart + (24 * 3600 * 1000L) - 1
                    val label = dayFormat.format(dayCal.time)

                    val newsInDay = newsViews.count { it.timestamp in dayStart..dayEnd }
                    val quizzesInDay = quizAttempts.filter { it.timestamp in dayStart..dayEnd }
                    val quizCount = quizzesInDay.size
                    val questions = quizzesInDay.sumOf { it.attemptedQuestions }
                    val correct = quizzesInDay.sumOf { it.correctAnswers }
                    val acc = if (questions > 0) (correct.toDouble() / questions.toDouble()) * 100.0 else 0.0

                    points.add(TrendPoint(label, newsInDay, quizCount, questions, acc))
                }
                points
            }

            AnalyticsDateFilter.LAST_30_DAYS -> {
                val points = mutableListOf<TrendPoint>()
                for (i in 5 downTo 0) {
                    val startCal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, -(i * 5 + 4))
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val endCal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, -(i * 5))
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    val startMs = startCal.timeInMillis
                    val endMs = endCal.timeInMillis
                    val label = shortDateFormat.format(startCal.time)

                    val newsInInterval = newsViews.count { it.timestamp in startMs..endMs }
                    val quizzesInInterval = quizAttempts.filter { it.timestamp in startMs..endMs }
                    val quizCount = quizzesInInterval.size
                    val questions = quizzesInInterval.sumOf { it.attemptedQuestions }
                    val correct = quizzesInInterval.sumOf { it.correctAnswers }
                    val acc = if (questions > 0) (correct.toDouble() / questions.toDouble()) * 100.0 else 0.0

                    points.add(TrendPoint(label, newsInInterval, quizCount, questions, acc))
                }
                points
            }
        }
    }

    private fun calculateReadinessScore(accuracy: Double, newsViewed: Int, quizzesAttempted: Int): Int {
        val accWeight = (accuracy * 0.5).toInt()
        val newsWeight = min(30, newsViewed * 5)
        val quizWeight = min(20, quizzesAttempted * 10)
        return (accWeight + newsWeight + quizWeight).coerceIn(0, 100)
    }

    private fun generateInsights(
        weakTopics: List<TopicPerformance>,
        strongTopics: List<TopicPerformance>,
        dailyNewsCount: Int,
        totalQuizzes: Int,
        accuracy: Double
    ): List<PerformanceInsight> {
        val insights = mutableListOf<PerformanceInsight>()

        if (weakTopics.isNotEmpty()) {
            val topWeak = weakTopics.first()
            insights.add(
                PerformanceInsight(
                    id = "weak_focus",
                    title = "Priority Revision Required",
                    description = "Accuracy in '${topWeak.topic}' is ${topWeak.accuracy.toInt()}%. Start AI Revision to improve score.",
                    type = InsightType.WEAKNESS_ALERT,
                    actionTopic = topWeak.topic
                )
            )
        }

        if (dailyNewsCount >= 3) {
            insights.add(
                PerformanceInsight(
                    id = "reading_great",
                    title = "Great Reading Habit!",
                    description = "You've read $dailyNewsCount news articles today. Regular reading boosts current affairs retention.",
                    type = InsightType.STREAK_MILESTONE
                )
            )
        } else if (dailyNewsCount == 0) {
            insights.add(
                PerformanceInsight(
                    id = "reading_prompt",
                    title = "Stay Up-to-Date",
                    description = "No current affairs read today yet. Browse today's news feeds to keep your preparation active.",
                    type = InsightType.GENERAL_TIP
                )
            )
        }

        if (totalQuizzes > 0 && accuracy >= 75.0) {
            insights.add(
                PerformanceInsight(
                    id = "acc_strong",
                    title = "High Exam Accuracy",
                    description = "Your overall quiz accuracy is ${accuracy.toInt()}%. Keep attempting mock quizzes to maintain performance.",
                    type = InsightType.ACCURACY_BOOST
                )
            )
        } else if (totalQuizzes == 0) {
            insights.add(
                PerformanceInsight(
                    id = "quiz_prompt",
                    title = "Evaluate Your Knowledge",
                    description = "Complete an AI Mock Quiz from any article to measure your exam readiness.",
                    type = InsightType.GENERAL_TIP
                )
            )
        }

        return insights
    }
}
