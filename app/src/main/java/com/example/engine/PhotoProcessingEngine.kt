package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ColorAdjustments
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
import com.example.model.PhotoEditState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

object PhotoProcessingEngine {

    suspend fun loadBitmap(context: Context, uriString: String, maxDimension: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val longest = max(w, h)
                        if (longest > maxDimension) {
                            val scale = maxDimension.toFloat() / longest
                            decoder.setTargetSize(
                                (w * scale).toInt().coerceAtLeast(1),
                                (h * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    val longest = max(opts.outWidth, opts.outHeight)
                    var sampleSize = 1
                    while (longest / sampleSize > maxDimension) {
                        sampleSize *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, decodeOpts)
                    }
                }
            }.getOrNull()
        }

    fun buildColorMatrix(adjustments: ColorAdjustments): ColorMatrix {
        val result = ColorMatrix()

        // 1. Preset matrix blended with identity by presetIntensity
        if (adjustments.preset != FilterPreset.ORIGINAL && adjustments.presetIntensity > 0f) {
            val t = adjustments.presetIntensity.coerceIn(0f, 1f)
            val identity = FilterPreset.ORIGINAL.matrix
            val target = adjustments.preset.matrix
            val blended = FloatArray(20) { i ->
                identity[i] * (1f - t) + target[i] * t
            }
            result.postConcat(ColorMatrix(blended))
        }

        // 2. Exposure (multiplicative RGB gain)
        if (adjustments.exposure != 0f) {
            val gain = 2f.pow(adjustments.exposure * 1.6f)
            val expMatrix = ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, 0f,
                    0f, gain, 0f, 0f, 0f,
                    0f, 0f, gain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(expMatrix)
        }

        // 3. Saturation
        if (adjustments.saturation != 1f) {
            val satMatrix = ColorMatrix().apply {
                setSaturation(adjustments.saturation.coerceIn(0f, 2f))
            }
            result.postConcat(satMatrix)
        }

        // 4. Contrast & Brightness & Fade
        val c = adjustments.contrast.coerceIn(0.5f, 1.8f) * (1f - adjustments.fade * 0.25f)
        val translate = 128f * (1f - c) + adjustments.brightness * 180f + adjustments.fade * 58f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(bcMatrix)

        // 5. Warmth & Tint
        if (adjustments.warmth != 0f || adjustments.tint != 0f) {
            val w = adjustments.warmth * 45f
            val t = adjustments.tint * 45f
            val wtMatrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, w,
                    0f, 1f, 0f, 0f, -t,
                    0f, 0f, 1f, 0f, -w,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(wtMatrix)
        }

        return result
    }

