package com.example.model

enum class Sex(val label: String, val strengthFactor: Float) {
    FEMALE("w", 0.7f),
    MALE("m", 1.0f)
}

enum class HairStyle {
    CURLY_BROWN,          // Julia: shoulder-length curly locks with spring-damper curls
    LONG_BLONDE,          // Sunny: long flowing blonde multi-segment pendulum chain
    SHORT_BLACK,          // Johnny: crisp short black tapered cut
    MAN_BUN_BLONDE,       // Gary: dark-blonde tied man bun with loose nape/temple strands
    HIGH_PONYTAIL_FIXED   // Elena: solid sculpted fixed high ponytail (zero gaps, zero physics)
}

enum class GlassesStyle {
    NONE,
    LARGE_THIN_FRAME, // Sunny: relatively large lenses & thin metal frame
    THIN_FRAME,       // Gary: thin-frame rectangular glasses
    SUNGLASSES        // Johnny: tinted dark sunglasses
}

enum class TopStyle {
    TIGHT_TOP,        // Julia: fitted athletic top
    LOOSE_CASUAL,     // Sunny: relaxed casual tee
    RIBBED_TANK,      // Johnny: white Feinripp ribbed tank top
    TSHIRT            // Gary: burgundy T-shirt
}

enum class PantsStyle {
    LEGGINGS,             // Julia: matte stretch leggings
    LOOSE_CASUAL_PANTS,   // Sunny: relaxed climbing pants
    BLACK_RED_POCKETS,    // Johnny: black pants with red pockets
    YELLOW_KNEE_PATCHES   // Gary: long yellow pants with black knee reinforcements
}

enum class MuscleGroup(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    UNTERARM("Unterarm", "UA", "Greifen & Halten an Griffen"),
    OBERARM("Oberarm", "OA", "Hochziehen & Wegdrücken"),
    OBERSCHENKEL("Oberschenkel", "OS", "Aufstehen aus der Hocke"),
    WADEN("Waden", "WD", "Stehen auf kleinen Tritten"),
    RUMPF("Rumpf", "RU", "Körperspannung im Überhang")
}

enum class SkillType(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    AUSDAUER("Ausdauer", "AUS", "Puls-Steuerung & Durchhaltevermögen"),
    KRAFT("Kraft", "KRF", "Gesamtwert aus 5 Muskelgruppen"),
    GELENKIGKEIT("Flexibilität", "FLX", "Bewegungsumfang & hohe Tritte"),
    MUT("Mut", "MUT", "Ruhe an Kanten, Runouts & kleinen Tritten"),
    BALANCE("Balance", "BAL", "Gewichtsverlagerung & Füße entlasten Arme"),
    GRIFFKRAFT("Griffkraft", "GRF", "Macht kleinere & rutschigere Griffe greifbar"),
    KONZENTRATION("Konzentration", "KON", "Sauberes, schnelles Greifen & Seilzug"),
    GEWICHT("Gewicht", "KG", "Masse aus Skelett, Muskeln & Fettpolster")
}

