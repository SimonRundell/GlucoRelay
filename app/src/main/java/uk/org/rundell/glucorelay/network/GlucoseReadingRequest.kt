package uk.org.rundell.glucorelay.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Payload contract - see docs/DESIGN.md §7. The backend project owns the final shape. */
@Serializable
data class GlucoseReadingRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("captured_at") val capturedAt: String, // ISO 8601 UTC
    @SerialName("value") val value: Double,
    @SerialName("unit") val unit: String,
    @SerialName("trend") val trend: String?,
    @SerialName("source") val source: String = "notification_listener",
    @SerialName("client_reading_id") val clientReadingId: String,
)
