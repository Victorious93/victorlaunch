package com.victorious.launch.core.search

/**
 * Offline unit converter for drawer search: "5 km to mi", "70 f in c", "2.5 gb to mb".
 * Units of one dimension convert through a base unit; temperature uses offsets.
 * Data units are decimal (1 KB = 1000 B) and binary (1 KiB = 1024 B) as written.
 */
object UnitConverter {
    enum class Dimension { LENGTH, MASS, VOLUME, TIME, SPEED, DATA, AREA, TEMPERATURE }

    data class Conversion(val value: Double, val from: String, val result: Double, val to: String) {
        fun text(): String = "${Calculator.format(value)} $from = ${Calculator.format(result)} $to"
    }

    private data class UnitDef(val symbol: String, val dimension: Dimension, val toBase: Double)

    private val units: Map<String, UnitDef> = buildMap {
        fun add(symbol: String, dim: Dimension, factor: Double, vararg aliases: String) {
            val u = UnitDef(symbol, dim, factor)
            put(symbol.lowercase(), u)
            aliases.forEach { put(it, u) }
        }
        val L = Dimension.LENGTH
        add("mm", L, 0.001, "millimeter", "millimeters", "millimetre", "millimetres")
        add("cm", L, 0.01, "centimeter", "centimeters", "centimetre", "centimetres")
        add("m", L, 1.0, "meter", "meters", "metre", "metres")
        add("km", L, 1000.0, "kilometer", "kilometers", "kilometre", "kilometres")
        add("in", L, 0.0254, "inch", "inches", "\"")
        add("ft", L, 0.3048, "foot", "feet", "'")
        add("yd", L, 0.9144, "yard", "yards")
        add("mi", L, 1609.344, "mile", "miles")
        add("nmi", L, 1852.0, "nautical mile", "nautical miles")
        val M = Dimension.MASS
        add("mg", M, 1e-6, "milligram", "milligrams")
        add("g", M, 0.001, "gram", "grams")
        add("kg", M, 1.0, "kilogram", "kilograms", "kilo", "kilos")
        add("t", M, 1000.0, "tonne", "tonnes", "metric ton")
        add("oz", M, 0.028349523125, "ounce", "ounces")
        add("lb", M, 0.45359237, "lbs", "pound", "pounds")
        add("st", M, 6.35029318, "stone", "stones")
        val V = Dimension.VOLUME
        add("ml", V, 0.001, "milliliter", "milliliters", "millilitre", "millilitres")
        add("l", V, 1.0, "liter", "liters", "litre", "litres")
        add("tsp", V, 0.00492892159375, "teaspoon", "teaspoons")
        add("tbsp", V, 0.01478676478125, "tablespoon", "tablespoons")
        add("fl oz", V, 0.0295735295625, "floz", "fluid ounce", "fluid ounces")
        add("cup", V, 0.2365882365, "cups")
        add("pt", V, 0.473176473, "pint", "pints")
        add("qt", V, 0.946352946, "quart", "quarts")
        add("gal", V, 3.785411784, "gallon", "gallons")
        val T = Dimension.TIME
        add("ms", T, 0.001, "millisecond", "milliseconds")
        add("s", T, 1.0, "sec", "secs", "second", "seconds")
        add("min", T, 60.0, "mins", "minute", "minutes")
        add("h", T, 3600.0, "hr", "hrs", "hour", "hours")
        add("d", T, 86400.0, "day", "days")
        add("wk", T, 604800.0, "week", "weeks")
        add("yr", T, 31557600.0, "year", "years")
        val S = Dimension.SPEED
        add("m/s", S, 1.0, "mps")
        add("km/h", S, 1000.0 / 3600.0, "kmh", "kph")
        add("mph", S, 0.44704, "mi/h")
        add("kn", S, 1852.0 / 3600.0, "knot", "knots", "kt")
        val D = Dimension.DATA
        add("B", D, 1.0, "byte", "bytes")
        add("KB", D, 1e3, "kilobyte", "kilobytes")
        add("MB", D, 1e6, "megabyte", "megabytes")
        add("GB", D, 1e9, "gigabyte", "gigabytes")
        add("TB", D, 1e12, "terabyte", "terabytes")
        add("KiB", D, 1024.0, "kibibyte")
        add("MiB", D, 1024.0 * 1024, "mebibyte")
        add("GiB", D, 1024.0 * 1024 * 1024, "gibibyte")
        add("TiB", D, 1024.0 * 1024 * 1024 * 1024, "tebibyte")
        val A = Dimension.AREA
        add("m²", A, 1.0, "m2", "sq m", "square meter", "square meters")
        add("km²", A, 1e6, "km2", "sq km")
        add("ft²", A, 0.09290304, "ft2", "sq ft", "square foot", "square feet")
        add("acre", A, 4046.8564224, "acres", "ac")
        add("ha", A, 10000.0, "hectare", "hectares")
        val C = Dimension.TEMPERATURE
        add("°C", C, 0.0, "c", "celsius", "°c", "degc")
        add("°F", C, 0.0, "f", "fahrenheit", "°f", "degf")
        add("K", C, 0.0, "k", "kelvin")
    }

    private val pattern = Regex("""^(-?\d+(?:\.\d+)?|-?\.\d+)\s*(.+?)\s+(?:to|in|as|into|=)\s+(.+)$""")

    fun convert(input: String): Conversion? {
        val m = pattern.matchEntire(input.trim().lowercase()) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = units[m.groupValues[2].trim()] ?: return null
        val to = units[m.groupValues[3].trim()] ?: return null
        if (from.dimension != to.dimension || from == to) return null
        val result =
            if (from.dimension == Dimension.TEMPERATURE) {
                fromKelvin(toKelvin(value, from.symbol), to.symbol)
            } else {
                value * from.toBase / to.toBase
            }
        if (!result.isFinite()) return null
        return Conversion(value, from.symbol, result, to.symbol)
    }

    private fun toKelvin(v: Double, symbol: String): Double =
        when (symbol) {
            "°C" -> v + 273.15
            "°F" -> (v - 32.0) * 5.0 / 9.0 + 273.15
            else -> v
        }

    private fun fromKelvin(k: Double, symbol: String): Double =
        when (symbol) {
            "°C" -> k - 273.15
            "°F" -> (k - 273.15) * 9.0 / 5.0 + 32.0
            else -> k
        }
}
