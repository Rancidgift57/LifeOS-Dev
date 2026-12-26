package com.lifeos.dev.integrations.wake

private val UNITS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
    "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val TENS = listOf("twenty", "thirty", "forty", "fifty")

/** Vosk writes numbers as words; reminder commands need digits before minute or hour. */
fun spokenNumbers(text: String): String {
    val values = buildMap {
        UNITS.forEachIndexed { i, word -> put(word, i + 1) }
        TENS.forEachIndexed { i, ten ->
            put(ten, 20 + i * 10)
            UNITS.take(9).forEachIndexed { j, unit -> put("$ten $unit", 21 + i * 10 + j) }
        }
    }
    val words = values.keys.sortedByDescending { it.length }.joinToString("|")
    return Regex("\\b($words)\\b(?= (?:minute|hour))").replace(text) { values.getValue(it.value).toString() }
}
