package com.example.aiapplication.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.aiapplication.model.FingerType
import com.example.aiapplication.model.HandType
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileUtils {

    private const val FOLDER_NAME = "Finger Data"

    private fun getTimestamp(): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        return sdf.format(Date())
    }

    fun getPalmFileName(handType: HandType): String {
        val handName = when (handType) {
            HandType.LEFT -> "Left_Hand"
            HandType.RIGHT -> "Right_Hand"
            HandType.UNKNOWN -> "Unknown_Hand"
        }
        return "${handName}_${getTimestamp()}.jpg"
    }

    fun getFingerFileName(handType: HandType, fingerType: FingerType): String {
        val handName = when (handType) {
            HandType.LEFT -> "Left_Hand"
            HandType.RIGHT -> "Right_Hand"
            HandType.UNKNOWN -> "Unknown_Hand"
        }
        val fingerName = "${fingerType.displayName}_Finger"
        return "${handName}_${fingerName}_${getTimestamp()}.jpg"
    }

    fun saveBitmapToExternalStorage(context: Context, bitmap: Bitmap, fileName: String): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveBitmapMediaStore(context, bitmap, fileName)
        } else {
            saveBitmapLegacy(bitmap, fileName)
        }
    }

    private fun saveBitmapMediaStore(context: Context, bitmap: Bitmap, fileName: String): String? {
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER_NAME")
        }

        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues
        ) ?: return null

        return try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            }
            uri.toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun saveBitmapLegacy(bitmap: Bitmap, fileName: String): String? {
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            FOLDER_NAME
        )
        if (!directory.exists()) {
            directory.mkdirs()
        }

        val file = File(directory, fileName)
        return try {
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            }
            file.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}