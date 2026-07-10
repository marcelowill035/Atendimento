package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.example.QueueViewModel.Screen
import com.example.ui.*
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: QueueViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize the View Model
        viewModel = ViewModelProvider(this)[QueueViewModel::class.java]
        
        enableEdgeToEdge()
        
        setContent {
            MyApplicationTheme {
                val currentScreen by viewModel.currentScreen.collectAsState()
                
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar(
                            containerColor = NavigationBarBg,
                            tonalElevation = 8.dp
                        ) {
                            NavigationBarItem(
                                selected = currentScreen == Screen.Register,
                                onClick = { viewModel.setScreen(Screen.Register) },
                                icon = { Icon(Icons.Default.AddCircleOutline, contentDescription = "Gerar Senha") },
                                label = { Text("Gerar Senha") },
                                modifier = Modifier.testTag("nav_register"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SelectedItemColor,
                                    selectedTextColor = SelectedItemColor,
                                    indicatorColor = SelectedIndicatorColor,
                                    unselectedIconColor = UnselectedItemColor,
                                    unselectedTextColor = UnselectedItemColor
                                )
                            )
                            NavigationBarItem(
                                selected = currentScreen == Screen.MobileStation,
                                onClick = { viewModel.setScreen(Screen.MobileStation) },
                                icon = { Icon(Icons.Default.SupportAgent, contentDescription = "Atendimento") },
                                label = { Text("Atendimento") },
                                modifier = Modifier.testTag("nav_station"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SelectedItemColor,
                                    selectedTextColor = SelectedItemColor,
                                    indicatorColor = SelectedIndicatorColor,
                                    unselectedIconColor = UnselectedItemColor,
                                    unselectedTextColor = UnselectedItemColor
                                )
                            )
                            NavigationBarItem(
                                selected = currentScreen == Screen.TvPanel,
                                onClick = { viewModel.setScreen(Screen.TvPanel) },
                                icon = { Icon(Icons.Default.LiveTv, contentDescription = "Painel TV") },
                                label = { Text("Lobby TV") },
                                modifier = Modifier.testTag("nav_tv"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SelectedItemColor,
                                    selectedTextColor = SelectedItemColor,
                                    indicatorColor = SelectedIndicatorColor,
                                    unselectedIconColor = UnselectedItemColor,
                                    unselectedTextColor = UnselectedItemColor
                                )
                            )
                            NavigationBarItem(
                                selected = currentScreen == Screen.Settings,
                                onClick = { viewModel.setScreen(Screen.Settings) },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Configurações") },
                                label = { Text("Ajustes") },
                                modifier = Modifier.testTag("nav_settings"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SelectedItemColor,
                                    selectedTextColor = SelectedItemColor,
                                    indicatorColor = SelectedIndicatorColor,
                                    unselectedIconColor = UnselectedItemColor,
                                    unselectedTextColor = UnselectedItemColor
                                )
                            )
                            NavigationBarItem(
                                selected = currentScreen == Screen.Operators,
                                onClick = { viewModel.setScreen(Screen.Operators) },
                                icon = { Icon(Icons.Default.People, contentDescription = "Operadores") },
                                label = { Text("Operadores") },
                                modifier = Modifier.testTag("nav_operators"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SelectedItemColor,
                                    selectedTextColor = SelectedItemColor,
                                    indicatorColor = SelectedIndicatorColor,
                                    unselectedIconColor = UnselectedItemColor,
                                    unselectedTextColor = UnselectedItemColor
                                )
                            )
                        }
                    },
                    containerColor = BackgroundDark
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BackgroundDark)
                            .padding(innerPadding)
                    ) {
                        when (currentScreen) {
                            Screen.Register -> RegisterScreen(viewModel)
                            Screen.MobileStation -> MobileStationScreen(viewModel)
                            Screen.TvPanel -> TvPanelScreen(viewModel)
                            Screen.Settings -> SettingsScreen(viewModel)
                            Screen.Operators -> OperatorsScreen(viewModel)
                        }
                    }
                }
            }
        }
    }
}
