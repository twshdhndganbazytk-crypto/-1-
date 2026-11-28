package com.example.core.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.KnowledgeDocumentEntity
import com.example.core.database.KnowledgeRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ln

/**
 * 100% offline local document indexing & passage retrieval (PDF + TXT/MD).
 * Extracts readable text, splits into overlapping Persian/English chunks,
 * stores in Room, and retrieves top passages using BM25-style keyword scoring.
 */
class AndroidLocalDocumentKnowledgeEngine(
    private val context: Context,
    private val knowledgeRepository: KnowledgeRepository
) : LocalDocumentKnowledgeEngine {

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBoxInitialized() {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
                    pdfBoxInitialized = true
                }
            }
        }
    }

    override suspend fun importDocumentFromUri(uri: Uri): Result<KnowledgeDocumentEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (fileName, byteSize) = resolveFileMeta(uri)
                val isPdf = fileName.endsWith(".pdf", ignoreCase = true) ||
                    (context.contentResolver.getType(uri)?.contains("pdf", ignoreCase = true) == true)

                val pageTexts: List<Pair<Int, String>> = if (isPdf) {
                    extractPdfPages(uri)
                } else {
                    val txt = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("خواندن فایل متنی امکان‌پذیر نیست.")
                    listOf(1 to txt)
                }

                val chunks = buildChunks(pageTexts)
                require(chunks.isNotEmpty()) {
                    "هیچ متن قابل خواندنی در این سند یافت نشد (فایل‌های PDF اسکن‌شده بدون لایه متن قابل استخراج نیستند)."
                }

                val totalChars = chunks.sumOf { it.second.length }
                val doc = KnowledgeDocumentEntity(
                    title = fileName.substringBeforeLast('.').ifBlank { fileName },
                    fileName = fileName,
                    docType = if (isPdf) "PDF" else "TXT",
                    fileSizeBytes = byteSize,
                    charCount = totalChars,
                    chunkCount = chunks.size
                )
                val id = knowledgeRepository.saveDocumentWithChunks(doc, chunks)
                doc.copy(id = id)
            }
        }

    private fun resolveFileMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    }
                }
        }
        return name to size
    }

    private fun extractPdfPages(uri: Uri): List<Pair<Int, String>> {
        ensurePdfBoxInitialized()
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            input.copyTo(out)
            out.toByteArray()
        } ?: error("دسترسی به فایل PDF امکان‌پذیر نیست.")

        PDDocument.load(bytes).use { document ->
            val stripper = PDFTextStripper()
            val pages = mutableListOf<Pair<Int, String>>()
            val totalPages = document.numberOfPages.coerceAtMost(250)
            for (p in 1..totalPages) {
                stripper.startPage = p
                stripper.endPage = p
                val text = stripper.getText(document).trim()
                if (text.isNotBlank()) {
                    pages += p to text
                }
            }
            return pages
        }
    }

    override suspend fun searchRelevantPassages(
        query: String,
        maxResults: Int
    ): List<RetrievedDocumentPassage> = withContext(Dispatchers.IO) {
        val docs = knowledgeRepository.getAllDocumentsSync()
        if (docs.isEmpty()) return@withContext emptyList()
        val docMap = docs.associateBy { it.id }
        val chunks = knowledgeRepository.getAllChunksSync()
        if (chunks.isEmpty()) return@withContext emptyList()

        val queryTokens = tokenizeForSearch(query)
        if (queryTokens.isEmpty()) return@withContext emptyList()

        val tokenizedChunks = chunks.map { chunk -> chunk to tokenizeForSearch(chunk.content) }
        val avgLen = tokenizedChunks.map { it.second.size }.average().coerceAtLeast(1.0)
        val totalDocs = tokenizedChunks.size.toDouble()

        val docFreq = mutableMapOf<String, Int>()
        tokenizedChunks.forEach { (_, tokens) ->
            tokens.toSet().forEach { tok ->
                docFreq[tok] = (docFreq[tok] ?: 0) + 1
            }
        }

        val k1 = 1.2
        val b = 0.75
        val scored = tokenizedChunks.mapNotNull { (chunk, tokens) ->
            if (tokens.isEmpty()) return@mapNotNull null
            val tfMap = tokens.groupingBy { it }.eachCount()
            var score = 0.0
            for (qTok in queryTokens.distinct()) {
                val tf = tfMap[qTok]?.toDouble() ?: 0.0
                if (tf > 0.0) {
                    val df = (docFreq[qTok] ?: 0).toDouble()
                    val idf = ln(((totalDocs - df + 0.5) / (df + 0.5)) + 1.0)
                    val denom = tf + k1 * (1.0 - b + b * (tokens.size / avgLen))
                    score += idf * ((tf * (k1 + 1.0)) / denom)
                }
            }
            // Boost exact phrase substring matches
            val normalizedQuery = normalizeSearchText(query)
            if (normalizedQuery.length >= 4 && normalizeSearchText(chunk.content).contains(normalizedQuery)) {
                score += 4.0
            }
            if (score <= 0.0) return@mapNotNull null
            val docTitle = docMap[chunk.documentId]?.title ?: "سند محلی"
            RetrievedDocumentPassage(
                documentId = chunk.documentId,
                documentTitle = docTitle,
                pageNumber = chunk.pageNumber,
                content = chunk.content,
                score = score
            )
        }

        scored.sortedByDescending { it.score }.take(maxResults)
    }

    override suspend fun deleteDocument(documentId: Long) {
        knowledgeRepository.deleteDocument(documentId)
    }

    companion object {
        private val STOP_WORDS = setOf(
            "از", "به", "در", "با", "برای", "که", "این", "آن", "را", "و", "یا", "تا", "بر", "هم",
            "است", "هست", "بود", "شد", "شود", "می", "های", "ها", "یک", "دو", "چه", "چطور", "کدام",
            "درباره", "مورد", "چیست", "چند", "من", "شما", "تو", "او", "ما", "the", "a", "an", "is",
            "are", "in", "on", "of", "to", "for", "and", "or", "what", "how", "why"
        )

        fun buildChunks(pageTexts: List<Pair<Int, String>>, chunkSize: Int = 520, overlap: Int = 90): List<Pair<Int, String>> {
            val result = mutableListOf<Pair<Int, String>>()
            for ((pageNum, rawText) in pageTexts) {
                val clean = rawText
                    .replace("\r\n", "\n")
                    .replace(Regex("""[ \t]+"""), " ")
                    .replace(Regex("""\n{3,}"""), "\n\n")
                    .trim()
                if (clean.isBlank()) continue

                var start = 0
                while (start < clean.length) {
                    var end = (start + chunkSize).coerceAtMost(clean.length)
                    if (end < clean.length) {
                        val breakIdx = clean.lastIndexOfAny(charArrayOf('\n', '.', '؟', '!', ' '), startIndex = end)
                        if (breakIdx > start + chunkSize / 2) {
                            end = breakIdx + 1
                        }
                    }
                    val piece = clean.substring(start, end).trim()
                    if (piece.length >= 20) {
                        result += pageNum to piece
                    }
                    if (end >= clean.length) break
                    start = (end - overlap).coerceAtLeast(start + 1)
                }
            }
            return result
        }

        fun normalizeSearchText(text: String): String {
            return PersianNumberFormatter.toEnglishDigits(text)
                .lowercase()
                .replace("ي", "ی")
                .replace("ك", "ک")
                .replace("ة", "ه")
                .replace("\u200c", " ")
                .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        fun tokenizeForSearch(text: String): List<String> {
            return normalizeSearchText(text)
                .split(" ")
                .map { it.trim() }
                .filter { it.length >= 2 && it !in STOP_WORDS }
        }
    }
}