data class CharacterSkills(
    val ausdauer: Float = 8f,
    val kraft: Float = 8f,
    val gelenkigkeit: Float = 8f,
    val mut: Float = 8f,
    val balance: Float = 8f,
    val griffkraft: Float = 8f,
    val konzentration: Float = 8f,
    val gewicht: Float = 75f,
    val muskelUnterarm: Float = kraft,
    val muskelOberarm: Float = kraft,
    val muskelOberschenkel: Float = kraft,
    val muskelWaden: Float = kraft,
    val muskelRumpf: Float = kraft,
    val fatKg: Float = 8.0f
) {
    operator fun get(skill: SkillType): Float = when (skill) {
        SkillType.AUSDAUER -> ausdauer
        SkillType.KRAFT -> muscleAverage
        SkillType.GELENKIGKEIT -> gelenkigkeit
        SkillType.MUT -> mut
        SkillType.BALANCE -> balance
        SkillType.GRIFFKRAFT -> griffkraft
        SkillType.KONZENTRATION -> konzentration
        SkillType.GEWICHT -> gewicht
    }

    fun getMuscle(group: MuscleGroup): Float = when (group) {
        MuscleGroup.UNTERARM -> muskelUnterarm
        MuscleGroup.OBERARM -> muskelOberarm
        MuscleGroup.OBERSCHENKEL -> muskelOberschenkel
        MuscleGroup.WADEN -> muskelWaden
        MuscleGroup.RUMPF -> muskelRumpf
    }

    val muscleAverage: Float
        get() = (muskelUnterarm + muskelOberarm + muskelOberschenkel + muskelWaden + muskelRumpf) / 5f

    /** Effective displayed UI muscle average (always 5..100). */
    fun muscleMassKg(heightScale: Float = 1.0f): Float {
        val hNorm = heightScale.coerceIn(0.85f, 1.20f)
        return (muscleAverage / 100f) * 11.5f * hNorm
    }

    /**
     * Realistic body weight in kg using the character's skeletal base mass + muscle mass + fat reserve.
     */
    fun bodyWeightKg(baseBodyKg: Float = 60.0f, heightScale: Float = 1.0f): Float {
        return (baseBodyKg + muscleMassKg(heightScale) + fatKg).coerceIn(42f, 130f)
    }

    /** Compatibility overload using heightScale alone. */
    fun bodyWeightKg(heightScale: Float): Float = bodyWeightKg(baseBodyKg = 60.0f * heightScale, heightScale = heightScale)

    fun withSyncedWeight(baseBodyKg: Float, heightScale: Float): CharacterSkills =
        copy(kraft = muscleAverage, gewicht = bodyWeightKg(baseBodyKg, heightScale))

    fun addMuscle(group: MuscleGroup, delta: Float, baseBodyKg: Float = 60f, heightScale: Float = 1f): CharacterSkills {
        val updated = when (group) {
            MuscleGroup.UNTERARM -> copy(muskelUnterarm = (muskelUnterarm + delta).coerceIn(5f, 100f))
            MuscleGroup.OBERARM -> copy(muskelOberarm = (muskelOberarm + delta).coerceIn(5f, 100f))
            MuscleGroup.OBERSCHENKEL -> copy(muskelOberschenkel = (muskelOberschenkel + delta).coerceIn(5f, 100f))
            MuscleGroup.WADEN -> copy(muskelWaden = (muskelWaden + delta).coerceIn(5f, 100f))
            MuscleGroup.RUMPF -> copy(muskelRumpf = (muskelRumpf + delta).coerceIn(5f, 100f))
        }
        return updated.withSyncedWeight(baseBodyKg, heightScale)
    }

    fun add(skill: SkillType, delta: Float, baseBodyKg: Float = 60f, heightScale: Float = 1f): CharacterSkills = when (skill) {
        SkillType.AUSDAUER -> copy(ausdauer = (ausdauer + delta).coerceIn(5f, 100f))
        SkillType.KRAFT -> copy(
            muskelUnterarm = (muskelUnterarm + delta).coerceIn(5f, 100f),
            muskelOberarm = (muskelOberarm + delta).coerceIn(5f, 100f),
            muskelOberschenkel = (muskelOberschenkel + delta).coerceIn(5f, 100f),
            muskelWaden = (muskelWaden + delta).coerceIn(5f, 100f),
            muskelRumpf = (muskelRumpf + delta).coerceIn(5f, 100f)
        ).withSyncedWeight(baseBodyKg, heightScale)
        SkillType.GELENKIGKEIT -> copy(gelenkigkeit = (gelenkigkeit + delta).coerceIn(5f, 100f))
        SkillType.MUT -> copy(mut = (mut + delta).coerceIn(5f, 100f))
        SkillType.BALANCE -> copy(balance = (balance + delta).coerceIn(5f, 100f))
        SkillType.GRIFFKRAFT -> copy(griffkraft = (griffkraft + delta).coerceIn(5f, 100f))
        SkillType.KONZENTRATION -> copy(konzentration = (konzentration + delta).coerceIn(5f, 100f))
        SkillType.GEWICHT -> copy(fatKg = (fatKg + delta).coerceIn(1.5f, 24f)).withSyncedWeight(baseBodyKg, heightScale)
    }

    fun addAll(delta: Float, baseBodyKg: Float = 60f, heightScale: Float = 1f): CharacterSkills = copy(
        ausdauer = (ausdauer + delta).coerceIn(5f, 100f),
        muskelUnterarm = (muskelUnterarm + delta).coerceIn(5f, 100f),
        muskelOberarm = (muskelOberarm + delta).coerceIn(5f, 100f),
        muskelOberschenkel = (muskelOberschenkel + delta).coerceIn(5f, 100f),
        muskelWaden = (muskelWaden + delta).coerceIn(5f, 100f),
        muskelRumpf = (muskelRumpf + delta).coerceIn(5f, 100f),
        gelenkigkeit = (gelenkigkeit + delta).coerceIn(5f, 100f),
        mut = (mut + delta).coerceIn(5f, 100f),
        balance = (balance + delta).coerceIn(5f, 100f),
        griffkraft = (griffkraft + delta).coerceIn(5f, 100f),
        konzentration = (konzentration + delta).coerceIn(5f, 100f)
    ).withSyncedWeight(baseBodyKg, heightScale)

    fun adjustFat(deltaKg: Float, baseBodyKg: Float = 60f, heightScale: Float = 1f): CharacterSkills =
        copy(fatKg = (fatKg + deltaKg).coerceIn(1.5f, 24f)).withSyncedWeight(baseBodyKg, heightScale)

    fun applyDetraining(daysSinceLastClimb: Float, baseBodyKg: Float = 60f, heightScale: Float = 1f): CharacterSkills {
        if (daysSinceLastClimb <= 7f) return this
        val extraWeeks = ((daysSinceLastClimb - 7f) / 7f).coerceAtMost(12f)
        val physDrop = extraWeeks * 1.4f
        val techDrop = extraWeeks * 0.7f
        val fatGain = extraWeeks * 0.35f
        return copy(
            ausdauer = (ausdauer - physDrop * 1.15f).coerceAtLeast(5f),
            muskelUnterarm = (muskelUnterarm - physDrop).coerceAtLeast(5f),
            muskelOberarm = (muskelOberarm - physDrop).coerceAtLeast(5f),
            muskelOberschenkel = (muskelOberschenkel - physDrop * 0.85f).coerceAtLeast(5f),
            muskelWaden = (muskelWaden - physDrop * 0.85f).coerceAtLeast(5f),
            muskelRumpf = (muskelRumpf - physDrop * 0.9f).coerceAtLeast(5f),
            griffkraft = (griffkraft - physDrop * 1.05f).coerceAtLeast(5f),
            gelenkigkeit = (gelenkigkeit - techDrop * 0.95f).coerceAtLeast(5f),
            balance = (balance - techDrop * 0.65f).coerceAtLeast(5f),
            konzentration = (konzentration - techDrop * 0.65f).coerceAtLeast(5f),
            mut = (mut - techDrop * 0.55f).coerceAtLeast(5f),
            fatKg = (fatKg + fatGain).coerceAtMost(22f)
        ).withSyncedWeight(baseBodyKg, heightScale)
    }

    /** Displayed average of all 7 active skills (UI always shows 5..100). */
    val average: Float
        get() = (ausdauer + muscleAverage + gelenkigkeit + mut + balance + griffkraft + konzentration) / 7f

    /**
     * Effective overall skill score used by physics & route evaluation.
     * Applies the sex-based hidden strength multiplier (0.7f for women, 1.0f for men) to strength.
     */
    fun effectiveAverage(strengthFactor: Float): Float {
        val effMuscle = muscleAverage * strengthFactor
        return (ausdauer + effMuscle + gelenkigkeit + mut + balance + griffkraft + konzentration) / 7f
    }

    fun effectiveMuscleFactor(strengthFactor: Float = 1.0f): Float {
        val effMuscle = muscleAverage * strengthFactor
        val effGrip = griffkraft * (0.85f + 0.15f * strengthFactor)
        return 0.78f + ((effMuscle + effGrip) / 200f) * 0.72f
    }

    val muscleFactor: Float
        get() = effectiveMuscleFactor(1.0f)

    fun weightLoadFactorFor(baseBodyKg: Float = 60f, heightScale: Float = 1.0f): Float {
        val hNorm = heightScale.coerceIn(0.85f, 1.20f)
        val idealRefKg = 68.0f * hNorm * hNorm
        return (bodyWeightKg(baseBodyKg, hNorm) / idealRefKg.coerceAtLeast(48f)).coerceIn(0.80f, 1.44f)
    }

    fun weightLoadFactorForHeight(heightScale: Float = 1.0f): Float =
        weightLoadFactorFor(60f * heightScale, heightScale)

    val weightLoadFactor: Float
        get() = weightLoadFactorFor(60f, 1.0f)
}

