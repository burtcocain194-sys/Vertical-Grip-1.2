package com.example.data

import com.example.engine3d.BalazucGeometry
import com.example.engine3d.PontDarcGeometry
import com.example.model.ArchSide
import com.example.model.ClimbingRoute
import com.example.model.CragArea
import com.example.model.HoldType
import com.example.model.QuickdrawBolt
import com.example.model.RockHold
import com.example.model.WallAngle
import com.example.model.WallZone
import kotlin.math.sin

/**
 * Single curated outdoor destination: Pont d'Arc (Vallon-Pont-d'Arc, Ardèche, France).
 *
 * Offers 8 authentic limestone routes split evenly across BOTH climbable sides of the natural arch:
 * - 4 routes on the sunlit SOUTH face (Kajakstrand / river beach side)
 * - 4 routes on the dramatic NORTH face (Schlucht / emerald gorge side)
 *
 * Every single hold and bolt is clamped onto verified solid limestone outside the open hollow arch.
 */
object RouteCatalog {

    val crags: List<CragArea> by lazy {
        listOf(pontDarcCrag(), balazucCrag())
    }

    val allRoutes: List<ClimbingRoute> by lazy {
        crags.flatMap { it.routes }
    }

    fun getRoute(id: String): ClimbingRoute =
        allRoutes.firstOrNull { it.id == id } ?: allRoutes.first()

    fun routesForSide(side: ArchSide): List<ClimbingRoute> =
        allRoutes.filter { it.archSide == side }

    private data class RouteSpec(
        val id: String,
        val name: String,
        val grade: String,
        val difficultyLevel: Int,
        val side: ArchSide,
        val startX: Float,
        val targetMidX: Float,
        val anchorX: Float,
        val anchorY: Float,
        val overhangPercent: Int,
        val description: String,
        val zones: List<WallZone>,
        val style: LaneHoldStyle
    )

