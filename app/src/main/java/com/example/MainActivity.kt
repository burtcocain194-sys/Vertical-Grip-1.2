package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CareerRepository
import com.example.data.FelsgriffDatabase
import com.example.data.RouteProgressRepository
import com.example.engine3d.GripMapStorage
import com.example.model.CareerCatalog
import com.example.model.CharacterVisualProfile
import com.example.ui.AppScreen
import com.example.ui.ClimbingViewModel
import com.example.ui.components.GuideDialog
import com.example.ui.game.ClimbingGameScreen
import com.example.ui.menu.CharacterLookDevScreen
import com.example.ui.menu.CragRoutePickerScreen
import com.example.ui.menu.MainMenuScreen
import com.example.ui.theme.FelsgriffTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: ClimbingViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = FelsgriffDatabase.getInstance(applicationContext)
        val repository = RouteProgressRepository(db.routeRecordDao())
        val careerRepository = CareerRepository(db.careerDao())
        val gripStorage = GripMapStorage(applicationContext)
        viewModel = ViewModelProvider(
            this,
            ClimbingViewModel.Factory(repository, careerRepository, gripStorage)
        )[ClimbingViewModel::class.java]

        setContent {
            FelsgriffTheme {
                val screen by viewModel.screen.collectAsStateWithLifecycle()
                val records by viewModel.routeRecords.collectAsStateWithLifecycle()
                val careerEntities by viewModel.careerEntities.collectAsStateWithLifecycle()
                val selectedCharId by viewModel.selectedCharacterId.collectAsStateWithLifecycle()
                val activeArchSide by viewModel.activeArchSide.collectAsStateWithLifecycle()
                val surfaceField by viewModel.surfaceField.collectAsStateWithLifecycle()
                val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
                val showGuide by viewModel.showGuide.collectAsStateWithLifecycle()
                val showFirstTip by viewModel.showFirstTip.collectAsStateWithLifecycle()
                val isNewBest by viewModel.isNewBest.collectAsStateWithLifecycle()
                val isFirstAscent by viewModel.isFirstAscentRun.collectAsStateWithLifecycle()
                val showGripHeatmap by viewModel.showGripHeatmap.collectAsStateWithLifecycle()
                val orbitYawDeg by viewModel.orbitYawDeg.collectAsStateWithLifecycle()
                val orbitPitchDeg by viewModel.orbitPitchDeg.collectAsStateWithLifecycle()
                val cragSelectedRouteId by viewModel.cragSelectedRouteId.collectAsStateWithLifecycle()
                val cragPanX by viewModel.cragPanX.collectAsStateWithLifecycle()
                val cragZoom by viewModel.cragZoom.collectAsStateWithLifecycle()
                val activeVisualProfile by viewModel.activeVisualProfile.collectAsStateWithLifecycle()
                val lastTrainingReport by viewModel.lastTrainingReport.collectAsStateWithLifecycle()
                val useNextGenCharacter by viewModel.useNextGenCharacter.collectAsStateWithLifecycle()

                val activeCharacter = CareerCatalog.characterById(selectedCharId)
                val activeSkills = careerEntities[selectedCharId]?.toSkills() ?: activeCharacter.baseSkills
                val currentVisual = CharacterVisualProfile.from(activeCharacter, activeSkills)
                val activeEffSkill = activeSkills.effectiveAverage(activeCharacter.strengthFactor).toInt()

                when (val cur = screen) {
                    AppScreen.Home -> {
                        MainMenuScreen(
                            selectedCharacterId = selectedCharId,
                            careerEntities = careerEntities,
                            crags = viewModel.crags,
                            routeRecords = records,
                            onSelectCharacter = viewModel::selectCharacter,
                            onOpenCrag = { cragId -> viewModel.openCragPicker(cragId) },
                            onOpenGuide = viewModel::openGuide,
                            onOpenLookDev = viewModel::openLookDev
                        )
                    }

                    AppScreen.CharacterLookDev -> {
                        CharacterLookDevScreen(
                            useNextGen = useNextGenCharacter,
                            onToggleNextGen = viewModel::setUseNextGenCharacter,
                            onBack = viewModel::openHome
                        )
                    }

                    is AppScreen.CragPicker -> {
                        val field = surfaceField
                        val snap = snapshot
                        if (field != null && snap != null) {
                            val crag = viewModel.crags.firstOrNull { it.id == cur.cragId } ?: viewModel.crags.first()
                            CragRoutePickerScreen(
                                crag = crag,
                                activeSide = activeArchSide,
                                surfaceField = field,
                                snapshot = snap,
                                characterVisual = activeVisualProfile ?: currentVisual,
                                selectedRouteId = cragSelectedRouteId,
                                routeRecords = records,
                                cragPanX = cragPanX,
                                cragZoom = cragZoom,
                                orbitYawDeg = orbitYawDeg,
                                orbitPitchDeg = orbitPitchDeg,
                                activeEffSkill = activeEffSkill,
                                onSelectSide = viewModel::selectArchSide,
                                onOrbitCrag = viewModel::orbitCameraBy,
                                onResetView = viewModel::resetCragView,
                                onZoomCrag = viewModel::zoomCragBy,
                                onSelectRoute = viewModel::selectRouteOnCrag,
                                onStartRoute = viewModel::startRoute,
                                onBack = viewModel::openHome
                            )
                        }
                    }

                    is AppScreen.Climbing -> {
                        val field = surfaceField
                        val snap = snapshot
                        if (field != null && snap != null) {
                            ClimbingGameScreen(
                                surfaceField = field,
                                snapshot = snap,
                                events = viewModel.events,
                                isNewBest = isNewBest,
                                isFirstAscent = isFirstAscent,
                                showFirstTip = showFirstTip,
                                showGripHeatmap = showGripHeatmap,
                                orbitYawDeg = orbitYawDeg,
                                orbitPitchDeg = orbitPitchDeg,
                                characterVisual = activeVisualProfile ?: currentVisual,
                                trainingReport = lastTrainingReport,
                                useNextGenCharacter = useNextGenCharacter,
                                onPhysicsStep = viewModel::stepPhysicsFromGL,
                                onJoystickDragStart = viewModel::onJoystickDragStart,
                                onJoystickDrag = viewModel::onJoystickDrag,
                                onJoystickRelease = viewModel::onJoystickRelease,
                                onJoystickShakeOut = viewModel::onJoystickShakeOut,
                                onGrabRopePad = viewModel::onGrabRopePad,
                                onCancelRopeClip = viewModel::onCancelRopeClip,
                                onToggleGripHeatmap = viewModel::toggleGripHeatmap,
                                onOrbitDrag = viewModel::orbitCameraBy,
                                onResetOrbit = viewModel::resetOrbitCamera,
                                onDismissFirstTip = viewModel::dismissFirstTip,
                                onSkipLowering = viewModel::skipLowering,
                                onResumeFromBolt = viewModel::resumeFromLastBolt,
                                onLowerOffAfterFall = viewModel::lowerOffAfterFall,
                                onRestart = viewModel::restartCurrentRoute,
                                onNextRoute = viewModel::startNextRoute,
                                onReturnToCrag = viewModel::returnToCragFromSummary,
                                onBack = viewModel::backFromClimbing,
                                onOpenGuide = viewModel::openGuide
                            )
                        }
                    }
                }

                if (showGuide) {
                    GuideDialog(onDismiss = viewModel::closeGuide)
                }
            }
        }
    }
}
