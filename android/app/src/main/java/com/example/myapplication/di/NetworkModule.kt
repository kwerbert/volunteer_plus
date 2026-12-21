package com.example.myapplication.di

import com.example.myapplication.BuildConfig
import com.example.myapplication.data.api.AuthApi
import com.example.myapplication.data.api.ChatApi
import com.example.myapplication.data.api.EventApi
import com.example.myapplication.data.api.FeedApi
import com.example.myapplication.data.api.OrganizationApi
import com.example.myapplication.data.api.SubscriptionApi
import com.example.myapplication.network.AuthInterceptor
import com.example.myapplication.network.TokenAuthenticator
import com.example.myapplication.util.Constants
import com.example.myapplication.data.api.AnalyticsApi
import com.example.myapplication.data.api.UserApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(Constants.CONNECT_TIMEOUT, TimeUnit.SECONDS)
        .readTimeout(Constants.READ_TIMEOUT, TimeUnit.SECONDS)
        .addInterceptor(authInterceptor)
        .authenticator(tokenAuthenticator)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
        })
        .build()

    @Provides @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(Constants.BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides @Singleton fun provideAuthApi(r: Retrofit): AuthApi = r.create(AuthApi::class.java)
    @Provides @Singleton fun provideFeedApi(r: Retrofit): FeedApi = r.create(FeedApi::class.java)
    @Provides @Singleton fun provideEventApi(r: Retrofit): EventApi = r.create(EventApi::class.java)
    @Provides @Singleton fun provideOrganizationApi(r: Retrofit): OrganizationApi = r.create(OrganizationApi::class.java)
    @Provides @Singleton fun provideSubscriptionApi(r: Retrofit): SubscriptionApi = r.create(SubscriptionApi::class.java)
    @Provides @Singleton fun provideChatApi(r: Retrofit): ChatApi = r.create(ChatApi::class.java)
    @Provides @Singleton fun provideUserApi(r: Retrofit): UserApi = r.create(UserApi::class.java)
    @Provides @Singleton fun provideAnalyticsApi(r: Retrofit): AnalyticsApi = r.create(AnalyticsApi::class.java)
}