package com.example.ui.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CareerCharacterEntity
import com.example.data.RouteRecord
import com.example.model.CareerCatalog
import com.example.model.CareerCharacter
import com.example.model.CharacterSkills
import com.example.model.CragArea
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import kotlin.math.roundToInt

/**
 * Clean Hauptmenü (Main Menu) for Vertical GRIP.
 * Lets the player pick their climber character and choose a climbing spot (Pont d'Arc).
 * Uses pure Compose & lightweight vector Canvas artwork so the first frame renders instantaneously
 * with zero OpenGL/bitmap startup stalls.
 */
@Composable
fun MainMenuScreen(
    selectedCharacterId: String,
    careerEntities: Map<String, CareerCharacterEntity>,
    crags: List<CragArea>,
    routeRecords: Map<String, RouteRecord>,
    onSelectCharacter: (String) -> Unit,
    onOpenCrag: (String) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenLookDev: () -> Unit = {}
) {
    val characters = CareerCatalog.characters
    val activeCharacter = remember(selectedCharacterId) { CareerCatalog.characterById(selectedCharacterId) }
    val activeSkills = remember(selectedCharacterId, careerEntities) {
        careerEntities[selectedCharacterId]?.toSkills() ?: activeCharacter.baseSkills
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E2331), SlateDeep, Color(0xFF0E1619))
                )
            )
    ) {
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // 1. Top Header Bar
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vertical GRIP",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.5).sp
                            ),
                            color = ChalkWhite
                        )
                        Text(
                            text = "Charakter & Kletterspot wählen",
                            style = MaterialTheme.typography.bodySmall,
                            color = SandMuted
                        )
                    }
                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.testTag("main_menu_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Steuerung und Hinweise",
                            tint = ChalkWhite
                        )
                    }
                }
            }

            // 2. Character Selection Section
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    SectionLabel(
                        icon = Icons.Filled.Person,
                        title = "Charakter"
                    )

                    // 2x2 + featured 5th character grid (Elena Pro-Alpin)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        characters.chunked(2).forEach { rowChars ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowChars.forEach { character ->
                                    val skills = careerEntities[character.id]?.toSkills() ?: character.baseSkills
                                    val isSelected = character.id == selectedCharacterId
                                    CharacterPickCard(
                                        character = character,
                                        skills = skills,
                                        isSelected = isSelected,
                                        onClick = { onSelectCharacter(character.id) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("character_card_${character.id}")
                                    )
                                }
                                if (rowChars.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Active character quick profile & stats strip
                    ActiveCharacterSummaryCard(
                        character = activeCharacter,
                        skills = activeSkills
                    )

                    // Direct entry to 360° PBR & Hair-Card Look-Dev Prototype Viewer
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateCard,
                        border = BorderStroke(1.dp, SafetyOrange.copy(alpha = 0.65f)),
                        onClick = onOpenLookDev,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("open_lookdev_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = SafetyOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "3D-Vorschau · Elena (Pro-Alpin)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = ChalkWhite
                                )
                                Text(
                                    text = "360°, fester Zopf, Überhang/Platte & Wand-Ausrichtung",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SandMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Vorschau öffnen",
                                tint = SafetyOrange,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 3. Crag / Kletterspot Selection Section
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    SectionLabel(
                        icon = Icons.Filled.Landscape,
                        title = "Kletterspot"
                    )

                    crags.forEach { crag ->
                        val toppedCount = crag.routes.count { (routeRecords[it.id]?.completedCount ?: 0) > 0 }
                        CragSpotCard(
                            crag = crag,
                            toppedCount = toppedCount,
                            onClick = { onOpenCrag(crag.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("crag_spot_card_${crag.id}")
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SectionLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CarabinerGold,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = ChalkWhite
        )
    }
}

@Composable
private fun CharacterPickCard(
    character: CareerCharacter,
    skills: CharacterSkills,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(character.appearance.accentHex)
    val shirt = Color(
        red = character.appearance.shirtR,
        green = character.appearance.shirtG,
        blue = character.appearance.shirtB
    )
    val skin = Color(
        red = character.appearance.skinR,
        green = character.appearance.skinG,
        blue = character.appearance.skinB
    )
    val effWeight = skills.bodyWeightKg(character.baseBodyKg, character.heightScale).roundToInt()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) SlateCard else SlateSurface.copy(alpha = 0.88f),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) CarabinerGold else SlateBorder
        ),
        shadowElevation = if (isSelected) 6.dp else 1.dp,
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(shirt, accent)
                            )
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(skin)
                    ) {
                        Text(
                            text = character.name.take(1),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = SlateDeep
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = ChalkWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${character.heightCm} cm · $effWeight kg",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SandMuted,
                        maxLines = 1
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Ausgewählt",
                        tint = CarabinerGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = character.archetype,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveCharacterSummaryCard(
    character: CareerCharacter,
    skills: CharacterSkills
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = character.bio,
                style = MaterialTheme.typography.bodySmall,
                color = SandMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniSkillBar("Kraft", skills.muscleAverage, Color(0xFFE86A2C), Modifier.weight(1f))
                MiniSkillBar("Ausd.", skills.ausdauer, Color(0xFF3CB371), Modifier.weight(1f))
                MiniSkillBar("Bal.", skills.balance, Color(0xFF56B4E9), Modifier.weight(1f))
                MiniSkillBar("Mut", skills.mut, CarabinerGold, Modifier.weight(1f))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniSkillBar("Flex.", skills.gelenkigkeit, Color(0xFFBA68C8), Modifier.weight(1f))
                MiniSkillBar("Griff", skills.griffkraft, Color(0xFFFF8A65), Modifier.weight(1f))
                MiniSkillBar("Konz.", skills.konzentration, Color(0xFF4DD0E1), Modifier.weight(1f))
            }
            Text(
                text = "Flex.: höhere Tritte & Reichweite · Konz.: präziseres Greifen & schnelleres Klippen",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = SandMuted.copy(alpha = 0.85f),
                maxLines = 2
            )
        }
    }
}

