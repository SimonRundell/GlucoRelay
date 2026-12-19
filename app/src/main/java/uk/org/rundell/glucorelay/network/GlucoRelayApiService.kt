package uk.org.rundell.glucorelay.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * The target URL is user-configured in full (Settings screen "Endpoint URL") rather than a
 * fixed path on a known host, so it's passed per-call as an absolute @Url instead of being
 * baked into Retrofit's baseUrl - see docs/DESIGN.md §4.7, §7.
 */
interface GlucoRelayApiService {
    @POST
    suspend fun postReading(
        @Url url: String,
        @Header("Authorization") authorization: String?,
        @Body reading: GlucoseReadingRequest,
    ): Response<Unit>
}