    private fun pontDarcCrag(): CragArea {
        val h = PontDarcGeometry.WORLD_HEIGHT
        val w = PontDarcGeometry.WORLD_WIDTH

        val slabVert = listOf(
            WallZone(0f, 5.2f, WallAngle.SLAB, 0f),
            WallZone(5.2f, 10.6f, WallAngle.VERTICAL, 0.06f),
            WallZone(10.6f, h, WallAngle.SLAB, 0f)
        )
        val shelfSteep = listOf(
            WallZone(0f, 4.3f, WallAngle.VERTICAL, 0.04f),
            WallZone(4.3f, 8.8f, WallAngle.STEEP, 0.24f),
            WallZone(8.8f, h, WallAngle.VERTICAL, 0.08f)
        )
        val archEdgeSteep = listOf(
            WallZone(0f, 3.8f, WallAngle.VERTICAL, 0.06f),
            WallZone(3.8f, 8.2f, WallAngle.STEEP, 0.34f),
            WallZone(8.2f, 11.4f, WallAngle.OVERHANG, 0.56f),
            WallZone(11.4f, h, WallAngle.VERTICAL, 0.10f)
        )
        val crownRoof = listOf(
            WallZone(0f, 3.6f, WallAngle.VERTICAL, 0.08f),
            WallZone(3.6f, 7.2f, WallAngle.STEEP, 0.36f),
            WallZone(7.2f, 10.8f, WallAngle.OVERHANG, 0.68f),
            WallZone(10.8f, h, WallAngle.STEEP, 0.22f)
        )

        val specs = listOf(
            // --- SÜDSEITE (Sunlit Kayak Beach Face — 7 routes, 3 to 7) ---
            RouteSpec(
                id = "pa_s_galets",
                name = "Sentier des Galets",
                grade = "3",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 2.4f,
                targetMidX = 2.6f,
                anchorX = 2.8f,
                anchorY = 9.4f,
                overhangPercent = 2,
                description = "Sehr leichte Einsteigertour auf dem sonnigen linken Kalksockel mit breiten Trittbändern und vielen Henkeln.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "pa_s_pilier_gauche",
                name = "Pilier de la Plage",
                grade = "4+",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 4.2f,
                targetMidX = 4.5f,
                anchorX = 4.1f,
                anchorY = 11.4f,
                overhangPercent = 6,
                description = "Sonniger linker Kalkpfeiler direkt über dem hellen Kieselstrand mit breiten Bändern und Henkeln.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "pa_s_figuier",
                name = "Terrasse du Figuier",
                grade = "3+",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 5.5f,
                targetMidX = 5.7f,
                anchorX = 5.6f,
                anchorY = 10.2f,
                overhangPercent = 4,
                description = "Genussvolle, griffige Kalkstufen mit kurzen Abständen zwischen den Exen — ideal zum Vorstieg üben.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "pa_s_voute_ouest",
                name = "Élan de l'Arche",
                grade = "6-",
                difficultyLevel = 3,
                side = ArchSide.SOUTH,
                startX = 6.9f,
                targetMidX = 7.8f,
                anchorX = 9.4f,
                anchorY = 11.2f,
                overhangPercent = 28,
                description = "Luftige Linie neben der Ufergrotte, die sich elegant über den linken Bogenrand in die Sonne zieht.",
                zones = archEdgeSteep,
                style = LaneHoldStyle.STEEP_TECHNICAL
            ),
            RouteSpec(
                id = "pa_s_toit_pont",
                name = "Toit du Pont",
                grade = "7",
                difficultyLevel = 4,
                side = ArchSide.SOUTH,
                startX = 18.0f,
                targetMidX = 16.4f,
                anchorX = 14.3f,
                anchorY = 11.0f,
                overhangPercent = 48,
                description = "Ausgesetzte Königslinie vom rechten Pfeiler über den markanten Bogenüberhang hoch über der smaragdgrünen Ardèche.",
                zones = crownRoof,
                style = LaneHoldStyle.OVERHANG_POWER
            ),
            RouteSpec(
                id = "pa_s_tour_est",
                name = "Falaise des Castors",
                grade = "5+",
                difficultyLevel = 2,
                side = ArchSide.SOUTH,
                startX = 21.4f,
                targetMidX = 20.9f,
                anchorX = 20.4f,
                anchorY = 12.0f,
                overhangPercent = 16,
                description = "Markanter Ostpfeiler über das charakteristische waagrechte Kalkband vorbei an der oberen Karsthöhle.",
                zones = shelfSteep,
                style = LaneHoldStyle.VERTICAL_CRIMP
            ),
            RouteSpec(
                id = "pa_s_oliviers",
                name = "Mur des Oliviers",
                grade = "4",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 23.4f,
                targetMidX = 23.2f,
                anchorX = 23.0f,
                anchorY = 10.8f,
                overhangPercent = 5,
                description = "Entspannte, sonnige Ostkante mit klaren Leisten und großzügigen Rastpositionen.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),

            // --- NORDSEITE (Dramatic Gorge Face — 7 routes, 3+ to 7+) ---
            RouteSpec(
                id = "pa_n_mousse",
                name = "Dalle de Mousse",
                grade = "3+",
                difficultyLevel = 1,
                side = ArchSide.NORTH,
                startX = 2.5f,
                targetMidX = 2.7f,
                anchorX = 2.9f,
                anchorY = 9.6f,
                overhangPercent = 3,
                description = "Leichte, schattige Einsteigerplatte an der ruhigen Schluchtseite mit bequemen Tritten.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "pa_n_balcon",
                name = "Balcon de l'Ardèche",
                grade = "5",
                difficultyLevel = 2,
                side = ArchSide.NORTH,
                startX = 4.3f,
                targetMidX = 4.8f,
                anchorX = 4.6f,
                anchorY = 11.6f,
                overhangPercent = 10,
                description = "Schluchtseite links: Fließende Kalkplatten und Querrisse mit Tiefblick auf die smaragdgrüne Flusskurve.",
                zones = slabVert,
                style = LaneHoldStyle.SLAB_CLASSIC
            ),
            RouteSpec(
                id = "pa_n_ombre",
                name = "Fraîcheur d'Ardèche",
                grade = "4",
                difficultyLevel = 1,
                side = ArchSide.NORTH,
                startX = 5.7f,
                targetMidX = 5.8f,
                anchorX = 5.9f,
                anchorY = 10.4f,
                overhangPercent = 5,
                description = "Angenehme Aufwärmroute im kühlen Schatten des Naturbogens mit gutmütigen Henkeln.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "pa_n_voute_emeraude",
                name = "Voûte d'Émeraude",
                grade = "6+",
                difficultyLevel = 3,
                side = ArchSide.NORTH,
                startX = 7.4f,
                targetMidX = 8.4f,
                anchorX = 10.6f,
                anchorY = 11.1f,
                overhangPercent = 36,
                description = "Athletische Kante direkt am Nord-Gewölbe mit freiem Blick durch den Bogen auf den sonnigen Kajakstrand.",
                zones = archEdgeSteep,
                style = LaneHoldStyle.STEEP_TECHNICAL
            ),
            RouteSpec(
                id = "pa_n_miroir",
                name = "Miroir du Canyon",
                grade = "7+",
                difficultyLevel = 4,
                side = ArchSide.NORTH,
                startX = 18.4f,
                targetMidX = 16.9f,
                anchorX = 14.8f,
                anchorY = 11.3f,
                overhangPercent = 52,
                description = "Steile Ausdauer-Linie durch die schattige Nord-Verschneidung direkt auf den höchsten Bogenabsatz.",
                zones = crownRoof,
                style = LaneHoldStyle.OVERHANG_POWER
            ),
            RouteSpec(
                id = "pa_n_grand_arc",
                name = "Grand Arc",
                grade = "6",
                difficultyLevel = 3,
                side = ArchSide.NORTH,
                startX = 21.6f,
                targetMidX = 21.2f,
                anchorX = 20.8f,
                anchorY = 12.2f,
                overhangPercent = 20,
                description = "Hoher, geschichteter Nordpfeiler über diagonal verlaufende Kalkrippen bis hinauf in die Steineichen.",
                zones = shelfSteep,
                style = LaneHoldStyle.VERTICAL_CRIMP
            ),
            RouteSpec(
                id = "pa_n_gorge",
                name = "Corniche de la Gorge",
                grade = "4+",
                difficultyLevel = 1,
                side = ArchSide.NORTH,
                startX = 23.6f,
                targetMidX = 23.4f,
                anchorX = 23.2f,
                anchorY = 11.0f,
                overhangPercent = 6,
                description = "Abwechslungsreiche, gut gesicherte Genussroute am rechten Schluchtrand.",
                zones = slabVert,
                style = LaneHoldStyle.BEGINNER_JUGS
            )
        )

        val rawRoutes = specs.map { spec ->
            buildArchRoute(
                spec = spec,
                cragId = PontDarcGeometry.CRAG_ID,
                cragName = "Pont d'Arc · Ardèche",
                cragGradeRange = "3–7+",
                width = w,
                height = h
            )
        }

        // Only attach companion holds/bolts from routes on the SAME side of the arch!
        val withCompanions = rawRoutes.map { route ->
            val sameSideOthers = rawRoutes.filter { it.id != route.id && it.archSide == route.archSide }
            route.copy(
                companionHolds = sameSideOthers.flatMap { it.holds },
                companionBolts = sameSideOthers.flatMap { it.bolts }
            )
        }

        return CragArea(
            id = PontDarcGeometry.CRAG_ID,
            name = "Pont d'Arc · Ardèche",
            gradeRange = "3–7+",
            description = "Der berühmte natürliche Kalksteinbogen von Vallon-Pont-d'Arc — beidseitig bekletterbar über smaragdgrünem Flusswasser.",
            routes = withCompanions
        )
    }

    private fun balazucCrag(): CragArea {
        val h = BalazucGeometry.WORLD_HEIGHT
        val w = BalazucGeometry.WORLD_WIDTH

        val sunnySlab = listOf(
            WallZone(0f, 4.6f, WallAngle.SLAB, 0f),
            WallZone(4.6f, 9.8f, WallAngle.VERTICAL, 0.05f),
            WallZone(9.8f, h, WallAngle.SLAB, 0f)
        )
        val blockyLedges = listOf(
            WallZone(0f, 4.2f, WallAngle.VERTICAL, 0.04f),
            WallZone(4.2f, 8.6f, WallAngle.STEEP, 0.16f),
            WallZone(8.6f, h, WallAngle.VERTICAL, 0.06f)
        )
        val dihedralCorner = listOf(
            WallZone(0f, 3.8f, WallAngle.VERTICAL, 0.06f),
            WallZone(3.8f, 8.0f, WallAngle.STEEP, 0.24f),
            WallZone(8.0f, 11.2f, WallAngle.VERTICAL, 0.10f),
            WallZone(11.2f, h, WallAngle.SLAB, 0.02f)
        )
        val pillarProw = listOf(
            WallZone(0f, 3.4f, WallAngle.VERTICAL, 0.08f),
            WallZone(3.4f, 7.6f, WallAngle.STEEP, 0.30f),
            WallZone(7.6f, 11.4f, WallAngle.OVERHANG, 0.44f),
            WallZone(11.4f, h, WallAngle.STEEP, 0.18f)
        )

        val specs = listOf(
            RouteSpec(
                id = "bz_petite_dalle",
                name = "Petite Dalle",
                grade = "3",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 1.9f,
                targetMidX = 2.1f,
                anchorX = 2.3f,
                anchorY = 8.8f,
                overhangPercent = 1,
                description = "Perfekte Einsteigerplatte ganz links am schattigen Wandfuß mit sehr großen Griffen und entspannten Zügen.",
                zones = sunnySlab,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "bz_ombre_chenes",
                name = "Ombre des Chênes",
                grade = "4+",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 3.8f,
                targetMidX = 4.2f,
                anchorX = 4.5f,
                anchorY = 10.6f,
                overhangPercent = 4,
                description = "Sonniger Einstieg direkt bei den schattigen Eichen am Wandfuß — große Leisten und gestufte Kalkbänder.",
                zones = sunnySlab,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "bz_terrasse_sud",
                name = "Terrasse du Sud",
                grade = "3+",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 5.5f,
                targetMidX = 5.7f,
                anchorX = 5.6f,
                anchorY = 9.6f,
                overhangPercent = 3,
                description = "Gestufte, gutmütige Kalkterrasse mit kurzen Hakenabständen und sonnigem Blick über den Hang.",
                zones = sunnySlab,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "bz_eperon_soleil",
                name = "L'Éperon du Soleil",
                grade = "5+",
                difficultyLevel = 2,
                side = ArchSide.SOUTH,
                startX = 7.3f,
                targetMidX = 7.6f,
                anchorX = 7.2f,
                anchorY = 12.1f,
                overhangPercent = 10,
                description = "Klassische Südwand-Platte über den linken Blockpfeiler mit feinen Tritten und klaren Horizontalschichten.",
                zones = blockyLedges,
                style = LaneHoldStyle.SLAB_CLASSIC
            ),
            RouteSpec(
                id = "bz_escalier_calcaire",
                name = "Escalier Calcaire",
                grade = "4",
                difficultyLevel = 1,
                side = ArchSide.SOUTH,
                startX = 9.3f,
                targetMidX = 9.5f,
                anchorX = 9.6f,
                anchorY = 10.2f,
                overhangPercent = 5,
                description = "Gleichmäßige, treppenartige Kalkbänder links der zentralen Verschneidung — ideal für flüssiges Klettern.",
                zones = sunnySlab,
                style = LaneHoldStyle.BEGINNER_JUGS
            ),
            RouteSpec(
                id = "bz_diedre_balazuc",
                name = "Dièdre de Balazuc",
                grade = "6",
                difficultyLevel = 3,
                side = ArchSide.SOUTH,
                startX = 11.4f,
                targetMidX = 12.1f,
                anchorX = 11.8f,
                anchorY = 10.3f,
                overhangPercent = 16,
                description = "Markante zentrale Verschneidung in hellem Jura-Kalk mit athletischer Spreiz- und Stütztechnik.",
                zones = dihedralCorner,
                style = LaneHoldStyle.VERTICAL_CRIMP
            ),
            RouteSpec(
                id = "bz_pilier_village",
                name = "Pilier du Village",
                grade = "6+",
                difficultyLevel = 3,
                side = ArchSide.SOUTH,
                startX = 15.2f,
                targetMidX = 15.8f,
                anchorX = 16.0f,
                anchorY = 12.6f,
                overhangPercent = 24,
                description = "Luftige Linie rechts neben der Verschneidung mit freiem Tiefblick auf Brücke und Felsen-Dorf.",
                zones = dihedralCorner,
                style = LaneHoldStyle.STEEP_TECHNICAL
            ),
            RouteSpec(
                id = "bz_fissure_donjon",
                name = "Fissure du Donjon",
                grade = "7+",
                difficultyLevel = 5,
                side = ArchSide.SOUTH,
                startX = 17.8f,
                targetMidX = 18.2f,
                anchorX = 17.7f,
                anchorY = 13.4f,
                overhangPercent = 34,
                description = "Steiler, sonnengebleichter Hauptpfeiler mit scharfen Risskanten, Löchern und kleingriffigem Ausstieg.",
                zones = pillarProw,
                style = LaneHoldStyle.OVERHANG_POWER
            ),
            RouteSpec(
                id = "bz_rue_pierre",
                name = "Rue de Pierre",
                grade = "5",
                difficultyLevel = 2,
                side = ArchSide.SOUTH,
                startX = 19.8f,
                targetMidX = 19.7f,
                anchorX = 19.6f,
                anchorY = 11.4f,
                overhangPercent = 9,
                description = "Schöne, gleichmäßige Südwand-Tour mit abwechslungsreichen Griffen zwischen Hauptpfeiler und Balkon.",
                zones = blockyLedges,
                style = LaneHoldStyle.SLAB_CLASSIC
            ),
            RouteSpec(
                id = "bz_grand_balcon",
                name = "Le Grand Balcon",
                grade = "6-",
                difficultyLevel = 2,
                side = ArchSide.SOUTH,
                startX = 21.8f,
                targetMidX = 22.1f,
                anchorX = 21.4f,
                anchorY = 9.8f,
                overhangPercent = 12,
                description = "Aussichtsreiche Kante ganz rechts über der Ardèche — mit Panoramablick auf den Pont de Balazuc.",
                zones = blockyLedges,
                style = LaneHoldStyle.SLAB_CLASSIC
            )
        )

        val rawRoutes = specs.map { spec ->
            buildArchRoute(
                spec = spec,
                cragId = BalazucGeometry.CRAG_ID,
                cragName = "Balazuc · Ardèche",
                cragGradeRange = "3–7+",
                width = w,
                height = h,
                hasArchHole = false
            )
        }

        val withCompanions = rawRoutes.map { route ->
            val others = rawRoutes.filter { it.id != route.id }
            route.copy(
                companionHolds = others.flatMap { it.holds },
                companionBolts = others.flatMap { it.bolts }
            )
        }

        return CragArea(
            id = BalazucGeometry.CRAG_ID,
            name = "Balazuc · Ardèche",
            gradeRange = "3–7+",
            description = "Sonnige Südwand aus hellem Jura-Kalk mit Schattenbäumen am Wandfuß — Blick auf Steinbrücke und das mittelalterliche Felsendorf.",
            routes = withCompanions
        )
    }

    private enum class LaneHoldStyle {
        BEGINNER_JUGS,
        SLAB_CLASSIC,
        VERTICAL_CRIMP,
        STEEP_TECHNICAL,
        OVERHANG_POWER
    }

    /**
     * Smoothly interpolates route centerline X(y) while ALWAYS guaranteeing solid limestone
     * (stays strictly outside the hollow arch tunnel opening for Pont d'Arc, and safely below crest!).
     */
    private fun safeRouteCenterX(spec: RouteSpec, rawX: Float, y: Float, hasArchHole: Boolean = true): Float {
        val maxW = if (hasArchHole) PontDarcGeometry.WORLD_WIDTH else BalazucGeometry.WORLD_WIDTH
        var x = rawX.coerceIn(1.2f, maxW - 1.2f)
        if (!hasArchHole) return x
        val archCx = PontDarcGeometry.archCenterX(spec.side)
        if (PontDarcGeometry.isInsideArchHole(x, y, spec.side, margin = 0.72f)) {
            // Push cleanly outward toward the nearer solid pier flank!
            x = if (x <= archCx) {
                var probe = x
                while (probe > 1.4f && PontDarcGeometry.isInsideArchHole(probe, y, spec.side, margin = 0.65f)) {
                    probe -= 0.25f
                }
                probe
            } else {
                var probe = x
                while (probe < PontDarcGeometry.WORLD_WIDTH - 1.4f &&
                    PontDarcGeometry.isInsideArchHole(probe, y, spec.side, margin = 0.65f)
                ) {
                    probe += 0.25f
                }
                probe
            }
        }
        return x.coerceIn(1.1f, maxW - 1.1f)
    }

    private fun interpolatedLaneX(spec: RouteSpec, y: Float, hasArchHole: Boolean = true): Float {
        val t = (y / spec.anchorY).coerceIn(0f, 1f)
        val raw = if (t < 0.55f) {
            val u = t / 0.55f
            spec.startX + (spec.targetMidX - spec.startX) * (u * u * (3f - 2f * u))
        } else {
            val u = (t - 0.55f) / 0.45f
            spec.targetMidX + (spec.anchorX - spec.targetMidX) * (u * u * (3f - 2f * u))
        }
        return safeRouteCenterX(spec, raw, y, hasArchHole)
    }

    private fun buildArchRoute(
        spec: RouteSpec,
        cragId: String,
        cragName: String,
        cragGradeRange: String,
        width: Float,
        height: Float,
        hasArchHole: Boolean = true
    ): ClimbingRoute {
        val prefix = spec.id
        val holds = mutableListOf<RockHold>()
        var idx = 0

        fun crestLimit(x: Float): Float =
            if (hasArchHole) PontDarcGeometry.crestY(x, spec.side) else BalazucGeometry.crestY(x)

        fun addHold(
            rawX: Float,
            rawY: Float,
            type: HoldType,
            w: Float,
            hgt: Float,
            rot: Float = 0f,
            start: Boolean = false
        ) {
            val maxSafeY = crestLimit(rawX) - 0.85f
            val y = rawY.coerceIn(0.45f, maxSafeY.coerceAtLeast(2.0f))
            val x = safeRouteCenterX(spec, rawX, y, hasArchHole)
            idx++
            holds += RockHold(
                id = "${prefix}_$idx",
                x = x,
                y = y,
                width = w,
                height = hgt,
                type = type,
                rotationDeg = rot,
                chalkLevel = if (type == HoldType.FOOTHOLD) 0.34f else 0.72f,
                isStart = start
            )
        }

        val startW = when (spec.style) {
            LaneHoldStyle.BEGINNER_JUGS -> 0.68f
            LaneHoldStyle.SLAB_CLASSIC -> 0.62f
            LaneHoldStyle.VERTICAL_CRIMP -> 0.58f
            else -> 0.54f
        }
        val sx = safeRouteCenterX(spec, spec.startX, 1.2f, hasArchHole)
        addHold(sx - 0.38f, 0.58f, HoldType.LEDGE, startW, 0.25f, -3f, start = true) // LF
        addHold(sx + 0.38f, 0.62f, HoldType.LEDGE, startW, 0.25f, 3f, start = true)   // RF
        addHold(sx - 0.48f, 1.54f, HoldType.JUG, startW, 0.29f, -5f, start = true)   // LH
        addHold(sx + 0.48f, 1.62f, HoldType.JUG, startW, 0.29f, 5f, start = true)     // RH

        val stepPattern = when (spec.style) {
            LaneHoldStyle.BEGINNER_JUGS -> listOf(
                HoldType.JUG, HoldType.LEDGE, HoldType.JUG, HoldType.LEDGE, HoldType.JUG, HoldType.PINCH
            )
            LaneHoldStyle.SLAB_CLASSIC -> listOf(
                HoldType.JUG, HoldType.LEDGE, HoldType.PINCH, HoldType.JUG, HoldType.LEDGE, HoldType.CRIMP
            )
            LaneHoldStyle.VERTICAL_CRIMP -> listOf(
                HoldType.JUG, HoldType.PINCH, HoldType.CRIMP, HoldType.LEDGE, HoldType.SLOPER, HoldType.CRIMP
            )
            LaneHoldStyle.STEEP_TECHNICAL -> listOf(
                HoldType.PINCH, HoldType.OVERHANG_HOLD, HoldType.SLOPER, HoldType.JUG, HoldType.CRIMP, HoldType.OVERHANG_HOLD
            )
            LaneHoldStyle.OVERHANG_POWER -> listOf(
                HoldType.OVERHANG_HOLD, HoldType.CRIMP, HoldType.JUG, HoldType.SLOPER, HoldType.OVERHANG_HOLD, HoldType.PINCH
            )
        }

        val laneSeed = spec.id.hashCode().toFloat() * 0.13f
        val safeAnchorY = minOf(spec.anchorY, crestLimit(spec.anchorX) - 1.15f)
        val safeAnchorX = safeRouteCenterX(spec, spec.anchorX, safeAnchorY, hasArchHole)

        var y = 1.12f
        var step = 0
        while (y < safeAnchorY - 0.45f) {
            val centerX = interpolatedLaneX(spec, y, hasArchHole)
            val wave = sin(step * 1.18f + laneSeed) * 0.44f
            val sideSign = if (step % 2 == 0) -1f else 1f
            val type = stepPattern[step % stepPattern.size]
            val baseW = when (type) {
                HoldType.JUG -> if (spec.style == LaneHoldStyle.BEGINNER_JUGS) 0.72f else 0.56f
                HoldType.LEDGE -> if (spec.style == LaneHoldStyle.BEGINNER_JUGS) 0.76f else 0.64f
                HoldType.SLOPER -> 0.54f
                HoldType.CRIMP -> 0.42f
                HoldType.PINCH -> 0.48f
                HoldType.OVERHANG_HOLD -> 0.46f
                HoldType.FOOTHOLD -> 0.40f
            }
            val baseH = when (type) {
                HoldType.JUG, HoldType.SLOPER -> 0.28f
                HoldType.LEDGE -> 0.27f
                HoldType.PINCH -> 0.34f
                HoldType.CRIMP -> 0.19f
                HoldType.OVERHANG_HOLD -> 0.24f
                HoldType.FOOTHOLD -> 0.20f
            }
            addHold(centerX + wave * 0.55f + sideSign * 0.34f, y + 0.32f, type, baseW, baseH, sideSign * (3f + (step % 4) * 2.5f))
            addHold(centerX - sideSign * 0.35f + wave * 0.30f, y, HoldType.FOOTHOLD, 0.42f, 0.21f, -sideSign * 3f)

            if (spec.difficultyLevel <= 2 && step % 3 == 1) {
                addHold(centerX + 0.08f * sideSign, y + 0.16f, HoldType.LEDGE, 0.70f, 0.28f, 0f)
            }

            y += when {
                spec.style == LaneHoldStyle.BEGINNER_JUGS -> 0.58f
                spec.difficultyLevel <= 2 -> 0.62f
                else -> 0.68f
            }
            step++
        }

        addHold(safeAnchorX - 0.36f, safeAnchorY - 0.38f, HoldType.JUG, 0.64f, 0.30f, -3f)
        addHold(safeAnchorX + 0.36f, safeAnchorY - 0.34f, HoldType.JUG, 0.64f, 0.30f, 3f)

        val bolts = mutableListOf<QuickdrawBolt>()
        var by = if (spec.style == LaneHoldStyle.BEGINNER_JUGS) 2.55f else 2.95f
        val boltStep = if (spec.style == LaneHoldStyle.BEGINNER_JUGS) 2.05f else 2.35f
        var bIdx = 1
        while (by < safeAnchorY - 1.1f) {
            val bx = safeRouteCenterX(spec, interpolatedLaneX(spec, by, hasArchHole) + sin(bIdx * 1.3f + laneSeed) * 0.14f, by, hasArchHole)
            bolts += QuickdrawBolt("${prefix}_b$bIdx", bx, by)
            by += boltStep
            bIdx++
        }
        bolts += QuickdrawBolt("${prefix}_top", safeAnchorX, safeAnchorY, isAnchor = true)

        val recommendedSkill = when {
            spec.grade.startsWith("7+") -> 54
            spec.grade.startsWith("7") -> 46
            spec.grade.startsWith("6+") -> 38
            spec.grade.startsWith("6") -> 30
            spec.grade.startsWith("5+") -> 24
            spec.grade.startsWith("5") -> 18
            spec.grade.startsWith("4+") -> 12
            spec.grade.startsWith("4") -> 9
            spec.grade.startsWith("3+") -> 6
            else -> 4
        }

        return ClimbingRoute(
            id = spec.id,
            name = spec.name,
            grade = spec.grade,
            difficultyLevel = spec.difficultyLevel,
            cragArea = "${spec.side.label} · UIAA ${spec.grade}",
            description = spec.description,
            heightMeters = height,
            overhangPercent = spec.overhangPercent,
            widthMeters = width,
            zones = spec.zones,
            holds = holds,
            bolts = bolts,
            startLeftHand = "${prefix}_3",
            startRightHand = "${prefix}_4",
            startLeftFoot = "${prefix}_1",
            startRightFoot = "${prefix}_2",
            cragId = cragId,
            cragName = cragName,
            cragGradeRange = cragGradeRange,
            laneCenterX = interpolatedLaneX(spec, safeAnchorY * 0.5f, hasArchHole),
            recommendedSkill = recommendedSkill,
            archSide = spec.side
        )
    }
}
