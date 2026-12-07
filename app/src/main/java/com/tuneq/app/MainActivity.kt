package com.tuneq.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tuneq.app.screens.BandsScreen
import com.tuneq.app.screens.CompressorScreen
import com.tuneq.app.screens.SettingsScreen
import com.tuneq.app.screens.ToneScreen
import com.tuneq.app.ui.components.noRippleClickable
import com.tuneq.design.TuneqTheme

class MainActivity : ComponentActivity() {
    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // If denied, Settings can re-prompt; service still runs (silent on 13+)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        // Ask for notification access so the preset quick-actions are visible
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        com.tuneq.app.service.EqForegroundService.start(this)
        setContent {
            val vm: TuneqViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsState()
            val amoled by vm.amoled.collectAsState()
            val dark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.DYNAMIC -> isSystemInDarkTheme()
            }
            TuneqTheme(
                darkTheme = dark,
                dynamicColor = themeMode == ThemeMode.DYNAMIC,
                // AMOLED monochrome only when the explicit Dark mode is active
                amoled = amoled && themeMode == ThemeMode.DARK,
            ) {
                TuneqApp(vm)
            }
        }
    }
}

private data class Tab(val route: String, val label: String)

/**
 * Bottom bar: Google-Photos-style floating pill (text tabs, no icons)
 * + separate power FAB on the right.
 * Tabs: Tone · Bands · Comp — Settings is in the top corner of each screen.
 */
@Composable
private fun TuneqApp(vm: TuneqViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val config by vm.config.collectAsState()

    val tabs = listOf(
        Tab("tone", "Tone"),
        Tab("bands", "Bands"),
        Tab("compressor", "Comp"),
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .shadow(8.dp, RoundedCornerShape(28.dp))
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(28.dp),
                        )
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        PillTab(
                            label = tab.label,
                            selected = current == tab.route,
                            onClick = {
                                // Settings is a peer page: always leave it and land on the tab.
                                // No save/restore — restoreState was resurrecting the Settings stack.
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.startDestinationId) {
                                        inclusive = false
                                        saveState = false
                                    }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(56.dp)
                        .shadow(8.dp, CircleShape)
                        .background(
                            if (config.eq.enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            CircleShape,
                        )
                        .noRippleClickable { vm.setEnabled(!config.eq.enabled) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = stringResource(R.string.eq_enabled),
                        tint = if (config.eq.enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "tone",
            modifier = Modifier.padding(padding),
        ) {
            // Settings is a standalone peer page (like the tabs), pushed normally
            composable("tone") {
                ToneScreen(vm, onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } })
            }
            composable("bands") {
                BandsScreen(vm, onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } })
            }
            composable("compressor") {
                CompressorScreen(vm, onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } })
            }
            composable("settings") {
                // No back button — bottom pill tabs always switch pages
                SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun RowScope.PillTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .background(bg, RoundedCornerShape(22.dp))
            .noRippleClickable(onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
