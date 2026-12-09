package com.pusula.service.di

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import android.util.Log
import com.pusula.service.BuildConfig
import com.pusula.service.data.remote.ApiService
import com.pusula.service.data.remote.AuthInterceptor
import com.pusula.service.util.SensitiveHttpLogRedactor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().create()

    @Provides
    @Singleton
    fun provideOkHttp(authInterceptor: AuthInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(com.pusula.service.core.GuideReadOnlyInterceptor())
            .addInterceptor(authInterceptor)
            .addNetworkInterceptor(com.pusula.service.core.GuideReadOnlyInterceptor())
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor { message ->
                            Log.d("OkHttp", SensitiveHttpLogRedactor.redact(message))
                        }.apply {
                            // Financial documents and customer data must not enter device logs, even in debug builds.
                            level = HttpLoggingInterceptor.Level.BASIC
                            redactHeader("Authorization")
                        }
                    )
                }
            }
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    @Provides
    @Singleton
    fun provideApiService(retrofit: Retrofit): ApiService = retrofit.create(ApiService::class.java)
}
