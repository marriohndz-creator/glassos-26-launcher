package com.glassos.launcher.search

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Dates, clocks and money understood from the text alone. Pure Kotlin; money still needs a rate. */
object QuickFacts {
    /** What was asked, what it is, and what tapping copies. */
    data class Fact(val question: String, val answer: String)
    data class Money(val amount: Double, val from: String, val to: String)

    private val spanish = Locale("es", "MX")
    private val months = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )
    private val special = mapOf(
        "navidad" to (12 to 25), "nochebuena" to (12 to 24), "ano nuevo" to (1 to 1), "reyes" to (1 to 6),
        "san valentin" to (2 to 14), "dia de muertos" to (11 to 2), "halloween" to (10 to 31),
        "independencia" to (9 to 16), "dia de las madres" to (5 to 10)
    )

    private val until = Regex("^(?:cuantos?\\s+)?(?:dias?|falta[n]?)\\s+(?:faltan\\s+)?(?:para\\s+)?(?:el\\s+|la\\s+)?(.+)$")
    private val dayMonth = Regex("^(\\d{1,2})\\s+(?:de\\s+)?([a-z]{3,})(?:\\s+(?:de\\s+)?(\\d{4}))?$")
    private val ahead = Regex("^(?:en|dentro de)\\s+(\\d{1,4})\\s+(dias?|semanas?|mes(?:es)?|anos?)$")
    private val back = Regex("^hace\\s+(\\d{1,4})\\s+(dias?|semanas?|mes(?:es)?|anos?)$")

    fun date(q: String, today: LocalDate): Fact? {
        (ahead.find(q) ?: back.find(q))?.let { m ->
            val n = m.groupValues[1].toLong() * if (q.startsWith("hace")) -1 else 1
            val day = when (m.groupValues[2].take(1)) {
                "s" -> today.plusWeeks(n)
                "m" -> today.plusMonths(n)
                "a" -> today.plusYears(n)
                else -> today.plusDays(n)
            }
            return Fact(q.replace("ano", "año"), long(day))
        }
        val wanted = until.find(q)?.groupValues?.get(1)?.trim() ?: return null
        val target = dayOf(wanted, today) ?: return null
        val days = ChronoUnit.DAYS.between(today, target)
        val text = when {
            days == 0L -> "Es hoy"
            days == 1L -> "Falta 1 día"
            days > 0 -> "Faltan $days días"
            days == -1L -> "Fue ayer"
            else -> "Pasaron ${-days} días"
        }
        return Fact(long(target), text)
    }

    private fun dayOf(text: String, today: LocalDate): LocalDate? {
        special[text]?.let { (m, d) -> return next(d, m, today) }
        val m = dayMonth.find(text) ?: return null
        val month = months.indexOfFirst { it.startsWith(m.groupValues[2]) || (m.groupValues[2].length == 3 && it.take(3) == m.groupValues[2]) } + 1
        if (month == 0) return null
        val day = m.groupValues[1].toInt()
        val year = m.groupValues[3].toIntOrNull() ?: return next(day, month, today)
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun next(day: Int, month: Int, today: LocalDate): LocalDate? = (today.year..today.year + 8)
        .firstNotNullOfOrNull { y -> runCatching { LocalDate.of(y, month, day) }.getOrNull()?.takeIf { !it.isBefore(today) } }

    private fun long(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", spanish))
        .replaceFirstChar { it.uppercase() }

    // ---- Clocks ----

    private val clock = Regex("^(?:que\\s+)?hora(?:\\s+es)?\\s+(?:en\\s+)?(.{3,})$")
    private val zones = mapOf(
        "tokio" to "Asia/Tokyo", "japon" to "Asia/Tokyo", "madrid" to "Europe/Madrid", "espana" to "Europe/Madrid",
        "barcelona" to "Europe/Madrid", "londres" to "Europe/London", "inglaterra" to "Europe/London",
        "nueva york" to "America/New_York", "miami" to "America/New_York", "los angeles" to "America/Los_Angeles",
        "san francisco" to "America/Los_Angeles", "las vegas" to "America/Los_Angeles", "chicago" to "America/Chicago",
        "houston" to "America/Chicago", "dallas" to "America/Chicago", "tijuana" to "America/Tijuana",
        "cancun" to "America/Cancun", "hermosillo" to "America/Hermosillo", "sonora" to "America/Hermosillo",
        "ciudad de mexico" to "America/Mexico_City", "cdmx" to "America/Mexico_City", "mexico" to "America/Mexico_City",
        "monterrey" to "America/Monterrey", "guadalajara" to "America/Mexico_City", "argentina" to "America/Argentina/Buenos_Aires",
        "chile" to "America/Santiago", "colombia" to "America/Bogota", "peru" to "America/Lima",
        "venezuela" to "America/Caracas", "brasil" to "America/Sao_Paulo", "alemania" to "Europe/Berlin",
        "francia" to "Europe/Paris", "italia" to "Europe/Rome", "roma" to "Europe/Rome", "china" to "Asia/Shanghai",
        "pekin" to "Asia/Shanghai", "corea" to "Asia/Seoul", "seul" to "Asia/Seoul", "moscu" to "Europe/Moscow",
        "rusia" to "Europe/Moscow", "india" to "Asia/Kolkata", "dubai" to "Asia/Dubai", "sidney" to "Australia/Sydney",
        "australia" to "Australia/Sydney", "hawai" to "Pacific/Honolulu", "suiza" to "Europe/Zurich"
    )

    fun clock(q: String, now: ZonedDateTime): Fact? {
        val place = clock.find(q)?.groupValues?.get(1)?.trim() ?: return null
        val zone = zones[place] ?: ZoneId.getAvailableZoneIds().firstOrNull {
            '/' in it && it.substringAfterLast('/').replace('_', ' ').lowercase(Locale.ROOT) == place
        } ?: return null
        val there = now.withZoneSameInstant(ZoneId.of(zone))
        val day = when (ChronoUnit.DAYS.between(now.toLocalDate(), there.toLocalDate())) {
            0L -> "hoy"
            1L -> "mañana"
            -1L -> "ayer"
            else -> ""
        }
        val name = place.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        return Fact("$name · $day", there.format(DateTimeFormatter.ofPattern("H:mm")))
    }

    // ---- Money ----

    private val currencies = listOf(
        "USD" to "usd dolar dolares dls dlls", "MXN" to "mxn peso pesos", "EUR" to "eur euro euros",
        "GBP" to "gbp esterlina esterlinas", "CAD" to "cad", "JPY" to "jpy yen yenes", "BRL" to "brl real reales",
        "COP" to "cop", "ARS" to "ars", "CLP" to "clp", "PEN" to "pen sol soles", "GTQ" to "gtq quetzal quetzales",
        "CNY" to "cny yuan yuanes", "KRW" to "krw won wones", "CHF" to "chf francos"
    ).flatMap { (code, words) -> words.split(' ').map { it to code } }.toMap()
    private val money = Regex("^\\$?\\s*([\\d.,]+)?\\s*([a-z]+)(?:\\s+(?:a|en|to)\\s+([a-z]+))?$")

    fun money(q: String, local: String): Money? {
        val m = money.find(q) ?: return null
        val from = currencies[m.groupValues[2]] ?: return null
        val amount = if (m.groupValues[1].isEmpty()) 1.0 else QuickAnswers.number(m.groupValues[1]) ?: return null
        // A lone word is a rate only when it is clearly money: "real" or "sol" are ordinary words
        if (m.groupValues[1].isEmpty() && m.groupValues[2] !in setOf("dolar", "usd", "euro", "eur")) return null
        val to = if (m.groupValues[3].isEmpty()) (if (from == local) "USD" else local) else currencies[m.groupValues[3]] ?: return null
        return if (to == from) null else Money(amount, from, to)
    }

    // ---- Weather and translation: only the words, the answer comes from elsewhere ----

    private val weather = Regex("^(?:el\\s+)?(?:clima|tiempo|temperatura|pronostico)\\s+(?:en\\s+|de\\s+)?(.{3,})$")
    fun weatherPlace(q: String): String? = weather.find(q)?.groupValues?.get(1)?.trim()

    private val translate = Regex("^(?:traducir|traduce|traductor)\\s+(\\S.*)$", RegexOption.IGNORE_CASE)
    fun translation(raw: String): String? = translate.find(raw.trim())?.groupValues?.get(1)

    private val password = Regex("^(?:generar\\s+)?(?:contrasena|password|clave)\\s*(?:segura\\s*)?(?:de\\s+)?(\\d{1,2})?$")
    fun passwordLength(q: String): Int? = password.find(q)?.let { (it.groupValues[1].toIntOrNull() ?: 16).coerceIn(8, 64) }

    /** Leaves out characters that are easily confused when read aloud or copied by hand. */
    fun password(length: Int, pick: (Int) -> Int): String {
        val groups = listOf("abcdefghijkmnpqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ", "23456789", "!#%+=?@-")
        val all = groups.joinToString("")
        val out = (groups.map { it[pick(it.length)] } + List(length - groups.size) { all[pick(all.length)] }).toMutableList()
        for (i in out.lastIndex downTo 1) { val j = pick(i + 1); val t = out[i]; out[i] = out[j]; out[j] = t }
        return out.joinToString("")
    }
}
