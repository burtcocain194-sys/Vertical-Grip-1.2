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
 * Generates crisp, seamless tileable OpenGL ES 3.0 textures matching the Indoor & Outdoor
 * material sets (Bild 2 & Bild 3):
 * - Indoor plywood with M10 T-nut grid & chalk streaks
 * - Indoor matte unperforated friction panels with joints & chalk residue
 * - Rough polyurethane hold grip texture
 * - Dark rubber/textile hall crash-pad mat with seams & chalk smudges
 * - Braided dynamic kernmantle climbing ropes (indoor red/black & outdoor green/orange)
 * - Outdoor forest dirt / gravel / roots ground texture
 * - Weathered timber wood grain & sunlit grass meadow
 * - Karst limestone / granite rock detail texture
 */
class ProceduralTextureSet {
    var plywoodTnut: Int = 0
        private set
    var plywoodPlain: Int = 0
        private set
    var holdResin: Int = 0
        private set
    var hallMat: Int = 0
        private set
    var ropeIndoor: Int = 0
        private set
    var ropeOutdoor: Int = 0
        private set
    var outdoorGround: Int = 0
        private set
    var woodGrain: Int = 0
        private set
    var parkGrass: Int = 0
        private set
    var rockDetail: Int = 0
        private set
    var dogboneSling: Int = 0
        private set
    var harnessWebbing: Int = 0
        private set
    var shoeUpper: Int = 0
        private set
    var skinMicro: Int = 0
        private set

    fun init() {
        if (ropeOutdoor != 0) return
        ropeOutdoor = uploadBitmap(genBraidedRope(128, intArrayOf(78, 118, 62), intArrayOf(228, 122, 34), intArrayOf(198, 196, 178)))
        woodGrain = uploadBitmap(genWoodGrain(128))
        dogboneSling = uploadBitmap(genDogboneWebbing(64, 128))
        harnessWebbing = uploadBitmap(genHarnessWebbing(128, 128))
        shoeUpper = uploadBitmap(genShoeUpper(128))
        skinMicro = uploadBitmap(genSkinMicro(128))
    }

    fun release() {
        val ids = intArrayOf(
            plywoodTnut, plywoodPlain, holdResin, hallMat,
            ropeIndoor, ropeOutdoor, outdoorGround, woodGrain, parkGrass, rockDetail,
            dogboneSling, harnessWebbing, shoeUpper, skinMicro
        ).filter { it != 0 }.toIntArray()
        if (ids.isNotEmpty()) GLES30.glDeleteTextures(ids.size, ids, 0)
        plywoodTnut = 0
        plywoodPlain = 0
        holdResin = 0
        hallMat = 0
        ropeIndoor = 0
        ropeOutdoor = 0
        outdoorGround = 0
        woodGrain = 0
        parkGrass = 0
        rockDetail = 0
        dogboneSling = 0
        harnessWebbing = 0
        shoeUpper = 0
        skinMicro = 0
    }

    private fun uploadBitmap(bmp: Bitmap): Int {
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

    private fun fbm(u: Float, v: Float, baseFreq: Int, seed: Int = 0): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = baseFreq
        var norm = 0f
        repeat(4) { i ->
            sum += tileNoise(u, v, freq, seed + i * 19) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2
        }
        return sum / norm
    }

    private fun clampByte(v: Float): Int = v.coerceIn(0f, 255f).toInt()

    private fun rgb(r: Float, g: Float, b: Float): Int =
        Color.rgb(clampByte(r), clampByte(g), clampByte(b))

