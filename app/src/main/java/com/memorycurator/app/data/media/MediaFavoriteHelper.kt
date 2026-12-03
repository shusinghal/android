package com.memorycurator.app.data.media

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

object MediaFavoriteHelper {
    fun isFavorite(context: Context, contentUri: Uri): Boolean {
        return try {
            val projection = arrayOf(MediaStore.Images.Media.IS_FAVORITE)
            context.contentResolver.query(contentUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(MediaStore.Images.Media.IS_FAVORITE)
                    if (colIdx != -1) {
                        cursor.getInt(colIdx) == 1
                    } else false
                } else false
            } ?: false
        } catch (e: Exception) {
            false
        }
    }
}
