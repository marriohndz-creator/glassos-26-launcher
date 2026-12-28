package com.glassos.launcher.search

import java.text.Normalizer
import java.util.Locale

/** Matching that forgives accents, typos, word order and initials. Pure text, no Android. */
object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val camel = Regex("(?<=[a-z0-9])(?=[A-Z])")
    private val separators = Regex("[^\\p{L}\\p{N}+]+")

    fun fold(text: String): String =
        marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT).trim()

    /** A label prepared once, so typing does not redo this work for every app on every letter. */
    class Label(text: String) {
        val folded = fold(text)
        val words = separators.split(folded).filter { it.isNotEmpty() }
        val initials = separators.split(camel.replace(text, " ")).filter { it.isNotEmpty() }
            .joinToString("") { fold(it).take(1) }
        val joined = words.joinToString("")
    }

    /** 0 = no match; higher is better. [query] must already be folded. */
    fun score(query: String, label: Label): Int {
        if (query.isEmpty() || label.folded.isEmpty()) return 0
        if (label.folded == query) return 1000
        if (label.folded.startsWith(query)) return 920 - (label.folded.length - query.length).coerceAtMost(40)
        val parts = separators.split(query).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return 0
        if (parts.size > 1) {
            var worst = 1000
            for (part in parts) {
                val s = label.words.maxOfOrNull { wordScore(part, it) } ?: 0
                if (s == 0) return 0
                worst = minOf(worst, s)
            }
            return worst - 20
        }
        val q = parts[0]
        var best = label.words.maxOfOrNull { wordScore(q, it) } ?: 0
        if (label.joined.startsWith(q)) best = maxOf(best, 780)
        if (q.length in 2..4 && label.initials.length > 1 && label.initials.startsWith(q)) best = maxOf(best, 740)
        if (q.length >= 3 && best < 560 && q in label.joined) best = 560
        if (best == 0 && q.length in 2..3 && label.words.any { it[0] == q[0] && isSubsequence(q, it) }) best = 300
        return best
    }

    private fun wordScore(q: String, word: String): Int {
        if (word == q) return 880
        if (word.startsWith(q)) return 820
        if (q.length < 5) return 0
        val allowed = if (q.length >= 7) 2 else 1
        var least = allowed + 1
        // Compare with the start of the word, so a typo is forgiven before the word is finished
        for (len in (q.length - 1)..(q.length + 1)) {
            if (len < 3) continue
            least = minOf(least, distance(q, word.take(len), allowed))
            if (len >= word.length) break
        }
        return if (least <= allowed) 520 - 60 * least else 0
    }

    private fun isSubsequence(q: String, word: String): Boolean {
        var i = 0
        for (c in word) if (i < q.length && c == q[i]) i++
        return i == q.length
    }

    /** Edits (insert, delete, change, swap neighbours) between two short words; stops caring beyond [limit]. */
    private fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var older = IntArray(b.length + 1)
        var old = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val now = IntArray(b.length + 1)
            now[0] = i
            for (j in 1..b.length) {
                val change = if (a[i - 1] == b[j - 1]) 0 else 1
                now[j] = minOf(now[j - 1] + 1, old[j] + 1, old[j - 1] + change)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    now[j] = minOf(now[j], older[j - 2] + 1)
                }
            }
            older = old
            old = now
        }
        return old[b.length]
    }
}