data class TrainingCategoryScore(
    val id: String,
    val label: String,
    val scorePct: Int,
    val detailText: String,
    val skillGainLabel: String
)

data class RouteGradeRecommendation(
    val comfortRange: String,
    val optimalRange: String,
    val challengeRange: String,
    val effectiveSkillScore: Int,
    val summaryText: String
)

data class ClimbTrainingReport(
    val routeName: String,
    val grade: String,
    val isSummit: Boolean,
    val isFirstAscent: Boolean = false,
    val loweringMood: LoweringMood = LoweringMood.CALM_ROUTINE,
    val performanceScore: Int = 70,
    val performanceLabel: String = "Solide Begehung",
    val performanceDetail: String = "",
    val routeRecommendedSkill: Int = 10,
    val climberEffectiveSkill: Int = 10,
    val gradeRecommendation: RouteGradeRecommendation? = null,
    val movementScore: Int,
    val effortScore: Int,
    val courageScore: Int,
    val enduranceScore: Int,
    val stretchScore: Int,
    val totalMoves: Int,
    val dynamicMoves: Int,
    val maxRunoutMeters: Float,
    val shakeOuts: Int,
    val activeClimbSeconds: Float,
    val skillGains: Map<SkillType, Float>,
    val categories: List<TrainingCategoryScore>,
    val muscleGains: Map<MuscleGroup, Float> = emptyMap(),
    val beforeSkills: CharacterSkills? = null,
    val afterSkills: CharacterSkills? = null,
    val fatDeltaKg: Float = 0f,
    val avgHeartRateBpm: Int = 110,
    val optimalHrSeconds: Float = 0f,
    val highHrSeconds: Float = 0f
) {
    val totalGain: Float get() = skillGains.values.sum() + muscleGains.values.sum()
    val overallScore: Int get() = ((movementScore + effortScore + courageScore + enduranceScore + stretchScore) / 5f).toInt()
    val hasEarnedProgress: Boolean get() = totalGain >= 0.05f || fatDeltaKg <= -0.02f
}

