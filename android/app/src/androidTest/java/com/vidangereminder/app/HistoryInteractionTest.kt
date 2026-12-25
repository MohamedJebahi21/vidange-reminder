package com.vidangereminder.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.vidangereminder.app.model.*
import com.vidangereminder.app.ui.i18n.copyFor
import com.vidangereminder.app.ui.screens.HistoryScreen
import com.vidangereminder.app.ui.theme.VidangeTheme
import org.junit.Rule
import org.junit.Test

class HistoryInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchAndClearHistory() {
        val vehicle = Vehicle(id = "v", name = "Car", brand = "A", model = "B", year = "2025")
        val state = AppState(vehicles = listOf(vehicle), language = AppLanguage.EN, records = listOf(
            MaintenanceRecord(id = "a", vehicleId = "v", mileage = 100, notes = "First service"),
            MaintenanceRecord(id = "b", vehicleId = "v", mileage = 200, notes = "Second service")))
        compose.setContent {
            VidangeTheme(ThemeMode.LIGHT) {
                HistoryScreen(state, copyFor(AppLanguage.EN), {}, {}, {})
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("Second")
        compose.onNodeWithText("First service").assertDoesNotExist()
        compose.onNodeWithText("Second service").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("First")
        compose.onNodeWithText("First service").assertIsDisplayed()
    }
}
