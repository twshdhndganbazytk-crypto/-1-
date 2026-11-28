package com.example.feature.assistant

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ai.AiEngineSource
import com.example.core.ai.LocalModelStatus
import com.example.core.ai.ResponseLengthPreset
import com.example.core.ai.TemperaturePreset
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.AiConversationMessageEntity
import com.example.core.database.FinancialType
import com.example.core.design.DarkBlue
import com.example.core.design.DeepNavy
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.TechnicalMonoStyle
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    state: AssistantUiState,
    viewModel: AssistantViewModel,
    onOpenModelManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showConversationsDialog by remember { mutableStateOf(false) }
    var showDocsDialog by remember { mutableStateOf(false) }

    val offlineSpeechAvailable = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        } else {
            false
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                inputText = spoken
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importKnowledgeDocument(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshModelStatus()
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(state.messages.size, state.isProcessing, state.streamingReplyText.length) {
        val targetIndex = if (state.isProcessing) {
            state.messages.size
        } else {
            (state.messages.size - 1).coerceAtLeast(0)
        }
        if (state.messages.isNotEmpty() || state.isProcessing) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    val starterPrompts = listOf(
        "چرا آسمان آبی است؟",
        "مفهوم مشتق را با مثال توضیح بده",
        "یک برنامه ساده Kotlin برای مدیریت کارها بنویس",
        "۲۰۰ هزار تومان ناهار خرج کردم"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                // Header with Model Status Pill & Quick Tools
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = TurquoiseAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "دستیار هوشمند",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val availableStatus = state.modelStatus as? LocalModelStatus.Available
                                    val dotColor = when {
                                        availableStatus?.isLoadedInMemory == true -> IncomeEmerald
                                        availableStatus != null -> GoldAccent
                                        else -> TurquoiseAccent
                                    }
                                    val statusLabel = when {
                                        availableStatus?.isLoadedInMemory == true ->
                                            "مدل فعال: ${availableStatus.modelName} (${availableStatus.activeBackendLabel ?: "CPU"})"
                                        availableStatus != null ->
                                            "مدل نصب‌شده: ${availableStatus.modelName} • آماده بارگذاری"
                                        else ->
                                            "مدل زبانی آفلاین نصب نشده • مدیریت مدل"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onOpenModelManager)
                                            .padding(vertical = 2.dp)
                                            .testTag("ai_model_status_pill")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showDocsDialog = true },
                                    modifier = Modifier.testTag("ai_docs_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Description,
                                        contentDescription = "اسناد و دانش محلی",
                                        tint = if (state.knowledgeDocuments.isNotEmpty()) IncomeEmerald else TurquoiseAccent
                                    )
                                }
                                IconButton(
                                    onClick = { showConversationsDialog = true },
                                    modifier = Modifier.testTag("ai_conversations_button")
                                ) {
                                    Icon(Icons.Filled.Forum, contentDescription = "لیست گفتگوها")
                                }
                                IconButton(
                                    onClick = { showSettingsDialog = true },
                                    modifier = Modifier.testTag("ai_privacy_settings")
                                ) {
                                    Icon(Icons.Filled.Tune, contentDescription = "تنظیمات پاسخ و حریم خصوصی", tint = TurquoiseAccent)
                                }
                                IconButton(
                                    onClick = { viewModel.createNewConversation() },
                                    modifier = Modifier.testTag("ai_new_conversation")
                                ) {
                                    Icon(Icons.Filled.AddComment, contentDescription = "گفتگوی جدید")
                                }
                                IconButton(
                                    onClick = { viewModel.clearCurrentConversation() },
                                    modifier = Modifier.testTag("ai_clear_conversation")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "پاک کردن گفتگوی فعلی")
                                }
                            }
                        }
                    }
                }

                // Messages List
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.messages.isEmpty() && !state.isProcessing) {
                        item {
                            ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "دستیار جامع و کاملاً آفلاین زندگی‌یار",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TurquoiseAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "می‌توانید سوالات علمی، ریاضی، برنامه‌نویسی، تاریخ، ترجمه، تحلیل متون یا امور مالی و برنامه‌ریزی روزانه خود را بپرسید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    starterPrompts.forEach { prompt ->
                                        AssistChip(
                                            onClick = { viewModel.sendMessage(prompt) },
                                            label = { Text(prompt, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                if (state.modelStatus !is LocalModelStatus.Available) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedButton(
                                        onClick = onOpenModelManager,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ai_empty_open_model_manager")
                                    ) {
                                        Icon(Icons.Filled.Memory, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("نصب یا مدیریت فایل مدل زبانی (.litertlm)")
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(state.messages, key = { _, msg -> "msg_${msg.id}" }) { index, msg ->
                        val isLastAssistant = !state.isProcessing &&
                            msg.sender == "ASSISTANT" &&
                            index == state.messages.lastIndex
                        ChatMessageBubble(
                            message = msg,
                            currencyUnit = state.currencyUnit,
                            canRegenerate = isLastAssistant,
                            viewModel = viewModel,
                            onCopyText = { textToCopy, label ->
                                clipboardManager.setText(AnnotatedString(textToCopy))
                                scope.launch { snackbarHostState.showSnackbar(label) }
                            },
                            onOpenModelManager = onOpenModelManager
                        )
                    }

                    if (state.isProcessing) {
                        item(key = "streaming_bubble") {
                            StreamingAssistantBubble(
                                partialText = state.streamingReplyText,
                                backendLabel = state.streamingBackendLabel,
                                citationTitles = state.streamingCitations.map { "${it.documentTitle} (ص ${it.pageNumber})" },
                                onCopyCode = { code ->
                                    clipboardManager.setText(AnnotatedString(code))
                                    scope.launch { snackbarHostState.showSnackbar("کد کپی شد.") }
                                }
                            )
                        }
                    }
                }

                // Composer Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (offlineSpeechAvailable) {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                                    }
                                    speechLauncher.launch(intent)
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("ورودی صوتی آفلاین روی این دستگاه فعال نیست.")
                                    }
                                }
                            },
                            modifier = Modifier.testTag("ai_mic_button")
                        ) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = "ورودی صوتی آفلاین",
                                tint = if (offlineSpeechAvailable) TurquoiseAccent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    "هر سوالی دارید بنویسید (علمی، کدنویسی، مالی، برنامه روزانه...)",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 4,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_message_input")
                        )

                        if (state.isProcessing) {
                            IconButton(
                                onClick = { viewModel.stopGeneration() },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ExpenseCoral)
                                    .testTag("ai_stop_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "توقف تولید پاسخ", tint = Color.White)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (inputText.isNotBlank()) {
                                        viewModel.sendMessage(inputText)
                                        inputText = ""
                                    }
                                },
                                enabled = inputText.isNotBlank(),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (inputText.isNotBlank()) TurquoiseAccent else MaterialTheme.colorScheme.surfaceVariant)
                                    .testTag("ai_send_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "ارسال پیام",
                                    tint = if (inputText.isNotBlank()) DeepNavy else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("تنظیمات پاسخ و دسترسی داده‌ها") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("طول پاسخ:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ResponseLengthPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.runtimeConfig.responseLength == preset,
                                onClick = { viewModel.setResponseLength(preset) },
                                label = { Text(preset.labelFa, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text("سبک پاسخ (Temperature):", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TemperaturePreset.entries.forEach { temp ->
                            FilterChip(
                                selected = state.runtimeConfig.temperaturePreset == temp,
                                onClick = { viewModel.setTemperaturePreset(temp) },
                                label = { Text(temp.labelFa, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text("حافظه پنجره گفتگو (Context):", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1024, 2048, 4096).forEach { ctx ->
                            FilterChip(
                                selected = state.runtimeConfig.contextSizeTokens == ctx,
                                onClick = { viewModel.setContextSizeTokens(ctx) },
                                label = { Text("${PersianNumberFormatter.toPersianDigits(ctx)} توکن", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("حریم خصوصی و منابع داده محلی:", style = MaterialTheme.typography.labelLarge)
                    PermissionToggleRow("جستجو در اسناد PDF/TXT واردشده", state.permissions.useKnowledgeDocuments) {
                        viewModel.setUseKnowledgeDocuments(it)
                    }
                    PermissionToggleRow("وظایف و برنامه روزانه", state.permissions.allowTasks) {
                        viewModel.togglePermission(tasks = it)
                    }
                    PermissionToggleRow("امور مالی و اقساط", state.permissions.allowFinance) {
                        viewModel.togglePermission(finance = it)
                    }
                    PermissionToggleRow("اهداف پس‌انداز", state.permissions.allowGoals) {
                        viewModel.togglePermission(goals = it)
                    }
                    PermissionToggleRow("عادت‌های روزانه", state.permissions.allowHabits) {
                        viewModel.togglePermission(habits = it)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("بستن") }
            }
        )
    }

    if (showConversationsDialog) {
        AlertDialog(
            onDismissRequest = { showConversationsDialog = false },
            title = { Text("تاریخچه گفتگوهای ایزوله") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "حافظه هر گفتگو کاملاً مستقل از گفتگوهای دیگر نگهداری می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.conversations.forEach { conv ->
                        val isSelected = conv.id == state.activeConversationId
                        Surface(
                            color = if (isSelected) TurquoiseAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectConversation(conv.id)
                                    showConversationsDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (conv.summaryText.isNotBlank()) {
                                        Text(
                                            text = "دارای خلاصه حافظه فشرده",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IncomeEmerald
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.deleteConversation(conv.id) },
                                    modifier = Modifier.testTag("ai_delete_conv_${conv.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف گفتگو", tint = ExpenseCoral)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createNewConversation()
                    showConversationsDialog = false
                }) { Text("گفتگوی جدید") }
            },
            dismissButton = {
                TextButton(onClick = { showConversationsDialog = false }) { Text("بستن") }
            }
        )
    }

    if (showDocsDialog) {
        AlertDialog(
            onDismissRequest = { showDocsDialog = false },
            title = { Text("دانش اسناد محلی (PDF و TXT)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "فایل‌های PDF یا متنی خود را بدون نیاز به اینترنت وارد کنید تا دستیار بر اساس متن دقیق آن‌ها پاسخ دهد و منبع را ذکر کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.isImportingDocument) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = { docPickerLauncher.launch(arrayOf("application/pdf", "text/plain")) },
                        enabled = !state.isImportingDocument,
                        colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_import_document_button")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("افزودن فایل PDF یا TXT")
                    }

                    if (state.knowledgeDocuments.isEmpty()) {
                        Text(
                            "هنوز سندی وارد نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        HorizontalDivider()
                        state.knowledgeDocuments.forEach { doc ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(doc.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    val sizeKb = (doc.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                    Text(
                                        "${doc.docType} • ${PersianNumberFormatter.toPersianDigits(doc.chunkCount)} بخش • ${PersianNumberFormatter.toPersianDigits(sizeKb)} KB",
                                        style = TechnicalMonoStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteKnowledgeDocument(doc.id) },
                                    modifier = Modifier.testTag("ai_delete_doc_${doc.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف سند", tint = ExpenseCoral)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDocsDialog = false }) { Text("بستن") }
            }
        )
    }
}

@Composable
private fun PermissionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StreamingAssistantBubble(
    partialText: String,
    backendLabel: String,
    citationTitles: List<String>,
    onCopyCode: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IncomeEmerald)
                    Text(
                        text = if (backendLabel.isNotBlank()) "در حال تولید پاسخ ($backendLabel)..." else "در حال پردازش محلی...",
                        style = MaterialTheme.typography.labelSmall,
                        color = IncomeEmerald
                    )
                }
                if (citationTitles.isNotEmpty()) {
                    Text(
                        text = "منابع مرتبط: ${citationTitles.joinToString(" • ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TurquoiseAccent
                    )
                }
                if (partialText.isNotBlank()) {
                    RichMessageContent(
                        text = "$partialText ▍",
                        isUser = false,
                        onCopyCode = onCopyCode
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageBubble(
    message: AiConversationMessageEntity,
    currencyUnit: com.example.core.common.CurrencyUnit,
    canRegenerate: Boolean,
    viewModel: AssistantViewModel,
    onCopyText: (String, String) -> Unit,
    onOpenModelManager: () -> Unit
) {
    val isUser = message.sender == "USER"
    val payload = remember(message.actionPayloadJson) { viewModel.parsePayload(message.actionPayloadJson) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            color = if (isUser) DarkBlue else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 4.dp else 18.dp,
                bottomEnd = if (isUser) 18.dp else 4.dp
            ),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isUser) {
                    val src = AiEngineSource.entries.find { it.name == message.engineSource } ?: AiEngineSource.DETERMINISTIC
                    val sourceColor = when (src) {
                        AiEngineSource.LOCAL_LLM -> IncomeEmerald
                        AiEngineSource.DOCUMENT_RAG -> GoldAccent
                        AiEngineSource.DETERMINISTIC -> TurquoiseAccent
                    }
                    Text(
                        text = src.labelFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = sourceColor
                    )
                }

                SelectionContainer {
                    RichMessageContent(
                        text = message.content,
                        isUser = isUser,
                        onCopyCode = { code -> onCopyText(code, "کد کپی شد.") }
                    )
                }

                if (!isUser && payload != null && payload.citations.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        payload.citations.forEach { cit ->
                            Surface(
                                color = GoldAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${cit.documentTitle} (ص ${PersianNumberFormatter.toPersianDigits(cit.pageNumber)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (payload != null && payload.actionType != "NONE") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            payload.transaction?.let { tx ->
                                val typeLabel = if (tx.financialType == FinancialType.INCOME) "درآمد" else "هزینه"
                                Text("خلاصه $typeLabel:", style = MaterialTheme.typography.labelLarge)
                                Text("مبلغ: ${PersianNumberFormatter.formatMoney(tx.amountRial, currencyUnit)}", style = MaterialTheme.typography.bodySmall)
                                Text("دسته: ${tx.categoryTitleFa} • ${JalaliCalendar.epochDayToJalali(tx.epochDay).formatLong()}", style = MaterialTheme.typography.bodySmall)
                            }
                            payload.schedule?.let { sched ->
                                Text(
                                    "تعداد کارهای پیشنهادی: ${PersianNumberFormatter.toPersianDigits(sched.proposedTasks.size)}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (message.isActionApplied) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = IncomeEmerald, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("با موفقیت ثبت شد", style = MaterialTheme.typography.labelMedium, color = IncomeEmerald)
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.approveActionInMessage(message) },
                                    colors = ButtonDefaults.buttonColors(containerColor = IncomeEmerald, contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_approve_action_${message.id}")
                                ) {
                                    Text(
                                        if (payload.actionType == "TRANSACTION_PREVIEW") "تأیید و ثبت تراکنش" else "تأیید و ثبت برنامه"
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isUser) {
                    if (message.engineSource == AiEngineSource.DETERMINISTIC.name &&
                        message.content.contains("مدل زبانی آفلاین")
                    ) {
                        OutlinedButton(
                            onClick = onOpenModelManager,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_msg_open_model_manager_${message.id}")
                        ) {
                            Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مدیریت و وارد کردن مدل آفلاین")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onCopyText(message.content, "پاسخ در حافظه کپی شد.") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("ai_copy_message_${message.id}")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("کپی", style = MaterialTheme.typography.labelSmall)
                        }

                        if (canRegenerate) {
                            TextButton(
                                onClick = { viewModel.regenerateLastResponse() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("ai_regenerate_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تولید مجدد", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface MessageSegment {
    data class Prose(val text: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

private fun parseMessageSegments(raw: String): List<MessageSegment> {
    val segments = mutableListOf<MessageSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val prose = raw.substring(lastIndex, match.range.first).trim()
            if (prose.isNotEmpty()) segments += MessageSegment.Prose(prose)
        }
        val lang = match.groupValues[1].trim().ifBlank { "code" }
        val code = match.groupValues[2].trimEnd()
        segments += MessageSegment.CodeBlock(lang, code)
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val tail = raw.substring(lastIndex).trim()
        if (tail.isNotEmpty()) segments += MessageSegment.Prose(tail)
    }
    if (segments.isEmpty() && raw.isNotBlank()) {
        segments += MessageSegment.Prose(raw)
    }
    return segments
}

@Composable
private fun RichMessageContent(
    text: String,
    isUser: Boolean,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(text) { parseMessageSegments(text) }
    val textColor = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEach { segment ->
            when (segment) {
                is MessageSegment.Prose -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        segment.text.lines().forEach { line ->
                            val trimmed = line.trimEnd()
                            when {
                                trimmed.startsWith("### ") -> Text(
                                    text = trimmed.removePrefix("### "),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                                trimmed.startsWith("## ") -> Text(
                                    text = trimmed.removePrefix("## "),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                                trimmed.startsWith("# ") -> Text(
                                    text = trimmed.removePrefix("# "),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Text(
                                    text = "• ${trimmed.drop(2)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor
                                )
                                trimmed.isNotBlank() -> Text(
                                    text = trimmed,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor
                                )
                            }
                        }
                    }
                }
                is MessageSegment.CodeBlock -> {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Surface(
                            color = Color(0xFF0E1726),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = segment.language.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TurquoiseAccent
                                    )
                                    TextButton(
                                        onClick = { onCopyCode(segment.code) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("کپی کد", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = segment.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFFE6EDF3),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
