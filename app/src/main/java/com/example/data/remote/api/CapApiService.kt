package com.example.data.remote.api

import com.example.data.model.ShortNotesFeedResponse
import com.example.data.model.ShortNotesDetailResponse
import com.example.data.model.ShortNotesRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface CapApiService {

    @GET("api/news")
    suspend fun getNews(
        @Query("category") category: String = "All",
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 40,
        @Query("search") search: String? = null,
        @Query("dateFilter") dateFilter: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null
    ): Response<NewsFeedResponse>

    @GET("api/news/{id}")
    suspend fun getArticleById(@Path("id") id: String): Response<SingleArticleResponse>

    @GET("api/news/short-notes/feed")
    suspend fun getShortNotesFeed(
        @Query("filter") filter: String = "today",
        @Query("customDate") customDate: String? = null
    ): Response<ShortNotesFeedResponse>

    @POST("api/auth/register")
    suspend fun register(@Body req: RegisterRequest): Response<AuthResponse>

    @POST("api/auth/verify-email")
    suspend fun verifyEmail(@Body req: VerifyEmailRequest): Response<AuthResponse>

    @POST("api/auth/resend-otp")
    suspend fun resendOtp(@Body req: ResendOtpRequest): Response<BaseResponse>

    @POST("api/auth/login")
    suspend fun login(@Body req: LoginRequest): Response<AuthResponse>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body req: ForgotPasswordRequest): Response<BaseResponse>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body req: ResetPasswordRequest): Response<BaseResponse>

    @POST("api/auth/logout")
    suspend fun logout(): Response<BaseResponse>

    @GET("api/auth/me")
    suspend fun getMe(): Response<UserResponse>

    @PUT("api/auth/profile")
    suspend fun updateProfile(@Body req: UpdateProfileRequest): Response<UserResponse>

    @DELETE("api/auth/account")
    suspend fun deleteAccount(): Response<BaseResponse>

    @POST("api/ai/analyze-news")
    suspend fun analyzeNews(@Body req: AnalyzeNewsRequest): Response<AnalysisResponse>

    @POST("api/ai/short-notes")
    suspend fun generateShortNotes(@Body req: ShortNotesRequest): Response<ShortNotesDetailResponse>

    @POST("api/ai/generate-questions")
    suspend fun generateQuestions(@Body req: GenerateQuestionsRequest): Response<QuestionsResponse>

    @POST("api/ai/explain-question")
    suspend fun explainQuestion(@Body req: ExplainQuestionRequest): Response<BaseResponse>

    @POST("api/ai/revision")
    suspend fun generateRevision(@Body req: RevisionRequest): Response<RevisionResponse>

    @GET("api/user/preparation-data")
    suspend fun getPreparationData(): Response<PreparationDataResponse>

    @POST("api/user/quiz-attempt")
    suspend fun recordQuizAttempt(@Body req: QuizAttemptRequest): Response<BaseResponse>

    @POST("api/user/bookmarks")
    suspend fun toggleBookmark(@Body req: BookmarkRequest): Response<BaseResponse>

    @POST("api/user/news-view")
    suspend fun recordNewsView(@Body req: NewsViewRequest): Response<BaseResponse>

    @GET("api/pyq/{category}")
    suspend fun getPyqList(@Path("category") category: String): Response<PyqListResponse>
    
    // Daily Quiz Endpoints
    @GET("api/quiz/daily/status")
    suspend fun getDailyQuizStatus(): Response<DailyQuizStatusResponse>

    @POST("api/quiz/daily/start")
    suspend fun startDailyQuiz(): Response<DailyQuizStartResponse>

    @POST("api/quiz/daily/save-progress")
    suspend fun saveDailyQuizProgress(@Body req: SaveDailyQuizProgressRequest): Response<BaseResponse>

    @POST("api/quiz/daily/submit")
    suspend fun submitDailyQuiz(@Body req: SubmitDailyQuizRequest): Response<SubmitDailyQuizResponse>

    @GET("api/quiz/daily/result/{dateStr}")
    suspend fun getDailyQuizResult(@Path("dateStr") dateStr: String): Response<DailyQuizResultResponse>
}
