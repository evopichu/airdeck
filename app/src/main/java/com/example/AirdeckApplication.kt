package com.example

import android.app.Application
import com.example.agent.ScreenAgentEngine
import com.example.ai.AiClient
import com.example.core.AppPreferences
import com.example.core.SecureKeyStore
import com.example.data.db.AirdeckDatabase
import com.example.data.repository.AirdeckRepository
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val database by lazy { AirdeckDatabase.getInstance(application) }
    private val keyStore by lazy { SecureKeyStore(application) }
    private val preferences by lazy { AppPreferences(application) }

    // Shared, battery-friendly connection pool for minimal radio wakeups.
    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .build()
    }

    val aiClient by lazy { AiClient(okHttpClient) }
    val screenAgentEngine by lazy { ScreenAgentEngine(aiClient) }

    val repository by lazy {
        AirdeckRepository(
            context = application,
            db = database,
            keyStore = keyStore,
            preferences = preferences
        )
    }
}

class AirdeckApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
