package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.ColorAdjustments
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
import com.example.model.TransitionEffect
import com.example.model.VideoClipItem
import com.example.model.VideoProjectState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import kotlin.math.min

@OptIn(UnstableApi::class)
object Media3VideoEngine {

    data class InspectedMedia(
        val durationMs: Long,
        val isImage: Boolean,
        val displayName: String
    )

    suspend fun inspectMedia(context: Context, uriString: String): InspectedMedia =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            val isResource = uri.scheme == "android.resource"
            val isImage = isResource || mime.startsWith("image/")

            if (isImage) {
                return@withContext InspectedMedia(
                    durationMs = 4500L,
                    isImage = true,
                    displayName = resolveDisplayName(context, uri, "Photo Clip")
                )
            }

            val duration = runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                retriever.release()
                durStr?.toLongOrNull()?.coerceAtLeast(1000L) ?: 5000L
            }.getOrElse { 5000L }

            InspectedMedia(
                durationMs = duration,
                isImage = false,
                displayName = resolveDisplayName(context, uri, "Video Clip")
            )
        }

    private fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name.substringBeforeLast('.')
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: fallback
    }

    suspend fun createClipFromUri(context: Context, uriString: String): VideoClipItem {
        val info = inspectMedia(context, uriString)
        return VideoClipItem(
            id = UUID.randomUUID().toString(),
            uriString = uriString,
            displayName = info.displayName,
            isImage = info.isImage,
            sourceDurationMs = info.durationMs,
            trimStartMs = 0L,
            trimEndMs = info.durationMs,
            speed = 1.0f,
            isMuted = false,
            rotationDegrees = 0,
            transitionToNext = TransitionEffect.CROSSFADE,
            transitionDurationMs = TransitionEffect.CROSSFADE.defaultDurationMs
        )
    }

    suspend fun extractThumbnailStrip(
        context: Context,
        clip: VideoClipItem,
        frameCount: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (clip.isImage) {
            val bmp = PhotoProcessingEngine.loadBitmap(context, clip.uriString, maxDimension = 180)
            return@withContext if (bmp != null) List(frameCount) { bmp } else emptyList()
        }

        val uri = Uri.parse(clip.uriString)
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        runCatching {
            retriever.setDataSource(context, uri)
            val startUs = clip.trimStartMs * 1000L
            val spanUs = ((clip.trimEndMs - clip.trimStartMs).coerceAtLeast(500L)) * 1000L
            for (i in 0 until frameCount) {
                val timeUs = startUs + (spanUs * i) / frameCount.coerceAtLeast(1)
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val scaled = Bitmap.createScaledBitmap(raw, 120, 90, true)
                    if (scaled !== raw) raw.recycle()
                    frames.add(scaled)
                }
            }
        }
        runCatching { retriever.release() }
        frames
    }

    fun buildGlobalVideoEffects(
        adjustments: ColorAdjustments,
        aspectRatio: CropAspectRatio
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Preset RGB / Grayscale grading
        val intensity = adjustments.presetIntensity.coerceIn(0f, 1f)
        when (adjustments.preset) {
            FilterPreset.ORIGINAL -> Unit
            FilterPreset.NOIR -> {
                if (intensity > 0.5f) {
                    effects.add(RgbFilter.createGrayscaleFilter())
                } else {
                    effects.add(
                        HslAdjustment.Builder()
                            .adjustSaturation(-100f * intensity)
                            .build()
                    )
                }
                effects.add(Contrast(0.24f * intensity))
            }
            FilterPreset.CINE_TEAL -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f - 0.10f * intensity)
                        .setGreenScale(1f + 0.04f * intensity)
                        .setBlueScale(1f + 0.22f * intensity)
                        .build()
                )
            }
            FilterPreset.KODAK_GOLD -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f + 0.20f * intensity)
                        .setGreenScale(1f + 0.08f * intensity)
                        .setBlueScale(1f - 0.16f * intensity)
                        .build()
                )
            }
            FilterPreset.VAPOR_NEON -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f + 0.18f * intensity)
                        .setGreenScale(1f - 0.10f * intensity)
                        .setBlueScale(1f + 0.28f * intensity)
                        .build()
                )
                effects.add(HslAdjustment.Builder().adjustSaturation(28f * intensity).build())
            }
            FilterPreset.FUJI_VELVIA -> {
                effects.add(HslAdjustment.Builder().adjustSaturation(38f * intensity).build())
                effects.add(Contrast(0.18f * intensity))
            }
            FilterPreset.ARCTIC_MIST -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f - 0.10f * intensity)
                        .setGreenScale(1f + 0.03f * intensity)
                        .setBlueScale(1f + 0.22f * intensity)
                        .build()
                )
                effects.add(Brightness(0.08f * intensity))
            }
            FilterPreset.SEPIA_MATTE -> {
                effects.add(
                    HslAdjustment.Builder()
                        .adjustSaturation(-55f * intensity)
                        .build()
                )
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f + 0.18f * intensity)
                        .setGreenScale(1f + 0.06f * intensity)
                        .setBlueScale(1f - 0.18f * intensity)
                        .build()
                )
            }
            FilterPreset.BLEACH_BYPASS -> {
                effects.add(HslAdjustment.Builder().adjustSaturation(-50f * intensity).build())
                effects.add(Contrast(0.32f * intensity))
            }
            FilterPreset.CYBER_LIME -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1f - 0.14f * intensity)
                        .setGreenScale(1f + 0.22f * intensity)
                        .setBlueScale(1f + 0.04f * intensity)
                        .build()
                )
            }
        }

        // 2. Manual Brightness & Exposure
        val brightnessVal = (adjustments.brightness + adjustments.exposure * 0.65f).coerceIn(-0.85f, 0.85f)
        if (kotlin.math.abs(brightnessVal) > 0.01f) {
            effects.add(Brightness(brightnessVal))
        }

        // 3. Manual Contrast
        val contrastVal = ((adjustments.contrast - 1f) * 0.9f).coerceIn(-0.85f, 0.85f)
        if (kotlin.math.abs(contrastVal) > 0.01f) {
            effects.add(Contrast(contrastVal))
        }

        // 4. Manual Saturation
        val satDelta = ((adjustments.saturation - 1f) * 100f).coerceIn(-100f, 100f)
        if (kotlin.math.abs(satDelta) > 1f) {
            effects.add(HslAdjustment.Builder().adjustSaturation(satDelta).build())
        }

        // 5. Manual Warmth & Tint
        if (kotlin.math.abs(adjustments.warmth) > 0.01f || kotlin.math.abs(adjustments.tint) > 0.01f) {
            val rScale = (1f + adjustments.warmth * 0.35f).coerceIn(0.4f, 1.6f)
            val gScale = (1f - adjustments.tint * 0.35f).coerceIn(0.4f, 1.6f)
            val bScale = (1f - adjustments.warmth * 0.35f).coerceIn(0.4f, 1.6f)
            effects.add(
                RgbAdjustment.Builder()
                    .setRedScale(rScale)
                    .setGreenScale(gScale)
                    .setBlueScale(bScale)
                    .build()
            )
        }

        // 6. Aspect ratio presentation crop
        aspectRatio.ratio?.let { ratio ->
            effects.add(Presentation.createForAspectRatio(ratio, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
        }

        return effects
    }

    fun buildComposition(project: VideoProjectState): Composition {
        val globalEffects = buildGlobalVideoEffects(project.adjustments, project.aspectRatio)
        val editedItems = project.clips.mapIndexed { index, clip ->
            val mediaBuilder = MediaItem.Builder().setUri(clip.uriString)
            if (clip.isImage) {
                mediaBuilder
                    .setMimeType(androidx.media3.common.MimeTypes.IMAGE_JPEG)
                    .setImageDurationMs(clip.trimmedDurationMs.coerceAtLeast(500L))
            } else {
                mediaBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
            }

            val clipVideoEffects = mutableListOf<Effect>()
            if (clip.rotationDegrees != 0) {
                clipVideoEffects.add(
                    ScaleAndRotateTransformation.Builder()
                        .setRotationDegrees(clip.rotationDegrees.toFloat())
                        .build()
                )
            }

            // Transition motion matrix baked into clip boundary for export & CompositionPlayer
            val prevClip = if (index > 0) project.clips[index - 1] else null
            if (prevClip != null && prevClip.transitionToNext != TransitionEffect.NONE) {
                buildEntryTransitionEffect(
                    prevClip.transitionToNext,
                    prevClip.transitionDurationMs
                )?.let { clipVideoEffects.add(it) }
            }

            clipVideoEffects.addAll(globalEffects)

            val audioProcessors = mutableListOf<AudioProcessor>()
            if (!clip.isImage && !clip.isMuted && kotlin.math.abs(clip.speed - 1f) > 0.05f) {
                val sonic = SonicAudioProcessor().apply {
                    setSpeed(clip.speed)
                    setPitch(1.0f)
                }
                audioProcessors.add(sonic)
            }

            val builder = EditedMediaItem.Builder(mediaBuilder.build())
                .setEffects(Effects(audioProcessors, clipVideoEffects))
                .setRemoveAudio(clip.isMuted || clip.isImage)

            if (clip.isImage) {
                builder.setFrameRate(30)
            } else {
                builder.setDurationUs(clip.sourceDurationMs * 1000L)
            }
            builder.build()
        }

        val sequence = EditedMediaItemSequence.Builder(editedItems).build()
        return Composition.Builder(sequence).build()
    }

    private fun buildEntryTransitionEffect(
        transition: TransitionEffect,
        durationMs: Long
    ): MatrixTransformation? {
        val durUs = (durationMs.coerceAtLeast(250L)) * 1000f
        return when (transition) {
            TransitionEffect.SLIDE_LEFT -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p)
                matrix.postTranslate((1f - eased) * 2f, 0f)
                matrix
            }
            TransitionEffect.SLIDE_UP -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p)
                matrix.postTranslate(0f, -(1f - eased) * 2f)
                matrix
            }
            TransitionEffect.ZOOM_IN -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                val scale = 1.38f - 0.38f * (1f - (1f - p) * (1f - p))
                matrix.postScale(scale, scale)
                matrix
            }
            TransitionEffect.WHIP_PAN -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                matrix.postTranslate((1f - eased) * 2.2f, 0f)
                matrix.postScale(1f + (1f - eased) * 0.25f, 1f)
                matrix
            }
            TransitionEffect.IRIS_WIPE -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                val scale = 0.25f + 0.75f * p
                matrix.postScale(scale, scale)
                matrix
            }
            TransitionEffect.GLITCH_SLICE -> MatrixTransformation { presentationTimeUs ->
                val matrix = Matrix()
                val p = (presentationTimeUs / durUs).coerceIn(0f, 1f)
                if (p < 0.98f) {
                    val jitter = kotlin.math.sin(presentationTimeUs / 28_000.0).toFloat() * (1f - p) * 0.18f
                    matrix.postTranslate(jitter, 0f)
                    matrix.postScale(1f + (1f - p) * 0.08f, 1f)
                }
                matrix
            }
            TransitionEffect.CROSSFADE,
            TransitionEffect.FLASH_WHITE,
            TransitionEffect.NONE -> null
        }
    }

    data class ExportedVideoResult(
        val mediaStoreUri: Uri,
        val shareUri: Uri
    )

    suspend fun exportComposition(
        context: Context,
        project: VideoProjectState,
        onProgress: (Float) -> Unit
    ): Result<ExportedVideoResult> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "ChromaCut_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)
        if (outFile.exists()) outFile.delete()

        val composition = buildComposition(project)

        var completed = false
        var error: Throwable? = null

        val transformer = withContext(Dispatchers.Main) {
            Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        completed = true
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        error = exportException
                        completed = true
                    }
                })
                .build()
        }

        withContext(Dispatchers.Main) {
            transformer.start(composition, outFile.absolutePath)
        }

        val progressHolder = ProgressHolder()
        while (!completed) {
            val state = withContext(Dispatchers.Main) {
                transformer.getProgress(progressHolder)
            }
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                onProgress((progressHolder.progress / 100f).coerceIn(0f, 1f))
            }
            delay(180)
        }

        error?.let { return Result.failure(it) }
        onProgress(1f)

        return withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ChromaCut")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val mediaUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create MediaStore video entry")

                resolver.openOutputStream(mediaUri)?.use { out ->
                    FileInputStream(outFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Failed to write exported video")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(mediaUri, values, null, null)
                }

                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                ExportedVideoResult(mediaStoreUri = mediaUri, shareUri = shareUri)
            }
        }
    }
}
