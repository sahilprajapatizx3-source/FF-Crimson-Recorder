package com.ffrecorder.crimson.utils

import android.app.ActivityManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.Settings
import java.io.File

data class SavedClip(
    val id: Long,
    val uri: Uri,
    val name: String,
    val sizeMb: Float,
    val durationSec: Long
)

data class DeviceHealthReport(
    val freeStorageGb: Float,
    val appCacheMb: Float,
    val isLowStorage: Boolean
)

object BoostAndCleanManager {

    fun runPreMatchBoost(context: Context): Pair<Long, DeviceHealthReport> {
        val freedBytes = clearOwnAppCache(context)
        trimAllowedBackgroundProcesses(context)
        val health = getDeviceHealth(context)
        return Pair(freedBytes, health)
    }

    fun clearOwnAppCache(context: Context): Long {
        var freed = 0L
        context.cacheDir?.let { freed += deleteChildren(it) }
        context.externalCacheDir?.let { freed += deleteChildren(it) }
        return freed
    }

    private fun deleteChildren(dir: File): Long {
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += deleteRecursively(child)
        }
        return total
    }

    private fun deleteRecursively(file: File): Long {
        var total = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { total += deleteRecursively(it) }
        }
        val size = file.length()
        if (file.delete()) total += size
        return total
    }

    @Suppress("DEPRECATION")
    fun trimAllowedBackgroundProcesses(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val protectedPackages = setOf(
            context.packageName,
            "com.dts.freefireth",
            "com.dts.freefiremax"
        )
        am.runningAppProcesses?.forEach { proc ->
            proc.pkgList?.forEach { pkg ->
                if (pkg !in protectedPackages) {
                    try {
                        am.killBackgroundProcesses(pkg)
                    } catch (_: SecurityException) {
                    }
                }
            }
        }
    }

    fun getDeviceHealth(context: Context): DeviceHealthReport {
        val freeBytes = getAvailableStorageBytes(context)
        val freeGb = freeBytes / (1024f * 1024f * 1024f)
        val cacheBytes = getFolderSize(context.cacheDir) + getFolderSize(context.externalCacheDir)
        val cacheMb = cacheBytes / (1024f * 1024f)

        return DeviceHealthReport(
            freeStorageGb = freeGb,
            appCacheMb = cacheMb,
            isLowStorage = freeGb < 1.5f
        )
    }

    private fun getAvailableStorageBytes(context: Context): Long {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val storageManager = context.getSystemService(StorageManager::class.java)
                val uuid = storageManager.getUuidForPath(context.filesDir)
                storageManager.getAllocatableBytes(uuid)
            } else {
                StatFs(Environment.getDataDirectory().path).availableBytes
            }
        } catch (_: Exception) {
            StatFs(Environment.getDataDirectory().path).availableBytes
        }
    }

    private fun getFolderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var size = 0L
        dir.listFiles()?.forEach {
            size += if (it.isDirectory) getFolderSize(it) else it.length()
        }
        return size
    }

    fun openSystemStorageCleaner(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            Intent(StorageManager.ACTION_MANAGE_STORAGE)
        } else {
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchFreeFireGame(context: Context): Boolean {
        val pm = context.packageManager
        val packages = listOf("com.dts.freefiremax", "com.dts.freefireth")
        for (pkg in packages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return true
            }
        }
        return false
    }

    fun loadRecentClips(context: Context): List<SavedClip> {
        val clips = mutableListOf<SavedClip>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION
        )
        val selection = "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("FF_Crimson_%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext() && clips.size < 10) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "FF_Clip.mp4"
                    val sizeMb = cursor.getLong(sizeCol) / (1024f * 1024f)
                    val durSec = cursor.getLong(durCol) / 1000L
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    clips.add(SavedClip(id, uri, name, sizeMb, durSec))
                }
            }
        } catch (_: Exception) {
        }
        return clips
    }
}
