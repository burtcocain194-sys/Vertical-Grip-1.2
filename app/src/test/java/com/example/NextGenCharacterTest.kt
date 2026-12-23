package com.example

import com.example.engine3d.ClimbingPostureSolver
import com.example.engine3d.ElenaSkinnedModel
import com.example.engine3d.MeshBuilders
import com.example.engine3d.NextGenJuliaMeshes
import com.example.engine3d.SkinnedMeshData
import com.example.model.CareerCatalog
import com.example.model.HairStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NextGenCharacterTest {

    @Test
    fun chestFacesWallAndKneesBendTowardWall() {
        for (stance in ClimbingPostureSolver.StancePreset.entries) {
            val posture = ClimbingPostureSolver.solve(
                ClimbingPostureSolver.presetTargets(stance, 0.97f),
                heightScale = 0.97f
            )
            assertTrue(
                "Brust muss zur Wand (-Z) zeigen bei $stance (torsoFwd.z=${posture.torsoFwd.z})",
                posture.torsoFwd.z < -0.5f
            )
            val hipFootMidLZ = (posture.hipL.z + posture.footL.z) * 0.5f
            val hipFootMidRZ = (posture.hipR.z + posture.footR.z) * 0.5f
            assertTrue(
                "Linkes Knie muss zur Wand (-Z) beugen bei $stance (knee=${posture.kneeL.z}, mid=$hipFootMidLZ)",
                posture.kneeL.z < hipFootMidLZ
            )
            assertTrue(
                "Rechtes Knie muss zur Wand (-Z) beugen bei $stance (knee=${posture.kneeR.z}, mid=$hipFootMidRZ)",
                posture.kneeR.z < hipFootMidRZ
            )
        }
    }

    @Test
    fun overhangExtendsArmsAndSlabBendsArms() {
        val overhang = ClimbingPostureSolver.solve(
            ClimbingPostureSolver.presetTargets(ClimbingPostureSolver.StancePreset.OVERHANG, 0.97f),
            heightScale = 0.97f
        )
        val slab = ClimbingPostureSolver.solve(
            ClimbingPostureSolver.presetTargets(ClimbingPostureSolver.StancePreset.SLAB, 0.97f),
            heightScale = 0.97f
        )
        val avgOverhangArm = (overhang.leftArmAngleDeg + overhang.rightArmAngleDeg) * 0.5f
        val avgSlabArm = (slab.leftArmAngleDeg + slab.rightArmAngleDeg) * 0.5f

        assertTrue(
            "Überhang muss deutlich gestrecktere Arme haben als Platte (Überhang=${avgOverhangArm}°, Platte=${avgSlabArm}°)",
            avgOverhangArm > avgSlabArm + 25f
        )
        assertTrue(
            "Überhang-Arme sollten weitgehend gestreckt sein (got ${avgOverhangArm}°)",
            avgOverhangArm >= 145f
        )
        assertTrue(
            "Platten-Arme sollten gebeugt sein (got ${avgSlabArm}°)",
            avgSlabArm <= 118f
        )
    }

    @Test
    fun skillFactorsAndWishStickMomentumDrivePosture() {
        val vertical = ClimbingPostureSolver.presetTargets(ClimbingPostureSolver.StancePreset.VERTICAL, 0.97f)
        val weak = ClimbingPostureSolver.solve(vertical, heightScale = 0.97f, strengthFactor = 0.30f, energyFactor = 0.6f)
        val strong = ClimbingPostureSolver.solve(vertical, heightScale = 0.97f, strengthFactor = 1.15f, energyFactor = 1.0f)
        assertTrue(
            "Höhere Kraft muss Hüfte weiter anheben (stark=${strong.pelvis.y}, schwach=${weak.pelvis.y})",
            strong.pelvis.y > weak.pelvis.y
        )

        val stiff = ClimbingPostureSolver.solve(vertical, heightScale = 0.97f, flexibilityFactor = 0.1f)
        val flex = ClimbingPostureSolver.solve(vertical, heightScale = 0.97f, flexibilityFactor = 0.95f)
        val stiffSpan = abs(stiff.kneeR.x - stiff.kneeL.x)
        val flexSpan = abs(flex.kneeR.x - flex.kneeL.x)
        assertTrue(
            "Höhere Flexibilität muss Knie weiter öffnen (flex=$flexSpan, stiff=$stiffSpan)",
            flexSpan > stiffSpan
        )

        val windUp = ClimbingPostureSolver.solve(
            vertical, heightScale = 0.97f, momentumVec = ClimbingPostureSolver.Vec2Like(0f, -1.8f)
        )
        val dynoUp = ClimbingPostureSolver.solve(
            vertical, heightScale = 0.97f, momentumVec = ClimbingPostureSolver.Vec2Like(0f, 2.2f)
        )
        assertTrue(
            "Wish-Stick Dyno-Impuls muss Körperschwerpunkt sichtbar nach oben treiben (dyno=${dynoUp.pelvis.y}, dip=${windUp.pelvis.y})",
            dynoUp.pelvis.y > windUp.pelvis.y + 0.08f
        )
    }

    @Test
    fun fiveCharactersExistWithElenaFixedPonytail() {
        val ids = CareerCatalog.characters.map { it.id }
        assertEquals(5, CareerCatalog.characters.size)
        assertTrue(ids.containsAll(listOf("julia", "sunny", "johnny", "gary", "elena")))
        val elena = CareerCatalog.characterById("elena")
        assertEquals(HairStyle.HIGH_PONYTAIL_FIXED, elena.appearance.hairStyle)
    }

    @Test
    fun elenaSkinnedModelIsValidWithNormalizedWeights() {
        val (belt, acc) = ElenaSkinnedModel.buildHarnessAndChalkBag()
        val meshes = listOf(
            "headAndNeck" to ElenaSkinnedModel.buildHeadAndNeckSkin(),
            "eyeballs" to ElenaSkinnedModel.buildEyeballs(),
            "lashes" to ElenaSkinnedModel.buildLashesAndBrows(true),
            "brows" to ElenaSkinnedModel.buildLashesAndBrows(false),
            "hair" to ElenaSkinnedModel.buildHairHoodAndPonytail(),
            "hairband" to ElenaSkinnedModel.buildHairband(),
            "shirt" to ElenaSkinnedModel.buildMerinoShirt(),
            "armL" to ElenaSkinnedModel.buildSkinnedArm(true),
            "armR" to ElenaSkinnedModel.buildSkinnedArm(false),
            "shorts" to ElenaSkinnedModel.buildSoftshellShorts(),
            "legL" to ElenaSkinnedModel.buildSkinnedLeg(true),
            "legR" to ElenaSkinnedModel.buildSkinnedLeg(false),
            "shoeUpper" to ElenaSkinnedModel.buildClimbingShoes(false),
            "shoeSole" to ElenaSkinnedModel.buildClimbingShoes(true),
            "harnessBelt" to belt,
            "harnessAcc" to acc
        )
        for ((name, m) in meshes) {
            val vertCount = m.vertexCount
            assertTrue("Elena $name vertex count $vertCount exceeds Short index limit", vertCount in 4..32767)
            assertTrue("Elena $name indices must be triangles", m.indexCount % 3 == 0 && m.indexCount >= 6)
            for (v in m.vertices) {
                assertTrue("Elena $name has non-finite vertex", v.isFinite())
            }
            for (i in 0 until vertCount) {
                val base = i * SkinnedMeshData.STRIDE_FLOATS
                val wSum = m.vertices[base + 12] + m.vertices[base + 13] + m.vertices[base + 14] + m.vertices[base + 15]
                assertTrue("Elena $name vertex $i weights must sum to 1 (got $wSum)", abs(wSum - 1f) < 0.002f)
                for (k in 0..3) {
                    val bi = m.vertices[base + 8 + k]
                    assertTrue("Elena $name vertex $i bone index out of range: $bi", bi in 0f..15f)
                }
            }
            for (idx in m.indices) {
                val i = idx.toInt() and 0xFFFF
                assertTrue("Elena $name index out of bounds: $i >= $vertCount", i < vertCount)
            }
        }
    }

    @Test
    fun elenaHairCoversCrownAboveBrowsAndShoesSitFlatOnZero() {
        val head = ElenaSkinnedModel.buildHeadAndNeckSkin()
        val hair = ElenaSkinnedModel.buildHairHoodAndPonytail()
        val sole = ElenaSkinnedModel.buildClimbingShoes(true)

        var maxHeadY = Float.NEGATIVE_INFINITY
        for (i in 0 until head.vertexCount) {
            val y = head.vertices[i * SkinnedMeshData.STRIDE_FLOATS + 1]
            if (y > maxHeadY) maxHeadY = y
        }

        var maxHairY = Float.NEGATIVE_INFINITY
        var minFrontHairY = Float.POSITIVE_INFINITY
        var maxFrontHairZ = Float.NEGATIVE_INFINITY
        for (i in 0 until hair.vertexCount) {
            val base = i * SkinnedMeshData.STRIDE_FLOATS
            val y = hair.vertices[base + 1]
            val z = hair.vertices[base + 2]
            if (y > maxHairY) maxHairY = y
            if (z > 0.04f) {
                if (y < minFrontHairY) minFrontHairY = y
                if (z > maxFrontHairZ) maxFrontHairZ = z
            }
        }

        val browTopY = ElenaSkinnedModel.HEAD_CENTER_Y + ElenaSkinnedModel.BROW_Y_LOCAL + 0.006f
        assertTrue(
            "Haarhaube muss Schädeldecke vollständig abdecken (hair=$maxHairY, head=$maxHeadY)",
            maxHairY > maxHeadY + 0.008f
        )
        assertTrue(
            "Vorderer Haaransatz muss sauber über den Augenbrauen liegen (hairFrontMin=$minFrontHairY, browTop=$browTopY)",
            minFrontHairY > browTopY + 0.008f
        )
        assertTrue(
            "Haarhaube darf nicht wie ein Schirm abstehen (maxFrontHairZ=$maxFrontHairZ)",
            maxFrontHairZ < 0.11f
        )

        var minSoleY = Float.POSITIVE_INFINITY
        for (i in 0 until sole.vertexCount) {
            val y = sole.vertices[i * SkinnedMeshData.STRIDE_FLOATS + 1]
            if (y < minSoleY) minSoleY = y
        }
        assertTrue(
            "Kletterschuh-Sohle muss exakt plan auf Boden y=0 liegen (minSoleY=$minSoleY)",
            abs(minSoleY) < 0.005f
        )
    }

    @Test
    fun nextGenJuliaMeshesAreValidAndWithinShortLimits() {
        val (hCore, hMid, hWisps) = NextGenJuliaMeshes.buildJuliaHairCardLayers()
        val meshes = listOf(
            "head" to NextGenJuliaMeshes.buildSeamlessHead(),
            "eyeball" to NextGenJuliaMeshes.buildEyeballMesh(),
            "lash" to NextGenJuliaMeshes.buildLashAndBrowMesh(true),
            "brow" to NextGenJuliaMeshes.buildLashAndBrowMesh(false),
            "scalp" to NextGenJuliaMeshes.buildScalpCap(),
            "hairCore" to hCore,
            "hairMid" to hMid,
            "hairWisps" to hWisps,
            "torso" to NextGenJuliaMeshes.buildAthleticTorso(),
            "collar" to NextGenJuliaMeshes.buildRibbedRing(0.068f, 0.056f, 0.032f, 0.14f)
        )
        for ((name, m) in meshes) {
            val vertCount = m.vertices.size / MeshBuilders.STRIDE_FLOATS
            assertTrue("$name vertex count $vertCount exceeds Short index limit", vertCount in 4..32767)
            assertTrue("$name indices must be triangles", m.indexCount % 3 == 0 && m.indexCount >= 6)
            for (v in m.vertices) {
                assertTrue("$name has non-finite vertex", v.isFinite())
            }
            for (idx in m.indices) {
                val i = idx.toInt() and 0xFFFF
                assertTrue("$name index out of bounds: $i >= $vertCount", i < vertCount)
            }
        }
    }
}