data class CharacterAppearance(
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    val hairR: Float,
    val hairG: Float,
    val hairB: Float,
    val shirtR: Float,
    val shirtG: Float,
    val shirtB: Float,
    val pantsR: Float,
    val pantsG: Float,
    val pantsB: Float,
    val shoeR: Float,
    val shoeG: Float,
    val shoeB: Float,
    val harnessR: Float = 0.14f,
    val harnessG: Float = 0.15f,
    val harnessB: Float = 0.18f,
    val harnessAccentR: Float = 0.90f,
    val harnessAccentG: Float = 0.72f,
    val harnessAccentB: Float = 0.18f,
    val baseHeightFactor: Float = 1.0f,
    val shoulderWidthFactor: Float = 1.0f,
    val hipWidthFactor: Float = 1.0f,
    val accentHex: Long = 0xFFE86A33,
    val hairStyle: HairStyle = HairStyle.SHORT_BLACK,
    val glassesStyle: GlassesStyle = GlassesStyle.NONE,
    val topStyle: TopStyle = TopStyle.TSHIRT,
    val pantsStyle: PantsStyle = PantsStyle.LOOSE_CASUAL_PANTS,
    val hasFreckles: Boolean = false,
    val hasGoatee: Boolean = false,
    val hasBrowRidge: Boolean = false,
    val shoeHasWhiteEmblem: Boolean = false,
    val shoeHasNeonOrangeLoop: Boolean = false,
    val irisR: Float = 0.28f,
    val irisG: Float = 0.42f,
    val irisB: Float = 0.56f
)

enum class LifeStage(
    val ageYears: Int,
    val label: String,
    val heightScale: Float,
    val headScale: Float,
    val stageMuscleMult: Float,
    val wearsHelmet: Boolean,
    val wearsHarness: Boolean,
    val isSwimwear: Boolean
) {
    ADULT_FREE(26, "Freikletterer", 1.0f, 0.98f, 1.0f, false, true, false)
}

data class CareerCharacter(
    val id: String,
    val name: String,
    val sex: Sex,
    val heightCm: Int,
    val baseBodyKg: Float,
    val archetype: String,
    val bio: String,
    val baseSkills: CharacterSkills,
    val appearance: CharacterAppearance
) {
    val strengthFactor: Float get() = sex.strengthFactor
    val heightScale: Float get() = (heightCm / 176f).coerceIn(0.92f, 1.12f)
    val startWeightKg: Float get() = baseSkills.bodyWeightKg(baseBodyKg, heightScale)
}