@Composable
private fun MiniSkillBar(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = SandMuted
            )
            Text(
                text = "${value.roundToInt()}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = ChalkWhite
            )
        }
        LinearProgressIndicator(
            progress = { (value / 50f).coerceIn(0.08f, 1f) },
            color = color,
            trackColor = SlateDeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun CragSpotCard(
    crag: CragArea,
    toppedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SlateCard,
        border = BorderStroke(1.5.dp, CarabinerGold.copy(alpha = 0.6f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Column {
            // Instant vector Canvas illustration tailored per Ardèche crag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                if (crag.id == com.example.engine3d.BalazucGeometry.CRAG_ID) {
                    BalazucBannerIllustration(modifier = Modifier.fillMaxSize())
                } else {
                    PontDarcBannerIllustration(modifier = Modifier.fillMaxSize())
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateDeep.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = "UIAA ${crag.gradeRange}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = CarabinerGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateDeep.copy(alpha = 0.85f)
                    ) {
                        val isBalazuc = crag.id == com.example.engine3d.BalazucGeometry.CRAG_ID
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                tint = if (isBalazuc) CarabinerGold else GripExcellent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (isBalazuc) "Südwand" else "Süd & Nord",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateDeep.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "$toppedCount / ${crag.routes.size} Top",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (toppedCount > 0) GripExcellent else ChalkWhite,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = crag.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = ChalkWhite,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Filled.Water,
                        contentDescription = null,
                        tint = Color(0xFF6AD0EA),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = crag.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SandMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyOrange,
                        contentColor = ChalkWhite
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_crag_button_${crag.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Zum Kletterspot",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun PontDarcBannerIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Sunny Mediterranean azure sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1F66A3),
                    Color(0xFF5FA8DC),
                    Color(0xFFCDE6F5)
                )
            )
        )

        // Warm sun glow top-left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF5D1), Color(0x44FFE090), Color.Transparent),
                center = Offset(w * 0.16f, h * 0.24f),
                radius = h * 0.55f
            ),
            radius = h * 0.55f,
            center = Offset(w * 0.16f, h * 0.24f)
        )

        // Distant Ardèche gorge hillside visible straight THROUGH the hollow arch!
        val hillPath = Path().apply {
            moveTo(0f, h * 0.78f)
            lineTo(w * 0.25f, h * 0.58f)
            lineTo(w * 0.45f, h * 0.50f)
            lineTo(w * 0.62f, h * 0.60f)
            lineTo(w, h * 0.66f)
            lineTo(w, h * 0.80f)
            lineTo(0f, h * 0.80f)
            close()
        }
        drawPath(hillPath, color = Color(0xFF5D7A58))

        // Far gravel river beach inside arch view
        drawOval(
            color = Color(0xFFD6C9B0),
            topLeft = Offset(w * 0.36f, h * 0.72f),
            size = Size(w * 0.28f, h * 0.10f)
        )

        // Emerald Ardèche river band
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF2B6F69), Color(0xFF1A4B4E)),
                startY = h * 0.74f,
                endY = h
            ),
            topLeft = Offset(0f, h * 0.74f),
            size = Size(w, h * 0.26f)
        )

        // Sculpted Pont d'Arc limestone bridge silhouette with hollow arch cutout!
        val archPath = Path().apply {
            // Left outer massif + pinnacle
            moveTo(0f, h * 0.80f)
            lineTo(0f, h * 0.24f)
            lineTo(w * 0.09f, h * 0.12f)
            lineTo(w * 0.18f, h * 0.22f)
            lineTo(w * 0.30f, h * 0.18f)
            // Bridge crown dipping organically
            lineTo(w * 0.46f, h * 0.23f)
            lineTo(w * 0.61f, h * 0.19f)
            // Towering right pier rising out of frame
            lineTo(w * 0.76f, h * 0.06f)
            lineTo(w, h * 0.08f)
            lineTo(w, h * 0.80f)
            // Right inner foot of arch
            lineTo(w * 0.65f, h * 0.80f)
            // Inner rounded asymmetric arch opening (so sky, hills & river peek through!)
            cubicTo(
                w * 0.61f, h * 0.56f,
                w * 0.54f, h * 0.39f,
                w * 0.47f, h * 0.40f
            )
            cubicTo(
                w * 0.39f, h * 0.41f,
                w * 0.35f, h * 0.56f,
                w * 0.32f, h * 0.80f
            )
            close()
        }
        drawPath(
            path = archPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFCFC7B8),
                    Color(0xFFAEA697),
                    Color(0xFF7D786F)
                )
            )
        )

        // Subtle warm ochre soffit underside highlight along arch ceiling
        val soffitLine = Path().apply {
            moveTo(w * 0.32f, h * 0.80f)
            cubicTo(
                w * 0.35f, h * 0.56f,
                w * 0.39f, h * 0.41f,
                w * 0.47f, h * 0.40f
            )
            cubicTo(
                w * 0.54f, h * 0.39f,
                w * 0.61f, h * 0.56f,
                w * 0.65f, h * 0.80f
            )
        }
        drawPath(
            path = soffitLine,
            color = Color(0xFFA88B63),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx())
        )

        // Mediterranean holm oak / garrigue tufts along arch crest
        val tufts = listOf(
            Offset(w * 0.06f, h * 0.24f) to 14f,
            Offset(w * 0.22f, h * 0.22f) to 12f,
            Offset(w * 0.37f, h * 0.20f) to 13f,
            Offset(w * 0.53f, h * 0.22f) to 14f,
            Offset(w * 0.68f, h * 0.14f) to 16f,
            Offset(w * 0.88f, h * 0.11f) to 17f
        )
        tufts.forEach { (pt, r) ->
            drawCircle(color = Color(0xFF3A5A35), radius = r, center = pt)
        }

        // Foreground left pebble beach + colorful kayak accents
        val beachPath = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * 0.78f)
            quadraticTo(w * 0.22f, h * 0.80f, w * 0.34f, h)
            close()
        }
        drawPath(beachPath, color = Color(0xFFD2C7B4))

        // Tiny bright orange & yellow kayaks on the river/beach
        drawRoundRect(
            color = Color(0xFFE86A2C),
            topLeft = Offset(w * 0.50f, h * 0.84f),
            size = Size(20.dp.toPx(), 4.5.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFFF2C92E),
            topLeft = Offset(w * 0.16f, h * 0.88f),
            size = Size(16.dp.toPx(), 4.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
    }
}

