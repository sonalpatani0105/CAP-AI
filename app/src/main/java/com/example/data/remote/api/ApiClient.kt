package com.example.data.remote.api

import android.content.Context
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import java.net.SocketTimeoutException
import java.net.ConnectException
import java.net.UnknownServiceException

object ApiClient {

    // ADB Reverse host for local backend on port 5000 (for physical devices)
    // Note: If using Android Emulator, change this to "http://10.0.2.2:5000/"
//    const val BASE_URL = "http://127.0.0.1:5000/"
    const val BASE_URL = "https://cap-ai-backend.onrender.com/"
    @Volatile
    private var instance: CapApiService? = null

    fun getService(context: Context, tokenManager: TokenManager): CapApiService {
        return instance ?: synchronized(this) {
            instance ?: buildRetrofit(context, tokenManager).create(CapApiService::class.java).also {
                instance = it
            }
        }
    }

    private fun buildRetrofit(context: Context, tokenManager: TokenManager): Retrofit {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val requestBuilder = original.newBuilder()

            val token = tokenManager.getToken()
            if (!token.isNullOrBlank()) {
                requestBuilder.header("Authorization", "Bearer $token")
            }
            requestBuilder.header("Accept", "application/json")
            requestBuilder.header("Content-Type", "application/json")

            chain.proceed(requestBuilder.build())
        }

        val logging = HttpLoggingInterceptor { message ->
            // Redact sensitive information from logs
            if (message.contains("\"password\"", ignoreCase = true) || 
                message.contains("\"newPassword\"", ignoreCase = true) || 
                message.contains("\"otp\"", ignoreCase = true) || 
                message.contains("Bearer ", ignoreCase = true)) {
                Log.d("ApiClient", "[REDACTED SENSITIVE DATA]")
            } else {
                Log.d("ApiClient", message)
            }
        }.apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val errorLoggingInterceptor = Interceptor { chain ->
            val request = chain.request()
            try {
                val response = chain.proceed(request)
                if (!response.isSuccessful) {
                    Log.e("ApiClient", "HTTP Error: ${response.code} for URL: ${request.url}")
                    // Note: Cannot read response.body() directly here without cloning the buffer, 
                    // but HttpLoggingInterceptor handles body logging.
                }
                response
            } catch (e: Exception) {
                Log.e("ApiClient", "Network Exception during request to ${request.url}", e)
                throw e
            }
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .addInterceptor(errorLoggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }
}