enum class EnvironmentTheme {
    OUTDOOR_CRAG
}

data class CharacterVisualProfile(
    val characterId: String,
    val sex: Sex,
    val lifeStage: LifeStage,
    val appearance: CharacterAppearance,
    val muscleScale: Float,
    val heightScale: Float,
    val forearmScale: Float = muscleScale,
    val upperArmScale: Float = muscleScale,
    val thighScale: Float = muscleScale,
    val calfScale: Float = muscleScale,
    val coreScale: Float = muscleScale,
    val fatScale: Float = 1.0f,
    val strengthFactor: Float = 0.7f,
    val flexibilityFactor: Float = 0.5f,
    val dynamicsFactor: Float = 0.5f
) {
    companion object {
        private fun segScale(muscleVal: Float, strengthFactor: Float, gripBonus: Float = 0f): Float {
            val eff = (muscleVal * (0.78f + 0.22f * strengthFactor) + gripBonus).coerceIn(5f, 105f)
            return (0.78f + (eff / 100f) * 0.54f).coerceIn(0.76f, 1.40f)
        }

        fun from(character: CareerCharacter, skills: CharacterSkills): CharacterVisualProfile {
            val sf = character.strengthFactor
            val hScale = character.heightScale
            val fatScale = (0.94f + (skills.fatKg / 14.5f) * 0.28f).coerceIn(0.94f, 1.28f)
            val femWaistMult = if (character.sex == Sex.FEMALE) 0.94f else 1.0f
            val combinedMuscle = (0.84f + (skills.muscleAverage * sf / 100f) * 0.42f).coerceIn(0.80f, 1.32f)
            val effStrength = ((skills.kraft * 0.55f + skills.muscleAverage * 0.45f) * sf / 60f).coerceIn(0.22f, 1.35f)
            val effFlex = (skills.gelenkigkeit / 100f).coerceIn(0.05f, 1.0f)
            val effDyn = ((skills.kraft * 0.45f + skills.balance * 0.30f + skills.mut * 0.25f) * sf / 75f).coerceIn(0.18f, 1.30f)
            return CharacterVisualProfile(
                characterId = character.id,
                sex = character.sex,
                lifeStage = LifeStage.ADULT_FREE,
                appearance = character.appearance,
                muscleScale = combinedMuscle,
                heightScale = hScale,
                forearmScale = segScale(skills.muskelUnterarm, sf, skills.griffkraft * 0.14f),
                upperArmScale = segScale(skills.muskelOberarm, sf),
                thighScale = segScale(skills.muskelOberschenkel, sf) * (if (character.id == "sunny") 1.10f else 1.0f),
                calfScale = segScale(skills.muskelWaden, sf) * (if (character.id == "sunny") 1.07f else 1.0f),
                coreScale = (segScale(skills.muskelRumpf, sf) * fatScale * femWaistMult).coerceIn(0.82f, 1.36f),
                fatScale = fatScale,
                strengthFactor = effStrength,
                flexibilityFactor = effFlex,
                dynamicsFactor = effDyn
            )
        }
    }
}

object CareerCatalog {

    private fun buildCharacter(
        id: String,
        name: String,
        sex: Sex,
        heightCm: Int,
        targetStartWeightKg: Float,
        archetype: String,
        bio: String,
        fatKg: Float,
        skills: CharacterSkills,
        appearance: CharacterAppearance
    ): CareerCharacter {
        val hScale = (heightCm / 176f).coerceIn(0.92f, 1.12f)
        val initialWithFat = skills.copy(fatKg = fatKg, kraft = skills.muscleAverage)
        val muscleKg = initialWithFat.muscleMassKg(hScale)
        val baseBodyKg = (targetStartWeightKg - muscleKg - fatKg).coerceAtLeast(36f)
        val syncedSkills = initialWithFat.withSyncedWeight(baseBodyKg, hScale)
        return CareerCharacter(
            id = id,
            name = name,
            sex = sex,
            heightCm = heightCm,
            baseBodyKg = baseBodyKg,
            archetype = archetype,
            bio = bio,
            baseSkills = syncedSkills,
            appearance = appearance
        )
    }

