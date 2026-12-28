package com.streamseal.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.streamseal.app.ui.MainViewModel
import com.streamseal.app.ui.screens.DownloadScreen
import com.streamseal.app.ui.screens.FilesScreen
import com.streamseal.app.ui.screens.SettingsScreen
import com.streamseal.app.ui.screens.TasksScreen
import com.streamseal.app.ui.theme.StreamSealTheme
import com.streamseal.core.model.AppLanguage
import com.streamseal.core.model.TaskStatus

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as StreamSealApplication).container)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue regardless of grant */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        handleShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val tasks by viewModel.tasks.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var currentTab by rememberSaveable { mutableIntStateOf(0) }

            val activeCount = tasks.count {
                it.status in listOf(TaskStatus.DOWNLOADING, TaskStatus.PARSING, TaskStatus.MERGING, TaskStatus.QUEUED)
            }

            LaunchedEffect(Unit) {
                viewModel.messages.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.navigateToTab.collect { tab ->
                    currentTab = tab.coerceIn(0, 3)
                }
            }

            val isZh = settings.language == AppLanguage.ZH
            val navLabels = if (isZh) {
                listOf("下载", "任务", "文件", "设置")
            } else {
                listOf("Download", "Tasks", "Files", "Settings")
            }
            val navIcons = listOf(
                Icons.Rounded.Download,
                Icons.Rounded.ListAlt,
                Icons.Rounded.Folder,
                Icons.Rounded.Settings
            )

            StreamSealTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            navLabels.forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = currentTab == index,
                                    onClick = { currentTab = index },
                                    icon = {
                                        if (index == 1 && activeCount > 0) {
                                            BadgedBox(badge = { Badge { Text("$activeCount") } }) {
                                                Icon(navIcons[index], contentDescription = label)
                                            }
                                        } else {
                                            Icon(navIcons[index], contentDescription = label)
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                0 -> DownloadScreen(
                                    viewModel = viewModel,
                                    onCheckEngineUpdate = {
                                        currentTab = 3
                                        viewModel.checkEngineUpdates()
                                    }
                                )
                                1 -> TasksScreen(
                                    viewModel = viewModel,
                                    onCheckEngineUpdate = {
                                        currentTab = 3
                                        viewModel.checkEngineUpdates()
                                    }
                                )
                                2 -> FilesScreen(viewModel = viewModel)
                                3 -> SettingsScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                viewModel.handleIncomingShareText(shared)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
