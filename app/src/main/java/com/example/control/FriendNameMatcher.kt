package com.example.control

import java.util.Locale

internal object FriendNameMatcher {

    private val BENGALI_CHAR_REGEX = Regex("[\\u0980-\\u09FF]")
    private val TOKEN_SPLIT_REGEX = Regex("[\\s,._\\-|()]+")

    fun matches(candidate: String, query: String, minScore: Int = 55): Boolean =
        scoreMatch(candidate, query) >= minScore

    fun scoreMatch(candidate: String, query: String): Int {
        val cleanCand = candidate.trim()
        val cleanQuery = query.trim()
        if (cleanCand.isEmpty() || cleanQuery.isEmpty()) return 0

        val candLower = cleanCand.lowercase(Locale.getDefault())
        val queryLower = cleanQuery.lowercase(Locale.getDefault())

        if (candLower == queryLower) return 100
        if (candLower.startsWith("$queryLower ") || candLower.endsWith(" $queryLower")) return 92

        val candWords = candLower.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (candWords.any { it == queryLower }) return 88
        if (candLower.contains(queryLower)) return 78

        val latinQuery = normalizePhoneticLatin(queryLower)
        val latinCand = normalizePhoneticLatin(candLower)
        if (latinQuery.length >= 2 && latinCand.isNotEmpty()) {
            if (latinCand == latinQuery) return 86
            val latinCandWords = latinCand.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
            if (latinCandWords.any { it == latinQuery }) return 82
            if (latinCand.contains(latinQuery)) return 72
        }

        val skelQuery = consonantSkeleton(latinQuery)
        val skelCandWords = latinCand
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() }
            .map { consonantSkeleton(it) }
            .filter { it.isNotEmpty() }

        if (skelQuery.length >= 2) {
            if (skelCandWords.any { it == skelQuery }) return 70
            val fullSkelCand = consonantSkeleton(latinCand)
            if (fullSkelCand == skelQuery) return 68
            if (skelQuery.length >= 3 && fullSkelCand.contains(skelQuery)) return 60
        }

        // Handle multi-word queries like "করিম ভাই" -> ["করিম", "ভাই"]
        val queryParts = queryLower.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }
        if (queryParts.size >= 2) {
            val partScores = queryParts.map { part -> scoreMatch(cleanCand, part) }
            val matchedParts = partScores.count { it >= 60 }
            if (matchedParts == queryParts.size) return 74
            if (matchedParts > 0 && partScores.max() >= 68) return 58
        }

        return 0
    }

    internal fun transliterateBengaliToLatin(input: String): String {
        if (!BENGALI_CHAR_REGEX.containsMatchIn(input)) return input
        val sb = StringBuilder(input.length * 2)
        for (ch in input) {
            when (ch) {
                'অ' -> sb.append("o")
                'আ', 'া' -> sb.append("a")
                'ই', 'ঈ', 'ি', 'ী' -> sb.append("i")
                'উ', 'ঊ', 'ু', 'ূ' -> sb.append("u")
                'ঋ', 'ৃ' -> sb.append("ri")
                'এ', 'ে' -> sb.append("e")
                'ঐ', 'ৈ' -> sb.append("oi")
                'ও', 'ো' -> sb.append("o")
                'ঔ', 'ৌ' -> sb.append("ou")
                'ক' -> sb.append("k")
                'খ' -> sb.append("kh")
                'গ' -> sb.append("g")
                'ঘ' -> sb.append("gh")
                'ঙ', 'ং' -> sb.append("ng")
                'চ', 'ছ' -> sb.append("ch")
                'জ', 'য' -> sb.append("j")
                'ঝ' -> sb.append("jh")
                'ঞ' -> sb.append("n")
                'ট', 'ত' -> sb.append("t")
                'ঠ', 'থ' -> sb.append("th")
                'ড', 'দ', 'ড়', 'ঢ়' -> sb.append("d")
                'ঢ', 'ধ' -> sb.append("dh")
                'ণ', 'ন' -> sb.append("n")
                'প' -> sb.append("p")
                'ফ' -> sb.append("f")
                'ব' -> sb.append("b")
                'ভ' -> sb.append("v")
                'ম' -> sb.append("m")
                'র' -> sb.append("r")
                'ল' -> sb.append("l")
                'শ', 'ষ', 'স' -> sb.append("s")
                'হ' -> sb.append("h")
                'য়' -> sb.append("y")
                'ৎ' -> sb.append("t")
                'ঃ' -> sb.append("h")
                'ঁ', '্' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    internal fun normalizePhoneticLatin(input: String): String {
        val base = transliterateBengaliToLatin(input.lowercase(Locale.US))
        return base
            .replace("ph", "f")
            .replace("bh", "v")
            .replace("sh", "s")
            .replace("ch", "c")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("jh", "j")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("w", "v")
            .replace("q", "k")
            .replace("z", "j")
            .replace(Regex("([a-z])\\1+"), "$1")
    }

    internal fun consonantSkeleton(normalizedLatin: String): String {
        val sb = StringBuilder(normalizedLatin.length)
        for (ch in normalizedLatin) {
            if (ch in 'a'..'z' && ch !in charArrayOf('a', 'e', 'i', 'o', 'u', 'y')) {
                if (sb.isEmpty() || sb.last() != ch) {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }
}
