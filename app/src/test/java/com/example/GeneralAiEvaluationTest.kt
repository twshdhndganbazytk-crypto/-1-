package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.AiChatContextPermissions
import com.example.core.ai.AiEngineSource
import com.example.core.ai.AndroidLocalDocumentKnowledgeEngine
import com.example.core.ai.ConversationContextManager
import com.example.core.ai.DeterministicLocalFinancialAnalysisEngine
import com.example.core.ai.DeterministicLocalPlanningEngine
import com.example.core.ai.DeterministicLocalRecommendationEngine
import com.example.core.ai.LiteRtLmLanguageModelEngine
import com.example.core.ai.LocalAiCoordinator
import com.example.core.ai.LocalModelStatus
import com.example.core.common.CurrencyUnit
import com.example.core.database.AiChatRepository
import com.example.core.database.AiConversationMessageEntity
import com.example.core.database.DatabaseSeeder
import com.example.core.database.FinanceRepository
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.KnowledgeRepository
import com.example.core.database.PlannerRepository
import com.example.core.database.ZendegiYarDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeneralAiEvaluationTest {

    private lateinit var context: Context
    private lateinit var db: ZendegiYarDatabase
    private lateinit var llmEngine: LiteRtLmLanguageModelEngine
    private lateinit var knowledgeRepo: KnowledgeRepository
    private lateinit var knowledgeEngine: AndroidLocalDocumentKnowledgeEngine
    private lateinit var chatRepo: AiChatRepository
    private lateinit var coordinator: LocalAiCoordinator

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = ZendegiYarDatabase.buildInMemory(context)
        DatabaseSeeder.ensureDefaults(db)

        val plannerRepo = PlannerRepository(db)
        val financeRepo = FinanceRepository(db)
        val goalsRepo = GoalsAndHabitsRepository(db)
        knowledgeRepo = KnowledgeRepository(db)
        chatRepo = AiChatRepository(db)
        llmEngine = LiteRtLmLanguageModelEngine(context)
        knowledgeEngine = AndroidLocalDocumentKnowledgeEngine(context, knowledgeRepo)

        coordinator = LocalAiCoordinator(
            languageModelEngine = llmEngine,
            documentKnowledgeEngine = knowledgeEngine,
            planningEngine = DeterministicLocalPlanningEngine(),
            financialAnalysisEngine = DeterministicLocalFinancialAnalysisEngine(),
            recommendationEngine = DeterministicLocalRecommendationEngine(),
            plannerRepository = plannerRepo,
            financeRepository = financeRepo,
            goalsAndHabitsRepository = goalsRepo,
            aiChatRepository = chatRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `30 general-purpose persian questions bypass personal-action hijacking and report honest unavailability without fake answers`() = runBlocking {
        val thirtyGeneralPrompts = listOf(
            // 10 mandatory prompt questions
            "چرا آسمان آبی است؟",
            "مفهوم مشتق را با مثال ساده توضیح بده.",
            "تاریخچه مختصر دوره صفویه را بنویس.",
            "یک ایمیل رسمی برای درخواست همکاری بنویس.",
            "این متن را به انگلیسی ترجمه کن: مدیریت زمان کلید موفقیت است.",
            "یک برنامه ساده Kotlin برای مدیریت کارها بنویس.",
            "تفاوت درآمد، سود و جریان نقدی چیست؟",
            "برای یادگیری زبان انگلیسی برنامه ۳۰ روزه بساز.",
            "چگونه تمرکز خود را افزایش دهم؟",
            "۵ ایده برای یک کسب‌وکار کوچک در ایران پیشنهاد بده.",
            // 20 additional diverse open-ended questions
            "فیزیک کوانتوم را به زبان ساده توضیح بده.",
            "چرا زلزله اتفاق می‌افتد؟",
            "تفاوت بین RAM و حافظه SSD چیست؟",
            "انتگرال نامعین چه کاربردی در مهندسی دارد؟",
            "قانون دوم ترمودینامیک را شرح بده.",
            "چگونه یک رزومه حرفه‌ای برای برنامه‌نویسی اندروید بنویسیم؟",
            "متن زیر را خلاصه کن: هوش مصنوعی محلی حریم خصوصی کاربر را حفظ می‌کند.",
            "فرق بین Coroutine و Thread در کاتلین چیست؟",
            "مقایسه بین معماری MVVM و Clean Architecture در اندروید.",
            "یک الگوریتم مرتب‌سازی سریع به زبان Python بنویس.",
            "تفاوت قراردادهای ساعتی و پروژه‌ای در فریلنسری چیست؟",
            "۵ کتاب مهم درباره عادت‌سازی و بهره‌وری معرفی کن.",
            "تورم چگونه بر قدرت خرید خانوار اثر می‌گذارد؟",
            "علت سقوط سلسله ساسانی چه بود؟",
            "تفاوت پروتکل HTTP و HTTPS را توضیح بده.",
            "چگونه می‌توان استرس شغلی را مدیریت کرد؟",
            "مفاهیم پایه حسابداری دوطرفه چیست؟",
            "جمله زیر را به فارسی روان ترجمه کن: Practice makes permanent.",
            "چرا برگ درختان در پاییز تغییر رنگ می‌دهند؟",
            "یک متن دعوت‌نامه رسمی برای جلسه هم‌اندیشی بنویس."
        )

        assertEquals(30, thirtyGeneralPrompts.size)
        val perms = AiChatContextPermissions()

        thirtyGeneralPrompts.forEach { prompt ->
            val resp = coordinator.processUserMessage(
                userMessage = prompt,
                history = emptyList(),
                permissions = perms,
                currency = CurrencyUnit.TOMAN,
                configuredModelPath = ""
            )
            assertNull("General question should NOT trigger personal transaction/schedule action: $prompt", resp.actionPayload)
            assertEquals("Without installed .litertlm file, must honestly report deterministic unavailability", AiEngineSource.DETERMINISTIC, resp.engineSource)
            assertTrue("Must set requiresModelSetup=true for unanswerable general query: $prompt", resp.requiresModelSetup)
            assertTrue("Must explain .litertlm model setup requirement: $prompt", resp.textFa.contains(".litertlm") || resp.textFa.contains("مدل زبانی"))
        }
    }

    @Test
    fun `litertlm engine exposes 5 evaluated candidate models and rejects invalid gguf or html model files`() = runBlocking {
        val candidates = llmEngine.getCandidateModels()
        assertEquals(5, candidates.size)
        assertTrue(candidates.any { it.name.contains("Qwen2.5-1.5B", ignoreCase = true) })
        assertTrue(candidates.any { it.name.contains("Gemma-4-E2B", ignoreCase = true) })
        assertTrue(candidates.any { it.name.contains("Qwen3-4B", ignoreCase = true) })
        assertTrue(candidates.all { it.formatRequirement == ".litertlm" })

        val tempDir = File(context.cacheDir, "model_validation_test").apply { mkdirs() }
        try {
            val ggufByExt = File(tempDir, "model.gguf").apply { writeText("GGUF_DUMMY") }
            assertTrue(LiteRtLmLanguageModelEngine.validateModelFileFormat(ggufByExt).isFailure)

            val ggufByMagic = File(tempDir, "disguised.litertlm").apply { writeBytes("GGUF\u0003\u0000\u0000\u0000".toByteArray()) }
            val ggufResult = LiteRtLmLanguageModelEngine.validateModelFileFormat(ggufByMagic)
            assertTrue(ggufResult.isFailure)
            assertTrue(ggufResult.exceptionOrNull()?.message?.contains("GGUF") == true)

            val htmlFile = File(tempDir, "broken.litertlm").apply { writeText("<!DOCTYPE html><html>404</html>") }
            assertTrue(LiteRtLmLanguageModelEngine.validateModelFileFormat(htmlFile).isFailure)

            val missingLoad = llmEngine.loadModel(File(tempDir, "nonexistent.litertlm").absolutePath)
            assertTrue(missingLoad.isFailure)
            assertTrue(llmEngine.inspectModelStatus("") is LocalModelStatus.Unavailable)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `conversation context manager enforces strict conversation isolation and extractive overflow summary`() = runBlocking {
        val conv1 = chatRepo.createConversation("فیزیک")
        val conv2 = chatRepo.createConversation("آشپزی")

        val conv1Messages = (1L..20L).map { idx ->
            AiConversationMessageEntity(
                id = idx,
                conversationId = conv1,
                sender = if (idx % 2L == 1L) "USER" else "ASSISTANT",
                content = "پرسش و توضیح طولانی شماره $idx درباره مکانیک کوانتومی و معادله شرودینگر و اصل عدم قطعیت هایزنبرگ " + "متن ".repeat(25),
                createdAtMillis = 1000L + idx
            )
        }
        val conv2Message = AiConversationMessageEntity(
            id = 99L,
            conversationId = conv2,
            sender = "USER",
            content = "طرز تهیه قورمه‌سبزی با سبزی تازه",
            createdAtMillis = 9999L
        )

        val window = ConversationContextManager.prepareContextWindow(
            activeConversationId = conv1,
            existingSummary = "",
            summarizedUpToMessageId = 0L,
            allMessagesInConversation = conv1Messages + conv2Message,
            currentUserPrompt = "ادامه بده",
            contextSizeTokens = 1024,
            reservedResponseTokens = 256,
            systemInstructionTokens = 180
        )

        assertFalse("Conversation 2 message must NEVER leak into Conversation 1 context", window.includedRecentMessages.any { it.conversationId == conv2 })
        assertFalse("Summary must NEVER include Conversation 2 content", window.conversationSummary.contains("قورمه‌سبزی"))
        assertNotNull("Overflowed turns must trigger local extractive summary", window.updatedSummaryText)
        assertTrue(window.conversationSummary.contains("موضوع کاربر"))
        assertTrue(window.includedRecentMessages.size < conv1Messages.size)
    }

    @Test
    fun `local document knowledge engine indexes txt file, retrieves relevant persian passage, and grounds coordinator response`() = runBlocking {
        val sampleDoc = File(context.cacheDir, "company_handbook.txt").apply {
            writeText(
                """
                آیین‌نامه دورکاری و مرخصی شرکت آفتاب
                کارمندان تمام‌وقت مجاز به استفاده از حداکثر سه روز دورکاری در هر هفته هستند.
                درخواست مرخصی استحقاقی باید حداقل چهل و هشت ساعت قبل از تاریخ شروع در سامانه داخلی ثبت شود.
                ساعت هسته حضور آنلاین بین ده صبح تا چهار بعدازظهر تعریف شده است.
                """.trimIndent(),
                Charsets.UTF_8
            )
        }

        try {
            val importResult = knowledgeEngine.importDocumentFromUri(Uri.fromFile(sampleDoc))
            assertTrue("TXT document import should succeed", importResult.isSuccess)
            val savedDoc = importResult.getOrThrow()
            assertEquals("TXT", savedDoc.docType)
            assertTrue(savedDoc.chunkCount >= 1)

            val hits = knowledgeEngine.searchRelevantPassages("حداکثر روز دورکاری و ساعت هسته چیست؟", maxResults = 2)
            assertTrue("BM25 retrieval should match relevant passage", hits.isNotEmpty())
            assertTrue(hits.first().content.contains("سه روز دورکاری"))

            // When no LLM is installed, LocalAiCoordinator honestly answers with direct RAG excerpts + citations
            val ragResponse = coordinator.processUserMessage(
                userMessage = "شرایط دورکاری و ساعت هسته شرکت چیست؟",
                history = emptyList(),
                permissions = AiChatContextPermissions(useKnowledgeDocuments = true),
                currency = CurrencyUnit.TOMAN,
                configuredModelPath = ""
            )
            assertEquals(AiEngineSource.DOCUMENT_RAG, ragResponse.engineSource)
            assertTrue(ragResponse.citations.isNotEmpty())
            assertTrue(ragResponse.textFa.contains("سه روز دورکاری"))
        } finally {
            sampleDoc.delete()
        }
    }
}
