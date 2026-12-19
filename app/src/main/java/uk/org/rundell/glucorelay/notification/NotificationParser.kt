package uk.org.rundell.glucorelay.notification

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/** A parsed CamAPS FX reading. Trend is frequently unavailable - see docs/DESIGN.md §3. */
data class ParsedReading(
    val value: Double,
    val unit: String,
    val trend: String?,
    val rawText: String,
)

/** Extracts a glucose reading from a CamAPS FX notification. */
interface NotificationParser {
    fun parse(context: Context, sbn: StatusBarNotification): ParsedReading?
}

/**
 * Parses CamAPS FX's notification, per docs/DESIGN.md §4.2.
 *
 * Confirmed on-device 2026-12-19 against a real mmol/L build (package
 * `com.camdiab.fx_alert.mmoll`): `Notification.extras` comes back effectively empty
 * (an unparcelled placeholder Bundle - the custom RemoteViews layout doesn't populate
 * the standard title/text/bigText fields), so extraction always falls through to the
 * RemoteViews walk in practice. A real capture looked like:
 * `["CamAPS FX", "Auto mode", "On", "8.7", "mmol/L"]` - app name, mode label, mode
 * status, glucose value, unit, in that order. No trend glyph was present in this
 * capture, confirming trend must stay optional rather than required.
 */
class CamApsNotificationParser : NotificationParser {

    override fun parse(context: Context, sbn: StatusBarNotification): ParsedReading? {
        val strings = extractExtrasText(sbn) + extractRemoteViewsText(context, sbn)
        if (strings.isEmpty()) return null

        val unitMatch = strings.firstNotNullOfOrNull { UNIT_PATTERN.find(it)?.value } ?: return null
        val value = strings
            .asSequence()
            .mapNotNull { VALUE_PATTERN.matchEntire(it.trim())?.value?.toDoubleOrNull() }
            .firstOrNull() ?: return null
        val trend = strings.firstOrNull { it.trim() in TREND_GLYPHS }

        return ParsedReading(
            value = value,
            unit = unitMatch,
            trend = trend,
            rawText = strings.joinToString(" | "),
        )
    }

    /** Tried first since it's cheap; CamAPS FX's custom layout rarely populates these. */
    private fun extractExtrasText(sbn: StatusBarNotification): List<String> {
        val extras = sbn.notification.extras
        val singleFields = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
        )
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString() }
            ?: emptyList()
        return singleFields + lines
    }

    /**
     * Inflates bigContentView (falling back to contentView) via the public RemoteViews.apply()
     * API into an off-screen FrameLayout, then walks the resulting view tree for TextView
     * content. Deliberately avoids reflecting into RemoteViews' private fields, which some
     * community tools do - apply() + view-tree-walk achieves the same result through
     * supported API and won't break silently across Android versions.
     */
    private fun extractRemoteViewsText(context: Context, sbn: StatusBarNotification): List<String> {
        val remoteViews = sbn.notification.bigContentView ?: sbn.notification.contentView ?: return emptyList()
        return try {
            val root = FrameLayout(context)
            val inflated = remoteViews.apply(context, root)
            root.addView(inflated)
            val texts = mutableListOf<String>()
            collectTextViewStrings(root, texts)
            texts
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun collectTextViewStrings(view: View, out: MutableList<String>) {
        if (view is TextView) {
            val text = view.text?.toString().orEmpty()
            if (text.isNotBlank()) out.add(text)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViewStrings(view.getChildAt(i), out)
            }
        }
    }

    companion object {
        private val UNIT_PATTERN = Regex("mmol/L", RegexOption.IGNORE_CASE)
        private val VALUE_PATTERN = Regex("""\d{1,2}(\.\d)?""")
        private val TREND_GLYPHS = setOf("↑", "↗", "→", "↘", "↓", "⇈", "⇊")
    }
}
