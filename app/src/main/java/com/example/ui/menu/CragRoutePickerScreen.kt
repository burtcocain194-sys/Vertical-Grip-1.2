package com.example.ui.menu

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RouteRecord
import com.example.engine3d.CragRouteMarkerPos
import com.example.engine3d.RenderOverlayState
import com.example.engine3d.RockPhotoStyles
import com.example.engine3d.RockSurfaceField
import com.example.model.ArchSide
import com.example.model.CharacterVisualProfile
import com.example.model.CragArea
import com.example.model.PhysicsSnapshot
import com.example.ui.formatClimbTime
import com.example.ui.game.ClimbingGLView
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import kotlin.math.roundToInt

/**
 * Interactive 3D Pont d'Arc Route Picker.
 * Root screen of Vertical GRIP: lets players orbit around the hollow limestone bridge arch,
 * toggle between the climbable Südseite (kayak beach) and Nordseite (gorge), tap UIAA route
 * markers directly on the rock face, and start climbing immediately.
 */
@Composable
fun CragRoutePickerScreen(
    crag: CragArea,
    activeSide: ArchSide,
    surfaceField: RockSurfaceField,
    snapshot: PhysicsSnapshot,
    characterVisual: CharacterVisualProfile?,
    selectedRouteId: String?,
    routeRecords: Map<String, RouteRecord>,
    cragPanX: Float,
    cragZoom: Float,
    orbitYawDeg: Float,
    orbitPitchDeg: Float,
    activeEffSkill: Int,
    onSelectSide: (ArchSide) -> Unit,
    onOrbitCrag: (deltaYawDeg: Float, deltaPitchDeg: Float) -> Unit,
    onResetView: () -> Unit,
    onZoomCrag: (factor: Float) -> Unit,
    onSelectRoute: (String) -> Unit,
    onStartRoute: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var markerPositions by remember { mutableStateOf<List<CragRouteMarkerPos>>(emptyList()) }
    val nature = remember(crag.id) { RockPhotoStyles.natureForCragId(crag.id) }
    val sideRoutes = remember(crag, activeSide) {
        crag.routes.filter { it.archSide == activeSide }.ifEmpty { crag.routes }
    }
    val selectedRoute = remember(sideRoutes, selectedRouteId) {
        sideRoutes.firstOrNull { it.id == selectedRouteId } ?: sideRoutes.first()
    }
    val selectedIdx = sideRoutes.indexOfFirst { it.id == selectedRoute.id }.coerceAtLeast(0)
    val selectedRecord = routeRecords[selectedRoute.id]

    val overlayState = RenderOverlayState(
        snapshot = snapshot,
        showHeatmap = false,
        brushActive = false,
        orbitYawDeg = orbitYawDeg,
        orbitPitchDeg = orbitPitchDeg,
        characterVisual = characterVisual,
        cragBrowseMode = true,
        cragPanX = cragPanX,
        cragZoom = cragZoom,
        cragSelectedRouteId = selectedRoute.id,
        cragRoutes = sideRoutes
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val markerHalfPx = with(density) { 24.dp.toPx() }

        // 1. Live 3D Pont d'Arc Arch & Ardèche Gorge Scenery
        ClimbingGLView(
            surfaceField = surfaceField,
            overlayState = overlayState,
            onPhysicsStep = { snapshot },
            onOrbitDrag = { deltaYawDeg, deltaPitchDeg ->
                onOrbitCrag(deltaYawDeg * 0.65f, deltaPitchDeg * 0.40f)
            },
            onResetOrbit = onResetView,
            onCragMarkersProjected = { projected -> markerPositions = projected },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Projected Interactive 48x48 dp UIAA Route Markers on the Active Face
        val routeById = remember(sideRoutes) { sideRoutes.associateBy { it.id } }
        markerPositions.forEach { marker ->
            if (!marker.visible) return@forEach
            val route = routeById[marker.routeId] ?: return@forEach
            val isSelected = route.id == selectedRoute.id
            val isClimbed = (routeRecords[route.id]?.completedCount ?: 0) > 0
            val diffDelta = route.recommendedSkill - activeEffSkill
            val badgeColor = when {
                diffDelta <= 6 -> GripExcellent
                diffDelta <= 22 -> CarabinerGold
                else -> GripOverhang
            }
            val clampedX = marker.screenX.coerceIn(markerHalfPx + 8f, (maxWidthPx - markerHalfPx - 8f).coerceAtLeast(markerHalfPx))
            val clampedY = marker.screenY.coerceIn(markerHalfPx + 185f, (maxHeightPx - markerHalfPx - 255f).coerceAtLeast(markerHalfPx + 185f))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (clampedX - markerHalfPx).roundToInt(),
                            (clampedY - markerHalfPx).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelectRoute(route.id) }
                    .testTag("crag_marker_${route.id}")
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) CarabinerGold else SlateDeep.copy(alpha = 0.88f),
                    border = BorderStroke(
                        width = if (isSelected) 2.5.dp else 1.5.dp,
                        color = if (isSelected) ChalkWhite else badgeColor
                    ),
                    shadowElevation = if (isSelected) 8.dp else 3.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = route.grade,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = if (isSelected) SlateDeep else badgeColor
                        )
                        if (isClimbed) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Begangen",
                                tint = if (isSelected) SlateDeep else GripExcellent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Top Header + Südseite / Nordseite Arch Side Switcher
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SlateDeep.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("crag_picker_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück zum Hauptmenü",
                            tint = ChalkWhite
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = crag.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = ChalkWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Water,
                                contentDescription = null,
                                tint = Color(0xFF7AD7F0),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${nature.highlightBadge} · Ziehen zum Drehen",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = SandMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { onZoomCrag(0.82f) },
                        modifier = Modifier.testTag("crag_zoom_out_button")
                    ) {
                        Icon(Icons.Filled.Remove, "Rauszoomen", tint = ChalkWhite)
                    }
                    IconButton(
                        onClick = { onZoomCrag(1.22f) },
                        modifier = Modifier.testTag("crag_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.Add, "Reinzoomen", tint = ChalkWhite)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Two-sided Arch Selector Pill (Pont d'Arc) vs single sunlit Südwand badge (Balazuc)
            if (crag.id == com.example.engine3d.BalazucGeometry.CRAG_ID) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SlateDeep.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.42f)),
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WbSunny,
                            contentDescription = null,
                            tint = CarabinerGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Südwand · Schattenbäume, Brücke & Felsendorf",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ChalkWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SlateDeep.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(4.dp)
                    ) {
                        ArchSideToggleButton(
                            side = ArchSide.SOUTH,
                            isSelected = activeSide == ArchSide.SOUTH,
                            onClick = { onSelectSide(ArchSide.SOUTH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("side_south_button")
                        )
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = SandMuted.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        ArchSideToggleButton(
                            side = ArchSide.NORTH,
                            isSelected = activeSide == ArchSide.NORTH,
                            onClick = { onSelectSide(ArchSide.NORTH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("side_north_button")
                        )
                    }
                }
            }
        }

        // 4. Bottom Floating Route Card + Start Button
        val diffDelta = selectedRoute.recommendedSkill - activeEffSkill
        val fitLabel = when {
            diffDelta <= -8 -> "Komfort"
            diffDelta <= 10 -> "Passend"
            diffDelta <= 22 -> "Fordernd"
            else -> "Sehr schwer"
        }
        val fitColor = when {
            diffDelta <= 6 -> GripExcellent
            diffDelta <= 22 -> GripModerate
            else -> GripOverhang
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, SlateBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("selected_route_card")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = {
                            val prev = if (selectedIdx > 0) sideRoutes[selectedIdx - 1] else sideRoutes.last()
                            onSelectRoute(prev.id)
                        },
                        modifier = Modifier.testTag("prev_route_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorherige Route", tint = ChalkWhite)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = fitColor
                            ) {
                                Text(
                                    text = "UIAA ${selectedRoute.grade}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = SlateDeep,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${activeSide.label} · ${selectedIdx + 1}/${sideRoutes.size} · $fitLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = fitColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = selectedRoute.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = ChalkWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = if (selectedIdx < sideRoutes.lastIndex) sideRoutes[selectedIdx + 1] else sideRoutes.first()
                            onSelectRoute(next.id)
                        },
                        modifier = Modifier.testTag("next_route_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächste Route", tint = ChalkWhite)
                    }
                }

                // Route stats strip
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateDeep.copy(alpha = 0.85f))
                        .padding(vertical = 8.dp, horizontal = 6.dp)
                ) {
                    RouteMetaStat("Höhe", "${selectedRoute.heightMeters.roundToInt()} m")
                    RouteMetaStat("Überhang", "${selectedRoute.overhangPercent}%")
                    RouteMetaStat("Seite", activeSide.label)
                    RouteMetaStat(
                        "Bestzeit",
                        if (selectedRecord?.bestTimeMs != null) {
                            formatClimbTime(selectedRecord.bestTimeMs)
                        } else {
                            "Unbegangen"
                        }
                    )
                }

                Button(
                    onClick = { onStartRoute(selectedRoute.id) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyOrange,
                        contentColor = ChalkWhite
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_selected_route_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Klettern",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchSideToggleButton(
    side: ArchSide,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) CarabinerGold else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = side.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = if (isSelected) SlateDeep else ChalkWhite,
                maxLines = 1
            )
            Text(
                text = side.subtitle.substringBefore(" ·"),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (isSelected) SlateDeep.copy(alpha = 0.8f) else SandMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RouteMetaStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = ChalkWhite,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = SandMuted,
            maxLines = 1
        )
    }
}
