package `in`.techwindow.academy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.HomeViewModel
import `in`.techwindow.academy.ui.screens.AccountScreen
import `in`.techwindow.academy.ui.screens.CourseDetailScreen
import `in`.techwindow.academy.ui.screens.CoursesScreen
import `in`.techwindow.academy.ui.screens.HomeScreen
import `in`.techwindow.academy.ui.screens.SettingsScreen
import `in`.techwindow.academy.ui.screens.TeacherScreen
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.TechWindowTheme
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwMuted
import `in`.techwindow.academy.update.UpdateCheckResult
import `in`.techwindow.academy.update.UpdateChecker
import `in`.techwindow.academy.update.UpdateManifest
import kotlinx.coroutines.launch

private sealed class Dest(val route: String, val label: String) {
    data object Home : Dest("home", "Home")
    data object Courses : Dest("courses", "Courses")
    data object Settings : Dest("settings", "Settings")
    data object Account : Dest("account", "Account")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AuthManager.init(applicationContext)
        `in`.techwindow.academy.ui.theme.ThemeManager.init(applicationContext)
        intent?.let { AuthManager.handleRedirect(applicationContext, it) }
        setContent {
            TechWindowTheme {
                TwAppRoot()
                UpdateGate()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AuthManager.handleRedirect(applicationContext, intent)
    }
}

private sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Available(val manifest: UpdateManifest) : UpdateUiState()
    data class Downloading(val manifest: UpdateManifest, val progress: Int) : UpdateUiState()
    data class ReadyToInstall(val file: java.io.File) : UpdateUiState()
    data class Failed(val manifest: UpdateManifest) : UpdateUiState()
}

/** Checks our own version.json (see android-native/release.sh) on every launch and
 *  offers, or forces, an in-app update — no Play Store needed. */
@Composable
private fun UpdateGate() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var dismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val current = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) current.longVersionCode.toInt() else current.versionCode
        when (val result = UpdateChecker.check(code)) {
            is UpdateCheckResult.UpdateAvailable -> state = UpdateUiState.Available(result.manifest)
            UpdateCheckResult.NoUpdate -> {}
        }
    }

    val current = state
    if (current == UpdateUiState.Idle || dismissed) return

    val manifest = when (current) {
        is UpdateUiState.Available -> current.manifest
        is UpdateUiState.Downloading -> current.manifest
        is UpdateUiState.Failed -> current.manifest
        else -> null
    }

    AlertDialog(
        onDismissRequest = { if (manifest?.forceUpdate != true) dismissed = true },
        title = { Text(if (manifest?.forceUpdate == true) "Update required" else "Update available") },
        text = {
            Column {
                Text("A new version${if (manifest?.versionName?.isNotBlank() == true) " (${manifest.versionName})" else ""} of Tech Window Academy is ready.")
                if (!manifest?.notes.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(manifest!!.notes, color = TwMuted)
                }
                when (current) {
                    is UpdateUiState.Downloading -> {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { current.progress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("${current.progress}%", color = TwMuted)
                    }
                    is UpdateUiState.Failed -> {
                        Spacer(Modifier.height(10.dp))
                        Text("Download failed. Please try again.", color = MaterialTheme.colorScheme.error)
                    }
                    else -> {}
                }
            }
        },
        confirmButton = {
            val downloading = current is UpdateUiState.Downloading
            TextButton(
                enabled = !downloading,
                onClick = {
                    val m = manifest ?: return@TextButton
                    if (current is UpdateUiState.ReadyToInstall) {
                        UpdateChecker.installApk(context, current.file)
                        return@TextButton
                    }
                    scope.launch {
                        state = UpdateUiState.Downloading(m, 0)
                        val file = UpdateChecker.downloadApk(context, m.apkUrl) { p ->
                            state = UpdateUiState.Downloading(m, p)
                        }
                        state = if (file != null) {
                            UpdateChecker.installApk(context, file)
                            UpdateUiState.ReadyToInstall(file)
                        } else UpdateUiState.Failed(m)
                    }
                }
            ) { Text(if (downloading) "Downloading…" else "Update now") }
        },
        dismissButton = {
            if (manifest?.forceUpdate != true && current !is UpdateUiState.Downloading) {
                TextButton(onClick = { dismissed = true }) { Text("Later") }
            }
        }
    )
}

@Composable
private fun TwAppRoot() {
    val vm: HomeViewModel = viewModel()
    val nav = rememberNavController()
    var selectedCourse by remember { mutableStateOf<Course?>(null) }
    var showTeacher by remember { mutableStateOf(false) }
    val palette = LocalTwPalette.current

    Scaffold(
        containerColor = palette.bg,
        bottomBar = {
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination
            NavigationBar(containerColor = palette.card) {
                listOf(
                    Triple(Dest.Home, Icons.Filled.Home, Dest.Home.label),
                    Triple(Dest.Courses, Icons.Filled.MenuBook, Dest.Courses.label),
                    Triple(Dest.Settings, Icons.Filled.Settings, Dest.Settings.label),
                    Triple(Dest.Account, Icons.Filled.Person, Dest.Account.label),
                ).forEach { (dest, icon, label) ->
                    val selected = current?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            selectedCourse = null
                            showTeacher = false
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TwBlue, selectedTextColor = TwBlue,
                            unselectedIconColor = TwMuted, unselectedTextColor = TwMuted,
                            indicatorColor = TwBlue.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            if (selectedCourse != null) {
                CourseDetailScreen(course = selectedCourse!!, onBack = { selectedCourse = null })
            } else if (showTeacher) {
                TeacherScreen(onBack = { showTeacher = false })
            } else {
                NavHost(nav, startDestination = Dest.Home.route) {
                    composable(Dest.Home.route) {
                        HomeScreen(
                            vm, onOpenCourse = { selectedCourse = it },
                            onBrowseCourses = {
                                nav.navigate(Dest.Courses.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                    composable(Dest.Courses.route) { CoursesScreen(vm, onOpenCourse = { selectedCourse = it }) }
                    composable(Dest.Settings.route) { SettingsScreen() }
                    composable(Dest.Account.route) { AccountScreen(onOpenTeacher = { showTeacher = true }) }
                }
            }
        }
    }
}
