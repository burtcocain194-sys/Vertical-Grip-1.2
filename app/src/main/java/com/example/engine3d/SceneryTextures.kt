package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates high-resolution, 100% seamless tileable OpenGL ES 3.0 UV maps for outdoor scenery:
 * - [foliageCanopy]: Overlapping Mediterranean holm-oak & willow leaves with midrib veins & depth AO
 * - [oakBark]: Deeply furrowed oak/olive bark ridges with dark fissures and sage lichen flecks
 * - [waterSurface]: Packed river UV map (R=normal slope X, G=normal slope Z, B=Voronoi caustics, A=foam)
 * - [pebbleBeach]: Rounded Voronoi river cobblestones with convex shading & damp pebble crevices
 * - [masonryStone]: Ashlar Ardèche limestone courses for bridge arches & medieval village walls
 * - [terracottaRoof]: Curved Provence/Ardèche barrel roof tiles (tuiles canal) with overlap shadows
 */
class SceneryTextureSet {
    var foliageCanopy: Int = 0
        private set
    var oakBark: Int = 0
        private set
    var waterSurface: Int = 0
        private set
    var pebbleBeach: Int = 0
        private set
    var masonryStone: Int = 0
        private set
    var terracottaRoof: Int = 0
        private set

    fun init(maxAnisotropy: Float = 0f) {
        if (foliageCanopy != 0) return
        foliageCanopy = uploadBitmap(genFoliageCanopy(256), maxAnisotropy)
        oakBark = uploadBitmap(genOakBark(256), maxAnisotropy)
        waterSurface = uploadBitmap(genWaterSurface(256), maxAnisotropy)
        pebbleBeach = uploadBitmap(genPebbleBeach(256), maxAnisotropy)
        masonryStone = uploadBitmap(genMasonryStone(256), maxAnisotropy)
        terracottaRoof = uploadBitmap(genTerracottaRoof(256), maxAnisotropy)
    }

    fun release() {
        val ids = intArrayOf(
            foliageCanopy, oakBark, waterSurface, pebbleBeach, masonryStone, terracottaRoof
        ).filter { it != 0 }.toIntArray()
        if (ids.isNotEmpty()) GLES30.glDeleteTextures(ids.size, ids, 0)
        foliageCanopy = 0
        oakBark = 0
        waterSurface = 0
        pebbleBeach = 0
        masonryStone = 0
        terracottaRoof = 0
    }

