package com.victorious.launch.core.launcher

/** The A to Z fast scrollbar beside the drawer: which letters to show and where each one starts. */
object DrawerIndex {
    /** Shown for names that don't start with a letter A to Z (digits, symbols, other scripts). */
    const val OTHER = '#'

    /** The letter a name files under: its first letter with accents removed, upper case, or [OTHER]. */
    fun letterOf(label: String): Char {
        val c = AppSearch.fold(label.trim()).firstOrNull()?.uppercaseChar() ?: return OTHER
        return if (c in 'A'..'Z') c else OTHER
    }

    /** Each letter present, in order ([OTHER] first), with the index of the first label under it. */
    fun letters(labels: List<String>): List<Pair<Char, Int>> {
        val first = LinkedHashMap<Char, Int>()
        labels.forEachIndexed { i, label -> first.putIfAbsent(letterOf(label), i) }
        return first.entries.sortedBy { if (it.key == OTHER) ' ' else it.key }.map { it.key to it.value }
    }

    /** The letter under a finger at [fraction] (0 top, 1 bottom) of the bar, or null with no letters. */
    fun at(fraction: Float, letters: List<Pair<Char, Int>>): Pair<Char, Int>? {
        if (letters.isEmpty()) return null
        val i = (fraction.coerceIn(0f, 0.9999f) * letters.size).toInt()
        return letters[i]
    }
}