    /** Bild 2 top-left: Birch/resin wall panel with M10 T-nut grid & chalk streaks. */
    private fun genPlywoodTnut(size: Int): Bitmap {
        val px = IntArray(size * size)
        val gridCols = 6
        val gridRows = 6
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val grain = fbm(u, v, 8, 11)
                val fine = tileNoise(u, v, 64, 3)
                val chalk = ((fbm(u * 1.0f, v * 1.0f, 4, 37) - 0.58f) * 3.0f).coerceIn(0f, 1f)
                val scratch = if (abs(tileNoise(u, v, 32, 91) - 0.5f) < 0.015f) 0.07f else 0f

                var lum = 198f + (grain - 0.5f) * 32f + (fine - 0.5f) * 18f - scratch * 40f
                var r = lum + chalk * 38f
                var g = lum * 0.985f + chalk * 38f
                var b = lum * 0.945f + chalk * 40f

                // Staggered M10 T-nut holes (offset alternating rows slightly like real climbing walls)
                val rowIdx = floor(v * gridRows).toInt()
                val uOffset = if ((rowIdx and 1) == 1) 0.5f else 0f
                val gx = ((u * gridCols + uOffset) % 1f) - 0.5f
                val gy = ((v * gridRows) % 1f) - 0.5f
                val dHole = sqrt(gx * gx + gy * gy)
                if (dHole < 0.088f) {
                    // Deep dark threaded hole interior
                    val rim = ((dHole - 0.060f) / 0.028f).coerceIn(0f, 1f)
                    val mult = 0.22f + rim * 0.25f
                    r *= mult; g *= mult; b *= mult
                } else if (dHole < 0.115f) {
                    // Subtle metallic chamfered T-nut bevel ring
                    r = r * 0.55f + 78f
                    g = g * 0.55f + 78f
                    b = b * 0.55f + 80f
                }
                px[y * size + x] = rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 2 top-right: Unperforated matte friction wall panels with subtle joints & chalk dust. */
    private fun genPlywoodPlain(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val base = fbm(u, v, 8, 53)
                val grit = tileNoise(u, v, 64, 7)
                val chalk = ((fbm(u, v, 4, 71) - 0.60f) * 3.1f).coerceIn(0f, 1f)
                var lum = 204f + (base - 0.5f) * 28f + (grit - 0.5f) * 24f

                // Subtle horizontal & staggered vertical panel seams
                val seamH = abs((v * 2f) % 1f)
                val row = floor(v * 2f).toInt()
                val seamV = abs(((u + row * 0.5f) * 2f) % 1f)
                if (seamH < 0.012f || seamV < 0.010f) lum *= 0.62f
                else if (seamH < 0.022f || seamV < 0.020f) lum *= 0.88f

                px[y * size + x] = rgb(lum + chalk * 36f, lum * 0.99f + chalk * 36f, lum * 0.95f + chalk * 38f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 2 middle: Grainy rough polyurethane climbing hold surface with subtle magnesia dusting. */
    private fun genHoldResin(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val macro = fbm(u, v, 8, 17)
                val grit = tileNoise(u, v, 64, 29)
                val micro = tileNoise(u, v, 128, 41)
                val chalk = ((fbm(u, v, 6, 83) - 0.56f) * 2.4f).coerceIn(0f, 0.55f)
                val lum = 196f + (macro - 0.5f) * 36f + (grit - 0.5f) * 44f + (micro - 0.5f) * 22f
                px[y * size + x] = rgb(lum + chalk * 48f, lum + chalk * 48f, lum + chalk * 48f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 2 bottom-left: Dark rubber/textile hall crash-pad mat weave with seams & chalk smudges. */
    private fun genHallMat(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val weaveX = sin(u * 128f * PI.toFloat())
                val weaveY = sin(v * 128f * PI.toFloat())
                val weave = (weaveX * weaveY) * 14f
                val wear = (fbm(u, v, 8, 23) - 0.5f) * 26f
                val chalk = ((fbm(u, v, 4, 67) - 0.62f) * 2.8f).coerceIn(0f, 0.72f)
                var lum = 165f + weave + wear

                // Subtle crash-pad tile joint
                if (u < 0.015f || u > 0.985f || v < 0.015f || v > 0.985f) {
                    lum *= 0.42f
                }
                px[y * size + x] = rgb(lum + chalk * 72f, lum + chalk * 72f, lum + chalk * 76f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 2 & 3 bottom-right: Braided dynamic kernmantle climbing rope diamond sheath weave. */
    private fun genBraidedRope(size: Int, primary: IntArray, tracer: IntArray, fleck: IntArray): Bitmap {
        val px = IntArray(size * size)
        val diagFreq = 12f
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val d1 = sin((u * diagFreq + v * diagFreq) * PI.toFloat())
                val d2 = sin((u * diagFreq - v * diagFreq) * PI.toFloat())
                val strand = (d1 * d2)
                val fiberShade = 0.76f + 0.24f * abs(strand)
                val fiberMicro = (tileNoise(u, v, 64, 5) - 0.5f) * 0.14f

                val cellA = floor(u * diagFreq + v * diagFreq).toInt()
                val cellB = floor(u * diagFreq - v * diagFreq).toInt()
                val isTracer = ((cellA + cellB) and 3) == 0 && abs(d1) > 0.25f
                val isFleck = ((cellA - cellB) and 7) == 2 && abs(d2) > 0.45f
                val col = when {
                    isTracer -> tracer
                    isFleck -> fleck
                    else -> primary
                }
                val s = (fiberShade + fiberMicro).coerceIn(0.45f, 1.15f)
                px[y * size + x] = rgb(col[0] * s, col[1] * s, col[2] * s)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 3 bottom-left: Outdoor forest floor, dirt, gravel stones & roots. */
    private fun genOutdoorGround(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val dirt = fbm(u, v, 8, 13)
                val grit = tileNoise(u, v, 64, 31)
                val pebbles = tileNoise(u, v, 24, 97)
                val moss = ((fbm(u, v, 4, 47) - 0.58f) * 2.5f).coerceIn(0f, 1f)

                var r = 132f + dirt * 60f + (grit - 0.5f) * 44f
                var g = 114f + dirt * 52f + (grit - 0.5f) * 40f
                var b = 88f + dirt * 40f + (grit - 0.5f) * 34f

                if (pebbles > 0.78f) {
                    val pLum = 180f + (grit - 0.5f) * 40f
                    r = r * 0.3f + pLum * 0.7f
                    g = g * 0.3f + pLum * 0.68f
                    b = b * 0.3f + pLum * 0.64f
                }
                // Subtle olive moss patches
                r = r * (1f - moss * 0.45f) + 92f * (moss * 0.45f)
                g = g * (1f - moss * 0.45f) + 122f * (moss * 0.45f)
                b = b * (1f - moss * 0.45f) + 64f * (moss * 0.45f)
                px[y * size + x] = rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Weathered timber wood grain for playground beams, park benches & tree trunks. */
    private fun genWoodGrain(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val warp = fbm(u, v, 4, 61) * 0.35f
                val rings = sin((u * 14f + warp * 8f) * 2f * PI.toFloat()) * 0.5f + 0.5f
                val fine = tileNoise(u, v, 48, 9)
                val lum = 158f + rings * 58f + (fine - 0.5f) * 26f
                px[y * size + x] = rgb(lum * 1.05f, lum * 0.94f, lum * 0.80f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Textured sunlit meadow grass for playground & slackline park. */
    private fun genParkGrass(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val patch = fbm(u, v, 8, 73)
                val blade = tileNoise(u, v, 64, 21)
                val lum = 165f + (patch - 0.5f) * 48f + (blade - 0.5f) * 38f
                px[y * size + x] = rgb(lum * 0.86f, lum * 1.06f, lum * 0.78f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Bild 3 top: Weathered karst limestone & granite micro-fractures, strata & chalk hints. */
    private fun genRockDetail(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val strata = sin((v * 8f + fbm(u, v, 4, 2) * 1.8f) * 2f * PI.toFloat()) * 0.5f + 0.5f
                val macro = fbm(u, v, 8, 43)
                val grain = tileNoise(u, v, 64, 15)
                val crackRaw = abs(fbm(u, v, 6, 89) - 0.5f)
                val crack = if (crackRaw < 0.025f) (crackRaw / 0.025f) else 1f
                val chalk = ((fbm(u, v, 6, 103) - 0.66f) * 3.2f).coerceIn(0f, 0.55f)

                var lum = (152f + macro * 52f + strata * 22f + (grain - 0.5f) * 38f) * (0.58f + crack * 0.42f)
                lum = lum + chalk * 52f
                px[y * size + x] = rgb(lum * 1.01f, lum * 0.99f, lum * 0.95f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Crisp white woven nylon sport-climbing dogbone webbing (Bandschlinge) matching reference photo Bild 4:
     * fine bright-white textile weave with 5 vivid red horizontal bar-tack reinforcement stitching bars.
     */
    private fun genDogboneWebbing(width: Int, height: Int): Bitmap {
        val px = IntArray(width * height)
        for (y in 0 until height) {
            val v = y.toFloat() / height
            val weaveY = sin(v * 98f * 2f * PI.toFloat()) * 0.5f + 0.5f
            for (x in 0 until width) {
                val u = x.toFloat() / width
                // Wrap U symmetrically across both front (u=0.25) and back (u=0.75) faces of the sling tube
                val faceU = abs(((u * 2f) % 1f) - 0.5f) * 2f // 0 at center of flat face, 1 at side edge
                val weaveX = sin(u * 74f * 2f * PI.toFloat()) * 0.5f + 0.5f
                val grain = (weaveX * 0.55f + weaveY * 0.45f - 0.5f) * 14f

                // Pure crisp white woven nylon webbing with softly shaded folded side edges
                val edgeShade = 1f - faceU * faceU * 0.14f
                var r = (242f + grain) * edgeShade
                var g = (241f + grain) * edgeShade
                var b = (237f + grain) * edgeShade

                // Subtle gray longitudinal selvage stitch lines along outer edges
                if (faceU in 0.72f..0.78f && sin(v * 116f * 2f * PI.toFloat()) > 0.1f) {
                    r *= 0.86f; g *= 0.86f; b *= 0.86f
                }

                // Five stacked vivid RED horizontal bar-tack reinforcement stitch bars across the middle waist
                if (faceU < 0.52f) {
                    val bar0 = v in 0.255f..0.305f
                    val bar1 = v in 0.355f..0.405f
                    val bar2 = v in 0.455f..0.505f
                    val bar3 = v in 0.555f..0.605f
                    val bar4 = v in 0.655f..0.705f
                    if (bar0 || bar1 || bar2 || bar3 || bar4) {
                        val zigZag = sin(u * 132f * 2f * PI.toFloat() + if (v * 200f % 2f > 1f) 1.2f else 0f)
                        if (zigZag > -0.58f) {
                            r = 216f + grain * 0.4f
                            g = 36f + grain * 0.25f
                            b = 34f + grain * 0.25f
                        }
                    }
                }

                // Subtle top/bottom sewn loop crease shadow
                if (v < 0.08f || v > 0.92f) {
                    r *= 0.87f; g *= 0.87f; b *= 0.87f
                }
                px[y * width + x] = rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Neutral-bright climbing harness webbing UV map: ballistic nylon twill weave,
     * horizontal padded comfort channels, crisp edge piping lines, and diagonal bar-tack stitches.
     * Tinted cleanly by each character's harness color in the shader.
     */
    private fun genHarnessWebbing(width: Int, height: Int): Bitmap {
        val px = IntArray(width * height)
        for (y in 0 until height) {
            val v = y.toFloat() / height
            val edgeBand = (v < 0.08f || v > 0.92f)
            val piping = (v in 0.08f..0.13f || v in 0.87f..0.92f)
            val centerRib = abs(v - 0.5f) < 0.045f
            val channel = sin(v * 6f * PI.toFloat()) * 0.5f + 0.5f
            for (x in 0 until width) {
                val u = x.toFloat() / width
                // Fine ballistic nylon cross-weave
                val warp = sin((u * 48f) * 2f * PI.toFloat()) * 0.5f + 0.5f
                val weft = sin((v * 34f) * 2f * PI.toFloat()) * 0.5f + 0.5f
                val weave = (warp * 0.55f + weft * 0.45f - 0.5f) * 26f
                val micro = (tileNoise(u, v, 32, 131) - 0.5f) * 14f

                var lum = 186f + channel * 24f + weave + micro
                // Breathable inner mesh dimples in padded zone
                if (v in 0.22f..0.78f) {
                    val cellU = ((u * 24f) % 1f) - 0.5f
                    val cellV = ((v * 10f) % 1f) - 0.5f
                    val dCell = sqrt(cellU * cellU + cellV * cellV)
                    if (dCell < 0.20f) lum -= 24f * (1f - dCell / 0.20f)
                }
                if (piping) lum = 238f + micro * 0.5f
                if (edgeBand) lum *= 0.72f
                if (centerRib) lum = 160f + warp * 22f

                // Periodic stitched bar-tack reinforcement panels along the waist/leg belt
                val panelU = (u * 4f) % 1f
                if (panelU in 0.42f..0.52f && v in 0.16f..0.84f) {
                    val zig = abs(((v * 16f) % 1f) - 0.5f)
                    val stitch = (sin(v * 52f * PI.toFloat()) > -0.2f) && (panelU in 0.43f..0.445f || panelU in 0.495f..0.51f)
                    val cross = abs(panelU - 0.47f) < 0.025f && zig < 0.10f
                    if (stitch || cross) lum = 246f
                }
                px[y * width + x] = rgb(lum, lum, lum * 1.01f)
            }
        }
        return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Neutral-bright climbing shoe microfiber suede UV map with fine grain,
     * breathable micro-perforations, and double-row vamp stitching.
     */
    private fun genShoeUpper(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val suede = (fbm(u, v, 8, 151) - 0.5f) * 28f
                val nap = (tileNoise(u, v, 48, 173) - 0.5f) * 22f
                var lum = 198f + suede + nap

                // Subtle toe-box seam & ankle collar border
                if (abs(v - 0.28f) < 0.015f || abs(v - 0.80f) < 0.015f) {
                    val dash = sin(u * 64f * PI.toFloat()) > 0.0f
                    lum = if (dash) 242f else lum * 0.78f
                }
                // Breathable micro-perforation dots across the midfoot panel
                if (v in 0.34f..0.72f) {
                    val cu = ((u * 20f) % 1f) - 0.5f
                    val cv = ((v * 14f) % 1f) - 0.5f
                    if (cu * cu + cv * cv < 0.032f) lum *= 0.72f
                }
                px[y * size + x] = rgb(lum, lum * 0.995f, lum * 0.985f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * Ultra-fine neutral human skin micro-detail UV map (subtle pores & warm tone variation)
     * so UV-mapped face, hands, and limbs look smooth and lifelike at any camera zoom.
     */
    private fun genSkinMicro(size: Int): Bitmap {
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val soft = (fbm(u, v, 6, 193) - 0.5f) * 16f
                val pore = (tileNoise(u, v, 48, 211) - 0.5f) * 12f
                val lum = 204f + soft + pore
                px[y * size + x] = rgb(lum * 1.03f, lum * 0.99f, lum * 0.96f)
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }
}