    val characters: List<CareerCharacter> = listOf(
        // 1. Julia (w): 175 cm, 81 kg, Flex 23, Kraft 29, Rest einstellig, etwas pummelig
        buildCharacter(
            id = "julia",
            name = "Julia",
            sex = Sex.FEMALE,
            heightCm = 175,
            targetStartWeightKg = 81.0f,
            archetype = "Flexibel & Kraftvoll",
            bio = "Startet etwas rundlicher mit braunen Locken, Leggings und starker Flexibilität.",
            fatKg = 14.5f,
            skills = CharacterSkills(
                ausdauer = 7f, kraft = 29f, gelenkigkeit = 23f, mut = 8f, balance = 7f,
                griffkraft = 8f, konzentration = 7f,
                muskelUnterarm = 29f, muskelOberarm = 29f, muskelOberschenkel = 29f, muskelWaden = 29f, muskelRumpf = 29f
            ),
            appearance = CharacterAppearance(
                skinR = 0.88f, skinG = 0.72f, skinB = 0.60f,
                hairR = 0.31f, hairG = 0.19f, hairB = 0.11f,
                shirtR = 0.78f, shirtG = 0.28f, shirtB = 0.42f,   // fitted berry-rose top
                pantsR = 0.14f, pantsG = 0.15f, pantsB = 0.19f,   // matte dark stretch leggings
                shoeR = 0.86f, shoeG = 0.34f, shoeB = 0.48f,
                harnessR = 0.20f, harnessG = 0.22f, harnessB = 0.26f,
                harnessAccentR = 0.92f, harnessAccentG = 0.66f, harnessAccentB = 0.72f,
                baseHeightFactor = 0.99f,
                shoulderWidthFactor = 0.94f,
                hipWidthFactor = 1.12f,
                accentHex = 0xFFD15B78,
                hairStyle = HairStyle.CURLY_BROWN,
                glassesStyle = GlassesStyle.NONE,
                topStyle = TopStyle.TIGHT_TOP,
                pantsStyle = PantsStyle.LEGGINGS,
                irisR = 0.36f, irisG = 0.24f, irisB = 0.14f
            )
        ),

        // 2. Sunny (w): 169 cm, 62 kg, Balance 31, Ausdauer 29, Beine muskulöser, Rest einstellig
        buildCharacter(
            id = "sunny",
            name = "Sunny",
            sex = Sex.FEMALE,
            heightCm = 169,
            targetStartWeightKg = 62.0f,
            archetype = "Balance & Ausdauer",
            bio = "Sommersprossen, große dünne Brille, türkiser Gurt und starke Beine.",
            fatKg = 6.2f,
            skills = CharacterSkills(
                ausdauer = 29f, kraft = 9.2f, gelenkigkeit = 8f, mut = 7f, balance = 31f,
                griffkraft = 6f, konzentration = 8f,
                muskelUnterarm = 6f, muskelOberarm = 6f, muskelOberschenkel = 14f, muskelWaden = 13f, muskelRumpf = 7f
            ),
            appearance = CharacterAppearance(
                skinR = 0.94f, skinG = 0.80f, skinB = 0.69f,      // fair sunlit skin
                hairR = 0.88f, hairG = 0.74f, hairB = 0.38f,      // golden blonde hair
                shirtR = 0.93f, shirtG = 0.88f, shirtB = 0.76f,   // loose casual cream top
                pantsR = 0.34f, pantsG = 0.44f, pantsB = 0.38f,   // relaxed sage-olive pants
                shoeR = 0.18f, shoeG = 0.70f, shoeB = 0.68f,
                harnessR = 0.12f, harnessG = 0.70f, harnessB = 0.68f, // turquoise climbing harness
                harnessAccentR = 0.86f, harnessAccentG = 0.96f, harnessAccentB = 0.94f,
                baseHeightFactor = 0.96f,
                shoulderWidthFactor = 0.92f,
                hipWidthFactor = 1.06f,
                accentHex = 0xFF1EB2AD,
                hairStyle = HairStyle.LONG_BLONDE,
                glassesStyle = GlassesStyle.LARGE_THIN_FRAME,
                topStyle = TopStyle.LOOSE_CASUAL,
                pantsStyle = PantsStyle.LOOSE_CASUAL_PANTS,
                hasFreckles = true,
                irisR = 0.28f, irisG = 0.56f, irisB = 0.72f
            )
        ),

        // 3. Johnny (m): 192 cm, 82 kg, Oberarme 42, Unterarme 21, Mut 21, Beine/Rumpf & Rest einstellig
        buildCharacter(
            id = "johnny",
            name = "Johnny",
            sex = Sex.MALE,
            heightCm = 192,
            targetStartWeightKg = 82.0f,
            archetype = "Armkraft & Mut",
            bio = "Südamerikanischer Teint, Sonnenbrille, weißes Feinripp-Shirt & weißer Gurt.",
            fatKg = 5.4f,
            skills = CharacterSkills(
                ausdauer = 7f, kraft = 17.2f, gelenkigkeit = 6f, mut = 21f, balance = 7f,
                griffkraft = 8f, konzentration = 7f,
                muskelUnterarm = 21f, muskelOberarm = 42f, muskelOberschenkel = 8f, muskelWaden = 7f, muskelRumpf = 8f
            ),
            appearance = CharacterAppearance(
                skinR = 0.68f, skinG = 0.48f, skinB = 0.34f,      // warm South American tan
                hairR = 0.08f, hairG = 0.07f, hairB = 0.07f,      // short black hair
                shirtR = 0.95f, shirtG = 0.94f, shirtB = 0.92f,   // white Feinripp tank top
                pantsR = 0.11f, pantsG = 0.11f, pantsB = 0.13f,   // black pants with red pockets
                shoeR = 0.78f, shoeG = 0.18f, shoeB = 0.16f,
                harnessR = 0.94f, harnessG = 0.93f, harnessB = 0.90f, // white climbing harness
                harnessAccentR = 0.80f, harnessAccentG = 0.18f, harnessAccentB = 0.16f,
                baseHeightFactor = 1.09f,
                shoulderWidthFactor = 1.06f,
                hipWidthFactor = 0.96f,
                accentHex = 0xFFD93B32,
                hairStyle = HairStyle.SHORT_BLACK,
                glassesStyle = GlassesStyle.SUNGLASSES,
                topStyle = TopStyle.RIBBED_TANK,
                pantsStyle = PantsStyle.BLACK_RED_POCKETS,
                irisR = 0.22f, irisG = 0.15f, irisB = 0.10f
            )
        ),

        // 4. Gary (m): 180 cm, 78 kg, Mut 23, Balance 27, Unterarme 19, Rest einstellig, breite Schultern
        buildCharacter(
            id = "gary",
            name = "Gary",
            sex = Sex.MALE,
            heightCm = 180,
            targetStartWeightKg = 78.0f,
            archetype = "Ruhe & Balance",
            bio = "Männer-Dutt, Ziegenbart, weinrotes Shirt, gelbe Hose & blaue Schuhe mit Neon-Schlaufe.",
            fatKg = 9.0f,
            skills = CharacterSkills(
                ausdauer = 7f, kraft = 10.0f, gelenkigkeit = 6f, mut = 23f, balance = 27f,
                griffkraft = 8f, konzentration = 8f,
                muskelUnterarm = 19f, muskelOberarm = 8f, muskelOberschenkel = 8f, muskelWaden = 7f, muskelRumpf = 8f
            ),
            appearance = CharacterAppearance(
                skinR = 0.85f, skinG = 0.67f, skinB = 0.54f,
                hairR = 0.58f, hairG = 0.46f, hairB = 0.26f,      // dark blonde hair & goatee
                shirtR = 0.48f, shirtG = 0.11f, shirtB = 0.18f,   // burgundy (weinrot) T-shirt
                pantsR = 0.92f, pantsG = 0.76f, pantsB = 0.18f,   // long yellow pants (+ black knees)
                shoeR = 0.14f, shoeG = 0.36f, shoeB = 0.78f,      // blue shoes (+ white emblem & neon orange loop)
                harnessR = 0.12f, harnessG = 0.32f, harnessB = 0.70f, // blue harness
                harnessAccentR = 0.96f, harnessAccentG = 0.80f, harnessAccentB = 0.16f, // yellow accents
                baseHeightFactor = 1.02f,
                shoulderWidthFactor = 1.15f,                      // broad shoulders
                hipWidthFactor = 0.98f,
                accentHex = 0xFFF2C92E,
                hairStyle = HairStyle.MAN_BUN_BLONDE,
                glassesStyle = GlassesStyle.THIN_FRAME,
                topStyle = TopStyle.TSHIRT,
                pantsStyle = PantsStyle.YELLOW_KNEE_PATCHES,
                hasGoatee = true,
                hasBrowRidge = true,
                shoeHasWhiteEmblem = true,
                shoeHasNeonOrangeLoop = true,
                irisR = 0.32f, irisG = 0.44f, irisB = 0.28f
            )
        ),

        // 5. Elena (w, 22 J.): brand-new modern PBR Pro-Alpin showcase climber with fixed high ponytail
        buildCharacter(
            id = "elena",
            name = "Elena",
            sex = Sex.FEMALE,
            heightCm = 171,
            targetStartWeightKg = 59.0f,
            archetype = "Pro-Alpin · 2027 PBR",
            bio = "22 J., athletisch, fester hoher Pferdeschwanz, Merino-Shirt & Softshell-Shorts.",
            fatKg = 4.6f,
            skills = CharacterSkills(
                ausdauer = 26f, kraft = 32f, gelenkigkeit = 34f, mut = 24f, balance = 28f,
                griffkraft = 26f, konzentration = 25f,
                muskelUnterarm = 30f, muskelOberarm = 28f, muskelOberschenkel = 32f, muskelWaden = 29f, muskelRumpf = 34f
            ),
            appearance = CharacterAppearance(
                skinR = 0.86f, skinG = 0.69f, skinB = 0.56f,      // warm sunlit skin
                hairR = 0.22f, hairG = 0.14f, hairB = 0.10f,      // deep espresso brunette
                shirtR = 0.27f, shirtG = 0.42f, shirtB = 0.35f,   // alpine sage-green Merino shirt
                pantsR = 0.16f, pantsG = 0.18f, pantsB = 0.21f,   // slate anthracite Softshell shorts
                shoeR = 0.16f, shoeG = 0.18f, shoeB = 0.22f,      // matte black/slate shoe
                harnessR = 0.14f, harnessG = 0.16f, harnessB = 0.19f, // graphite alpine harness
                harnessAccentR = 0.40f, harnessAccentG = 0.72f, harnessAccentB = 0.81f, // ice-blue accent
                baseHeightFactor = 0.97f,
                shoulderWidthFactor = 0.96f,
                hipWidthFactor = 1.02f,
                accentHex = 0xFF66B8CE,
                hairStyle = HairStyle.HIGH_PONYTAIL_FIXED,
                glassesStyle = GlassesStyle.NONE,
                topStyle = TopStyle.TIGHT_TOP,
                pantsStyle = PantsStyle.LEGGINGS,
                irisR = 0.38f, irisG = 0.26f, irisB = 0.15f
            )
        )
    )

