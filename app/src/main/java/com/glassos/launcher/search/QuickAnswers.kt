package com.glassos.launcher.search

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Things that can be understood from the text alone, without the network. Pure text, no Android. */
object QuickAnswers {
    data class Conversion(val from: String, val to: String)
    data class Alarm(val hour: Int, val minute: Int, val label: String)

    /** Accepts 1,200.50 and 1200,5. */
    fun number(text: String): Double? {
        val t = text.trim()
        val plain = if (Regex("[+-]?\\d{1,3}(,\\d{3})+(\\.\\d+)?").matches(t)) t.replace(",", "") else t.replace(',', '.')
        return plain.toDoubleOrNull()
    }

    fun show(value: Double): String {
        val digits = if (kotlin.math.abs(value) >= 1000) 9 else 5
        val rounded = BigDecimal(value).round(MathContext(digits, RoundingMode.HALF_UP))
        return DecimalFormat("#,##0.######", DecimalFormatSymbols(Locale.US)).format(rounded)
    }

    // ---- Units ----

    private class U(val kind: Int, val name: String, val factor: Double, val other: String, vararg val words: String)

    private val units = listOf(
        U(0, "km", 1000.0, "mi", "km", "kilometro", "kilometros", "kms"),
        U(0, "m", 1.0, "ft", "m", "metro", "metros", "mts"),
        U(0, "cm", 0.01, "in", "cm", "centimetro", "centimetros"),
        U(0, "mm", 0.001, "in", "mm", "milimetro", "milimetros"),
        U(0, "mi", 1609.344, "km", "mi", "milla", "millas", "mile", "miles"),
        U(0, "ft", 0.3048, "m", "ft", "pie", "pies", "feet"),
        U(0, "in", 0.0254, "cm", "in", "pulgada", "pulgadas", "inch", "inches"),
        U(0, "yd", 0.9144, "m", "yd", "yarda", "yardas"),
        U(1, "kg", 1000.0, "lb", "kg", "kilo", "kilos", "kilogramo", "kilogramos", "kgs"),
        U(1, "g", 1.0, "oz", "g", "gr", "gramo", "gramos"),
        U(1, "mg", 0.001, "g", "mg", "miligramo", "miligramos"),
        U(1, "lb", 453.59237, "kg", "lb", "lbs", "libra", "libras"),
        U(1, "oz", 28.349523125, "g", "oz", "onza", "onzas"),
        U(2, "L", 1.0, "gal", "l", "lt", "lts", "litro", "litros"),
        U(2, "ml", 0.001, "fl oz", "ml", "mililitro", "mililitros"),
        U(2, "gal", 3.785411784, "L", "gal", "galon", "galones"),
        U(2, "fl oz", 0.0295735295625, "ml", "floz"),
        U(2, "tazas", 0.2365882365, "ml", "taza", "tazas", "cup", "cups"),
        U(3, "km/h", 1.0, "mph", "km/h", "kmh", "kph"),
        U(3, "mph", 1.609344, "km/h", "mph", "mi/h"),
        U(4, "MB", 1.0, "GB", "mb", "megas", "megabytes"),
        U(4, "GB", 1024.0, "MB", "gb", "gigas", "gigabytes"),
        U(4, "TB", 1048576.0, "GB", "tb", "teras", "terabytes"),
        U(5, "min", 60.0, "h", "minuto", "minutos"),
        U(5, "h", 3600.0, "min", "h", "hr", "hrs", "hora", "horas"),
        U(5, "días", 86400.0, "h", "dia", "dias"),
        U(5, "semanas", 604800.0, "días", "semana", "semanas"),
        U(9, "°C", 0.0, "°F", "c", "°c", "celsius", "centigrados"),
        U(9, "°F", 0.0, "°C", "f", "°f", "fahrenheit")
    )

    private val conversion = Regex("^([+-]?[\\d.,]+)\\s*(?:grados?\\s+)?([a-z°/]+)(?:\\s+(?:a|en|to|in)\\s+(?:grados?\\s+)?([a-z°/]+))?$")

    fun convert(foldedQuery: String): Conversion? {
        val m = conversion.find(foldedQuery) ?: return null
        val value = number(m.groupValues[1]) ?: return null
        val from = units.firstOrNull { m.groupValues[2] in it.words } ?: return null
        val target = m.groupValues[3]
        val to = if (target.isEmpty()) units.first { it.name == from.other }
        else units.firstOrNull { target in it.words } ?: return null
        if (to.kind != from.kind || to === from) return null
        val out = when {
            from.kind != 9 -> value * from.factor / to.factor
            from.name == "°C" -> value * 9 / 5 + 32
            else -> (value - 32) * 5 / 9
        }
        return Conversion("${show(value)} ${from.name}", "${show(out)} ${to.name}")
    }

    // ---- Percentages the plain calculator reads differently ----

    private val percentOf = Regex("^([\\d.,]+)\\s*%\\s*(?:de|of)\\s+([\\d.,]+)$")
    private val percentOn = Regex("^([\\d.,]+)\\s*([+-])\\s*([\\d.,]+)\\s*%$")

    /** "20% de 850" and "850 + 16%", which people mean as 850 plus its 16%. */
    fun percent(foldedQuery: String): String? {
        percentOf.find(foldedQuery)?.let { m ->
            val p = number(m.groupValues[1]) ?: return null
            val n = number(m.groupValues[2]) ?: return null
            return show(n * p / 100)
        }
        percentOn.find(foldedQuery)?.let { m ->
            val n = number(m.groupValues[1]) ?: return null
            val p = number(m.groupValues[3]) ?: return null
            return show(if (m.groupValues[2] == "+") n * (1 + p / 100) else n * (1 - p / 100))
        }
        return null
    }

    // ---- Alarms and timers ----

    private val alarm = Regex(
        "^(?:pon(?:er|me)?\\s+)?(?:una\\s+)?(?:alarma|alarm|despiertame|despertador)\\s+(?:a\\s+)?(?:las?\\s+)?" +
            "(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?(?:\\s+(.+))?$"
    )
    private val timer = Regex(
        "^(?:pon(?:er|me)?\\s+)?(?:un\\s+)?(?:temporizador|timer|cronometro)\\s+(?:de\\s+)?(\\d{1,4})\\s*(s|seg|segundos?|m|min|mins|minutos?|h|hr|hrs|horas?)?$"
    )

    fun alarm(foldedQuery: String): Alarm? {
        val m = alarm.find(foldedQuery) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        val half = m.groupValues[3].take(1)
        if (half == "p" && hour in 1..11) hour += 12
        if (half == "a" && hour == 12) hour = 0
        if (hour > 23 || minute > 59) return null
        return Alarm(hour, minute, m.groupValues[4])
    }

    /** Seconds, or null. */
    fun timer(foldedQuery: String): Int? {
        val m = timer.find(foldedQuery) ?: return null
        val n = m.groupValues[1].toInt()
        val seconds = when (m.groupValues[2].take(1)) {
            "s" -> n
            "h" -> n * 3600
            else -> n * 60
        }
        return seconds.takeIf { it in 1..86400 }
    }

    /** A phone number typed by itself, or null. */
    fun phone(query: String): String? {
        val t = query.trim()
        if (!Regex("\\+?[\\d ()\\-]{7,20}").matches(t)) return null
        val digits = t.filter { it.isDigit() || it == '+' }
        // "2026-2020" is a sum, not a phone
        return digits.takeIf { it.count(Char::isDigit) in 8..15 && !(t.contains('-') && !t.contains(' ') && t.count { c -> c == '-' } == 1) }
    }
}
