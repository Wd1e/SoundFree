package com.ktotogdeto.spot.data.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val PREFS_NAME = "spot_profile_prefs"
private const val KEY_DISPLAY_NAME_PREFIX = "display_name_"
private const val KEY_AVATAR_PATH_PREFIX = "avatar_path_"

class ProfilePreferences(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDisplayName(userId: String): String? =
        prefs.getString("$KEY_DISPLAY_NAME_PREFIX$userId", null)?.takeIf { it.isNotBlank() }

    fun setDisplayName(userId: String, name: String) {
        prefs.edit().putString("$KEY_DISPLAY_NAME_PREFIX$userId", name.trim()).apply()
    }

    fun getAvatarUriString(userId: String): String? {
        val path = prefs.getString("$KEY_AVATAR_PATH_PREFIX$userId", null) ?: return null
        val file = File(path)
        return if (file.exists()) Uri.fromFile(file).toString() else null
    }

    suspend fun saveAvatarFromUri(userId: String, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val maxDim = 512
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            appContext.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return@withContext null

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return@withContext null
            }

            var sampleSize = 1
            while ((boundsOptions.outWidth / sampleSize) > maxDim * 2 ||
                (boundsOptions.outHeight / sampleSize) > maxDim * 2
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val decoded = appContext.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val scale = max(decoded.width, decoded.height).let { largest ->
                if (largest > maxDim) maxDim.toFloat() / largest.toFloat() else 1f
            }
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                ).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val avatarFile = File(appContext.filesDir, "avatar_${userId}_${System.currentTimeMillis()}.jpg")
            appContext.filesDir.listFiles { _, name ->
                name.startsWith("avatar_${userId}_") && name.endsWith(".jpg")
            }?.forEach { oldFile ->
                oldFile.delete()
            }

            FileOutputStream(avatarFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            scaled.recycle()

            prefs.edit().putString("$KEY_AVATAR_PATH_PREFIX$userId", avatarFile.absolutePath).apply()
            Uri.fromFile(avatarFile).toString()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }
}
