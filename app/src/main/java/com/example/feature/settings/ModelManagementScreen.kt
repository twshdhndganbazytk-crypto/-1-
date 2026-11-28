package com.example.feature.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ai.InferenceBackendPreference
import com.example.core.ai.LocalModelStatus
import com.example.core.ai.ResponseLengthPreset
import com.example.core.ai.TemperaturePreset
import com.example.core.common.PersianNumberFormatter
import com.example.core.design.DeepNavy
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.TechnicalMonoStyle
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModelManagementScreen(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    val snackbarHostState = remember { SnackbarHostState() }
    var showGuideDialog by remember { mutableStateOf(false) }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importLocalAiModel(it) }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("مدیریت مدل هوش مصنوعی آفلاین") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("model_mgr_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isBusy || state.runtimeTelemetry.isLoading) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }

                // 1. Active Model Status & Lifecycle Card
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = TurquoiseAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("موتور اجرایی LiteRT-LM (۱۰۰٪ آفلاین)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        when (val status = state.modelStatus) {
                            is LocalModelStatus.Available -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (status.isLoadedInMemory) Icons.Filled.CheckCircle else Icons.Filled.Memory,
                                        contentDescription = null,
                                        tint = if (status.isLoadedInMemory) IncomeEmerald else GoldAccent
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (status.isLoadedInMemory) {
                                            "بارگذاری‌شده در حافظه (${status.activeBackendLabel ?: "CPU"})"
                                        } else {
                                            "نصب‌شده روی حافظه (آماده بارگذاری)"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (status.isLoadedInMemory) IncomeEmerald else GoldAccent
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("نام فایل: ${status.modelName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "فرمت: ${status.formatLabel} • حجم: ${PersianNumberFormatter.toPersianDigits(status.fileSizeMb)} MB • رم تخمینی: ~${PersianNumberFormatter.toPersianDigits(status.estimatedRamMb)} MB",
                                    style = TechnicalMonoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (status.lastInferenceTimeMs != null) {
                                    val tps = status.lastTokensPerSecond?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "-"
                                    Text(
                                        "عملکرد: Load=${status.lastLoadTimeMs}ms | Gen=${status.lastInferenceTimeMs}ms | $tps tok/s | ΔRAM=${status.lastMemoryDeltaMb}MB",
                                        style = TechnicalMonoStyle,
                                        color = TurquoiseAccent
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (status.isLoadedInMemory) {
                                        OutlinedButton(
                                            onClick = { viewModel.unloadLocalAiModel() },
                                            enabled = !state.isBusy,
                                            modifier = Modifier.weight(1f).testTag("model_mgr_unload")
                                        ) {
                                            Icon(Icons.Filled.StopCircle, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("تخلیه از رم")
                                        }
                                    } else {
                                        Button(
                                            onClick = { viewModel.loadLocalAiModel() },
                                            enabled = !state.isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = IncomeEmerald, contentColor = Color.White),
                                            modifier = Modifier.weight(1f).testTag("model_mgr_load")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("بارگذاری مدل")
                                        }
                                    }
                                    Button(
                                        onClick = { viewModel.runLocalModelBenchmark() },
                                        enabled = !state.isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                                        modifier = Modifier.weight(1f).testTag("settings_benchmark_llm")
                                    ) {
                                        Icon(Icons.Filled.Speed, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("تست و بنچمارک")
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                                        enabled = !state.isBusy,
                                        modifier = Modifier.weight(1f).testTag("settings_import_llm")
                                    ) {
                                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("جایگزینی مدل")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.removeLocalAiModel() },
                                        enabled = !state.isBusy,
                                        modifier = Modifier.weight(1f).testTag("model_mgr_delete")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, tint = ExpenseCoral)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("حذف مدل", color = ExpenseCoral)
                                    }
                                }
                            }
                            is LocalModelStatus.Unavailable -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = GoldAccent)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("مدل زبانی عمومی نصب نشده است", style = MaterialTheme.typography.labelLarge, color = GoldAccent)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(status.reasonFa, style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                                    enabled = !state.isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                                    modifier = Modifier.fillMaxWidth().testTag("settings_import_llm")
                                ) {
                                    Icon(Icons.Filled.FileOpen, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("وارد کردن فایل مدل (.litertlm) از حافظه")
                                }
                            }
                            null -> Unit
                        }

                        state.runtimeTelemetry.lastErrorFa?.let { err ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("پیام موتور: $err", style = MaterialTheme.typography.bodySmall, color = ExpenseCoral)
                        }

                        state.benchmarkResult?.let { bench ->
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))
                            if (bench.success) {
                                val tpsStr = String.format(java.util.Locale.US, "%.1f", bench.tokensPerSecond)
                                Text(
                                    "نتیجه تست واقعی (${bench.backendUsed}): بارگذاری ${bench.loadTimeMs}ms • تولید ${bench.inferenceTimeMs}ms ($tpsStr tok/s) • مصرف رم ${bench.memoryDeltaMb}MB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IncomeEmerald
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("نمونه پاسخ مدل: ${bench.outputPreview}", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("تست ناموفق: ${bench.errorReasonFa}", style = MaterialTheme.typography.bodySmall, color = ExpenseCoral)
                            }
                        }
                    }
                }

                // 2. Device Hardware & Memory Telemetry
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("وضعیت سخت‌افزار و حافظه دستگاه", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        val t = state.runtimeTelemetry
                        val abis = Build.SUPPORTED_ABIS?.joinToString().orEmpty()
                        Text(
                            "رم کل: ${t.deviceTotalRamMb} MB • رم آزاد: ${t.deviceAvailableRamMb} MB • Heap بومی: ${t.nativeHeapAllocatedMb} MB",
                            style = TechnicalMonoStyle
                        )
                        Text("معماری پردازنده: $abis", style = TechnicalMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // 3. Runtime Inference Settings
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("تنظیمات اجرای مدل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))

                        Text("شتاب‌دهنده پردازش:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InferenceBackendPreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = state.prefs.aiBackendPreference == pref.name,
                                    onClick = { viewModel.setAiBackendPreference(pref) },
                                    label = { Text(pref.labelFa, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("ظرفیت پنجره گفتگو (Context Window):", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1024, 2048, 4096).forEach { ctx ->
                                FilterChip(
                                    selected = state.prefs.aiContextSizeTokens == ctx,
                                    onClick = { viewModel.setAiContextSizeTokens(ctx) },
                                    label = { Text("${PersianNumberFormatter.toPersianDigits(ctx)} توکن") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("طول پاسخ پیش‌فرض:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResponseLengthPreset.entries.forEach { len ->
                                FilterChip(
                                    selected = state.prefs.aiMaxResponseLength == len.name,
                                    onClick = { viewModel.setAiMaxResponseLength(len) },
                                    label = { Text(len.labelFa) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("سبک و دقت پاسخ (Temperature):", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TemperaturePreset.entries.forEach { temp ->
                                FilterChip(
                                    selected = state.prefs.aiTemperaturePreset == temp.name,
                                    onClick = { viewModel.setAiTemperaturePreset(temp) },
                                    label = { Text(temp.labelFa, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // 4. Offline Obtaining & Format Note
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("راهنمای دریافت فایل مدل (آفلاین)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "• برای حفظ امنیت، حریم خصوصی و سبک ماندن نصاب، مدل درون برنامه دانلود نمی‌شود.\n" +
                                "• تنها فرمت‌های رسمی LiteRT-LM (.litertlm) پشتیبانی می‌شوند (فایل‌های .gguf به‌صورت مستقیم قابل اجرا نیستند).\n" +
                                "• فایل مدل را از مخزن رسمی litert-community روی سیستم یا مرورگر دریافت کرده و با دکمه بالا انتخاب کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 5. Evaluated General-Purpose Model Comparison
                item {
                    Text(
                        "مقایسه مدل‌های ارزیابی‌شده برای فارسی و دانش عمومی",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(state.candidateModels, key = { it.id }) { spec ->
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(spec.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(spec.license, style = MaterialTheme.typography.labelSmall, color = TurquoiseAccent)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "حجم: ~${spec.approximateSizeMb}MB • رم لازم: ${spec.minDeviceRamMb}MB+ • کانتکست: ${spec.contextWindowTokens} • فرمت: ${spec.formatRequirement}",
                            style = TechnicalMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("فارسی: ${spec.persianScore} | استدلال: ${spec.reasoningScore}", style = MaterialTheme.typography.labelMedium, color = IncomeEmerald)
                        Text(spec.persianQualityNote, style = MaterialTheme.typography.bodySmall)
                        if (spec.recommendedSourceFa.isNotBlank()) {
                            Text("منبع: ${spec.recommendedSourceFa}", style = TechnicalMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
