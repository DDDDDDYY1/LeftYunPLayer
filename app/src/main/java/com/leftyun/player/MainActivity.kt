package com.leftyun.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.leftyun.player.data.SettingsRepository
import com.leftyun.player.ui.PlayerScreen
import com.leftyun.player.ui.VideoListScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 把已保存的 SESSDATA 同步给网络层
        val repo = SettingsRepository(applicationContext)
        lifecycleScope.launch { repo.applyAuth() }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    NavHost(navController = navController, startDestination = "list") {
                        composable("list") {
                            VideoListScreen(
                                onOpenVideo = { bvid -> navController.navigate("player/$bvid") },
                                repo = repo
                            )
                        }
                        composable(
                            "player/{bvid}",
                            arguments = listOf(navArgument("bvid") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val bvid = backStackEntry.arguments?.getString("bvid") ?: ""
                            PlayerScreen(
                                bvid = bvid,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
