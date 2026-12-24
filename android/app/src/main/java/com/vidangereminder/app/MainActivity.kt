package com.vidangereminder.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.notifications.ReminderScheduler
import com.vidangereminder.app.ui.MainViewModel
import com.vidangereminder.app.ui.screens.VidangeApp
import com.vidangereminder.app.ui.theme.VidangeTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)

        setContent {
            val state by viewModel.state.collectAsState()
            val isDark = state.theme == ThemeMode.DARK || (state.theme == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme())

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }

            VidangeTheme(themeMode = state.theme) {
                VidangeApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.reconcileReminders()
        viewModel.refreshCloudOnResume()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        intent?.data?.takeIf { it.scheme == "vidangereminder" && it.host == "auth" }?.let {
            viewModel.receiveAuthLink(it.toString())
            intent.data = null
        }
        val vehicleId = intent?.getStringExtra(ReminderScheduler.EXTRA_VEHICLE_ID)
        if (!vehicleId.isNullOrBlank()) {
            viewModel.openReminder(vehicleId)
            intent.removeExtra(ReminderScheduler.EXTRA_VEHICLE_ID)
        }
    }
}
