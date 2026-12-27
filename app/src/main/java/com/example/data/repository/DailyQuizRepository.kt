package com.example.data.repository

import com.example.data.remote.api.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DailyQuizRepository(private val apiService: CapApiService) {

    suspend fun getStatus(): Result<DailyQuizStatusResponse> = withContext(Dispatchers.IO) {
        try {
            val res = apiService.getDailyQuizStatus()
            if (res.isSuccessful && res.body() != null) {
                Result.success(res.body()!!)
            } else {
                Result.failure(Exception("Failed to get status"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startQuiz(): Result<DailyQuizStartResponse> = withContext(Dispatchers.IO) {
        try {
            val res = apiService.startDailyQuiz()
            if (res.isSuccessful && res.body() != null) {
                Result.success(res.body()!!)
            } else {
                Result.failure(Exception(res.body()?.message ?: "Failed to start quiz"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveProgress(answers: Map<String, Int>, currentIndex: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val res = apiService.saveDailyQuizProgress(SaveDailyQuizProgressRequest(answers, currentIndex))
            Result.success(res.isSuccessful)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitQuiz(answers: Map<String, Int>): Result<SubmitDailyQuizResponse> = withContext(Dispatchers.IO) {
        try {
            val res = apiService.submitDailyQuiz(SubmitDailyQuizRequest(answers))
            if (res.isSuccessful && res.body() != null) {
                Result.success(res.body()!!)
            } else {
                Result.failure(Exception(res.body()?.message ?: "Failed to submit quiz"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getResult(dateStr: String): Result<DailyQuizResultResponse> = withContext(Dispatchers.IO) {
        try {
            val res = apiService.getDailyQuizResult(dateStr)
            if (res.isSuccessful && res.body() != null) {
                Result.success(res.body()!!)
            } else {
                Result.failure(Exception("Failed to load result"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
