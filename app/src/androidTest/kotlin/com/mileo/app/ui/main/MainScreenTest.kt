package com.mileo.app.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [MileoAppShellContent]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    val sampleVehicle = VehicleEntity(
      id = 1L,
      name = "Honda CB350 RS",
      registrationNumber = "KA 05 MN 4821",
      vehicleType = VehicleType.BIKE,
      fuelType = FuelType.PETROL,
      tankCapacityLiters = 15.0,
      currentOdometerKm = 3245.0,
      isDefault = true,
    )
    val state = MileoUiState(
      isLoading = false,
      vehicles = listOf(sampleVehicle),
      activeVehicle = sampleVehicle,
      vehiclesById = mapOf(sampleVehicle.id to sampleVehicle),
    )

    composeTestRule.setContent {
      MileoTheme {
        MileoAppShellContent(
          uiState = state,
          snackbarHostState = SnackbarHostState(),
          onOpenScan = {},
          onSelectVehicle = {},
          onAddVehicle = { _, _, _, _, _, _, _ -> },
          onUpdateVehicle = {},
          onDeleteVehicle = {},
          onDeleteFuelLog = {},
          onUpsertStation = {},
          onUpdateStationRating = { _, _ -> },
          onAddExpense = {},
          onDeleteExpense = {},
          onAddReminder = {},
          onToggleReminderCompleted = {},
          onDeleteReminder = {},
          onExportCsvClick = {},
        )
      }
    }
  }

  @Test
  fun homeHeaderAndBottomTabs_exist() {
    composeTestRule.onNodeWithText("Honda CB350 RS").assertExists()
    composeTestRule.onNodeWithText("Home").assertExists()
    composeTestRule.onNodeWithText("Charts").assertExists()
    composeTestRule.onNodeWithText("Pumps").assertExists()
    composeTestRule.onNodeWithText("Garage").assertExists()
  }
}
