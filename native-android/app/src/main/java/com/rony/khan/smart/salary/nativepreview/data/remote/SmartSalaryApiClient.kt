package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object SmartSalaryApiClient {
    const val BASE_URL = "https://smart-salary-app.onrender.com/"

    val gson: Gson = GsonBuilder()
        .serializeNulls()
        .create()

    fun create(tokenProvider: AccessTokenProvider): SmartSalaryApi {
        val authenticatedClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val token = tokenProvider.currentToken()
                val request: Request = original.newBuilder().apply {
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                }.build()
                chain.proceed(request)
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(authenticatedClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SmartSalaryApi::class.java)
    }
}
