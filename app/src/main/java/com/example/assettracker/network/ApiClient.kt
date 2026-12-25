package com.example.assettracker.network
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import com.example.assettracker.util.PreferencesManager
object ApiClient {
    @Volatile private var cacheKey=""
    private var service:ApiService?=null
    @Synchronized fun getApiService(baseUrl:String, token:String):ApiService {
        val url=PreferencesManager.normalizeUrl(baseUrl)
        val key=url+"|"+token
        if(key==cacheKey) service?.let { return it }
        val client=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(15,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS).callTimeout(45,TimeUnit.SECONDS)
            .addInterceptor { chain->chain.proceed(chain.request().newBuilder()
                .header("Authorization","Bearer $token").header("Accept","application/json").build()) }.build()
        return Retrofit.Builder().baseUrl(url).client(client).addConverterFactory(GsonConverterFactory.create()).build()
            .create(ApiService::class.java).also { service=it;cacheKey=key }
    }
}
