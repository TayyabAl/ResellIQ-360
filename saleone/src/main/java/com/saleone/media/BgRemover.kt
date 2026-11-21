package com.saleone.media

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.tasks.await

sealed class BgResult {
    data class Ok(val cutout: Bitmap) : BgResult()
    data class Fail(val message: String) : BgResult()
}

/**
 * On-device AI background removal (Google ML Kit subject segmentation).
 * The model comes from Google Play services; the very first run may need a minute to download it.
 */
object BgRemover {
    private val segmenter by lazy {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    }

    /** Returns the product cut out on a transparent background. */
    suspend fun cutout(src: Bitmap): BgResult {
        val input = scaleDown(src, 1280)
        return try {
            val result = segmenter.process(InputImage.fromBitmap(input, 0)).await()
            val fg = result.foregroundBitmap
            if (fg == null) BgResult.Fail("Is image mein product detect nahi hua.") else BgResult.Ok(fg)
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            BgResult.Fail(
                if (msg.contains("download", true) || msg.contains("waiting", true) || msg.contains("unavailable", true))
                    "AI model Google Play services se download ho raha hai — 1-2 minute baad dobara try karein (internet on rakhein)."
                else "AI background remover nahi chala: ${msg.take(120)}"
            )
        }
    }

    private fun scaleDown(b: Bitmap, max: Int): Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= max) return b
        val s = max.toFloat() / longest
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }
}
