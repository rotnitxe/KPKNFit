package com.example.kpkn

import com.example.kpkn.BuildConfig
import com.example.kpkn.ui.tour.*

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.diagnostics.KpknDiagnosticLogger
import com.example.kpkn.navigation.DeepLinkRouter
import com.example.kpkn.navigation.KpknRoute
import com.example.kpkn.screens.sessioneditor.CatalogLaunchOrigin
import com.example.kpkn.screens.sessioneditor.CatalogLaunchRequest
import com.example.kpkn.screens.sessioneditor.CatalogResult
import com.example.kpkn.screens.sessioneditor.CatalogSavedStateKeys
import com.example.kpkn.screens.sessioneditor.CatalogSelectionMode
import com.example.kpkn.screens.sessioneditor.components.ExerciseCatalogScreen
import com.example.kpkn.screens.home.HomeScreen
import com.example.kpkn.screens.home.rememberHomeViewModel
import com.example.kpkn.screens.home.HomeGlassOverlay
import com.example.kpkn.screens.home.HomeGlassOverlayChange
import com.example.kpkn.screens.home.ConceptosClaveScreen
import com.example.kpkn.screens.home.LocalConceptsBottomOcclusion
import com.example.kpkn.screens.competitions.CompetitionDetailScreen
import com.example.kpkn.screens.competitions.CompetitionFlowScreen
import com.example.kpkn.screens.competitions.CompetitionsHubScreen
import com.example.kpkn.screens.stories.CompetitionStoryShareHost
import com.example.kpkn.screens.nutrition.BodyProgressScreen
import com.example.kpkn.screens.nutrition.MealHistoryScreen
import com.example.kpkn.screens.nutrition.NutritionScreen
import com.example.kpkn.screens.nutrition.NutritionPlanEditorScreen
import com.example.kpkn.screens.nutrition.NutritionViewModel
import com.example.kpkn.screens.profile.ProfileScreen
import com.example.kpkn.screens.albums.WorkoutAlbumDetailScreen
import com.example.kpkn.screens.albums.WorkoutAlbumsScreen
import com.example.kpkn.screens.albums.WorkoutMediaViewerScreen
import com.example.kpkn.screens.programdetail.ProgramDetailScreen
import com.example.kpkn.screens.programs.ProgramCreationRequests
import com.example.kpkn.screens.programs.ProgramEditorScreen
import com.example.kpkn.screens.programs.ProgramsScreen
import com.example.kpkn.screens.programs.ProgramsViewModel
import com.example.kpkn.screens.programs.importer.ImportProgramScreen
import com.example.kpkn.screens.sessioneditor.SessionEditorScreen
import com.example.kpkn.screens.settings.SettingsScreen
import com.example.kpkn.screens.workout.WorkoutScreen
import com.example.kpkn.screens.workout.RepairBenchmarkTrace
import com.example.kpkn.screens.habits.HabitsRoute

import com.example.kpkn.services.workout.ActiveWorkoutHolder
import com.example.kpkn.services.workout.WorkoutRestAlertManager
import com.example.kpkn.telemetry.TelemetryHelper
import com.example.kpkn.telemetry.nutrition.NutritionTelemetry
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.components.LocalHazeState
import com.example.kpkn.ui.components.LocalKpknOverlayHost
import com.example.kpkn.ui.components.KpknOverlayHostContent
import com.example.kpkn.ui.components.kpknGlass
import com.example.kpkn.ui.components.KpknBottomBar
import com.example.kpkn.ui.components.KpknBottomBarItem
import com.example.kpkn.ui.components.MeasuredKpknBottomDock
import com.example.kpkn.ui.components.rememberKpknOverlayHostController
import com.example.kpkn.data.models.Block
import com.example.kpkn.data.models.Macrocycle
import com.example.kpkn.data.models.Mesocycle
import com.example.kpkn.data.models.NutritionTrackingChoice
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.ProgramStructure
import com.example.kpkn.data.models.ProgramWeek
import com.example.kpkn.data.models.Session
import java.util.UUID
import com.example.kpkn.ui.locale.LocaleManager
import com.example.kpkn.ui.theme.AppThemeMode
import com.example.kpkn.ui.motion.KpknBrandSplash
import com.example.kpkn.ui.theme.KPKNTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.ui.components.permissions.RecommendedPermissionsDialog