    fun characterById(id: String): CareerCharacter =
        characters.firstOrNull { it.id == id } ?: characters.first()

    /**
     * Evaluates which UIAA range best matches a climber's current effective skill score
     * (accounting for female 0.7x hidden strength multiplier).
     */
    fun recommendGrades(skills: CharacterSkills, strengthFactor: Float): RouteGradeRecommendation {
        val eff = skills.effectiveAverage(strengthFactor).toInt()
        fun uiaaFor(score: Int): String = when {
            score < 12 -> "3"
            score < 20 -> "3+"
            score < 28 -> "4"
            score < 36 -> "4+"
            score < 44 -> "5-"
            score < 52 -> "5"
            score < 60 -> "5+"
            score < 68 -> "6-"
            score < 76 -> "6"
            score < 84 -> "6+"
            score < 92 -> "7"
            else -> "8+"
        }
        val comfortLow = uiaaFor((eff - 12).coerceAtLeast(4))
        val comfortHigh = uiaaFor((eff - 2).coerceAtLeast(8))
        val optLow = uiaaFor((eff + 2).coerceAtLeast(10))
        val optHigh = uiaaFor((eff + 12).coerceAtLeast(18))
        val chalGrade = uiaaFor((eff + 20).coerceAtLeast(24))
        val comfort = if (comfortLow == comfortHigh) "UIAA $comfortLow" else "UIAA $comfortLow – $comfortHigh"
        val optimal = if (optLow == optHigh) "UIAA $optLow" else "UIAA $optLow – $optHigh"
        val challenge = "UIAA $chalGrade"
        return RouteGradeRecommendation(
            comfortRange = comfort,
            optimalRange = optimal,
            challengeRange = challenge,
            effectiveSkillScore = eff,
            summaryText = "Passend: $optimal · Herausforderung: $challenge"
        )
    }
}
