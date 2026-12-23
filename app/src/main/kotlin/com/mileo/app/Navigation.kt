package com.mileo.app

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mileo.app.ui.logs.AllLogsScreen
import com.mileo.app.ui.main.MileoAppShell
import com.mileo.app.ui.scan.ScanFillScreen

/** Top-level Navigation 3 graph hosting [MileoAppShell] and the full-screen [ScanFillScreen]. */
@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MileoAppShell(
            onOpenScan = { vehicleId ->
              backStack.add(ScanFill(vehicleId = vehicleId))
            },
            onViewAllLogs = { vehicleId ->
              backStack.add(AllLogs(vehicleId = vehicleId))
            },
          )
        }
        entry<ScanFill> { key ->
          ScanFillScreen(
            initialVehicleId = key.vehicleId,
            onClose = { backStack.removeLastOrNull() },
            onSaved = { backStack.removeLastOrNull() },
          )
        }
        entry<AllLogs> { key ->
          AllLogsScreen(
            vehicleId = key.vehicleId,
            onBack = { backStack.removeLastOrNull() },
          )
        }
      },
  )
}
