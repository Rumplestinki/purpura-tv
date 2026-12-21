package dev.purpura.tv.player

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object ClienteHttp {
    val instancia: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
