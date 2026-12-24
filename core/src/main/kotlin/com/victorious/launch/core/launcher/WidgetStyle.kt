package com.victorious.launch.core.launcher

/**
 * How one widget looks, chosen from its ⋮ menu → Customize. The card colour and opacity apply to
 * every widget, because VictorLaunch draws the card behind it. Font, text size and text colours
 * apply only to VictorLaunch's own widgets: another app's widget draws its own text, and a
 * launcher can't restyle it.
 *
 * Null colours mean "follow the fleet theme", so a widget you never touched keeps changing with
 * the theme.
 */
data class WidgetStyle(
    val font: WidgetFont = WidgetFont.THEME,
    val bold: Boolean = false,
    val textScalePct: Int = 100,
    /** ARGB for the title and the refresh button; null follows the theme. */
    val titleColor: Int? = null,
    /** ARGB for the other lines; null follows the theme. */
    val textColor: Int? = null,
    /** Keep the green / amber / red status colour on the main line even when [textColor] is set. */
    val keepStatusColor: Boolean = true,
    /** RGB for the card behind the widget; null uses the theme's tile colour (own widgets) or no card (other apps). */
    val cardColor: Int? = null,
    /** Card opacity 0 to 100; null uses the theme's (own widgets) or 85 when a card colour is set. */
    val cardAlphaPct: Int? = null,
) {
    val isDefault: Boolean get() = this == WidgetStyle()

    /** True when something changes the card, which for another app's widget means a card is drawn at all. */
    val hasCard: Boolean get() = cardColor != null || cardAlphaPct != null
}

enum class WidgetFont(val label: String, val family: String?) {
    THEME("Default", null),
    SANS("Sans", "sans-serif"),
    CONDENSED("Condensed", "sans-serif-condensed"),
    MEDIUM("Medium", "sans-serif-medium"),
    SERIF("Serif", "serif"),
    MONO("Mono", "monospace"),
    CASUAL("Casual", "casual"),
}

object WidgetStyles {
    val TEXT_SCALE = 70..160
    const val TEXT_SCALE_STEP = 10
    const val DEFAULT_CARD_ALPHA = 85

    /** Colours offered as swatches; the editor also takes a hex code. Opaque ARGB. */
    val SWATCHES: List<Int> =
        listOf(
            0xFFFFFFFF.toInt(),
            0xFFB0B8C8.toInt(),
            0xFF00E5FF.toInt(),
            0xFFE840FF.toInt(),
            0xFF39FF14.toInt(),
            0xFFFFC400.toInt(),
            0xFFFF5252.toInt(),
            0xFF448AFF.toInt(),
            0xFF1C1F2A.toInt(),
            0xFF000000.toInt(),
        )

    fun stepScale(pct: Int, up: Boolean): Int =
        (pct + if (up) TEXT_SCALE_STEP else -TEXT_SCALE_STEP).coerceIn(TEXT_SCALE.first, TEXT_SCALE.last)

    /** Text size after scaling, in sp. */
    fun scaledSp(baseSp: Float, pct: Int): Float = baseSp * pct.coerceIn(TEXT_SCALE.first, TEXT_SCALE.last) / 100f

    /**
     * The card's ARGB: the chosen colour (or [themeTileArgb]'s colour) at the chosen opacity (or
     * the theme tile's own alpha).
     */
    fun cardArgb(style: WidgetStyle, themeTileArgb: Int): Int {
        val rgb = (style.cardColor ?: themeTileArgb) and 0xFFFFFF
        val alpha =
            style.cardAlphaPct?.let { (it.coerceIn(0, 100) * 255 + 50) / 100 }
                ?: if (style.cardColor != null && themeTileArgb ushr 24 == 0) {
                    DEFAULT_CARD_ALPHA * 255 / 100
                } else {
                    (themeTileArgb ushr 24) and 0xFF
                }
        return (alpha shl 24) or rgb
    }

    /** "#RRGGBB" or "#AARRGGBB", with or without '#'. Null when it isn't a colour. */
    fun parseHex(text: String): Int? {
        val hex = text.trim().removePrefix("#")
        if (hex.length != 6 && hex.length != 8) return null
        if (!hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val value = hex.toLong(16)
        return if (hex.length == 6) (0xFF000000L or value).toInt() else value.toInt()
    }

    fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

    /** One line, `key=value` pairs split by ';'. Unknown keys are skipped, so older builds read newer styles. */
    fun encode(style: WidgetStyle): String =
        buildList {
            if (style.font != WidgetFont.THEME) add("font=${style.font.name}")
            if (style.bold) add("bold=1")
            if (style.textScalePct != 100) add("scale=${style.textScalePct}")
            style.titleColor?.let { add("title=%08X".format(it)) }
            style.textColor?.let { add("text=%08X".format(it)) }
            if (!style.keepStatusColor) add("status=0")
            style.cardColor?.let { add("card=%08X".format(it)) }
            style.cardAlphaPct?.let { add("alpha=$it") }
        }.joinToString(";")

    fun decode(text: String?): WidgetStyle {
        if (text.isNullOrBlank()) return WidgetStyle()
        val map =
            text.split(';').mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
            }.toMap()
        fun color(key: String): Int? = map[key]?.let { v -> v.toLongOrNull(16)?.takeIf { v.length == 8 }?.toInt() }
        return WidgetStyle(
            font = map["font"]?.let { name -> WidgetFont.entries.firstOrNull { it.name == name } } ?: WidgetFont.THEME,
            bold = map["bold"] == "1",
            textScalePct = map["scale"]?.toIntOrNull()?.coerceIn(TEXT_SCALE.first, TEXT_SCALE.last) ?: 100,
            titleColor = color("title"),
            textColor = color("text"),
            keepStatusColor = map["status"] != "0",
            cardColor = color("card"),
            cardAlphaPct = map["alpha"]?.toIntOrNull()?.coerceIn(0, 100),
        )
    }
}