@Composable
private fun BalazucBannerIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep vivid Mediterranean cobalt-cerulean sky
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0E4EC7),
                    Color(0xFF3E8BE6),
                    Color(0xFFBDDDF7)
                )
            )
        )

        // Bright crisp summer cumulus cloud puff near the village ridge
        drawOval(Color(0xEFFFFFFF), topLeft = Offset(w * 0.56f, h * 0.11f), size = Size(w * 0.16f, h * 0.11f))
        drawOval(Color(0xFFFFFFFF), topLeft = Offset(w * 0.62f, h * 0.07f), size = Size(w * 0.14f, h * 0.12f))
        drawOval(Color(0xEAFFFFFF), topLeft = Offset(w * 0.70f, h * 0.12f), size = Size(w * 0.10f, h * 0.09f))

        // Far opposite stratified limestone cliff holding the medieval village of Balazuc!
        val villageCliff = Path().apply {
            moveTo(w * 0.50f, h * 0.78f)
            lineTo(w * 0.54f, h * 0.45f)
            lineTo(w * 0.72f, h * 0.41f)
            lineTo(w * 0.92f, h * 0.44f)
            lineTo(w, h * 0.48f)
            lineTo(w, h * 0.78f)
            close()
        }
        drawPath(
            villageCliff,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFD8CCB4), Color(0xFFAEA18A))
            )
        )

        // Medieval cliffside houses, terracotta roofs & bell tower silhouette!
        val roofs = Color(0xFFB3573A)
        val stone = Color(0xFFE1C89E)
        // Tiered houses
        listOf(
            Triple(0.58f, 0.34f, 0.055f),
            Triple(0.64f, 0.31f, 0.06f),
            Triple(0.71f, 0.33f, 0.055f),
            Triple(0.77f, 0.30f, 0.06f),
            Triple(0.84f, 0.34f, 0.06f),
            Triple(0.90f, 0.36f, 0.05f)
        ).forEach { (fx, fy, fw) ->
            drawRect(stone, topLeft = Offset(w * fx, h * fy), size = Size(w * fw, h * (0.45f - fy)))
            drawRect(roofs, topLeft = Offset(w * (fx - 0.004f), h * (fy - 0.025f)), size = Size(w * (fw + 0.008f), h * 0.03f))
        }
        // Iconic square Romanesque church bell tower + spire
        drawRect(Color(0xFFE8D1A8), topLeft = Offset(w * 0.735f, h * 0.21f), size = Size(w * 0.042f, h * 0.20f))
        val spire = Path().apply {
            moveTo(w * 0.731f, h * 0.21f)
            lineTo(w * 0.756f, h * 0.135f)
            lineTo(w * 0.781f, h * 0.21f)
            close()
        }
        drawPath(spire, color = roofs)

        // Emerald Ardèche river band
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF28736D), Color(0xFF194E52)),
                startY = h * 0.71f,
                endY = h
            ),
            topLeft = Offset(0f, h * 0.71f),
            size = Size(w, h * 0.29f)
        )

        // Historic multi-arch Pont de Balazuc stone bridge spanning across the river!
        drawRect(Color(0xFFDCC9A8), topLeft = Offset(w * 0.44f, h * 0.63f), size = Size(w * 0.56f, h * 0.06f))
        for (i in 0 until 4) {
            val ax = w * (0.50f + i * 0.12f)
            drawRect(Color(0xFFCBB692), topLeft = Offset(ax, h * 0.68f), size = Size(w * 0.025f, h * 0.12f))
            drawOval(Color(0xFF1F383C), topLeft = Offset(ax + w * 0.026f, h * 0.665f), size = Size(w * 0.088f, h * 0.10f))
        }

        // Foreground left sun-bleached Jurassic limestone south wall with dihedral & ledges!
        val cliffPath = Path().apply {
            moveTo(0f, h * 0.88f)
            lineTo(0f, h * 0.16f)
            lineTo(w * 0.12f, h * 0.08f)
            lineTo(w * 0.25f, h * 0.14f)
            // V-notch dihedral cleft
            lineTo(w * 0.30f, h * 0.23f)
            // Sharp sunlit right pillar shoulder
            lineTo(w * 0.39f, h * 0.07f)
            lineTo(w * 0.47f, h * 0.26f)
            lineTo(w * 0.52f, h * 0.58f)
            lineTo(w * 0.48f, h * 0.88f)
            close()
        }
        drawPath(
            cliffPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFE7DFCF), Color(0xFFC8BFA9), Color(0xFF9C9380))
            )
        )
        // Subtle sunlit dihedral shadow accent
        drawLine(
            color = Color(0x66544D41),
            start = Offset(w * 0.30f, h * 0.23f),
            end = Offset(w * 0.28f, h * 0.82f),
            strokeWidth = 4.dp.toPx()
        )

        // Small leafy green Mediterranean oak trees offering dappled shade at the foot of the south wall!
        val sunGreen = Color(0xFF5A8A3C)
        val darkGreen = Color(0xFF396127)
        listOf(
            Offset(w * 0.08f, h * 0.78f) to 20f,
            Offset(w * 0.16f, h * 0.81f) to 16f,
            Offset(w * 0.39f, h * 0.79f) to 18f,
            Offset(w * 0.47f, h * 0.82f) to 15f
        ).forEach { (pt, r) ->
            drawCircle(darkGreen, radius = r, center = pt)
            drawCircle(sunGreen, radius = r * 0.76f, center = Offset(pt.x - r * 0.22f, pt.y - r * 0.24f))
        }
        // Crest holm-oak tufts
        listOf(
            Offset(w * 0.11f, h * 0.10f) to 12f,
            Offset(w * 0.22f, h * 0.13f) to 10f,
            Offset(w * 0.41f, h * 0.09f) to 11f
        ).forEach { (pt, r) ->
            drawCircle(darkGreen, radius = r, center = pt)
        }
    }
}
