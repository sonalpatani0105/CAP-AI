package com.example.data.remote.api

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DailyQuizStatusResponse(
    val success: Boolean,
    val date: String? = null,
    val status: String? = null, // "not_attempted", "in_progress", "completed"
    val score: Int? = null,
    val totalQuestions: Int = 30,
    val hasSufficientNews: Boolean = true,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class DailyQuizStartResponse(
    val success: Boolean,
    val quizDate: String? = null,
    val status: String? = null,
    val currentQuestionIndex: Int = 0,
    val answers: Map<String, Int>? = null,
    val questions: List<DailyQuizQuestionDto>? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class DailyQuizQuestionDto(
    val id: Int,
    val question: String,
    val options: List<String>,
    val category: String,
    val source: String
)

@JsonClass(generateAdapter = true)
data class SaveDailyQuizProgressRequest(
    val answers: Map<String, Int>,
    val currentQuestionIndex: Int
)

@JsonClass(generateAdapter = true)
data class SubmitDailyQuizRequest(
    val answers: Map<String, Int>
)

@JsonClass(generateAdapter = true)
data class SubmitDailyQuizResponse(
    val success: Boolean,
    val message: String? = null,
    val result: DailyQuizResultSummaryDto? = null
)

@JsonClass(generateAdapter = true)
data class DailyQuizResultSummaryDto(
    val totalQuestions: Int,
    val correctAnswers: Int,
    val incorrectAnswers: Int,
    val unattempted: Int,
    val score: Int,
    val percentage: Int
)

@JsonClass(generateAdapter = true)
data class DailyQuizResultResponse(
    val success: Boolean,
    val date: String? = null,
    val totalQuestions: Int = 30,
    val correctAnswers: Int = 0,
    val incorrectAnswers: Int = 0,
    val unattempted: Int = 0,
    val score: Int = 0,
    val percentage: Int = 0,
    val review: List<DailyQuizReviewDto>? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class DailyQuizReviewDto(
    val id: Int,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val category: String,
    val source: String,
    val selectedOption: Int?,
    val isCorrect: Boolean
)
