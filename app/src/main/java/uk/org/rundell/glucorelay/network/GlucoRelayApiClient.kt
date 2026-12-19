package uk.org.rundell.glucorelay.network

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.Retrofit

/**
 * Builds the Retrofit client. There's no real per-host base URL to configure (see
 * GlucoRelayApiService) so this only exists to wire up logging + the JSON converter;
 * cheap enough to rebuild lazily rather than worth threading through DI for a single
 * background worker that runs every few minutes at most.
 */
object GlucoRelayApiClient {
    private val json = Json { ignoreUnknownKeys = true }

    val service: GlucoRelayApiService by lazy {
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            .build()

        Retrofit.Builder()
            // Unused at request time (GlucoRelayApiService.postReading takes an absolute @Url),
            // but Retrofit.Builder requires a syntactically valid base URL regardless.
            .baseUrl("http://localhost/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GlucoRelayApiService::class.java)
    }
}
