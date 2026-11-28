package com.example.core.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.ZendegiYarApplication
import com.example.core.common.JalaliCalendar
import com.example.core.database.RecurrenceType
import com.example.core.database.ReminderCategory
import com.example.core.database.ReminderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object NotificationHelper {
    const val CHANNEL_REMINDERS = "zendegiyar_reminders_channel"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_REMINDERS,
                "یادآورها و زمان‌بندی‌ها",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "اعلان‌های محلی وظایف، اقساط، قبوض و عادت‌ها"
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun showReminderNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body.ifBlank { "زمان یادآوری شما فرا رسیده است." })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked by user
        }
    }
}

class ReminderScheduler(private val context: Context) {

    fun scheduleReminder(reminder: ReminderEntity) {
        if (!reminder.isEnabled) {
            cancelReminder(reminder.id)
            return
        }
        val triggerMillis = JalaliCalendar.epochDayAndMinuteToMillis(
            reminder.triggerEpochDay,
            reminder.triggerMinuteOfDay
        )
        if (triggerMillis <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(reminder.id)

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else true

            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun cancelReminder(reminderId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(reminderId))
    }

    fun ensurePeriodicWorkers(autoBackupEnabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        val reminderSyncWork = PeriodicWorkRequestBuilder<ReminderIntegrityWorker>(12, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            "zendegiyar_reminder_integrity",
            ExistingPeriodicWorkPolicy.KEEP,
            reminderSyncWork
        )
        if (autoBackupEnabled) {
            val backupWork = PeriodicWorkRequestBuilder<AutoLocalBackupWorker>(24, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                "zendegiyar_auto_local_backup",
                ExistingPeriodicWorkPolicy.UPDATE,
                backupWork
            )
        } else {
            wm.cancelUniqueWork("zendegiyar_auto_local_backup")
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } else true
    }

    private fun buildPendingIntent(reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? ZendegiYarApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app?.container ?: return@launch
                val prefs = container.preferencesDataStore.getSnapshot()
                val reminder = container.reminderRepository.getByIdSync(reminderId) ?: return@launch
                if (reminder.isEnabled && prefs.notificationsEnabled) {
                    val catLabel = ReminderCategory.entries.find { it.name == reminder.category }?.labelFa ?: "یادآور"
                    NotificationHelper.showReminderNotification(
                        context = context,
                        notificationId = reminder.id.toInt(),
                        title = "[$catLabel] ${reminder.title}",
                        body = reminder.message
                    )
                }

                // Reschedule recurring reminders or mark one-shot reminder as completed
                val recurrence = RecurrenceType.entries.find { it.name == reminder.recurrence } ?: RecurrenceType.NONE
                if (recurrence != RecurrenceType.NONE && reminder.isEnabled) {
                    val nextDay = when (recurrence) {
                        RecurrenceType.DAILY -> reminder.triggerEpochDay + 1L
                        RecurrenceType.WEEKLY -> reminder.triggerEpochDay + 7L
                        RecurrenceType.MONTHLY -> {
                            val j = JalaliCalendar.epochDayToJalali(reminder.triggerEpochDay)
                            val nextMonth = if (j.month == 12) 1 else j.month + 1
                            val nextYear = if (j.month == 12) j.year + 1 else j.year
                            val clampedDay = j.day.coerceAtMost(JalaliCalendar.jalaliMonthLength(nextYear, nextMonth))
                            JalaliCalendar.jalaliToEpochDay(nextYear, nextMonth, clampedDay)
                        }
                        RecurrenceType.NONE -> reminder.triggerEpochDay
                    }
                    val updated = reminder.copy(triggerEpochDay = nextDay)
                    container.reminderRepository.update(updated)
                    container.reminderScheduler.scheduleReminder(updated)
                } else if (recurrence == RecurrenceType.NONE && reminder.isEnabled) {
                    container.reminderRepository.update(reminder.copy(isEnabled = false))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            intent.action != Intent.ACTION_TIME_CHANGED &&
            intent.action != Intent.ACTION_TIMEZONE_CHANGED
        ) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? ZendegiYarApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app?.container ?: return@launch
                val activeReminders = container.reminderRepository.getEnabledSync()
                activeReminders.forEach { container.reminderScheduler.scheduleReminder(it) }
                val prefs = container.preferencesDataStore.getSnapshot()
                container.reminderScheduler.ensurePeriodicWorkers(prefs.autoBackupEnabled)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ReminderIntegrityWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ZendegiYarApplication ?: return Result.success()
        val reminders = app.container.reminderRepository.getEnabledSync()
        reminders.forEach { app.container.reminderScheduler.scheduleReminder(it) }
        return Result.success()
    }
}

class AutoLocalBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ZendegiYarApplication ?: return Result.success()
        val prefs = app.container.preferencesDataStore.getSnapshot()
        if (!prefs.autoBackupEnabled) return Result.success()

        return try {
            val sealToken = KeyStoreBackupKeyHelper.getOrCreateDeviceSealToken(applicationContext)
                ?: return Result.failure()
            val dir = File(applicationContext.filesDir, "auto_backups").apply { mkdirs() }
            val encryptedSnapshot = app.container.backupRepository.exportEncryptedBackup(
                passphrase = sealToken
            )
            val targetFile = File(dir, "zendegiyar_auto_latest.zybak")
            targetFile.writeText(encryptedSnapshot, Charsets.UTF_8)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/**
 * Generates and persists a random 256-bit device seal token wrapped with a hardware-backed
 * AndroidKeyStore AES-GCM key so automatic local snapshots are persistently decryptable
 * without any hardcoded credentials.
 */
object KeyStoreBackupKeyHelper {
    private const val KEY_ALIAS = "zendegiyar_auto_backup_key"

    fun getOrCreateDeviceSealToken(context: Context): String? {
        return try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(KEY_ALIAS)) {
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
            val secretKey = ks.getKey(KEY_ALIAS, null) as SecretKey
            val dir = File(context.filesDir, "auto_backups").apply { mkdirs() }
            val keyFile = File(dir, ".seal_key")

            if (keyFile.exists()) {
                val obj = JSONObject(keyFile.readText(Charsets.UTF_8))
                val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
                val cipherText = Base64.decode(obj.getString("data"), Base64.NO_WRAP)
                val decCipher = Cipher.getInstance("AES/GCM/NoPadding")
                decCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                val plainBytes = decCipher.doFinal(cipherText)
                String(plainBytes, Charsets.UTF_8)
            } else {
                val randomBytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
                val rawPassphrase = Base64.encodeToString(randomBytes, Base64.NO_WRAP)
                val encCipher = Cipher.getInstance("AES/GCM/NoPadding")
                encCipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val sealed = encCipher.doFinal(rawPassphrase.toByteArray(Charsets.UTF_8))
                val envelope = JSONObject().apply {
                    put("iv", Base64.encodeToString(encCipher.iv, Base64.NO_WRAP))
                    put("data", Base64.encodeToString(sealed, Base64.NO_WRAP))
                }
                keyFile.writeText(envelope.toString(), Charsets.UTF_8)
                rawPassphrase
            }
        } catch (_: Exception) {
            null
        }
    }
}
