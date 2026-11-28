package com.example.core.ai

import com.example.core.database.AiConversationMessageEntity

data class ContextWindowResult(
    val conversationSummary: String,
    val includedRecentMessages: List<AiConversationMessageEntity>,
    val updatedSummaryText: String?,
    val updatedSummarizedUpToId: Long?,
    val estimatedTokensUsed: Int
)

/**
 * Manages conversation memory within the model's context token budget.
 * Strictly isolates messages to the active conversation and applies local extractive
 * summarization when older messages overflow the context window.
 */
object ConversationContextManager {

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        // Persian UTF-8 + mixed English averages ~2.6 characters per SentencePiece/BPE token
        return (text.length / 2.6).toInt().coerceAtLeast(1)
    }

    fun prepareContextWindow(
        activeConversationId: Long,
        existingSummary: String,
        summarizedUpToMessageId: Long,
        allMessagesInConversation: List<AiConversationMessageEntity>,
        currentUserPrompt: String,
        contextSizeTokens: Int,
        reservedResponseTokens: Int,
        systemInstructionTokens: Int
    ): ContextWindowResult {
        // Strict isolation: only messages belonging to activeConversationId
        val scoped = allMessagesInConversation
            .filter { it.conversationId == activeConversationId }
            .sortedWith(compareBy<AiConversationMessageEntity> { it.createdAtMillis }.thenBy { it.id })

        val promptTokens = estimateTokens(currentUserPrompt)
        val availableHistoryBudget = (contextSizeTokens - reservedResponseTokens - systemInstructionTokens - promptTokens - 120)
            .coerceAtLeast(280)

        var used = 0
        val recentKeptReversed = mutableListOf<AiConversationMessageEntity>()
        val overflowed = mutableListOf<AiConversationMessageEntity>()

        for (msg in scoped.asReversed()) {
            val msgTokens = estimateTokens(msg.content) + 12
            if (used + msgTokens <= availableHistoryBudget && recentKeptReversed.size < 16) {
                recentKeptReversed += msg
                used += msgTokens
            } else {
                overflowed += msg
            }
        }
        val recentKept = recentKeptReversed.reversed()
        val overflowChronological = overflowed.reversed()

        val newlyOverflowed = overflowChronological.filter { it.id > summarizedUpToMessageId }
        val updatedSummary = if (newlyOverflowed.isNotEmpty()) {
            buildLocalExtractiveSummary(existingSummary, newlyOverflowed)
        } else null
        val newUpToId = newlyOverflowed.lastOrNull()?.id

        val effectiveSummary = updatedSummary ?: existingSummary
        return ContextWindowResult(
            conversationSummary = effectiveSummary,
            includedRecentMessages = recentKept,
            updatedSummaryText = updatedSummary,
            updatedSummarizedUpToId = newUpToId,
            estimatedTokensUsed = systemInstructionTokens + promptTokens + used + estimateTokens(effectiveSummary)
        )
    }

    fun buildLocalExtractiveSummary(
        previousSummary: String,
        newlyOverflowedMessages: List<AiConversationMessageEntity>
    ): String {
        val bullets = mutableListOf<String>()
        if (previousSummary.isNotBlank()) {
            bullets += previousSummary.lineSequence().filter { it.isNotBlank() }.take(4)
        }
        val userTurns = newlyOverflowedMessages.filter { it.sender == "USER" }
        for (msg in userTurns.takeLast(6)) {
            val snippet = msg.content
                .replace("\n", " ")
                .trim()
                .take(90)
            if (snippet.isNotBlank()) {
                bullets += "• موضوع کاربر: $snippet"
            }
        }
        return bullets.distinct().takeLast(6).joinToString("\n").take(550)
    }
}