    private fun uploadBitmap(bmp: Bitmap, maxAnisotropy: Float): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        if (maxAnisotropy >= 2f) {
            GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, 0x84FE /* GL_TEXTURE_MAX_ANISOTROPY_EXT */, maxAnisotropy)
        }
        bmp.recycle()
        return id
    }

    private fun hash2(ix: Int, iy: Int, seed: Int = 0): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0x7fffffff).toFloat() / 2147483647f
    }

    private fun tileNoise(u: Float, v: Float, freq: Int, seed: Int = 0): Float {
        val x = u * freq
        val y = v * freq
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val ix0 = ((x0 % freq) + freq) % freq
        val ix1 = (ix0 + 1) % freq
        val iy0 = ((y0 % freq) + freq) % freq
        val iy1 = (iy0 + 1) % freq
        val a = hash2(ix0, iy0, seed)
        val b = hash2(ix1, iy0, seed)
        val c = hash2(ix0, iy1, seed)
        val d = hash2(ix1, iy1, seed)
        return (a + (b - a) * sx) * (1f - sy) + (c + (d - c) * sx) * sy
    }

    private fun fbm(u: Float, v: Float, baseFreq: Int, octaves: Int = 4, seed: Int = 0): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = baseFreq
        var norm = 0f
        repeat(octaves) { i ->
            sum += tileNoise(u, v, freq, seed + i * 23) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2
        }
        return sum / norm
    }

    private fun clampByte(v: Float): Int = v.coerceIn(0f, 255f).toInt()
    private fun rgb(r: Float, g: Float, b: Float): Int = Color.rgb(clampByte(r), clampByte(g), clampByte(b))
    private fun argb(a: Float, r: Float, g: Float, b: Float): Int =
        Color.argb(clampByte(a), clampByte(r), clampByte(g), clampByte(b))

    /**
     * Rich Mediterranean leaf-cluster canopy UV map: ~360 overlapping pointed leaves with
     * toroidal wrap, subtle midrib vein highlights, and deep canopy crevice shadows.
     * Kept moderately neutral-bright so vertex/material color tints cleanly for olive, oak, or willow!
     */
    private fun genFoliageCanopy(size: Int): Bitmap {
        val rBuf = FloatArray(size * size) { 46f }
        val gBuf = FloatArray(size * size) { 64f }
        val bBuf = FloatArray(size * size) { 36f }

        // Soft ambient canopy variation behind leaves
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val bg = fbm(u, v, 6, 3, 13)
                val idx = y * size + x
                rBuf[idx] = 42f + bg * 36f
                gBuf[idx] = 62f + bg * 44f
                bBuf[idx] = 34f + bg * 24f
            }
        }

        val leafCount = 380
        for (i in 0 until leafCount) {
            val cx = hash2(i, 1, 7) * size
            val cy = hash2(i, 2, 11) * size
            val angle = hash2(i, 3, 19) * 2f * PI.toFloat()
            val ca = cos(angle)
            val sa = sin(angle)
            val len = (0.042f + hash2(i, 4, 29) * 0.048f) * size
            val wid = len * (0.34f + hash2(i, 5, 37) * 0.24f)
            val layerShade = 0.56f + (i.toFloat() / leafCount) * 0.56f
            val hueVar = hash2(i, 6, 41)

            // Neutral-bright green-tinted leaf palette so shader uColor blends naturally
            val baseR = (138f + hueVar * 58f) * layerShade
            val baseG = (168f + hueVar * 54f) * layerShade
            val baseB = (108f + hueVar * 44f) * layerShade

            val bound = (len + 4f).toInt()
            for (oy in -bound..bound) {
                val py = ((floor(cy).toInt() + oy) % size + size) % size
                val dy = (floor(cy).toInt() + oy) - cy
                for (ox in -bound..bound) {
                    val px = ((floor(cx).toInt() + ox) % size + size) % size
                    val dx = (floor(cx).toInt() + ox) - cx

                    // Rotate into leaf local space: uLeaf in [-len..len], vLeaf across width
                    val uLeaf = dx * ca + dy * sa
                    val vLeaf = -dx * sa + dy * ca
                    val t = uLeaf / len
                    if (abs(t) > 1f) continue

                    // Pointed lanceolate leaf silhouette (olive/holm-oak/willow feel)
                    val maxW = wid * sqrt((1f - t * t).coerceAtLeast(0f)) * (1f - 0.16f * abs(t))
                    val absV = abs(vLeaf)
                    if (absV > maxW + 1.5f) continue

                    val idx = py * size + px
                    if (absV > maxW) {
                        // Subtle drop shadow around each overlapping leaf for crisp 3D cluster depth!
                        val sh = 0.72f
                        rBuf[idx] *= sh
                        gBuf[idx] *= sh
                        bBuf[idx] *= sh
                    } else {
                        val edgeFrac = absV / maxW.coerceAtLeast(0.5f)
                        val midrib = (1f - (edgeFrac / 0.16f).coerceIn(0f, 1f)) * 0.22f
                        val tipLight = (t * 0.5f + 0.5f) * 0.24f
                        val dome = (1f - edgeFrac * edgeFrac) * 0.20f + 0.80f
                        val mult = dome + tipLight + midrib
                        rBuf[idx] = baseR * mult
                        gBuf[idx] = baseG * (mult + 0.04f)
                        bBuf[idx] = baseB * mult
                    }
                }
            }
        }

        val px = IntArray(size * size)
        for (i in px.indices) {
            px[i] = rgb(rBuf[i], gBuf[i], bBuf[i])
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Deeply furrowed Mediterranean holm-oak & olive tree bark UV map with vertical ridges,
     * dark split crevices, horizontal lenticels, and sparse pale sage lichen flecks.
     */
    private fun genOakBark(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val warp = (fbm(u, v, 4, 3, 51) - 0.5f) * 0.14f
                val ridgeRaw = sin((u + warp) * 14f * 2f * PI.toFloat())
                val ridge2 = sin((u * 2.0f - warp * 1.4f) * 12f * 2f * PI.toFloat()) * 0.45f
                val plates = fbm(u, v * 0.65f, 8, 4, 73)
                val crack = (abs(ridgeRaw + ridge2 * 0.55f)).coerceIn(0f, 1.4f)
                val furrow = (crack * 0.72f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                val micro = (tileNoise(u, v, 48, 17) - 0.5f) * 26f
                val lichen = ((fbm(u, v, 8, 3, 127) - 0.68f) * 4.2f).coerceIn(0f, 0.55f)

                var r = (84f + furrow * 92f + plates * 34f + micro)
                var g = (76f + furrow * 82f + plates * 30f + micro)
                var b = (66f + furrow * 66f + plates * 24f + micro)
                r = r * (1f - lichen) + 158f * lichen
                g = g * (1f - lichen) + 170f * lichen
                b = b * (1f - lichen) + 136f * lichen
                px[y * size + x] = rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Packed tileable river surface UV map (256x256):
     * - R: ripple height derivative dH/dU mapped to [0..255] (0.5 = flat)
     * - G: ripple height derivative dH/dV mapped to [0..255] (0.5 = flat)
     * - B: crisp seamless Voronoi water caustic network for sunlit riverbed shimmer
     * - A: delicate wispy surface foam streaks
     */
    private fun genWaterSurface(size: Int): Bitmap {
        val heights = FloatArray(size * size)
        val caustics = FloatArray(size * size)
        val cellCount = 6

        // Precompute seamless Voronoi feature points for caustics
        val ptsX = FloatArray(cellCount * cellCount)
        val ptsY = FloatArray(cellCount * cellCount)
        for (cy in 0 until cellCount) {
            for (cx in 0 until cellCount) {
                val i = cy * cellCount + cx
                ptsX[i] = cx + 0.14f + hash2(cx, cy, 31) * 0.72f
                ptsY[i] = cy + 0.14f + hash2(cx, cy, 67) * 0.72f
            }
        }

        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val h = fbm(u, v, 8, 4, 19) * 0.70f +
                    (sin((u * 6f + v * 3f) * 2f * PI.toFloat()) * 0.5f + 0.5f) * 0.16f +
                    (cos((u * 4f - v * 9f) * 2f * PI.toFloat()) * 0.5f + 0.5f) * 0.14f
                heights[y * size + x] = h

                // Seamless Voronoi F2 - F1 edge ridge => authentic sharp water caustics!
                val fx = u * cellCount
                val fy = v * cellCount
                val ix = floor(fx).toInt()
                val iy = floor(fy).toInt()
                var d1 = 99f
                var d2 = 99f
                for (oy in -1..1) {
                    for (ox in -1..1) {
                        val ncx = ((ix + ox) % cellCount + cellCount) % cellCount
                        val ncy = ((iy + oy) % cellCount + cellCount) % cellCount
                        val pi = ncy * cellCount + ncx
                        var px = ptsX[pi]
                        var py = ptsY[pi]
                        // Wrap neighbor offset correctly
                        if (ix + ox < 0) px -= cellCount
                        else if (ix + ox >= cellCount) px += cellCount
                        if (iy + oy < 0) py -= cellCount
                        else if (iy + oy >= cellCount) py += cellCount
                        val dx = fx - px
                        val dy = fy - py
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist < d1) {
                            d2 = d1; d1 = dist
                        } else if (dist < d2) {
                            d2 = dist
                        }
                    }
                }
                val edge = (1f - ((d2 - d1) / 0.24f).coerceIn(0f, 1f))
                caustics[y * size + x] = edge * edge * edge
            }
        }

        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            val ym = (y - 1 + size) % size
            val yp = (y + 1) % size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val xm = (x - 1 + size) % size
                val xp = (x + 1) % size
                val dhdu = (heights[y * size + xp] - heights[y * size + xm]) * 6.5f
                val dhdv = (heights[yp * size + x] - heights[ym * size + x]) * 6.5f
                val r = (0.5f + dhdu * 0.5f).coerceIn(0f, 1f) * 255f
                val g = (0.5f + dhdv * 0.5f).coerceIn(0f, 1f) * 255f
                val b = caustics[y * size + x].coerceIn(0f, 1f) * 255f
                val foamBase = fbm(u, v, 8, 3, 149)
                val foam = ((foamBase - 0.56f) * 2.8f + caustics[y * size + x] * 0.42f).coerceIn(0f, 1f) * 255f
                px[y * size + x] = argb(foam, r, g, b)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Rounded Voronoi-packed Ardèche limestone river pebbles with convex lighting,
     * warm cream/buff/slate-grey stone hues, and crisp dark crevices between stones.
     */
    private fun genPebbleBeach(size: Int): Bitmap {
        val cells = 12
        val ptsX = FloatArray(cells * cells)
        val ptsY = FloatArray(cells * cells)
        val colR = FloatArray(cells * cells)
        val colG = FloatArray(cells * cells)
        val colB = FloatArray(cells * cells)
        for (cy in 0 until cells) {
            for (cx in 0 until cells) {
                val i = cy * cells + cx
                ptsX[i] = cx + 0.16f + hash2(cx, cy, 43) * 0.68f
                ptsY[i] = cy + 0.16f + hash2(cx, cy, 83) * 0.68f
                val tone = hash2(cx, cy, 101)
                val tint = hash2(cx, cy, 137)
                // Sun-bleached ivory, warm ochre limestone, and cool grey river slate pebbles
                when {
                    tint < 0.30f -> {
                        colR[i] = 170f + tone * 52f
                        colG[i] = 174f + tone * 50f
                        colB[i] = 178f + tone * 48f
                    }
                    tint < 0.72f -> {
                        colR[i] = 204f + tone * 44f
                        colG[i] = 194f + tone * 42f
                        colB[i] = 176f + tone * 40f
                    }
                    else -> {
                        colR[i] = 216f + tone * 34f
                        colG[i] = 200f + tone * 32f
                        colB[i] = 166f + tone * 28f
                    }
                }
            }
        }

        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val fx = u * cells
                val fy = v * cells
                val ix = floor(fx).toInt()
                val iy = floor(fy).toInt()
                var d1 = 99f
                var d2 = 99f
                var bestI = 0
                var bestDx = 0f
                var bestDy = 0f
                for (oy in -1..1) {
                    for (ox in -1..1) {
                        val ncx = ((ix + ox) % cells + cells) % cells
                        val ncy = ((iy + oy) % cells + cells) % cells
                        val pi = ncy * cells + ncx
                        var ppx = ptsX[pi]
                        var ppy = ptsY[pi]
                        if (ix + ox < 0) ppx -= cells
                        else if (ix + ox >= cells) ppx += cells
                        if (iy + oy < 0) ppy -= cells
                        else if (iy + oy >= cells) ppy += cells
                        val dx = fx - ppx
                        val dy = fy - ppy
                        val d = sqrt(dx * dx + dy * dy)
                        if (d < d1) {
                            d2 = d1; d1 = d; bestI = pi; bestDx = dx; bestDy = dy
                        } else if (d < d2) {
                            d2 = d
                        }
                    }
                }
                val border = ((d2 - d1) / 0.14f).coerceIn(0f, 1f)
                val dome = sqrt((1f - (d1 / 0.62f).coerceIn(0f, 1f).let { it * it }).coerceAtLeast(0f))
                val sunN = (-bestDx * 0.45f - bestDy * 0.45f + dome * 0.85f).coerceIn(0.45f, 1.18f)
                val micro = (tileNoise(u, v, 64, 59) - 0.5f) * 18f
                val shade = (0.34f + border * 0.66f) * sunN
                px[y * size + x] = rgb(colR[bestI] * shade + micro, colG[bestI] * shade + micro, colB[bestI] * shade + micro)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Weathered Ardèche ashlar limestone masonry courses for Pont de Balazuc stone bridge
     * and medieval cliffside village walls (running bond blocks, mortar recesses, warm variation).
     */
    private fun genMasonryStone(size: Int): Bitmap {
        val rows = 8
        val cols = 4
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            val ry = v * rows
            val rIdx = floor(ry).toInt()
            val rf = ry - rIdx
            val rowOff = if ((rIdx and 1) == 1) 0.5f else 0.0f
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val cx = (u * cols + rowOff)
                val cIdx = ((floor(cx).toInt() % cols) + cols) % cols
                val cf = cx - floor(cx)

                val mortarH = minOf(rf, 1f - rf)
                val mortarV = minOf(cf, 1f - cf) * 2.0f
                val isMortar = mortarH < 0.07f || mortarV < 0.06f
                val stoneVar = hash2(cIdx, rIdx, 97)
                val grit = (fbm(u, v, 8, 3, 21) - 0.5f) * 34f
                val fine = (tileNoise(u, v, 48, 37) - 0.5f) * 22f

                if (isMortar) {
                    val m = 112f + grit * 0.45f + fine * 0.5f
                    px[y * size + x] = rgb(m * 1.02f, m * 0.98f, m * 0.90f)
                } else {
                    val bevel = (minOf(mortarH / 0.14f, 1f) * minOf(mortarV / 0.12f, 1f)).coerceIn(0.75f, 1f)
                    val lum = (196f + (stoneVar - 0.5f) * 36f + grit + fine) * bevel
                    px[y * size + x] = rgb(lum * 1.04f, lum * 0.97f, lum * 0.85f)
                }
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Authentic Provence/Ardèche rounded barrel roof tiles (tuiles canal) with convex cylindrical
     * shading, course overlap step shadows, and weathered terracotta/ochre/sienna color variation.
     */
    private fun genTerracottaRoof(size: Int): Bitmap {
        val cols = 10
        val rows = 6
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            val ry = v * rows
            val rIdx = floor(ry).toInt()
            val rf = ry - rIdx
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val cx = u * cols
                val cIdx = floor(cx).toInt()
                val cf = cx - cIdx

                val tileVar = hash2(cIdx, rIdx, 163)
                val curve = sin(cf * PI.toFloat()) // Rounded barrel crest
                val overlapAO = if (rf < 0.14f) 0.58f + (rf / 0.14f) * 0.42f else 1.0f
                val troughAO = 0.64f + curve * 0.42f
                val grit = (tileNoise(u, v, 48, 79) - 0.5f) * 20f
                val shade = troughAO * overlapAO

                val r = (188f + (tileVar - 0.5f) * 48f + grit) * shade
                val g = (104f + (tileVar - 0.5f) * 34f + grit * 0.7f) * shade
                val b = (68f + (tileVar - 0.5f) * 24f + grit * 0.5f) * shade
                px[y * size + x] = rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }
}
