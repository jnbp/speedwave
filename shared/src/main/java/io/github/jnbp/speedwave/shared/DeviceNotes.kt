package io.github.jnbp.speedwave.shared

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.text.format.DateUtils

/** What only concerns this device: neither shared with the other one nor part of a backup. */
object DeviceNotes {
    private const val INTRO = "intro_seen"
    private const val BACKUP = "backup_ms"

    internal fun of(context: Context) = context.getSharedPreferences("device", Context.MODE_PRIVATE)

    fun introSeen(context: Context) = of(context).getBoolean(INTRO, false)

    fun setIntroSeen(context: Context) = of(context).edit().putBoolean(INTRO, true).apply()

    /**
     * When Android last took the app's data for a backup: "Today, 03:12". Null before the first time.
     * Android does not tell apps whether the upload worked, so the texts must not promise that.
     */
    fun lastBackup(context: Context): String? = of(context).getLong(BACKUP, 0L).takeIf { it > 0L }?.let {
        DateUtils.getRelativeDateTimeString(context, it, DateUtils.DAY_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0).toString()
    }

    /** At once: the process of a backup ends right after it. */
    internal fun setBackup(context: Context, ms: Long) {
        of(context).edit().putLong(BACKUP, ms).commit()
    }

    /** The backup page of the system settings, or else their start page. */
    fun openBackupSettings(context: Context) {
        listOf(
            Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.backup.UserBackupSettingsActivity")),
            Intent(Settings.ACTION_SETTINGS),
        ).any { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    }
}

/**
 * Android's own backup of the files named in backup_rules.xml and data_extraction_rules.xml. This
 * only notes when it ran, for the settings. It runs without the rest of the app.
 */
class BackupNote : BackupAgent() {
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onFullBackup(data: FullBackupDataOutput) {
        super.onFullBackup(data)
        // Moving to a new device is no backup.
        if (data.transportFlags and FLAG_DEVICE_TO_DEVICE_TRANSFER == 0) DeviceNotes.setBackup(this, System.currentTimeMillis())
    }

    /** Too much for the backup: it did not happen. */
    override fun onQuotaExceeded(backupDataBytes: Long, quotaBytes: Long) = DeviceNotes.setBackup(this, 0L)
}