    fun renderEditedBitmap(source: Bitmap, state: PhotoEditState, includeOverlays: Boolean = true): Bitmap {
        // Step 1: Apply geometric transforms (rotate, straighten, flip, aspect crop)
        val rotated = applyGeometry(source, state)

        // Step 2: Apply color matrix onto mutable bitmap
        val output = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(state.adjustments))
        }
        canvas.drawBitmap(rotated, 0f, 0f, paint)
        if (rotated !== source) {
            rotated.recycle()
        }

        // Step 3: Fast Sharpen / Clarity if > 0
        if (state.adjustments.sharpen > 0.02f) {
            applySharpenInPlace(output, state.adjustments.sharpen)
        }

        // Step 4: Film Grain if > 0
        if (state.adjustments.grain > 0.02f) {
            applyGrainInPlace(output, state.adjustments.grain)
        }

        // Step 5: Vignette radial falloff
        if (state.adjustments.vignette > 0.01f) {
            val cx = output.width / 2f
            val cy = output.height / 2f
            val radius = max(output.width, output.height) * 0.75f
            val alpha = (state.adjustments.vignette.coerceIn(0f, 1f) * 210).toInt()
            val gradient = RadialGradient(
                cx, cy, radius,
                intArrayOf(0x00000000, 0x00000000, (alpha shl 24)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
            canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vigPaint)
        }

        // Step 6: Text overlay if present
        if (includeOverlays && state.textOverlay.text.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = state.textOverlay.colorHex.toInt()
                textSize = (min(output.width, output.height) * 0.075f * state.textOverlay.sizeScale)
                    .coerceAtLeast(18f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(10f, 0f, 3f, 0xCC000000.toInt())
            }
            val x = output.width / 2f
            val y = output.height * state.textOverlay.positionYFraction.coerceIn(0.1f, 0.94f)
            canvas.drawText(state.textOverlay.text, x, y, textPaint)
        }

        return output
    }

    private fun applyGeometry(source: Bitmap, state: PhotoEditState): Bitmap {
        val matrix = Matrix()
        val sx = if (state.flipHorizontal) -1f else 1f
        val sy = if (state.flipVertical) -1f else 1f
        matrix.postScale(sx, sy)

        val totalAngle = state.rotationDegrees.toFloat() + state.straightenDegrees
        if (totalAngle != 0f) {
            matrix.postRotate(totalAngle)
        }

        // If straightening, zoom slightly so tilted corners do not leave black triangles
        var transformed = if (totalAngle != 0f || state.flipHorizontal || state.flipVertical) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        if (abs(state.straightenDegrees) > 0.2f) {
            val rad = Math.toRadians(abs(state.straightenDegrees).toDouble())
            val w = transformed.width.toFloat()
            val h = transformed.height.toFloat()
            // Inscribed rectangle crop after rotation
            val scaleDown = (1.0 / (cos(rad) + sin(rad) * max(w / h, h / w))).toFloat()
                .coerceIn(0.55f, 1f)
            val cropW = (w * scaleDown).toInt().coerceAtLeast(1)
            val cropH = (h * scaleDown).toInt().coerceAtLeast(1)
            val left = ((w - cropW) / 2f).toInt().coerceAtLeast(0)
            val top = ((h - cropH) / 2f).toInt().coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(transformed, left, top, cropW, cropH)
            if (transformed !== source) transformed.recycle()
            transformed = cropped
        }

        val targetRatio = state.aspectRatio.ratio ?: return transformed
        val curW = transformed.width.toFloat()
        val curH = transformed.height.toFloat()
        val curRatio = curW / curH
        if (abs(curRatio - targetRatio) < 0.01f) return transformed

        val cropW: Int
        val cropH: Int
        if (curRatio > targetRatio) {
            cropH = curH.toInt()
            cropW = (curH * targetRatio).toInt().coerceAtLeast(1)
        } else {
            cropW = curW.toInt()
            cropH = (curW / targetRatio).toInt().coerceAtLeast(1)
        }
        val x = ((curW - cropW) / 2f).toInt().coerceAtLeast(0)
        val y = ((curH - cropH) / 2f).toInt().coerceAtLeast(0)
        val aspectCropped = Bitmap.createBitmap(transformed, x, y, cropW, cropH)
        if (transformed !== source) transformed.recycle()
        return aspectCropped
    }

    private fun applySharpenInPlace(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3) return
        val src = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()
        val strength = amount.coerceIn(0f, 1f) * 1.1f

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val top = src[idx - w]
                val bottom = src[idx + w]
                val left = src[idx - 1]
                val right = src[idx + 1]

                val rC = (c shr 16) and 0xFF
                val gC = (c shr 8) and 0xFF
                val bC = c and 0xFF

                val rAvg = (((top shr 16) and 0xFF) + ((bottom shr 16) and 0xFF) +
                    ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) / 4
                val gAvg = (((top shr 8) and 0xFF) + ((bottom shr 8) and 0xFF) +
                    ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) / 4
                val bAvg = ((top and 0xFF) + (bottom and 0xFF) +
                    (left and 0xFF) + (right and 0xFF)) / 4

                val rOut = (rC + ((rC - rAvg) * strength)).toInt().coerceIn(0, 255)
                val gOut = (gC + ((gC - gAvg) * strength)).toInt().coerceIn(0, 255)
                val bOut = (bC + ((bC - bAvg) * strength)).toInt().coerceIn(0, 255)
                dst[idx] = (c and 0xFF000000.toInt()) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    private fun applyGrainInPlace(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rng = Random(42)
        val maxDelta = (amount.coerceIn(0f, 1f) * 34f).toInt().coerceAtLeast(1)
        for (i in pixels.indices) {
            val c = pixels[i]
            val delta = rng.nextInt(-maxDelta, maxDelta + 1)
            val r = (((c shr 16) and 0xFF) + delta).coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) + delta).coerceIn(0, 255)
            val b = ((c and 0xFF) + delta).coerceIn(0, 255)
            pixels[i] = (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    data class ExportedPhotoResult(
        val mediaStoreUri: Uri,
        val shareUri: Uri
    )

    suspend fun exportToGalleryAndShareCache(
        context: Context,
        state: PhotoEditState
    ): Result<ExportedPhotoResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fullRes = loadBitmap(context, state.sourceUri, maxDimension = 3840)
                ?: error("Unable to decode source photo")
            val rendered = renderEditedBitmap(fullRes, state, includeOverlays = true)
            if (fullRes !== rendered) fullRes.recycle()

            val fileName = "ChromaCut_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ChromaCut")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore entry")

            resolver.openOutputStream(uri)?.use { out ->
                rendered.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: error("Failed to open output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }

            // Also save a cache copy for FileProvider sharing
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val cacheFile = File(exportDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                rendered.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            rendered.recycle()

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )
            ExportedPhotoResult(mediaStoreUri = uri, shareUri = shareUri)
        }
    }
}
