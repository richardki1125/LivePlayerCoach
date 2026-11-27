package com.example.smartwatchproject.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var cachedService: CoachApiService? = null

    @Volatile
    private var cachedBaseUrl: String? = null

    val apiService: CoachApiService
        get() {
            val targetUrl = NetworkConfig.BASE_URL
            val existing = cachedService
            if (existing != null && cachedBaseUrl == targetUrl) {
                return existing
            }
            return synchronized(this) {
                val again = cachedService
                if (again != null && cachedBaseUrl == targetUrl) {
                    again
                } else {
                    val created = Retrofit.Builder()
                        .baseUrl(targetUrl)
                        .client(okHttpClient)
                        .addConverterFactory(GsonConverterFactory.create())
                        .build()
                        .create(CoachApiService::class.java)
                    cachedService = created
                    cachedBaseUrl = targetUrl
                    created
                }
            }
        }

    fun rebuild() {
        synchronized(this) {
            cachedService = null
            cachedBaseUrl = null
        }
    }
}
