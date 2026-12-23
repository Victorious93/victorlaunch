package com.victorious.launch.core.launcher

/** How a folder on home previews its first apps. */
enum class FolderStyle(val title: String) {
    /** Two by two, as before. */
    GRID("Grid"),
    STACK("Stack"),
    FAN("Fan"),
    LINE("Line"),
    ;

    companion object {
        val DEFAULT = GRID

        fun fromName(name: String?): FolderStyle = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** The shape behind a folder on home. */
enum class FolderShape(val title: String) {
    ROUNDED("Rounded square"),
    CIRCLE("Circle"),
    NONE("None"),
    ;

    companion object {
        val DEFAULT = ROUNDED

        fun fromName(name: String?): FolderShape = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Where one preview icon sits in a square box: [x] and [y] are the icon's top-left corner as a
 * share of the box (0 to 1 minus [size]), [size] its side as a share of the box, [rotation] in
 * degrees. Later icons draw on top.
 */
data class PreviewSlot(val x: Float, val y: Float, val size: Float, val rotation: Float = 0f)

object FolderPreviews {
    const val MAX = 4

    fun slots(style: FolderStyle, count: Int): List<PreviewSlot> {
        val n = count.coerceIn(0, MAX)
        if (n == 0) return emptyList()
        return when (style) {
            FolderStyle.GRID -> List(n) { i -> PreviewSlot(x = (i % 2) * 0.5f, y = (i / 2) * 0.5f, size = 0.5f) }
            FolderStyle.STACK ->
                // Drawn back to front: the last slot is the front card at the top-left, and the
                // ones behind it peek out down and to the right. Callers draw the first app last.
                List(n) { i ->
                    val depth = n - 1 - i
                    PreviewSlot(x = depth * 0.1f, y = depth * 0.1f, size = 0.7f)
                }
            FolderStyle.FAN -> {
                val angles = when (n) {
                    1 -> listOf(0f)
                    2 -> listOf(-12f, 12f)
                    3 -> listOf(-18f, 0f, 18f)
                    else -> listOf(-24f, -8f, 8f, 24f)
                }
                List(n) { i ->
                    val step = if (n == 1) 0f else 0.3f / (n - 1)
                    PreviewSlot(x = 0.05f + i * step, y = 0.2f, size = 0.6f, rotation = angles[i])
                }
            }
            FolderStyle.LINE -> {
                val size = 1f / MAX
                val start = (1f - n * size) / 2f
                List(n) { i -> PreviewSlot(x = start + i * size, y = (1f - size) / 2f, size = size) }
            }
        }
    }
}
