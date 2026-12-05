package com.example.util

import java.util.Locale

object OcrFuzzyMatcher {

    /**
     * Calculates the Levenshtein distance between two strings (number of single-character edits).
     */
    fun levenshteinDistance(s1: String, s2: String): Int {
        val len1 = s1.length
        val len2 = s2.length
        var prevRow = IntArray(len2 + 1) { it }
        var currRow = IntArray(len2 + 1)

        for (i in 1..len1) {
            currRow[0] = i
            for (j in 1..len2) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                currRow[j] = minOf(
                    prevRow[j] + 1,      // deletion
                    currRow[j - 1] + 1,      // insertion
                    prevRow[j - 1] + cost    // substitution
                )
            }
            val temp = prevRow
            prevRow = currRow
            currRow = temp
        }
        return prevRow[len2]
    }

    /**
     * Calculates similarity score between 0.0 and 1.0 based on Levenshtein distance.
     */
    fun similarityScore(s1: String, s2: String): Double {
        if (s1.isEmpty() && s2.isEmpty()) return 1.0
        val maxLen = maxOf(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(s1, s2)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    /**
     * Corrects common OCR visual confusion characters in tracking strings (e.g. O->0, I->1, S->5, B->8).
     */
    fun correctOcrArtifacts(raw: String): String {
        val upper = raw.uppercase(Locale.getDefault()).trim()
        val sb = StringBuilder()
        for (ch in upper) {
            when (ch) {
                'O', 'Q', 'D' -> sb.append('0')
                'I', 'L', 'T' -> sb.append('1')
                'S' -> sb.append('5')
                'B' -> sb.append('8')
                'Z' -> sb.append('2')
                else -> if (ch.isDigit() || ch in 'A'..'Z') sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Finds the best matching expected AWB or tracking candidate among a set of known formats
     * using fuzzy matching and OCR artifact correction.
     */
    fun fuzzyMatchCandidate(detected: String, expectedList: List<String>): Pair<String, Double> {
        val cleaned = detected.replace(Regex("[^A-Za-z0-9]"), "")
        val corrected = correctOcrArtifacts(cleaned)

        var bestMatch = detected
        var highestSimilarity = 0.0

        for (expected in expectedList) {
            val simRaw = similarityScore(cleaned, expected)
            val simCorrected = similarityScore(corrected, expected)
            val bestSim = maxOf(simRaw, simCorrected)

            if (bestSim > highestSimilarity) {
                highestSimilarity = bestSim
                bestMatch = expected
            }
        }

        return Pair(bestMatch, highestSimilarity)
    }
}
