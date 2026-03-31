package com.phuocpham.pdspyseaitalkshow.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FeaturedPlayList
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.phuocpham.pdspyseaitalkshow.ui.screen.auth.LoginScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.auth.RegisterScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.episodes.EpisodeDetailScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.episodes.EpisodeListScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.feed.FeedScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.generator.GeneratorScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.personas.PersonaBuilderScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.personas.PersonaListScreen
import com.phuocpham.pdspyseaitalkshow.ui.screen.profile.ProfileScreen
import com.phuocpham.pdspyseaitalkshow.viewmodel.AuthViewModel

sealed class Screen(val route: String, val label: String, val icon: ImageVector? = null) {
    object Login : Screen("login", "Đăng nhập")
    object Register : Screen("register", "Đăng ký")
    object Generator : Screen("generator", "Tạo Talk Show", Icons.Default.AutoAwesome)
    object Episodes : Screen("episodes", "Tập của tôi", Icons.Default.FeaturedPlayList)
    object EpisodeDetail : Screen("episode/{id}", "Chi tiết tập") {
        fun createRoute(id: String) = "episode/$id"
    }
    object Personas : Screen("personas", "Nhân vật", Icons.Default.SmartToy)
    object PersonaBuilder : Screen("persona_builder?id={id}", "Tạo nhân vật") {
        fun createRoute(id: String? = null) = if (id != null) "persona_builder?id=$id" else "persona_builder"
    }
    object Feed : Screen("feed", "Cộng đồng", Icons.Default.Public)
    object Profile : Screen("profile", "Hồ sơ", Icons.Default.Person)
}

val bottomNavItems = listOf(
    Screen.Generator,
    Screen.Episodes,
    Screen.Personas,
    Screen.Feed,
    Screen.Profile
)

@Composable
fun AppNavigation() {
    val authViewModel: AuthViewModel = hiltViewModel()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()

    val navController = rememberNavController()
    val startDestination = remember { if (isLoggedIn) Screen.Generator.route else Screen.Login.route }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = bottomNavItems.any { it.route == currentDestination?.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon!!, contentDescription = screen.label) },
                            label = { Text(screen.label) },
                            selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Login.route) {
                LoginScreen(
                    onLoginSuccess = {
                        navController.navigate(Screen.Generator.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    },
                    onNavigateToRegister = { navController.navigate(Screen.Register.route) }
                )
            }
            composable(Screen.Register.route) {
                RegisterScreen(
                    onRegisterSuccess = { navController.popBackStack() },
                    onNavigateToLogin = { navController.popBackStack() }
                )
            }
            composable(Screen.Generator.route) {
                GeneratorScreen()
            }
            composable(Screen.Episodes.route) { entry ->
                val episodeViewModel: com.phuocpham.pdspyseaitalkshow.viewmodel.EpisodeViewModel =
                    hiltViewModel(entry)
                EpisodeListScreen(
                    onEpisodeClick = { id ->
                        navController.navigate(Screen.EpisodeDetail.createRoute(id))
                    },
                    viewModel = episodeViewModel
                )
            }
            composable(
                route = Screen.EpisodeDetail.route,
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { backStackEntry ->
                val parentEntry = remember(backStackEntry) {
                    navController.getBackStackEntry(Screen.Episodes.route)
                }
                val episodeViewModel: com.phuocpham.pdspyseaitalkshow.viewmodel.EpisodeViewModel =
                    hiltViewModel(parentEntry)
                EpisodeDetailScreen(
                    episodeId = backStackEntry.arguments?.getString("id") ?: "",
                    onBack = {
                        episodeViewModel.loadEpisodes()
                        navController.popBackStack()
                    },
                    episodeViewModel = episodeViewModel
                )
            }
            composable(Screen.Personas.route) { entry ->
                val personaViewModel: com.phuocpham.pdspyseaitalkshow.viewmodel.PersonaViewModel =
                    hiltViewModel(entry)
                PersonaListScreen(
                    onCreatePersona = { navController.navigate(Screen.PersonaBuilder.createRoute()) },
                    onEditPersona = { id -> navController.navigate(Screen.PersonaBuilder.createRoute(id)) },
                    viewModel = personaViewModel
                )
            }
            composable(
                route = Screen.PersonaBuilder.route,
                arguments = listOf(navArgument("id") {
                    type = NavType.StringType; nullable = true; defaultValue = null
                })
            ) { backStackEntry ->
                val parentEntry = remember(backStackEntry) {
                    navController.getBackStackEntry(Screen.Personas.route)
                }
                val personaViewModel: com.phuocpham.pdspyseaitalkshow.viewmodel.PersonaViewModel =
                    hiltViewModel(parentEntry)
                PersonaBuilderScreen(
                    personaId = backStackEntry.arguments?.getString("id"),
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                    viewModel = personaViewModel
                )
            }
            composable(Screen.Feed.route) {
                FeedScreen(
                    onEpisodeClick = { id ->
                        navController.navigate(Screen.EpisodeDetail.createRoute(id))
                    }
                )
            }
            composable(Screen.Profile.route) {
                ProfileScreen(
                    onLogout = {
                        authViewModel.signOut()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}
