package com.lifeos.dev.domain.usecase

import com.lifeos.dev.domain.model.KnowledgeItem

data class SearchWeights(
    val title: Int = 5,
    val tag: Int = 3,
    val content: Int = 1,
    val phrase: Int = 4,
    val recent: Int = 1
)

private const val WEEK = 7 * 24 * 60 * 60 * 1000L

/**
 * Keyword ranking, not semantic search. Every word must match somewhere, as a prefix
 * or part of a word. A blank query returns everything, newest first.
 */
fun searchKnowledge(
    items: List<KnowledgeItem>,
    query: String,
    now: Long,
    weights: SearchWeights = SearchWeights()
): List<KnowledgeItem> {
    val phrase = query.trim().lowercase()
    if (phrase.isEmpty()) return items.sortedByDescending { it.updatedAt }
    val words = phrase.split(Regex("\\s+"))

    fun score(item: KnowledgeItem): Int? {
        val title = item.title.lowercase()
        val tags = item.tags.lowercase()
        val body = "${item.content}\n${item.category}\n${item.source}".lowercase()
        var total = 0
        for (word in words) {
            val points = (if (word in title) weights.title else 0) +
                    (if (word in tags) weights.tag else 0) +
                    (if (word in body) weights.content else 0)
            if (points == 0) return null
            total += points
        }
        if (phrase in title || phrase in body) total += weights.phrase
        if (now - item.updatedAt < WEEK) total += weights.recent
        return total
    }

    return items.mapNotNull { item -> score(item)?.let { item to it } }
        .sortedWith(
            compareByDescending<Pair<KnowledgeItem, Int>> { it.second }
                .thenByDescending { it.first.updatedAt }
        )
        .map { it.first }
}
