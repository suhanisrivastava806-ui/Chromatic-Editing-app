package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ProjectType
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.photo.PhotoEditorScreen
import com.example.ui.photo.PhotoEditorViewModel
import com.example.ui.theme.ChromaCutTheme
import com.example.ui.video.VideoEditorScreen
import com.example.ui.video.VideoEditorViewModel
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
data class PhotoEditorRoute(
    val sourceUri: String,
    val title: String = "Photo Studio",
    val projectId: Long = 0L
)

@Serializable
data class VideoEditorRoute(
    val uris: List<String> = emptyList(),
    val projectId: Long = 0L,
    val isMultiOrDemo: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ChromaCutTheme {
                ChromaCutNavHost()
            }
        }
    }
}

@Composable
private fun ChromaCutNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = HomeRoute
    ) {
        composable<HomeRoute> {
            val homeViewModel: HomeViewModel = viewModel()
            HomeScreen(
                viewModel = homeViewModel,
                onOpenPhotoUri = { uri, title ->
                    navController.navigate(
                        PhotoEditorRoute(
                            sourceUri = uri,
                            title = title,
                            projectId = 0L
                        )
                    )
                },
                onOpenVideoUris = { uris, isMultiOrDemo ->
                    navController.navigate(
                        VideoEditorRoute(
                            uris = uris,
                            projectId = 0L,
                            isMultiOrDemo = isMultiOrDemo
                        )
                    )
                },
                onReopenProject = { project ->
                    if (project.type == ProjectType.PHOTO.name) {
                        navController.navigate(
                            PhotoEditorRoute(
                                sourceUri = project.thumbnailUri,
                                title = project.title,
                                projectId = project.id
                            )
                        )
                    } else {
                        navController.navigate(
                            VideoEditorRoute(
                                uris = emptyList(),
                                projectId = project.id,
                                isMultiOrDemo = project.clipCount > 1
                            )
                        )
                    }
                }
            )
        }

        composable<PhotoEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<PhotoEditorRoute>()
            val photoViewModel: PhotoEditorViewModel = viewModel()
            PhotoEditorScreen(
                sourceUri = route.sourceUri,
                title = route.title,
                projectId = route.projectId,
                viewModel = photoViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<VideoEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<VideoEditorRoute>()
            val videoViewModel: VideoEditorViewModel = viewModel()
            VideoEditorScreen(
                initialUris = route.uris,
                projectId = route.projectId,
                isDemoOrMulti = route.isMultiOrDemo,
                viewModel = videoViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
