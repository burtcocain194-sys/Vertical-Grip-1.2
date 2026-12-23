package com.example.engine3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.R
import kotlin.math.sqrt

/**
 * Manages photorealistic pre-bundled character PBR texture sheets + derived tangent-space normal maps
 * and crisp alpha-cutout hair-strand card RGBA textures.
 * Uploaded once per OpenGL ES 3.0 context with mipmaps and linear filtering.
 */
internal class PbrCharacterTextures {
    var hairCardsRgba: Int = 0; private set
    var hairCardsNormal: Int = 0; private set
    var skinAlbedo: Int = 0; private set
    var skinNormal: Int = 0; private set
    var knitAlbedo: Int = 0; private set
    var knitNormal: Int = 0; private set
    var leggingsAlbedo: Int = 0; private set
    var leggingsNormal: Int = 0; private set
    var eyeIrisAlbedo: Int = 0; private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized && hairCardsRgba != 0) return
        release()
        initialized = true

        // 1. Hair-strand atlas: extract clean strand alpha mask from pure-black background + directional normal map
        decodeBitmap(context, R.drawable.img_pbr_hair_cards_1798041524880, 1024)?.let { bmp ->
            val rgbaBmp = buildHairRgbaWithAlpha(bmp)
            hairCardsRgba = uploadTexture(rgbaBmp, clampEdges = true)
            hairCardsNormal = uploadTexture(deriveNormalMap(bmp, strength = 3.2f, tileable = false), clampEdges = true)
            rgbaBmp.recycle()
            bmp.recycle()
        }

        // 2. Human skin pores albedo + fine micro-pore normal map
        decodeBitmap(context, R.drawable.img_pbr_skin_albedo_1798041525389, 512)?.let { bmp ->
            skinAlbedo = uploadTexture(bmp, clampEdges = false)
            skinNormal = uploadTexture(deriveNormalMap(bmp, strength = 1.9f, tileable = true), clampEdges = false)
            bmp.recycle()
        }

        // 3. Athletic dusty-berry knit jersey albedo + knit-stitch normal map
        decodeBitmap(context, R.drawable.img_pbr_fabric_knit_1798041527070, 512)?.let { bmp ->
            knitAlbedo = uploadTexture(bmp, clampEdges = false)
            knitNormal = uploadTexture(deriveNormalMap(bmp, strength = 3.6f, tileable = true), clampEdges = false)
            bmp.recycle()
        }

        // 4. Matte charcoal technical stretch leggings albedo + diagonal weave normal map
        decodeBitmap(context, R.drawable.img_pbr_leggings_weave_1798041526492, 512)?.let { bmp ->
            leggingsAlbedo = uploadTexture(bmp, clampEdges = false)
            leggingsNormal = uploadTexture(deriveNormalMap(bmp, strength = 2.8f, tileable = true), clampEdges = false)
            bmp.recycle()
        }

        // 5. Photorealistic human hazel-brown iris & sclera map
        decodeBitmap(context, R.drawable.img_pbr_eye_iris_1798041526161, 512)?.let { bmp ->
            eyeIrisAlbedo = uploadTexture(bmp, clampEdges = true)
            bmp.recycle()
        }
    }

    fun release() {
        val ids = intArrayOf(
            hairCardsRgba, hairCardsNormal,
            skinAlbedo, skinNormal,
            knitAlbedo, knitNormal,
            leggingsAlbedo, leggingsNormal,
            eyeIrisAlbedo
        ).filter { it != 0 }.toIntArray()
        if (ids.isNotEmpty()) GLES30.glDeleteTextures(ids.size, ids, 0)
        hairCardsRgba = 0
        hairCardsNormal = 0
        skinAlbedo = 0
        skinNormal = 0
        knitAlbedo = 0
        knitNormal = 0
        leggingsAlbedo = 0
        leggingsNormal = 0
        eyeIrisAlbedo = 0
        initialized = false
    }

    private fun decodeBitmap(context: Context, resId: Int, targetMaxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            var sample = 1
            while (bounds.outWidth / sample > targetMaxDim * 2 || bounds.outHeight / sample > targetMaxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return null
            if (raw.width > targetMaxDim || raw.height > targetMaxDim) {
                val scale = targetMaxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(16),
                    (raw.height * scale).toInt().coerceAtLeast(16),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else raw
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Converts the pure-black-background hair-lock atlas into an RGBA texture where:
     * - Alpha follows fine fiber coverage sharply (so wisps stay airy and cores stay solid)
     * - RGB stays premultiplied-free & lifted slightly on semi-transparent fibers to avoid black halos
     */
    private fun buildHairRgbaWithAlpha(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val v = y.toFloat() / h
            // Gentle feather fade only at the very bottom 4% of the strip so tips taper cleanly
            val tipFade = if (v > 0.94f) ((1f - v) / 0.06f).coerceIn(0f, 1f) else 1f
            val rowOff = y * w
            for (x in 0 until w) {
                val c = px[rowOff + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                // Max channel gives crispest response for dark chestnut strands against #000000
                val maxCh = maxOf(r, maxOf(g, b))
                val lum = (0.299f * r + 0.587f * g + 0.114f * b)
                val rawSignal = maxOf(maxCh * 0.78f, lum)
                val aNorm = ((rawSignal - 9f) / 36f).coerceIn(0f, 1f) * tipFade
                val a = (aNorm * 255f).toInt().coerceIn(0, 255)
                // Lift very dark fringe RGB gently so alpha-blend doesn't draw dark outlines
                val lift = if (aNorm > 0.05f && aNorm < 0.85f) 1.32f else 1.08f
                val nr = (r * lift).toInt().coerceIn(0, 255)
                val ng = (g * lift).toInt().coerceIn(0, 255)
                val nb = (b * lift).toInt().coerceIn(0, 255)
                out[rowOff + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Synthesizes a clean tangent-space normal map from grayscale height (luminance) via Sobel kernel.
     */
    private fun deriveNormalMap(src: Bitmap, strength: Float, tileable: Boolean): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val lum = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        fun sample(x: Int, y: Int): Float {
            val sx = if (tileable) ((x % w) + w) % w else x.coerceIn(0, w - 1)
            val sy = if (tileable) ((y % h) + h) % h else y.coerceIn(0, h - 1)
            return lum[sy * w + sx]
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val tl = sample(x - 1, y - 1); val t = sample(x, y - 1); val tr = sample(x + 1, y - 1)
                val l = sample(x - 1, y);                                val r = sample(x + 1, y)
                val bl = sample(x - 1, y + 1); val b = sample(x, y + 1); val br = sample(x + 1, y + 1)
                val dx = (tr + 2f * r + br - (tl + 2f * l + bl)) * strength
                val dy = (bl + 2f * b + br - (tl + 2f * t + tr)) * strength
                var nx = -dx
                var ny = -dy
                var nz = 1.0f
                val invLen = 1f / sqrt((nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f))
                nx *= invLen; ny *= invLen; nz *= invLen
                val nr = ((nx * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val ng = ((ny * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val nb = ((nz * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                out[rowOff + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun uploadTexture(bmp: Bitmap, clampEdges: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (clampEdges) GLES30.GL_CLAMP_TO_EDGE else GLES30.GL_REPEAT
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return id
    }
}
