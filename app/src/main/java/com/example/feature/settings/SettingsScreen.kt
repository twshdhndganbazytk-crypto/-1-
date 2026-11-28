package com.example.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.ai.LocalModelStatus
import com.example.core.common.CurrencyUnit
import com.example.core.common.PersianNumberFormatter
import com.example.core.design.DeepNavy
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.ThemeMode
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard
import com.example.core.reminders.NotificationHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenModelManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showExportPassDialog by remember { mutableStateOf(false) }
    var showImportPassDialog by remember { mutableStateOf(false) }
    var pendingPassphrase by remember { mutableStateOf("") }
    var showWipeDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshModelStatus()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && pendingPassphrase.length >= 4) {
            viewModel.exportEncryptedBackupToUri(context, uri, pendingPassphrase)
            pendingPassphrase = ""
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingPassphrase.length >= 4) {
            viewModel.importEncryptedBackupFromUri(context, uri, pendingPassphrase)
            pendingPassphrase = ""
        }
    }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importLocalAiModel(it) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val biometricSupported = remember(context) {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    }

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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isBusy) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }

                // 1. User Profile Card
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = TurquoiseAccent)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(state.profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(state.profile.roleLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            OutlinedButton(onClick = { showProfileDialog = true }) {
                                Text("ویرایش پروفایل")
                            }
                        }
                    }
                }

                // 2. Appearance, Language & Currency
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("ظاهر، زبان و واحد پول", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("تم برنامه", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.prefs.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(mode.labelFa) },
                                    modifier = Modifier.testTag("theme_${mode.name}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("واحد پول", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CurrencyUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = state.prefs.currencyUnit == unit,
                                    onClick = { viewModel.setCurrencyUnit(unit) },
                                    label = { Text(unit.labelFa) },
                                    modifier = Modifier.testTag("currency_${unit.name}")
                                )
                            }
                        }
                    }
                }

                // 3. Notifications & Security
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = GoldAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("اعلان‌ها و امنیت محلی", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("اعلان‌های یادآوری محلی", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = state.prefs.notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasNotificationPermission(context)) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setNotificationsEnabled(enabled)
                                    }
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("قفل پین (PIN)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (state.prefs.pinEnabled) "فعال (هش‌شده با PBKDF2)" else "غیرفعال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (state.prefs.pinEnabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { showPinDialog = true }) { Text("تغییر") }
                                    TextButton(onClick = { viewModel.disablePin() }) { Text("حذف", color = ExpenseCoral) }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier.testTag("settings_enable_pin")
                                ) {
                                    Text("تنظیم پین")
                                }
                            }
                        }
                        if (state.prefs.pinEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ورود با اثر انگشت / بیومتریک", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.prefs.biometricEnabled,
                                    enabled = biometricSupported,
                                    onCheckedChange = { viewModel.setBiometricEnabled(it) }
                                )
                            }
                        }
                    }
                }

                // 4. Encrypted Backup & Restore
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = TurquoiseAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("پشتیبان‌گیری رمزنگاری‌شده آفلاین", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "پشتیبان با الگوریتم AES-256-GCM و کلید PBKDF2 روی حافظه دستگاه شما ذخیره می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showExportPassDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                                modifier = Modifier.weight(1f).testTag("settings_export_backup")
                            ) {
                                Text("خروجی پشتیبان")
                            }
                            OutlinedButton(
                                onClick = { showImportPassDialog = true },
                                modifier = Modifier.weight(1f).testTag("settings_import_backup")
                            ) {
                                Text("بازیابی فایل")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("پشتیبان خودکار روزانه در حافظه امن برنامه", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = state.prefs.autoBackupEnabled,
                                onCheckedChange = { viewModel.setAutoBackupEnabled(it) }
                            )
                        }
                    }
                }

                // 5. Local AI Model (LiteRT-LM Management Entry)
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = TurquoiseAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مدیریت مدل هوش مصنوعی آفلاین", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        when (val status = state.modelStatus) {
                            is LocalModelStatus.Available -> {
                                val memTag = if (status.isLoadedInMemory) {
                                    "بارگذاری‌شده (${status.activeBackendLabel ?: "CPU"})"
                                } else {
                                    "نصب‌شده روی دستگاه"
                                }
                                Text(
                                    text = "مدل: ${status.modelName} (${PersianNumberFormatter.toPersianDigits(status.fileSizeMb)} مگابایت) • $memTag",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IncomeEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            is LocalModelStatus.Unavailable -> {
                                Text(
                                    text = "برای گفتگوی عمومی آفلاین، یک مدل سازگار LiteRT-LM (.litertlm) وارد کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            null -> Unit
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenModelManager,
                                colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                                modifier = Modifier.weight(1f).testTag("settings_open_model_manager")
                            ) {
                                Text("مدیریت مدل و بنچمارک")
                            }
                            OutlinedButton(
                                onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f).testTag("settings_import_llm")
                            ) {
                                Text("وارد کردن .litertlm")
                            }
                        }
                    }
                }

                // 6. Data Management, Privacy Policy & About
                item {
                    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showPrivacyDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Policy, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("حریم خصوصی")
                            }
                            OutlinedButton(
                                onClick = { showAboutDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Info, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("درباره برنامه")
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { showWipeDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("settings_wipe_all_data")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("پاک‌سازی کامل تمامی داده‌های شخصی")
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        EditProfileDialog(
            initialName = state.profile.displayName,
            initialRole = state.profile.roleLabel,
            onDismiss = { showProfileDialog = false },
            onSave = { name, role ->
                viewModel.updateProfile(name, role, state.profile.dailyAvailableMinutes)
                showProfileDialog = false
            }
        )
    }

    if (showPinDialog) {
        SetPinDialog(
            onDismiss = { showPinDialog = false },
            onConfirm = { pin ->
                viewModel.setPin(pin)
                showPinDialog = false
            }
        )
    }

    if (showExportPassDialog) {
        BackupPassphraseDialog(
            title = "رمز عبور فایل پشتیبان",
            subtitle = "یک رمز حداقل ۴ کاراکتری وارد کنید؛ بازیابی فایل فقط با همین رمز ممکن است.",
            onDismiss = { showExportPassDialog = false },
            onConfirm = { pass ->
                pendingPassphrase = pass
                showExportPassDialog = false
                exportBackupLauncher.launch("zendegiyar_backup.zybak")
            }
        )
    }

    if (showImportPassDialog) {
        BackupPassphraseDialog(
            title = "رمز فایل پشتیبان برای بازیابی",
            subtitle = "رمز عبوری که هنگام خروجی گرفتن فایل تعیین کرده‌اید را وارد کنید.",
            onDismiss = { showImportPassDialog = false },
            onConfirm = { pass ->
                pendingPassphrase = pass
                showImportPassDialog = false
                importBackupLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("هشدار پاک‌سازی کامل") },
            text = { Text("تمامی وظایف، تراکنش‌های مالی، بودجه‌ها، اهداف، عادت‌ها، یادآورها و گفتگوها به‌صورت دائمی حذف می‌شوند. آیا مطمئن هستید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllPersonalData(context)
                        showWipeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral, contentColor = Color.White)
                ) {
                    Text("بله، همه چیز پاک شود")
                }
            },
            dismissButton = { TextButton(onClick = { showWipeDialog = false }) { Text("انصراف") } }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("سیاست حریم خصوصی زندگییار AI") },
            text = {
                Text(
                    "۱. تمامی اطلاعات مالی، وظایف، عادت‌ها و گفتگوها منحصراً روی حافظه داخلی دستگاه شما (Room Database) ذخیره می‌شوند.\n" +
                        "۲. این برنامه بدون دسترسی اینترنت کار می‌کند و هیچ سروری برای جمع‌آوری یا ارسال اطلاعات وجود ندارد.\n" +
                        "۳. فایل‌های پشتیبان با رمزنگاری AES-256-GCM محافظت می‌شوند.\n" +
                        "۴. هیچ تبلیغاتی در برنامه نمایش داده نمی‌شود و داده‌ای با اشخاص ثالث به اشتراک گذاشته نمی‌شود."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("بستن") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("درباره زندگییار AI") },
            text = {
                Text(
                    "زندگییار AI (ZendegiYar AI) — نسخه ۱.۰.۰\n" +
                        "دستیار هوشمند مدیریت زندگی، زمان، اهداف، عادت‌ها و امور مالی.\n" +
                        "طراحی‌شده با معماری تمیز، پایگاه‌داده آفلاین Room و موتورهای تحلیل محلی برای انتشار در مایکت."
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("تأیید") } }
        )
    }
}

@Composable
private fun EditProfileDialog(
    initialName: String,
    initialRole: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var role by remember { mutableStateOf(initialRole) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش پروفایل") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("نام شما") }, singleLine = true)
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("نقش یا عنوان (مثلاً دانشجو، کارمند، فریلنسر)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(name, role) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیم رمز پین محلی") },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() }.take(8) },
                label = { Text("رمز ۴ تا ۸ رقمی") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(pin) }, enabled = pin.length >= 4) { Text("فعال‌سازی") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun BackupPassphraseDialog(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("رمز رمزنگاری (حداقل ۴ کاراکتر)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(pass) }, enabled = pass.length >= 4) { Text("ادامه") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
