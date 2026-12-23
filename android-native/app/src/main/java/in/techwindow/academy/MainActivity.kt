package `in`.techwindow.academy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.HomeViewModel
import `in`.techwindow.academy.ui.screens.AccountScreen
import `in`.techwindow.academy.ui.screens.CourseDetailScreen
import `in`.techwindow.academy.ui.screens.CoursesScreen
import `in`.techwindow.academy.ui.screens.HomeScreen
import `in`.techwindow.academy.ui.theme.TechWindowTheme
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwBg
import `in`.techwindow.academy.ui.theme.TwMuted

private sealed class Dest(val route: String, val label: String) {
    data object Home : Dest("home", "Home")
    data object Courses : Dest("courses", "Courses")
    data object Account : Dest("account", "Account")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TechWindowTheme {
                TwAppRoot()
            }
        }
    }
}

@Composable
private fun TwAppRoot() {
    val vm: HomeViewModel = viewModel()
    val nav = rememberNavController()
    var selectedCourse by remember { mutableStateOf<Course?>(null) }

    Scaffold(
        containerColor = TwBg,
        bottomBar = {
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination
            NavigationBar(containerColor = androidx.compose.ui.graphics.Color.White) {
                listOf(
                    Triple(Dest.Home, Icons.Filled.Home, Dest.Home.label),
                    Triple(Dest.Courses, Icons.Filled.MenuBook, Dest.Courses.label),
                    Triple(Dest.Account, Icons.Filled.Person, Dest.Account.label),
                ).forEach { (dest, icon, label) ->
                    val selected = current?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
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
            } else {
                NavHost(nav, startDestination = Dest.Home.route) {
                    composable(Dest.Home.route) { HomeScreen(vm, onOpenCourse = { selectedCourse = it }) }
                    composable(Dest.Courses.route) { CoursesScreen(vm, onOpenCourse = { selectedCourse = it }) }
                    composable(Dest.Account.route) { AccountScreen() }
                }
            }
        }
    }
}