class MainActivity : ComponentActivity() {
    private val pendingDeepLinkRoute = mutableStateOf<String?>(null)
    private val pendingSharedNutritionText = mutableStateOf<String?>(null)
    private val notificationPermissionInFlight = mutableStateOf(false)
    private lateinit var telemetryHelper: TelemetryHelper

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(LocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // SplashScreen API: va antes de super.onCreate. Aplica el splash de marca (Theme.KPKN.Starting)
        // y, al terminar, deja la Activity con Theme.KPKN (postSplashScreenTheme).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        initialPermissionFlowStarted = savedInstanceState?.getBoolean("kpkn.initialPermissionFlowStarted") == true
        notificationPermissionInFlight.value = savedInstanceState?.getBoolean(STATE_NOTIF_IN_FLIGHT) == true
        // La app es SIEMPRE oscura (KPKNTheme dark): íconos claros fijos para
        // contraste correcto de status/nav bar en wizard y rutas setup/*.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        // HazeLogger must stay off — enabling it floods logcat and tanks emulator FPS.

        // Initialize telemetry
        telemetryHelper = TelemetryHelper(this)
        telemetryHelper.logAppOpen()

        RepairBenchmarkTrace.workoutEntryIntentReceived(intent)
        // C6: una Activity recreada (rotación, plegado, idioma, muerte del proceso) recibe de nuevo el
        // intent ORIGINAL (ACTION_SEND, extra del widget); solo un lanzamiento fresco puede consumirlo.
        if (savedInstanceState != null) {
            pendingDeepLinkRoute.value = savedInstanceState.getString(STATE_PENDING_DEEP_LINK_ROUTE)
            pendingSharedNutritionText.value = savedInstanceState.getString(STATE_PENDING_SHARED_TEXT)
        } else {
            val launchRequest = com.example.kpkn.navigation.LaunchIntentResolver.forLaunch(
                intent = intent,
                isRecreation = false,
            )
            pendingDeepLinkRoute.value = launchRequest?.route
            pendingSharedNutritionText.value = launchRequest?.sharedText
            if (launchRequest != null) {
                intent?.data = null
                intent?.removeExtra(com.example.kpkn.navigation.LaunchIntentResolver.EXTRA_NUTRITION_ACTION)
            }
        }

        // Initialize each repository independently before setContent so one failure does not skip the rest.
        initRepositorySafely("ProgramRepository") { ProgramRepository.init(this@MainActivity) }
        initRepositorySafely("CompetitionRepository") { com.example.kpkn.data.repository.CompetitionRepository.init(this@MainActivity) }
        initRepositorySafely("TrainingObservationRepository") { com.example.kpkn.data.repository.TrainingObservationRepository.getInstance(this@MainActivity) }
        initRepositorySafely("NutritionRepository") { com.example.kpkn.data.repository.NutritionRepository.init(this@MainActivity) }
        initRepositorySafely("CustomExerciseRepository") { com.example.kpkn.data.repository.CustomExerciseRepository.initialize(this@MainActivity) }
        initRepositorySafely("WorkoutMediaRepository") { com.example.kpkn.data.repository.WorkoutMediaRepository.init(this@MainActivity) }

        if (processBootstrapStarted.compareAndSet(false, true)) {
            val appContext = applicationContext
            val appScope = (application as? KpknApplication)?.processScope ?: lifecycleScope
            appScope.launch(Dispatchers.IO) {
                runCatching {
                    com.example.kpkn.data.repository.WorkoutMediaRepository.getInstance().importLegacyIfNeeded()
                }.onFailure { logKpknError("MainActivity", "Error importing workout media", it) }
                // Técnica en vídeo: rehace las filas que falten desde sus sidecars y limpia huérfanos, ya con los medios importados.
                runCatching {
                    com.example.kpkn.data.work.TechniqueAnalysisScheduler.reconcileInBackground(appContext)
                }.onFailure { logKpknError("MainActivity", "Error reconciling technique analysis", it) }
            }

            appScope.launch(Dispatchers.IO) {
                runCatching {
                    com.example.kpkn.data.migrations.clearLegacyLearnPreferencesOnce(appContext)
                }.onFailure { logKpknError("MainActivity", "Error clearing legacy Learn preferences", it) }

                runCatching {
                    com.example.kpkn.data.exercises.initializeExerciseDatabase(appContext)
                }.onFailure { logKpknError("MainActivity", "Error initializing exercise database", it) }

                runCatching {
                    val db = com.example.kpkn.data.db.KpknDatabase.getInstance(appContext)
                    com.example.kpkn.data.repository.WikiLabRepository.initialize(appContext, db)
                }.onFailure { logKpknError("MainActivity", "Error initializing WikiLab", it) }

                runCatching {
                    com.example.kpkn.data.exercises.loadCustomExercisesAsync(appContext)
                }.onFailure { logKpknError("MainActivity", "Error loading custom exercises", it) }

                runCatching {
                    WorkoutRestAlertManager(appContext).ensureChannels()
                }.onFailure { logKpknError("MainActivity", "Error setting up WorkoutRestAlertManager channels", it) }

                // Wait for Room hydration before syncing locale and scheduling reminders from real Settings.
                val repo = runCatching { ProgramRepository.getInstance() }.getOrNull()
                if (repo != null) {
                    repo.isReady.first { it }
                    val settings = repo.settings.value

                    runCatching {
                        LocaleManager.syncFromSavedSettings(appContext, settings.appLanguage)
                    }.onFailure { logKpknError("MainActivity", "Error syncing app language", it) }

                    runCatching {
                        val nutritionNotifManager = com.example.kpkn.services.nutrition.NutritionNotificationManager(appContext)
                        nutritionNotifManager.createChannels()
                        if (com.example.kpkn.domain.nutrition.areMealRemindersAvailable(settings)) {
                            nutritionNotifManager.scheduleMealReminders(
                                breakfastTime = settings.mealReminderBreakfast,
                                lunchTime = settings.mealReminderLunch,
                                dinnerTime = settings.mealReminderDinner,
                            )
                            nutritionNotifManager.scheduleDailyMacroCheck()
                        }
                    }.onFailure { logKpknError("MainActivity", "Error setting up nutrition notifications", it) }

                    runCatching {
                        val workoutReminderManager = com.example.kpkn.services.workout.WorkoutReminderManager(appContext)
                        workoutReminderManager.createChannels()
                        com.example.kpkn.services.workout.LoopNotificationManager(appContext).createChannels()
                        com.example.kpkn.services.competition.CompetitionReminderManager(appContext).createChannels()
                        if (settings.workoutReminderEnabled) {
                            workoutReminderManager.scheduleWorkoutReminder(settings.workoutReminderTime)
                        }
                        if (settings.sleepReminderEnabled) {
                            workoutReminderManager.scheduleSleepReminder(settings.sleepReminderTime)
                        }
                    }.onFailure { logKpknError("MainActivity", "Error setting up workout reminders", it) }
                }

                // Preload Catalog V2 picker cache (decodes the ~2.3 MB asset once per process)
                runCatching {
                    com.example.kpkn.data.exercises.catalogv2.CatalogV2ProcessCache.getOrLoad(appContext)
                }.onFailure { logKpknError("MainActivity", "Error preloading Catalog V2 cache", it) }
            }
        }

        // API ≤ 32: observe locale change events emitted by SettingsViewModel
        lifecycleScope.launch {
            LocaleManager.recreateEvent.collect { recreate() }
        }

        // El splash animado de marca solo suena en un arranque en frío desde el ícono: ni al recrear la Activity
        // (rotación, plegado, idioma) ni al abrir un enlace, un widget o un compartir, que van directo a su destino.
        val showBrandSplashOnLaunch = savedInstanceState == null &&
            pendingDeepLinkRoute.value == null && pendingSharedNutritionText.value == null

        setContent {
            var themeMode by remember { mutableStateOf(AppThemeMode.HIGH_CONTRAST) }
            var showBrandSplash by rememberSaveable { mutableStateOf(showBrandSplashOnLaunch) }

            KPKNTheme(themeMode = themeMode) {
                Box(Modifier.fillMaxSize()) {
                    // La app se compone debajo mientras suena la animación: el arranque real no espera a nadie.
                    KPKNApp(
                        themeMode = themeMode,
                        onThemeChange = { themeMode = it },
                        pendingDeepLinkRoute = pendingDeepLinkRoute.value,
                        onDeepLinkHandled = { pendingDeepLinkRoute.value = null },
                        pendingSharedNutritionText = pendingSharedNutritionText.value,
                        onSharedNutritionHandled = { pendingSharedNutritionText.value = null },
                        notificationPermissionInFlight = notificationPermissionInFlight.value,
                        onRequestRequiredPermissions = { requestRequiredPermissions() },
                    )
                    if (showBrandSplash) {
                        KpknBrandSplash(onFinished = { showBrandSplash = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        RepairBenchmarkTrace.workoutEntryIntentReceived(intent)
        val deepLinkRoute = com.example.kpkn.navigation.LaunchIntentResolver.route(intent)
        pendingDeepLinkRoute.value = deepLinkRoute
        
        if (!deepLinkRoute.isNullOrBlank()) {
            telemetryHelper.logDeepLinkOpen(deepLinkRoute)
            intent.data = null
            intent.removeExtra(com.example.kpkn.navigation.LaunchIntentResolver.EXTRA_NUTRITION_ACTION)
        }
        
        val shared = com.example.kpkn.navigation.LaunchIntentResolver.sharedText(intent)
        pendingSharedNutritionText.value = shared
        if (!shared.isNullOrBlank()) {
            telemetryHelper.logFoodItemAdd("shared_text", "Shared nutrition text", null)
        }
    }

    private inline fun initRepositorySafely(component: String, block: () -> Unit) {
        runCatching(block).onFailure { logKpknError("MainActivity", "Error initializing $component", it) }
    }

    private fun logKpknError(tag: String, message: String, throwable: Throwable?) {
        if (BuildConfig.DEBUG) {
            android.util.Log.e(tag, message, throwable)
        }
        if (throwable != null) {
            KpknDiagnosticLogger.exception(
                namespace = "app",
                name = "startup_error",
                error = throwable,
                fields = mapOf("tag" to tag, "message" to message),
            )
        }
    }

    override fun onStop() {
        KpknDiagnosticLogger.event("app", "activity_stop")
        super.onStop()
        telemetryHelper.logAppBackground()
        KpknDiagnosticLogger.flushAsync()
        // Flush pending writes on a process-level scope so onDestroy() does not cancel persistence.
        val app = application as? KpknApplication
        if (app != null) {
            app.flushPendingWritesOnBackground()
        } else {
            CoroutineScope(SupervisorJob() + Dispatchers.IO + NonCancellable).launch {
                withTimeoutOrNull(3_000L) {
                    runCatching { ActiveWorkoutHolder.get()?.flushOngoingForBackgroundAndAwait() }
                        .onFailure { logKpknError("MainActivity", "Error flushing workout writes on stop", it) }
                    runCatching { ProgramRepository.getInstance().flushPendingWrites() }
                        .onFailure { logKpknError("MainActivity", "Error flushing program writes on stop", it) }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        KpknDiagnosticLogger.event("app", "activity_start")
    }

    override fun onResume() {
        super.onResume()
        if (hasResumedOnce) {
            telemetryHelper.logAppForeground()
        } else {
            hasResumedOnce = true
        }
    }

    private var hasResumedOnce = false
    private var initialPermissionFlowStarted = false

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("kpkn.initialPermissionFlowStarted", initialPermissionFlowStarted)
        outState.putBoolean(STATE_NOTIF_IN_FLIGHT, notificationPermissionInFlight.value)
        pendingDeepLinkRoute.value?.let { outState.putString(STATE_PENDING_DEEP_LINK_ROUTE, it) }
        pendingSharedNutritionText.value?.let { outState.putString(STATE_PENDING_SHARED_TEXT, it) }
        super.onSaveInstanceState(outState)
    }

    private fun requestRequiredPermissions() {
        // Keep the platform request guarded even while its own permission window is recreated.
        if (initialPermissionFlowStarted) return
        initialPermissionFlowStarted = true
        val shouldRequestNotifications =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (shouldRequestNotifications) {
            notificationPermissionInFlight.value = true
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            val canScheduleExact = alarmManager?.canScheduleExactAlarms() == true
            if (!canScheduleExact) {
                logKpknPermissionIssue("SCHEDULE_EXACT_ALARM")
            }
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            notificationPermissionInFlight.value = false
        }
    }

    private fun logKpknPermissionIssue(permission: String) {
        runCatching {
            com.example.kpkn.telemetry.KpknTelemetry.getInstance(this).logEvent(
                "permission_issue",
                "permission" to permission,
                "blocker" to false
            )
        }
    }

    companion object {
        private const val STATE_PENDING_DEEP_LINK_ROUTE = "kpkn.pendingDeepLinkRoute"
        private const val STATE_PENDING_SHARED_TEXT = "kpkn.pendingSharedNutritionText"
        private const val STATE_NOTIF_IN_FLIGHT = "kpkn.notificationPermissionInFlight"
        private val processBootstrapStarted = AtomicBoolean(false)
    }
}

// ─── App root with Navigation Compose ───────────────────────────────────────

private fun resolveRouteTemplate(route: String?, arguments: android.os.Bundle?): String? {
    if (route == null || arguments == null) return route
    var resolved: String = route
    Regex("\\{([^}]+)\\}").findAll(route).forEach { match ->
        val key = match.groupValues[1]
        val value = arguments.get(key)?.toString()
        if (value != null) resolved = resolved.replace(match.value, value)
    }
    return resolved
}

private const val PERMISSION_UI_PREFS = "kpkn_permission_ui_prefs"
private const val KEY_NOTIF_RATIONALE_DISMISSED = "notif_rationale_dismissed"
private const val WORKOUT_ENTRY_COMPLETED_KEY = "kpkn.workout_entry_completed"

@Composable
fun KPKNApp(
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    pendingDeepLinkRoute: String? = null,
    onDeepLinkHandled: () -> Unit = {},
    pendingSharedNutritionText: String? = null,
    onSharedNutritionHandled: () -> Unit = {},
    notificationPermissionInFlight: Boolean = false,
    onRequestRequiredPermissions: () -> Unit = {},
) {
    val context = LocalContext.current
    val cancellationScope = androidx.compose.runtime.rememberCoroutineScope()
    var cancellationPending by remember { mutableStateOf(false) }
    val telemetryHelper = remember { TelemetryHelper(context) }
    val navController = rememberNavController()
    val programsViewModel: ProgramsViewModel = viewModel()
    val nutritionViewModel: NutritionViewModel = viewModel()
    val activeProgram by programsViewModel.activeProgram.collectAsState()
    val allPrograms by programsViewModel.programs.collectAsState()
    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStack?.destination?.route
    val resolvedRoute = remember(currentBackStack) {
        resolveRouteTemplate(currentRoute, currentBackStack?.arguments)
    }
    val previousRoute = remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var showPermissionAlert by remember { mutableStateOf(false) }
    var missingPermissions by remember { mutableStateOf(emptyList<String>()) }
    var permissionsPrefLoaded by remember { mutableStateOf(false) }
    var permissionsSkipped by rememberSaveable { mutableStateOf(false) }
    val settings by ProgramRepository.getInstance().settings.collectAsState()

    LaunchedEffect(context) {
        val dismissed = withContext(Dispatchers.IO) {
            context.applicationContext
                .getSharedPreferences(PERMISSION_UI_PREFS, android.content.Context.MODE_PRIVATE)
                .getBoolean(KEY_NOTIF_RATIONALE_DISMISSED, false)
        }
        if (dismissed) permissionsSkipped = true
        permissionsPrefLoaded = true
    }

    fun refreshMissingPermissions() {
        if (!ProgramRepository.getInstance().settings.value.onboardingCompleted ||
            notificationPermissionInFlight ||
            !permissionsPrefLoaded
        ) {
            missingPermissions = emptyList()
            showPermissionAlert = false
            return
        }
        val missing = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val postNotifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!postNotifGranted) {
                missing.add("Notificaciones: recordatorios y avisos del descanso")
            }
        }
        missingPermissions = missing
        showPermissionAlert = missing.isNotEmpty() && !permissionsSkipped
    }

    LaunchedEffect(notificationPermissionInFlight, permissionsPrefLoaded, permissionsSkipped, settings.onboardingCompleted) {
        refreshMissingPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                ProgramRepository.getInstance().reconcileTemporalState()
                refreshMissingPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    // Log navigation when route changes
    LaunchedEffect(resolvedRoute) {
        KpknDiagnosticLogger.setCurrentScreen(resolvedRoute)
        val destination = resolvedRoute ?: return@LaunchedEffect
        val traceId = UUID.randomUUID().toString()
        KpknDiagnosticLogger.event(
            "app",
            "screen_visible",
            mapOf("route" to destination),
            traceId = traceId,
        )
        if (destination != previousRoute.value) {
            telemetryHelper.logNavigation(
                from = previousRoute.value ?: "unknown",
                to = destination,
                traceId = traceId,
            )
            previousRoute.value = destination
        }
    }

    com.example.kpkn.ui.components.permissions.InitialPermissionRequestEffect(
        onboardingCompleted = settings.onboardingCompleted,
        onSetupRoute = currentRoute?.startsWith(KpknRoute.SetupWizard.SETUP_ROUTES_BASE) == true,
        onRequestPermissions = onRequestRequiredPermissions,
    )
    
    val isFullscreenWizard =
        currentRoute?.startsWith("session-editor") == true ||
        currentRoute?.startsWith("workout") == true ||
        currentRoute?.startsWith("progress/exercise") == true ||
        currentRoute?.startsWith("media/") == true ||
        // El reproductor y el CTA de comparación de técnica necesitan su propio borde inferior.
        (currentRoute == KpknRoute.TechniqueHub.route ||
            currentRoute?.startsWith("${KpknRoute.TechniqueHub.route}/") == true) ||
        currentRoute?.startsWith(KpknRoute.ExerciseCatalog.route) == true ||
        currentRoute?.startsWith(KpknRoute.NutritionWizard.BASE_ROUTE) == true ||
        currentRoute?.startsWith(KpknRoute.NutritionPlanEditor.BASE_ROUTE) == true ||
        currentRoute?.startsWith(KpknRoute.ProgramEditor.BASE_ROUTE) == true ||
        // TODAS las rutas setup/* (entry, visual-gate, wizard) ocultan el
        // chrome de navegación: el CTA «Continuar» del visual gate no puede
        // quedar tapado por la bottom bar.
        currentRoute?.startsWith(KpknRoute.SetupWizard.SETUP_ROUTES_BASE) == true ||
        currentRoute == KpknRoute.ImportProgram.route ||
        currentRoute == KpknRoute.CompetitionDetail.route ||
        resolvedRoute?.startsWith("competition/") == true ||
        currentRoute == KpknRoute.CompetitionFlow.route ||
        resolvedRoute?.startsWith("competition-flow/") == true
    val primaryProgramId = activeProgram?.id ?: allPrograms.firstOrNull()?.id

    val currentTab = when {
        currentRoute?.startsWith(KpknRoute.Training.route) == true -> KpknRoute.Training.route
        currentRoute?.startsWith("program/") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("program-four-weeks/") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("program-metric-") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("program-editor") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("program-import") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("session-editor") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("workout") == true -> KpknRoute.Training.route
        currentRoute?.startsWith(KpknRoute.Competitions.BASE_ROUTE) == true -> KpknRoute.Training.route
        currentRoute?.startsWith("competition/") == true -> KpknRoute.Training.route
        currentRoute?.startsWith("competition-flow/") == true -> KpknRoute.Training.route
        currentRoute == KpknRoute.ProgramDetail.route -> KpknRoute.Training.route
        currentRoute == "log-workout" -> KpknRoute.Training.route
        currentRoute?.startsWith(KpknRoute.BodyProgress.route) == true -> KpknRoute.BodyProgress.route
        currentRoute?.startsWith(KpknRoute.Nutrition.route) == true -> KpknRoute.Nutrition.route
        currentRoute?.startsWith(KpknRoute.Concepts.BASE_ROUTE) == true -> KpknRoute.Home.route
        else -> KpknRoute.Home.route
    }

    val ongoingWorkout by ProgramRepository.getInstance().ongoingWorkout.collectAsState()

    LaunchedEffect(pendingDeepLinkRoute, settings.onboardingCompleted, currentRoute, resolvedRoute) {
        val route = pendingDeepLinkRoute ?: return@LaunchedEffect
        if (currentRoute == null || !settings.onboardingCompleted || currentRoute.startsWith(KpknRoute.SetupWizard.SETUP_ROUTES_BASE)) return@LaunchedEffect
        val targetRoute = if (route.startsWith("workout/")) {
            val repo = ProgramRepository.getInstance()
            if (!repo.isReady.value) repo.isReady.first { it }
            val parts = route.removePrefix("workout/").split("/")
            val targetProgramId = Uri.decode(parts.getOrNull(0).orEmpty())
            val targetSessionId = Uri.decode(parts.getOrNull(1).orEmpty())
            val activeOngoing = repo.ongoingWorkout.value
            val isStillLive = activeOngoing != null &&
                activeOngoing.programId == targetProgramId &&
                activeOngoing.session.id == targetSessionId &&
                activeOngoing.logAlreadyWrittenId.isNullOrBlank()
            if (isStillLive) route else KpknRoute.Home.route
        } else {
            route
        }
        if (targetRoute != resolvedRoute && targetRoute != currentRoute) {
            runCatching {
                navController.navigate(targetRoute) {
                    launchSingleTop = true
                    restoreState = targetRoute != KpknRoute.Home.route
                }
            }.onFailure { error ->
                KpknDiagnosticLogger.exception(
                    namespace = "app",
                    name = "deeplink_navigation_failed",
                    error = error,
                    fields = mapOf("route" to targetRoute),
                )
                runCatching {
                    navController.navigate(KpknRoute.Home.route) { launchSingleTop = true }
                }
            }
        }
        onDeepLinkHandled()
    }

    LaunchedEffect(pendingSharedNutritionText, settings.onboardingCompleted, currentRoute) {
        val shared = pendingSharedNutritionText ?: return@LaunchedEffect
        if (!settings.onboardingCompleted || currentRoute?.startsWith(KpknRoute.SetupWizard.SETUP_ROUTES_BASE) == true) return@LaunchedEffect
        val normalized = shared.trim()
        if (normalized.isBlank()) {
            onSharedNutritionHandled()
            return@LaunchedEffect
        }
        telemetryHelper.logMealLogStart("shared")
        NutritionTelemetry.event(
            "shared_text_received",
            mapOf("channel" to "intent", "descriptionLength" to normalized.length),
        )
        nutritionViewModel.enqueueSharedDescription(normalized, openTab = 0)
        if (currentRoute != KpknRoute.Nutrition.route) {
            navController.navigate(KpknRoute.Nutrition.route) {
                launchSingleTop = true
                restoreState = true
            }
        }
        onSharedNutritionHandled()
    }

    val showContextualSubtabbar = false

    val hazeState = remember { HazeState() }
    val overlayHost = rememberKpknOverlayHostController()
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val bottomBarHeightDp = remember(bottomBarHeightPx, density) {
        with(density) { bottomBarHeightPx.toDp() }
    }
    // KpknBottomBar's measured height includes its 64 dp row, 8 dp outer margin, and navigation-bar safe inset.
    // The 72 dp fallback is used for the first frame before measurement; the fullscreen wizard has no dock.
    val conceptsBottomOcclusion = when {
        isFullscreenWizard -> 0.dp
        bottomBarHeightDp > 0.dp -> bottomBarHeightDp
        else -> 72.dp
    }
    var homeGlassOverlay by remember { mutableStateOf<HomeGlassOverlay?>(null) }
    var homeModalOverlay by remember { mutableStateOf<HomeGlassOverlay?>(null) }
    var homeOnboardingOverlay by remember { mutableStateOf<HomeGlassOverlay?>(null) }
    // Stable callbacks — never key DisposableEffect on these.
    val onHomeGlassOverlayChange = remember<HomeGlassOverlayChange> {
        { overlay, expectedCurrent ->
            when {
                overlay != null -> {
                    if (homeGlassOverlay !== overlay) homeGlassOverlay = overlay
                }
                // Only clear when the caller proves it still owns the registration.
                expectedCurrent != null && homeGlassOverlay === expectedCurrent -> {
                    homeGlassOverlay = null
                }
            }
        }
    }
    val onHomeModalOverlayChange = remember<HomeGlassOverlayChange> {
        { overlay, expectedCurrent ->
            when {
                overlay != null -> {
                    if (homeModalOverlay !== overlay) homeModalOverlay = overlay
                }
                expectedCurrent != null && homeModalOverlay === expectedCurrent -> {
                    homeModalOverlay = null
                }
            }
        }
    }
    val onHomeOnboardingOverlayChange = remember<HomeGlassOverlayChange> {
        { overlay, expectedCurrent ->
            when {
                overlay != null -> {
                    if (homeOnboardingOverlay !== overlay) homeOnboardingOverlay = overlay
                }
                expectedCurrent != null && homeOnboardingOverlay === expectedCurrent -> {
                    homeOnboardingOverlay = null
                }
            }
        }
    }
    // Exact Home route (not currentTab) so Settings/Profile don't keep the pill.
    // AnimatedVisibility retains content during exit — no delayed nulling (that raced remounts).
    val showHomeGlassOverlays = currentRoute == KpknRoute.Home.route
    CompositionLocalProvider(
        com.example.kpkn.screens.progress.LocalExerciseProgressOpener provides { exerciseId ->
            navController.navigate(KpknRoute.ExerciseProgress.create(exerciseId))
        },
        LocalHazeState provides hazeState,
        LocalKpknOverlayHost provides overlayHost,
        LocalConceptsBottomOcclusion provides conceptsBottomOcclusion,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Un solo NavHost compartido para no destruir ni remontar el árbol de navegación al cambiar a pantalla completa.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .hazeSource(state = hazeState),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            ) {
                KPKNNavGraph(
                    navController = navController,
                    themeMode = themeMode,
                    onThemeChange = onThemeChange,
                    primaryProgramId = primaryProgramId,
                    nutritionViewModel = nutritionViewModel,
                    onHomeGlassOverlayChange = onHomeGlassOverlayChange,
                    onHomeModalOverlayChange = onHomeModalOverlayChange,
                    onHomeOnboardingOverlayChange = onHomeOnboardingOverlayChange,
                )
            }
        }

        if (!isFullscreenWizard) {
            // ─── Session in progress banner ─────────────────────────────────
            // Glass overlays must be siblings drawn after hazeSource.
            val isHomeOrTrainingTab = currentTab == KpknRoute.Home.route || currentTab == KpknRoute.Training.route
            val showOngoingFloatingCard = ongoingWorkout != null && isHomeOrTrainingTab

            if (showOngoingFloatingCard) {
                val targetClearance = 12.dp + (if (bottomBarHeightDp > 0.dp) bottomBarHeightDp else (if (showContextualSubtabbar) 130.dp else 76.dp)) + 8.dp
                val floatingSessionBottomPadding by animateDpAsState(
                    targetValue = targetClearance,
                    label = "ongoingSessionDockClearance",
                )
                val bgValue = ongoingWorkout?.session?.background?.value
                val accentColor = remember(bgValue) {
                    when (bgValue) {
                        "gradient://ember" -> Color(0xFFE08E45)
                        "gradient://lagoon" -> Color(0xFF5FA8D3)
                        "gradient://velvet" -> Color(0xFFE26D5A)
                        "gradient://forest" -> Color(0xFF95D5B2)
                        "solid://obsidian" -> Color(0xFF3B82F6)
                        "solid://steel" -> Color(0xFF94A3B8)
                        "solid://ember-red" -> Color(0xFFEF4444)
                        "solid://ocean" -> Color(0xFF38BDF8)
                        "solid://moss" -> Color(0xFF4ADE80)
                        else -> Color(0xFFE08E45)
                    }
                }
                var offsetY by remember { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .offset { IntOffset(0, offsetY.toInt()) }
                        .padding(horizontal = 16.dp)
                        .padding(bottom = floatingSessionBottomPadding)
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                offsetY = (offsetY + delta).coerceIn(-300f, 0f)
                            },
                        )
                        .kpknGlass(hazeState, RoundedCornerShape(20.dp))
                        .zIndex(10f)
                        .clickable {
                            val state = ongoingWorkout ?: return@clickable
                            navController.navigate(KpknRoute.Workout.create(state.programId, state.session.id)) { launchSingleTop = true }
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = CircleShape, color = accentColor.copy(alpha = 0.25f), modifier = Modifier.size(36.dp)) {
                            Icon(KpknLineIcons.PlayFilled, null, Modifier.padding(8.dp), tint = accentColor)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Sesión en curso", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            Text(
                                ongoingWorkout?.session?.name ?: "Entrenamiento activo",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledIconButton(
                                onClick = {
                                    val state = ongoingWorkout ?: return@FilledIconButton
                                    navController.navigate(KpknRoute.Workout.create(state.programId, state.session.id)) { launchSingleTop = true }
                                },
                                modifier = Modifier.size(38.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Icon(
                                    imageVector = KpknLineIcons.PlayFilled,
                                    contentDescription = "Reanudar sesión",
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.Black,
                                )
                            }
                            FilledIconButton(
                                enabled = !cancellationPending,
                                onClick = {
                                    val expected = ongoingWorkout ?: return@FilledIconButton
                                    val live = ActiveWorkoutHolder.get()?.takeIf {
                                        it.uiState.value.startTimeMs == expected.startTime &&
                                            it.uiState.value.session?.id == expected.session.id
                                    }
                                    if (live != null) {
                                        live.cancelWorkout()
                                    } else {
                                        cancellationPending = true
                                        cancellationScope.launch {
                                            try {
                                                ProgramRepository.getInstance().clearOngoingWorkoutAndFlush(expected)
                                            } catch (error: kotlinx.coroutines.CancellationException) {
                                                throw error
                                            } catch (error: Throwable) {
                                                android.widget.Toast.makeText(context,
                                                    "No se pudo cancelar. Tus datos se conservan; reintenta.",
                                                    android.widget.Toast.LENGTH_LONG).show()
                                            } finally {
                                                cancellationPending = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.size(38.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = KpknLineIcons.Close,
                                    contentDescription = "Cancelar sesión",
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // ─── Barra inferior: isla de vidrio de 64 dp con las pestañas KPKN Line (I11b) ───
            // SKIPPED oculta Nutrición (semántica intacta); el modo de solo registro nunca la oculta.
            val nutritionTabVisible = com.example.kpkn.domain.nutrition.isNutritionVisible(settings)
            val bottomBarItems = listOfNotNull(
                KpknBottomBarItem(KpknRoute.Home.route, stringResource(R.string.nav_home), KpknLineIcons.Home),
                KpknBottomBarItem(KpknRoute.Training.route, stringResource(R.string.nav_training), KpknLineIcons.Training),
                if (nutritionTabVisible) {
                    KpknBottomBarItem(KpknRoute.Nutrition.route, stringResource(R.string.nav_nutrition), KpknLineIcons.Nutrition)
                } else {
                    null
                },
                KpknBottomBarItem(KpknRoute.BodyProgress.route, stringResource(R.string.nav_body), KpknLineIcons.Person),
            )
            MeasuredKpknBottomDock(
                hazeState = hazeState,
                onMeasuredHeightChanged = { bottomBarHeightPx = it },
                modifier = Modifier.align(Alignment.BottomCenter).zIndex(50f).testTag("main_measured_bottom_dock"),
            ) {
                KpknBottomBar(
                    items = bottomBarItems,
                    selectedRoute = currentTab,
                    onSelect = { route ->
                        when (route) {
                            KpknRoute.Home.route -> {
                                val popped = navController.popBackStack(
                                    route = KpknRoute.Home.route,
                                    inclusive = false,
                                    saveState = true,
                                )
                                if (!popped) {
                                    navController.navigate(KpknRoute.Home.route) {
                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            KpknRoute.Training.route -> {
                                val activeProgramId = activeProgram?.id
                                if (activeProgramId != null) {
                                    navController.navigate(KpknRoute.ProgramDetail.create(activeProgramId)) {
                                        popUpTo(KpknRoute.Home.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                } else {
                                    navController.navigate(KpknRoute.Training.route) {
                                        popUpTo(KpknRoute.Home.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            KpknRoute.Nutrition.route -> {
                                telemetryHelper.logNutritionOpen()
                                navController.navigate(KpknRoute.Nutrition.route) {
                                    popUpTo(KpknRoute.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                            KpknRoute.BodyProgress.route -> {
                                navController.navigate(KpknRoute.BodyProgress.route) {
                                    popUpTo(KpknRoute.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    },
                    modifier = Modifier.tourAnchor(TourAnchors.HOME_BARRA),
                )
            }
        }

        // Sibling of hazeSource (drawn after). Visible only on exact Home route.
        // zIndex keeps the pill above NavHost content after back-stack returns.
        AnimatedVisibility(
            visible = showHomeGlassOverlays,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(100f),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
            homeGlassOverlay?.invoke(hazeState)
        }

        AnimatedVisibility(
            visible = showHomeGlassOverlays,
            modifier = Modifier.zIndex(101f),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
            homeModalOverlay?.invoke(hazeState)
        }

        AnimatedVisibility(
            visible = showHomeGlassOverlays,
            modifier = Modifier.zIndex(102f),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
            homeOnboardingOverlay?.invoke(hazeState)
        }

        // Sheets/dialogs portaled out of NavGraph so they are siblings of hazeSource.
        // Only mount the full-screen host when there is at least one entry — an empty
        // fillMaxSize Box at zIndex 400 would swallow every touch in the app.
        val overlayEntries = overlayHost.entries
        if (overlayEntries.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(400f),
            ) {
                KpknOverlayHostContent(overlayHost)
            }
        }

    }

    if (showPermissionAlert) {
        RecommendedPermissionsDialog(
            missing = missingPermissions,
            onOpenSettings = {
                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "No se pudieron abrir los ajustes de la aplicación.", Toast.LENGTH_SHORT).show()
                }
            },
            onSkip = {
                showPermissionAlert = false
                permissionsSkipped = true
                cancellationScope.launch(Dispatchers.IO) {
                    context.applicationContext
                        .getSharedPreferences(PERMISSION_UI_PREFS, android.content.Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_NOTIF_RATIONALE_DISMISSED, true)
                        .apply()
                }
            },
        )
    }
    } // CompositionLocalProvider(LocalHazeState)
}

@Composable
private fun KPKNNavGraph(
    navController: androidx.navigation.NavHostController,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    primaryProgramId: String?,
    nutritionViewModel: NutritionViewModel,
    onHomeGlassOverlayChange: HomeGlassOverlayChange = { _, _ -> },
    onHomeModalOverlayChange: HomeGlassOverlayChange = { _, _ -> },
    onHomeOnboardingOverlayChange: HomeGlassOverlayChange = { _, _ -> },
) {
    NavHost(
        navController = navController,
        startDestination = KpknRoute.SetupEntry.route,
        enterTransition = { fadeIn(tween(140)) },
        exitTransition = { fadeOut(tween(110)) },
        popEnterTransition = { fadeIn(tween(140)) },
        popExitTransition = { fadeOut(tween(110)) },
    ) {
        composable(KpknRoute.SetupEntry.route) {
            com.example.kpkn.screens.onboarding.SetupEntryScreen(
                onStart = { mode, draftId ->
                    navController.navigate(KpknRoute.SetupWizard.create(mode, draftId))
                },
                onCompleted = {
                    navController.navigate(KpknRoute.Home.route) {
                        popUpTo(KpknRoute.SetupEntry.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(KpknRoute.Home.route) { homeBackStack ->
            val homeViewModel = rememberHomeViewModel()
            val openCreateProgram = {
                val onboardingCompleted = ProgramRepository.getInstance().settings.value.onboardingCompleted
                if (onboardingCompleted) {
                    // Registros v4 (cr-new): Inicio abre la misma hoja «Nuevo programa» de cuatro caminos, la de Programas.
                    ProgramCreationRequests.openSheet = true
                    navController.navigate(KpknRoute.Training.route) {
                        popUpTo(KpknRoute.Home.route) { inclusive = false }
                        launchSingleTop = true
                    }
                } else {
                    createProgramAndOpen(navController)
                }
            }
            val homeResumedState = remember(homeBackStack) {
                mutableStateOf(homeBackStack.lifecycle.currentState == Lifecycle.State.RESUMED)
            }
            DisposableEffect(homeBackStack) {
                val lifecycle = homeBackStack.lifecycle
                val observer = LifecycleEventObserver { _, _ ->
                    homeResumedState.value = lifecycle.currentState == Lifecycle.State.RESUMED
                }
                lifecycle.addObserver(observer)
                homeResumedState.value = lifecycle.currentState == Lifecycle.State.RESUMED
                onDispose { lifecycle.removeObserver(observer) }
            }
            val homeIsResumed by homeResumedState
            Box(
                modifier = Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    RepairBenchmarkTrace.workoutHomeDrawn(
                        isResumed = homeIsResumed,
                    )
                },
            ) {
                HomeScreen(
                viewModel = homeViewModel,
                themeMode = themeMode,
                nutritionViewModel = nutritionViewModel,
                onThemeChange = onThemeChange,
                onNavigateToProfile = { navController.navigate(KpknRoute.Profile.route) },
                onNavigateToProgram = { programId ->
                    navController.navigate(KpknRoute.ProgramDetail.create(programId))
                },
                onCreateProgram = openCreateProgram,
                onStartWorkout = { session, program ->
                    navController.navigate(KpknRoute.Workout.create(program.id, session.id))
                },
                // Registros v4 (C-D2): «¿Cómo te fue…?» abre el registro (c-log) y «Modo competición» el modo competición (c-today).
                onRegisterCompetition = { recordId ->
                    val route = if (recordId.isBlank()) {
                        KpknRoute.Competitions.create(openNew = true)
                    } else {
                        KpknRoute.CompetitionFlow.log(recordId)
                    }
                    navController.navigate(route) { launchSingleTop = true }
                },
                onOpenCompetitionToday = { recordId ->
                    navController.navigate(KpknRoute.CompetitionFlow.today(recordId)) { launchSingleTop = true }
                },
                onOpenCompetitions = { navController.navigate(KpknRoute.Competitions.create()) { launchSingleTop = true } },
                onResumeWorkout = {
                    val ongoing = ProgramRepository.getInstance().ongoingWorkout.value
                    if (ongoing != null) {
                        navController.navigate(KpknRoute.Workout.create(ongoing.programId, ongoing.session.id))
                    }
                },
                onEditSession = { session, program ->
                    navController.navigate(KpknRoute.SessionEditor.create(program.id, session.id))
                },
                onNavigateToCard = { cardId ->
                    when (cardId) {
                        // Remediation 4: retired destination — no-op.
                        "training-metrics" -> Unit
                        "body-progress", "ffmi", "imc", "fat", "muscle" -> {
                            navController.navigate(KpknRoute.BodyProgress.route) {
                                popUpTo(KpknRoute.Home.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        "star-targets", "relative-strength", "history", "ipf-gl" -> {
                            val programId = primaryProgramId
                            if (programId != null) {
                                navController.navigate(
                                    KpknRoute.ProgramDetail.create(programId)
                                )
                            } else {
                                openCreateProgram()
                            }
                        }
                    }
                },
                onOpenExerciseProgress = { exerciseId ->
                    navController.navigate(KpknRoute.ExerciseProgress.create(exerciseId)) { launchSingleTop = true }
                },
                onHeaderOverlayChange = onHomeGlassOverlayChange,
                onNutritionOverlayChange = onHomeModalOverlayChange,
                onOnboardingOverlayChange = onHomeOnboardingOverlayChange,
                onNavigateToNutritionEditor = {
                    // Post-onboarding: solo editor directo, nunca el wizard.
                    navController.navigate(KpknRoute.NutritionPlanEditor.create()) { launchSingleTop = true }
                },
                // E-18: desde la biblioteca de Inicio, «Configurar este plan» lleva el plan elegido al asistente
                // (planId); el aviso de bienvenida lo abre sin plan (null).
                onOpenSetupWizard = { planId ->
                    if (planId == null) {
                        // El aviso de bienvenida: el alta completa, sin plan.
                        navController.navigate(KpknRoute.SetupWizard.create()) { launchSingleTop = true }
                    } else {
                        openLibraryPlanInWizard(navController, planId)
                    }
                },
                onOpenConcept = { conceptId ->
                    navController.navigate(KpknRoute.Concepts.create(conceptId))
                },
                onNavigate = { destination ->
                    when (destination) {
                        destination.takeIf { it.startsWith("concepts?") } -> {
                            val conceptId = destination
                                .substringAfter("expand=", "")
                                .substringBefore('&')
                                .takeIf { it.isNotBlank() }
                                ?.let(android.net.Uri::decode)
                            navController.navigate(
                                if (conceptId != null && com.example.kpkn.domain.concepts.findConceptoClave(conceptId) != null) {
                                    KpknRoute.Concepts.create(conceptId)
                                } else {
                                    KpknRoute.Concepts.create()
                                },
                            )
                        }
                        "concepts", "wiki-concepts", "wiki-concept", "wiki-concept-detail", "wikilab/concepts" ->
                            navController.navigate(KpknRoute.Concepts.create())
                        "nutrition" -> navController.navigate(KpknRoute.Nutrition.route) {
                            popUpTo(KpknRoute.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                        "settings/notifications", "settings/auge", "settings/general", "settings/nutrition", "settings/training", "settings/data", "settings/diagnostics" -> navController.navigate(KpknRoute.Settings.route)
                        "learn", "cursos", "wiki-home", "wikilab", "wikilab/" -> {
                            navController.popBackStack(KpknRoute.Home.route, inclusive = false, saveState = true)
                        }
                        "powerlifter-corner" -> {
                            navController.navigate(KpknRoute.Profile.route)
                        }
                        else -> {
                            if (destination.startsWith("concept/")) {
                                val conceptId = destination.removePrefix("concept/")
                                if (com.example.kpkn.domain.concepts.findConceptoClave(conceptId) != null) {
                                    navController.navigate(KpknRoute.Concepts.create(conceptId))
                                } else {
                                    navController.navigate(KpknRoute.Concepts.create())
                                }
                            } else if (destination.startsWith("wikilab/concept/")) {
                                val conceptId = destination.removePrefix("wikilab/concept/")
                                if (com.example.kpkn.domain.concepts.findConceptoClave(conceptId) != null) {
                                    navController.navigate(KpknRoute.Concepts.create(conceptId))
                                } else {
                                    navController.navigate(KpknRoute.Concepts.create())
                                }
                            } else if (destination.startsWith("learn/")) {
                                navController.navigate(KpknRoute.Home.route)
                            }
                        }
                    }
                },
                )
            }
        }
        composable(KpknRoute.Training.route) {
            ProgramsScreen(
                onNavigateToProgram = { programId ->
                    navController.navigate(KpknRoute.ProgramDetail.create(programId))
                },
                onCreateProgram = { createProgramAndOpen(navController) },
                onImportProgram = { navController.navigate(KpknRoute.ImportProgram.route) { launchSingleTop = true } },
                // Edición: ruta real del editor con programaId existente.
                onEditProgram = { programId ->
                    navController.navigate(KpknRoute.ProgramEditor.create(programId)) {
                        launchSingleTop = true
                    }
                },
                // E-18: la biblioteca entrega el plan elegido (planes propios, de autor, plantillas y métodos) y el
                // asistente lo guarda como intención con el objetivo prefijado.
                onSelectPlan = { entry -> openLibraryPlanInWizard(navController, entry.id) },
                onCreateTailoredProgram = { openLibraryPlanInWizard(navController) },
                onReturnToSession = { programId, sessionId ->
                    navController.navigate(KpknRoute.Workout.create(programId, sessionId)) { launchSingleTop = true }
                },
                onOpenConcept = { conceptId ->
                    navController.navigate(KpknRoute.Concepts.create(conceptId))
                },
            )
        }
        composable(KpknRoute.ImportProgram.route) {
            ImportProgramScreen(
                onBack = { navController.popBackStack() },
                onSaved = { savedProgramId ->
                    navController.navigate(KpknRoute.ProgramDetail.create(savedProgramId)) {
                        popUpTo(KpknRoute.ImportProgram.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onUseCatalogProgram = { planId -> openLibraryPlanInWizard(navController, planId) },
            )
        }
        // Competencias (Registros v4): la página, la ficha y los recorridos. «Compartir» queda para el paquete de Historias.
        composable(
            route = KpknRoute.Competitions.route,
            arguments = listOf(navArgument(KpknRoute.Competitions.ARG_NEW) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { backStack ->
            CompetitionsHubScreen(
                openNew = backStack.arguments?.getString(KpknRoute.Competitions.ARG_NEW) == "true",
                onBack = { navController.popBackStack() },
                onOpenCompetition = { id -> navController.navigate(KpknRoute.CompetitionDetail.create(id)) { launchSingleTop = true } },
                onStartFlow = { id, mode, discipline ->
                    navController.navigate(KpknRoute.CompetitionFlow.create(id, mode, discipline)) { launchSingleTop = true }
                },
                onOpenBodyweight = {
                    navController.navigate(KpknRoute.BodyProgress.route) {
                        popUpTo(KpknRoute.Home.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable(KpknRoute.CompetitionDetail.route) { backStack ->
            val competitionId = backStack.arguments
                ?.getString(KpknRoute.CompetitionDetail.ARG_COMPETITION_ID)
                .orEmpty()
            if (competitionId.isBlank() || competitionId == KpknRoute.CompetitionDetail.NEW_ID) {
                CompetitionsHubScreen(
                    openNew = true,
                    onBack = { navController.popBackStack() },
                    onOpenCompetition = { id -> navController.navigate(KpknRoute.CompetitionDetail.create(id)) { launchSingleTop = true } },
                    onStartFlow = { id, mode, discipline ->
                        navController.navigate(KpknRoute.CompetitionFlow.create(id, mode, discipline)) { launchSingleTop = true }
                    },
                    onOpenBodyweight = {
                        navController.navigate(KpknRoute.BodyProgress.route) {
                            popUpTo(KpknRoute.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            } else {
                var sharingId by remember { mutableStateOf<String?>(null) }
                CompetitionDetailScreen(
                    competitionId = competitionId,
                    onBack = { navController.popBackStack() },
                    onStartFlow = { id, mode -> navController.navigate(KpknRoute.CompetitionFlow.create(id, mode)) { launchSingleTop = true } },
                    onShare = { id -> sharingId = id },
                )
                sharingId?.let { id -> CompetitionStoryShareHost(competitionId = id, onDismiss = { sharingId = null }) }
            }
        }
        composable(
            route = KpknRoute.CompetitionFlow.route,
            arguments = listOf(
                navArgument(KpknRoute.CompetitionFlow.ARG_COMPETITION_ID) { type = NavType.StringType },
                navArgument(KpknRoute.CompetitionFlow.ARG_MODE) { type = NavType.StringType },
                navArgument(KpknRoute.CompetitionFlow.ARG_DISCIPLINE) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStack ->
            val args = backStack.arguments
            var sharingId by remember { mutableStateOf<String?>(null) }
            sharingId?.let { id -> CompetitionStoryShareHost(competitionId = id, onDismiss = { sharingId = null }) }
            CompetitionFlowScreen(
                competitionId = args?.getString(KpknRoute.CompetitionFlow.ARG_COMPETITION_ID).orEmpty(),
                mode = args?.getString(KpknRoute.CompetitionFlow.ARG_MODE).orEmpty(),
                disciplineId = args?.getString(KpknRoute.CompetitionFlow.ARG_DISCIPLINE),
                onBack = { navController.popBackStack() },
                onFinished = { id ->
                    val previous = navController.previousBackStackEntry
                    val backToRecord = previous?.destination?.route == KpknRoute.CompetitionDetail.route &&
                        previous.arguments?.getString(KpknRoute.CompetitionDetail.ARG_COMPETITION_ID) == id
                    if (backToRecord) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(KpknRoute.CompetitionDetail.create(id)) {
                            popUpTo(KpknRoute.CompetitionFlow.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                onShare = { id -> sharingId = id },
            )
        }
        composable(KpknRoute.Nutrition.route) {
            NutritionScreen(
                viewModel = nutritionViewModel,
                onNavigateToMealHistory = {
                    navController.navigate(KpknRoute.MealHistory.route)
                },
                onNavigateToPlanEditor = { editPlanId ->
                    navController.navigate(KpknRoute.NutritionPlanEditor.create(editPlanId))
                },
                onOpenPendingDraft = { draftId ->
                    // Los pendientes también van al editor directo: nunca se
                    // reabre el wizard de módulo.
                    navController.navigate(KpknRoute.NutritionPlanEditor.create(pendingDraftId = draftId)) {
                        launchSingleTop = true
                    }
                },
            )
        }

        // Route de acciones rápidas internas para navegación directa desde widgets/atajos.
        // C3: la composición NO hace nada; un único LaunchedEffect resuelve el destino, pide
        // abrir el logger si corresponde y REEMPLAZA esta entrada de la pila (popUpTo inclusive
        // en el propio navigate). Antes se navegaba durante la composición y luego
        // popBackStack(NutritionAction, inclusive) sacaba también Nutrición: el widget aterrizaba
        // en Home sin logger y «weight» no abría la pantalla de cuerpo.
        composable(KpknRoute.NutritionAction.route) { backStack ->
            val action = backStack.arguments?.getString(KpknRoute.NutritionAction.ARG_ACTION)
            LaunchedEffect(action) {
                val target = com.example.kpkn.navigation.NutritionActionRouting.resolve(action)
                if (target is com.example.kpkn.navigation.NutritionActionTarget.OpenLogger) {
                    nutritionViewModel.requestFoodLoggerOpen(tab = target.tab)
                }
                navController.navigate(target.route) {
                    popUpTo(KpknRoute.NutritionAction.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        composable(
            route = KpknRoute.NutritionWizard.route,
            arguments = listOf(
                navArgument(KpknRoute.NutritionWizard.ARG_MODE) {
                    type = NavType.StringType
                    defaultValue = "create"
                },
                navArgument(KpknRoute.NutritionWizard.ARG_PLAN_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            // LEGACY: la ruta del wizard solo redirige al editor directo. Ni
            // chat ni wizard nutricional; retirada física en Fase 7.
            val wizardPlanId = backStackEntry.arguments
                ?.getString(KpknRoute.NutritionWizard.ARG_PLAN_ID)
                ?.takeIf { it.isNotBlank() }
            LaunchedEffect(wizardPlanId) {
                navController.navigate(KpknRoute.NutritionPlanEditor.create(planId = wizardPlanId)) {
                    popUpTo(KpknRoute.NutritionWizard.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        composable(
            route = KpknRoute.NutritionPlanEditor.route,
            arguments = listOf(
                navArgument(KpknRoute.NutritionPlanEditor.ARG_PLAN_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(KpknRoute.NutritionPlanEditor.ARG_DRAFT_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            NutritionPlanEditorScreen(
                planId = backStackEntry.arguments
                    ?.getString(KpknRoute.NutritionPlanEditor.ARG_PLAN_ID)
                    ?.takeIf { it.isNotBlank() },
                pendingDraftId = backStackEntry.arguments
                    ?.getString(KpknRoute.NutritionPlanEditor.ARG_DRAFT_ID)
                    ?.takeIf { it.isNotBlank() },
                onDone = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = KpknRoute.SetupWizard.route,
            arguments = listOf(navArgument(KpknRoute.SetupWizard.ARG_MODE) {
                type = NavType.StringType
                defaultValue = "FULL"
            }, navArgument(KpknRoute.SetupWizard.ARG_DRAFT_ID) {
                type = NavType.StringType
                defaultValue = ""
            }, navArgument(KpknRoute.SetupWizard.ARG_PLAN_ID) {
                type = NavType.StringType
                defaultValue = ""
            }),
        ) { entry ->
            val mode = runCatching {
                com.example.kpkn.screens.onboarding.SetupWizardMode.valueOf(
                    entry.arguments?.getString(KpknRoute.SetupWizard.ARG_MODE) ?: "FULL",
                )
            }.getOrDefault(com.example.kpkn.screens.onboarding.SetupWizardMode.FULL)
            val draftId = entry.arguments?.getString(KpknRoute.SetupWizard.ARG_DRAFT_ID).orEmpty().ifBlank { null }
            val preselectedPlanId = entry.arguments?.getString(KpknRoute.SetupWizard.ARG_PLAN_ID).orEmpty().ifBlank { null }
            com.example.kpkn.screens.onboarding.SetupWizardScreen(
                mode = mode,
                draftId = draftId,
                preselectedPlanId = preselectedPlanId,
                // Las hojas «Cómo funciona» del asistente abren Conceptos clave y, al volver, el asistente sigue
                // donde estaba (su ViewModel vive en esta entrada de la pila).
                onOpenConcept = { conceptId ->
                    navController.navigate(KpknRoute.Concepts.create(conceptId))
                },
                onDone = {
                    // H7: si Inicio ya está en la pila (el asistente se abrió desde la biblioteca, con el alta hecha), se
                    // vuelve a él en lugar de apilar otro Inicio encima: así «Atrás» desde Inicio no regresa a un
                    // asistente ya activado. Sin Inicio en la pila (el alta inicial: [SetupEntry, asistente]) se navega a
                    // Inicio y se retira el arranque, como siempre.
                    if (!navController.popBackStack(KpknRoute.Home.route, inclusive = false)) {
                        navController.navigate(KpknRoute.Home.route) {
                            popUpTo(KpknRoute.SetupEntry.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                onCancel = { navController.popBackStack() },
                // Instancia «Nuevo programa»: tras «Listo para empezar», Programas con el programa nuevo abierto.
                onProgramCreated = { programId -> openCreatedProgram(navController, programId) },
            )
        }
        composable(KpknRoute.BodyProgress.route) {
            BodyProgressScreen(
                // La altura vive en el perfil; con plan activo, la meta se edita en el editor del plan (una sola fuente).
                onAddHeight = { navController.navigate(KpknRoute.Profile.route) },
                onEditNutritionPlan = { planId -> navController.navigate(KpknRoute.NutritionPlanEditor.create(planId)) },
            )
        }
        composable(KpknRoute.MealHistory.route) {
            // Vuelve a Nutrición (si la pila no la tiene, por enlace, la abre); un día elegido queda como fecha de Nutrición.
            fun volverANutricion() {
                if (!navController.popBackStack(KpknRoute.Nutrition.route, inclusive = false)) {
                    navController.navigate(KpknRoute.Nutrition.route) { launchSingleTop = true }
                }
            }
            MealHistoryScreen(
                onBack = { navController.popBackStack() },
                onOpenDay = { date ->
                    nutritionViewModel.setSelectedDate(date)
                    volverANutricion()
                },
                onRegister = {
                    nutritionViewModel.requestFoodLoggerOpen()
                    volverANutricion()
                },
            )
        }

        // Conceptos Clave lives in Home; the former conceptual deep links land here.
        composable(
            route = KpknRoute.Concepts.route,
            arguments = listOf(
                navArgument(KpknRoute.Concepts.ARG_EXPAND_CONCEPT_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            ConceptosClaveScreen(
                expandedConceptId = backStackEntry.arguments
                    ?.getString(KpknRoute.Concepts.ARG_EXPAND_CONCEPT_ID),
                onBack = { navController.popBackStack() },
            )
        }

        composable(KpknRoute.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                healthConnectAvailable = false,
                onOpenHealthConnect = {},
            )
        }
        composable(KpknRoute.NutritionCalibration.route) {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                navController.navigate(KpknRoute.Nutrition.route) {
                    popUpTo(KpknRoute.NutritionCalibration.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        composable(KpknRoute.Profile.route) {
            ProfileScreen(
                onBack = { navController.popBackStack() },
                onNavigateToSettings = { navController.navigate(KpknRoute.Settings.route) },
                onOpenCompetitions = { navController.navigate(KpknRoute.Competitions.create()) { launchSingleTop = true } },
                onOpenAlbums = { navController.navigate(KpknRoute.WorkoutAlbums.route) },
                onOpenTechnique = { navController.navigate(KpknRoute.TechniqueHub.route) },
                onOpenTechniqueAnalysis = { id -> navController.navigate(KpknRoute.TechniqueAnalysis.create(id)) },
                onOpenMuscleVolume = { navController.navigate(KpknRoute.MuscleVolumePanel.create()) },
                onOpenHabits = { navController.navigate(KpknRoute.Habits.route) },

                onOpenExerciseProgress = { navController.navigate(KpknRoute.ExerciseProgress.create(it)) },

            )
        }
        composable(KpknRoute.WorkoutAlbums.route) {
            WorkoutAlbumsScreen(
                onBack = { navController.popBackStack() },
                onOpenAlbum = { albumKey ->
                    navController.navigate(KpknRoute.WorkoutAlbumDetail.create(albumKey))
                },
            )
        }
        composable(
            route = KpknRoute.WorkoutAlbumDetail.route,
            arguments = listOf(navArgument(KpknRoute.WorkoutAlbumDetail.ARG_ALBUM_KEY) { type = NavType.StringType }),
        ) { backStack ->
            val albumKey = backStack.arguments
                ?.getString(KpknRoute.WorkoutAlbumDetail.ARG_ALBUM_KEY)
                .orEmpty()
            WorkoutAlbumDetailScreen(
                albumKey = albumKey,
                onBack = { navController.popBackStack() },
                onOpenMedia = { mediaId ->
                    navController.navigate(KpknRoute.WorkoutMediaViewer.create(mediaId))
                },
            )
        }
        composable(
            route = KpknRoute.WorkoutMediaViewer.route,
            arguments = listOf(navArgument(KpknRoute.WorkoutMediaViewer.ARG_MEDIA_ID) { type = NavType.StringType }),
        ) { backStack ->
            val mediaId = backStack.arguments
                ?.getString(KpknRoute.WorkoutMediaViewer.ARG_MEDIA_ID)
                .orEmpty()
            WorkoutMediaViewerScreen(
                mediaId = mediaId,
                onBack = { navController.popBackStack() },
                onOpenAnalysis = { id -> navController.navigate(KpknRoute.TechniqueAnalysis.create(id)) },
            )
        }
        composable(KpknRoute.TechniqueHub.route) { backStack ->
            val catalogResultJson by backStack.savedStateHandle
                .getStateFlow<String?>(CatalogSavedStateKeys.RESULT, null)
                .collectAsState()
            val catalogResult = catalogResultJson?.let { encoded ->
                runCatching { Json.decodeFromString<CatalogResult>(encoded) }.getOrNull()
            }
            com.example.kpkn.screens.technique.hub.TechniqueHubRoute(
                savedStateHandle = backStack.savedStateHandle,
                onBack = { navController.popBackStack() },
                onOpenTrends = { key -> navController.navigate(KpknRoute.TechniqueTrends.create(key)) },
                onOpenAnalysis = { id -> navController.navigate(KpknRoute.TechniqueAnalysis.create(id)) },
                onOpenCatalog = { request ->
                    backStack.savedStateHandle[CatalogSavedStateKeys.request(request.requestId)] = Json.encodeToString(request)
                    navController.navigate(KpknRoute.ExerciseCatalog.create(request))
                },
                catalogResult = catalogResult,
                onCatalogResultConsumed = { backStack.savedStateHandle.remove<String>(CatalogSavedStateKeys.RESULT) },
            )
        }
        composable(
            route = KpknRoute.TechniqueAnalysis.route,
            arguments = listOf(
                navArgument(KpknRoute.TechniqueAnalysis.ARG_MEDIA_ID) { type = NavType.StringType },
                navArgument(KpknRoute.TechniqueAnalysis.ARG_DELIVER_TO_DRAFT) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { backStack ->
            val mediaId = backStack.arguments?.getString(KpknRoute.TechniqueAnalysis.ARG_MEDIA_ID).orEmpty()
            val deliverToDraft =
                backStack.arguments?.getBoolean(KpknRoute.TechniqueAnalysis.ARG_DELIVER_TO_DRAFT) == true
            com.example.kpkn.screens.technique.analysis.TechniqueAnalysisRoute(
                mediaId = mediaId,
                onBack = { navController.popBackStack() },
                onOpenTrends = { key -> navController.navigate(KpknRoute.TechniqueTrends.create(key)) },
                onUseReviewedResult = if (deliverToDraft) {
                    { result: com.example.kpkn.screens.technique.analysis.ReviewedAnalysisResult ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            com.example.kpkn.screens.technique.analysis.TECHNIQUE_ANALYSIS_RESULT_KEY,
                            Json.encodeToString(
                                com.example.kpkn.screens.technique.analysis.ReviewedAnalysisDelivery(
                                    mediaId = mediaId,
                                    complete = result.completeReps,
                                    partial = result.partialReps,
                                    failed = result.failedReps,
                                    corrections = result.corrections.mapValues { it.value.name },
                                ),
                            ),
                        )
                        navController.popBackStack()
                    }
                } else {
                    null
                },
            )
        }
        composable(
            route = KpknRoute.TechniqueTrends.route,
            arguments = listOf(navArgument(KpknRoute.TechniqueTrends.ARG_EXERCISE_KEY) { type = NavType.StringType }),
        ) { backStack ->
            val exerciseKey = backStack.arguments
                ?.getString(KpknRoute.TechniqueTrends.ARG_EXERCISE_KEY)
                .orEmpty()
            com.example.kpkn.screens.technique.trends.TechniqueTrendsRoute(
                exerciseKey = exerciseKey,
                onBack = { navController.popBackStack() },
                onOpenAnalysis = { mediaId ->
                    navController.navigate(KpknRoute.TechniqueAnalysis.create(mediaId))
                },
                onCompare = { mediaA, mediaB ->
                    navController.navigate(KpknRoute.TechniqueCompare.create(mediaA, mediaB))
                },
            )
        }
        composable(
            route = KpknRoute.TechniqueCompare.route,
            arguments = listOf(
                navArgument(KpknRoute.TechniqueCompare.ARG_MEDIA_A) { type = NavType.StringType },
                navArgument(KpknRoute.TechniqueCompare.ARG_MEDIA_B) { type = NavType.StringType },
            ),
        ) { backStack ->
            val mediaA = backStack.arguments
                ?.getString(KpknRoute.TechniqueCompare.ARG_MEDIA_A)
                .orEmpty()
            val mediaB = backStack.arguments
                ?.getString(KpknRoute.TechniqueCompare.ARG_MEDIA_B)
                .orEmpty()
            com.example.kpkn.screens.technique.compare.TechniqueCompareRoute(
                mediaIdA = mediaA,
                mediaIdB = mediaB,
                onBack = { navController.popBackStack() },
            )
        }
        composable(KpknRoute.ProgramDetail.route) { backStack ->
            val id = backStack.arguments?.getString(KpknRoute.ProgramDetail.ARG_PROGRAM_ID) ?: ""
            CompositionLocalProvider(
                com.example.kpkn.screens.progress.LocalMuscleVolumePanelOpener provides { volumeProgramId ->
                    navController.navigate(KpknRoute.MuscleVolumePanel.create(volumeProgramId ?: id)) { launchSingleTop = true }
                },
                com.example.kpkn.screens.progress.LocalProgramFourWeeksOpener provides { fourWeeksProgramId ->
                    navController.navigate(KpknRoute.ProgramFourWeeks.create(fourWeeksProgramId ?: id)) { launchSingleTop = true }
                },
                com.example.kpkn.screens.progress.LocalExerciseProgressOpener provides { exerciseId ->
                    navController.navigate(KpknRoute.ExerciseProgress.create(exerciseId = exerciseId, programId = id)) { launchSingleTop = true }
                },
            ) {
            val returnToTraining = {
                if (!navController.popBackStack(KpknRoute.Training.route, inclusive = false)) {
                    navController.navigate(KpknRoute.Training.route) {
                        popUpTo(KpknRoute.Home.route) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
            ProgramDetailScreen(
                programId = id,
                onBack = returnToTraining,
                onProgramDeleted = returnToTraining,
                onReturnToSession = { programId, sessionId ->
                    navController.navigate(KpknRoute.Workout.create(programId, sessionId)) {
                        launchSingleTop = true
                    }
                },
                onStartWorkout = { session, program ->
                    navController.navigate(KpknRoute.Workout.create(program.id, session.id))
                },
                onEditSession = { sessionId ->
                    navController.navigate(KpknRoute.SessionEditor.create(id, sessionId))
                },
                onCreateSession = { sessionId, weekId, macroIndex, mesoIndex, dayOfWeek ->
                    navController.navigate(
                        KpknRoute.SessionEditor.create(
                            programId = id,
                            sessionId = sessionId,
                            weekId = weekId,
                            macroIndex = macroIndex,
                            mesoIndex = mesoIndex,
                            dayOfWeek = dayOfWeek,
                        )
                    )
                },
                onOpenProgram = { newProgramId ->
                    navController.navigate(KpknRoute.ProgramDetail.create(newProgramId)) {
                        launchSingleTop = true
                    }
                },
                onOpenCatalog = {
                    com.example.kpkn.screens.programs.ProgramCreationRequests.openSheet = true
                    navController.navigate(KpknRoute.Training.route) { launchSingleTop = true }
                },
                onOpenCompetition = { recordId ->
                    navController.navigate(KpknRoute.CompetitionDetail.create(recordId)) { launchSingleTop = true }
                },
                onOpenCompetitionPlan = { recordId ->
                    navController.navigate(KpknRoute.CompetitionFlow.plan(recordId)) { launchSingleTop = true }
                },
                onOpenCompetitionToday = { recordId ->
                    navController.navigate(KpknRoute.CompetitionFlow.today(recordId)) { launchSingleTop = true }
                },
            )
            }
        }
        composable(KpknRoute.ProgramFourWeeks.route) { backStack ->
            val id = backStack.arguments?.getString(KpknRoute.ProgramFourWeeks.ARG_PROGRAM_ID) ?: ""
            // Comparte el ViewModel de Program Detail (de donde se abre) solo si coincide con el mismo programa.
            val detailEntry = remember(backStack, id) {
                runCatching { navController.getBackStackEntry(KpknRoute.ProgramDetail.route) }
                    .getOrNull()
                    ?.takeIf { it.arguments?.getString(KpknRoute.ProgramDetail.ARG_PROGRAM_ID) == id }
            }
            val detailViewModel: com.example.kpkn.screens.programdetail.ProgramDetailViewModel = if (detailEntry != null) {
                viewModel(
                    viewModelStoreOwner = detailEntry,
                    key = "program_detail_$id",
                    factory = com.example.kpkn.screens.programdetail.ProgramDetailViewModel.factory(id),
                )
            } else {
                viewModel(
                    key = "program_detail_$id",
                    factory = com.example.kpkn.screens.programdetail.ProgramDetailViewModel.factory(id),
                )
            }
            com.example.kpkn.screens.programdetail.design.progress.ProgramFourWeeksRoute(
                viewModel = detailViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = KpknRoute.ProgramEditor.route,
            arguments = listOf(
                navArgument(KpknRoute.ProgramEditor.ARG_PROGRAM_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val editorProgramId = backStackEntry.arguments
                ?.getString(KpknRoute.ProgramEditor.ARG_PROGRAM_ID)
                ?.takeIf { it.isNotBlank() }
            ProgramEditorScreen(
                programId = editorProgramId,
                onSaved = { savedProgramId ->
                    navController.navigate(KpknRoute.ProgramDetail.create(savedProgramId)) {
                        popUpTo(KpknRoute.ProgramEditor.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(KpknRoute.ExerciseCatalog.route) { backStack ->
            val requestId = backStack.arguments
                ?.getString(KpknRoute.ExerciseCatalog.ARG_REQUEST_ID)
                .orEmpty()
            val previousEntry = navController.previousBackStackEntry
            val requestJson = previousEntry?.savedStateHandle
                ?.get<String>(CatalogSavedStateKeys.request(requestId))
            val request = requestJson?.let { encoded ->
                runCatching { Json.decodeFromString<CatalogLaunchRequest>(encoded) }.getOrNull()
            } ?: CatalogLaunchRequest(
                requestId = requestId.ifBlank { CatalogLaunchRequest().requestId },
                origin = backStack.arguments
                    ?.getString(KpknRoute.ExerciseCatalog.ARG_ORIGIN)
                    ?.let { runCatching { CatalogLaunchOrigin.valueOf(it) }.getOrNull() }
                    ?: CatalogLaunchOrigin.SESSION_EDITOR,
                selectionMode = backStack.arguments
                    ?.getString(KpknRoute.ExerciseCatalog.ARG_SELECTION_MODE)
                    ?.let { runCatching { CatalogSelectionMode.valueOf(it) }.getOrNull() }
                    ?: CatalogSelectionMode.MULTIPLE,
                targetExerciseId = backStack.arguments
                    ?.getString(KpknRoute.ExerciseCatalog.ARG_TARGET_EXERCISE_ID),
                targetGroupName = backStack.arguments
                    ?.getString(KpknRoute.ExerciseCatalog.ARG_TARGET_GROUP_NAME),
                initialQuery = backStack.arguments
                    ?.getString(KpknRoute.ExerciseCatalog.ARG_INITIAL_QUERY)
                    .orEmpty(),
            )

            ExerciseCatalogScreen(
                request = request,
                onResult = { result ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        CatalogSavedStateKeys.RESULT,
                        Json.encodeToString(result),
                    )
                    navController.previousBackStackEntry?.savedStateHandle?.remove<String>(
                        CatalogSavedStateKeys.request(request.requestId),
                    )
                    navController.popBackStack()
                },
                onBack = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        CatalogSavedStateKeys.RESULT,
                        Json.encodeToString(CatalogResult.cancel(request)),
                    )
                    navController.popBackStack()
                },
                // Atlas exercise pages were retired; the catalog keeps its compact knowledge overlay.
                onOpenExerciseDetail = {},
            )
        }
        composable(KpknRoute.SessionEditor.route) { backStack ->
            val repairBenchmarkEditorRequestId = remember(backStack) {
                RepairBenchmarkTrace.editorCompositionRequested()
            }
            val programId = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_PROGRAM_ID) ?: ""
            val sessionId = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_SESSION_ID) ?: ""
            val weekId = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_WEEK_ID)
            val macroIndex = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_MACRO_INDEX)?.toIntOrNull()
            val mesoIndex = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_MESO_INDEX)?.toIntOrNull()
            val dayOfWeek = backStack.arguments?.getString(KpknRoute.SessionEditor.ARG_DAY_OF_WEEK)?.toIntOrNull()
            val catalogResultJson by backStack.savedStateHandle
                .getStateFlow<String?>(CatalogSavedStateKeys.RESULT, null)
                .collectAsState()
            val catalogResult = catalogResultJson?.let { encoded ->
                runCatching { Json.decodeFromString<CatalogResult>(encoded) }.getOrNull()
            }
            SessionEditorScreen(
                programId = programId,
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onOpenExerciseDetail = {},
                onOpenCatalog = { request ->
                    backStack.savedStateHandle[CatalogSavedStateKeys.request(request.requestId)] =
                        Json.encodeToString(request)
                    navController.navigate(KpknRoute.ExerciseCatalog.create(request))
                },
                catalogResult = catalogResult,
                onCatalogResultConsumed = {
                    backStack.savedStateHandle.remove<String>(CatalogSavedStateKeys.RESULT)
                },
                onSavedAndExit = {
                    navController.navigate(KpknRoute.ProgramDetail.create(programId)) {
                        popUpTo(KpknRoute.SessionEditor.route) { inclusive = true }
                    }
                },
                draftWeekId = weekId,
                draftMacroIndex = macroIndex,
                draftMesoIndex = mesoIndex,
                draftDayOfWeek = dayOfWeek,
                repairBenchmarkEditorRequestId = repairBenchmarkEditorRequestId,
            )
        }
        composable(KpknRoute.Workout.route) { backStack ->
            val programId = backStack.arguments?.getString(KpknRoute.Workout.ARG_PROGRAM_ID) ?: ""
            val sessionId = backStack.arguments?.getString(KpknRoute.Workout.ARG_SESSION_ID) ?: ""
            val entryAlreadyEnded by backStack.savedStateHandle
                .getStateFlow(WORKOUT_ENTRY_COMPLETED_KEY, false)
                .collectAsState()
            if (entryAlreadyEnded) {
                LaunchedEffect(Unit) {
                    navController.navigate(KpknRoute.Home.route) {
                        popUpTo(navController.graph.id) {
                            inclusive = true
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
                return@composable
            }
            val catalogResultJson by backStack.savedStateHandle
                .getStateFlow<String?>(CatalogSavedStateKeys.RESULT, null)
                .collectAsState()
            val catalogResult = catalogResultJson?.let { encoded ->
                runCatching { Json.decodeFromString<CatalogResult>(encoded) }.getOrNull()
            }
            val analysisResultJson by backStack.savedStateHandle
                .getStateFlow<String?>(
                    com.example.kpkn.screens.technique.analysis.TECHNIQUE_ANALYSIS_RESULT_KEY,
                    null,
                )
                .collectAsState()
            val analysisResult = analysisResultJson?.let { encoded ->
                runCatching {
                    Json.decodeFromString<com.example.kpkn.screens.technique.analysis.ReviewedAnalysisDelivery>(encoded)
                }.getOrNull()
            }
            WorkoutScreen(
                programId = programId,
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onComplete = {
                    backStack.savedStateHandle[WORKOUT_ENTRY_COMPLETED_KEY] = true
                    navController.navigate(KpknRoute.Home.route) {
                        popUpTo(navController.graph.id) {
                            inclusive = true
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                },
                onSessionEndedDurable = {
                    backStack.savedStateHandle[WORKOUT_ENTRY_COMPLETED_KEY] = true
                },
                onNavigateToWikiLab = {},
                onOpenCatalog = { request ->
                    backStack.savedStateHandle[CatalogSavedStateKeys.request(request.requestId)] =
                        Json.encodeToString(request)
                    navController.navigate(KpknRoute.ExerciseCatalog.create(request))
                },
                catalogResult = catalogResult,
                onCatalogResultConsumed = {
                    backStack.savedStateHandle.remove<String>(CatalogSavedStateKeys.RESULT)
                },
                onOpenTechniqueAnalysis = { mediaId ->
                    navController.navigate(KpknRoute.TechniqueAnalysis.create(mediaId, deliverToDraft = true))
                },
                reviewedAnalysisResult = analysisResult,
                onReviewedAnalysisConsumed = {
                    backStack.savedStateHandle.remove<String>(
                        com.example.kpkn.screens.technique.analysis.TECHNIQUE_ANALYSIS_RESULT_KEY,
                    )
                },
                onOpenExistingWorkout = { existingProgramId, existingSessionId ->
                    navController.navigate(KpknRoute.Workout.create(existingProgramId, existingSessionId)) {
                        popUpTo(KpknRoute.Workout.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(
            route = KpknRoute.ExerciseProgress.route,
            arguments = listOf(
                navArgument(KpknRoute.ExerciseProgress.ARG_EXERCISE_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(KpknRoute.ExerciseProgress.ARG_PROGRAM_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            com.example.kpkn.screens.progress.ExerciseProgressRoute(
                exerciseId = entry.arguments?.getString(KpknRoute.ExerciseProgress.ARG_EXERCISE_ID)?.takeIf { it.isNotBlank() },
                onBack = { navController.popBackStack() },
                programId = entry.arguments?.getString(KpknRoute.ExerciseProgress.ARG_PROGRAM_ID)?.takeIf { it.isNotBlank() },
            )
        }
        composable(
            route = KpknRoute.MuscleVolumePanel.route,
            arguments = listOf(
                navArgument(KpknRoute.MuscleVolumePanel.ARG_PROGRAM_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStack ->
            val volumeProgramId = backStack.arguments
                ?.getString(KpknRoute.MuscleVolumePanel.ARG_PROGRAM_ID)
                ?.takeIf { it.isNotBlank() }
            com.example.kpkn.screens.progress.MuscleVolumePanelRoute(
                programId = volumeProgramId,
                onBack = { navController.popBackStack() },
            )
        }
        composable(KpknRoute.Habits.route) {
            HabitsRoute(onBack = { navController.popBackStack() })

        }
    }
}

/**
 * «Configurar este plan» desde la biblioteca (Planes e Inicio): lleva el plan elegido al asistente. Con el alta ya
 * completada abre el asistente de SOLO entrenamiento (no vuelve a pedir nutrición ni Rings); con el alta incompleta, el
 * completo. La regla es de [com.example.kpkn.navigation.PostDischargeRouting.libraryPlanRoute].
 */
private fun openLibraryPlanInWizard(navController: androidx.navigation.NavHostController, planId: String? = null) {
    val onboardingCompleted = ProgramRepository.getInstance().settings.value.onboardingCompleted
    navController.navigate(
        com.example.kpkn.navigation.PostDischargeRouting.libraryPlanRoute(onboardingCompleted, planId),
    ) { launchSingleTop = true }
}

/** Al terminar de crear un programa: Programas y, encima, el programa nuevo abierto (atrás vuelve a Programas). */
private fun openCreatedProgram(navController: androidx.navigation.NavHostController, programId: String) {
    navController.navigate(KpknRoute.Training.route) {
        popUpTo(KpknRoute.Home.route) { inclusive = false }
        launchSingleTop = true
    }
    navController.navigate(KpknRoute.ProgramDetail.create(programId)) { launchSingleTop = true }
}

private fun createProgramAndOpen(navController: androidx.navigation.NavHostController) {
    // Post-alta: SIEMPRE editor directo, nunca el wizard de módulo
    // (TRAINING_ONLY). Con onboarding incompleto se mantiene la puerta FULL.
    val onboardingCompleted = ProgramRepository.getInstance().settings.value.onboardingCompleted
    navController.navigate(
        com.example.kpkn.navigation.PostDischargeRouting.createProgramRoute(onboardingCompleted),
    ) { launchSingleTop = true }
}

@Composable
internal fun navIconTint(selected: Boolean): Color =
    if (selected) WizardColors.text
    else WizardColors.textMuted

/** Color de la etiqueta de una pestaña: la misma tinta que su icono (cálida si está elegida, gris cálido si no). */
private fun navLabelColor(selected: Boolean): Color =
    if (selected) WizardColors.text
    else WizardColors.textMuted

/**
 * Etiqueta de una pestaña de la barra inferior. La elegida lleva debajo un punto de 4 dp en el acento de músculo, separado
 * 4 dp. El hueco del punto existe también en las demás: así las cuatro etiquetas miden lo mismo y la barra no salta al cambiar.
 */
@Composable
internal fun NavLabel(text: String, selected: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text,
            color = navLabelColor(selected),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(4.dp)
                .background(if (selected) SymbolPalette.musculo else Color.Transparent, CircleShape),
        )
    }
}
