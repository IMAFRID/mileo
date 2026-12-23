package com.mileo.app.ui.garage

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.FileProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.AppThemeMode
import com.mileo.app.data.model.CurrencyOption
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.data.model.VehicleType
import com.mileo.app.ui.components.VehicleEditorBottomSheet
import com.mileo.app.ui.components.formatDateShort
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.components.formatDueDateCountdown
import com.mileo.app.ui.components.formatGroupedNumber
import com.mileo.app.ui.components.vehicleTypeIcon
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DAY_MS = 86_400_000L

/**
 * Multi-vehicle garage, non-fuel ownership expenses, and odometer/date service reminders screen.
 */
@Composable
fun GarageScreen(
  uiState: MileoUiState,
  bottomContentPadding: Dp,
  focusRemindersSignal: Int,
  onSelectVehicle: (Long) -> Unit,
  onAddVehicle: (
    name: String,
    registrationNumber: String,
    vehicleType: VehicleType,
    fuelType: FuelType,
    tankCapacityLiters: Double,
    currentOdometerKm: Double,
    isDefault: Boolean,
  ) -> Unit,
  onUpdateVehicle: (VehicleEntity) -> Unit,
  onDeleteVehicle: (VehicleEntity) -> Unit,
  onAddExpense: (ExpenseEntity) -> Unit,
  onDeleteExpense: (Long) -> Unit,
  onAddReminder: (ServiceReminderEntity) -> Unit,
  onToggleReminderCompleted: (ServiceReminderEntity) -> Unit,
  onDeleteReminder: (Long) -> Unit,
  onUpdateEfficiencyUnit: (EfficiencyUnit) -> Unit = {},
  onUpdateCurrency: (CurrencyOption) -> Unit = {},
  onUpdateThemeMode: (AppThemeMode) -> Unit = {},
  onExportJsonBackup: suspend () -> String = { "" },
  onImportJsonBackup: suspend (String) -> Result<Int> = { Result.success(0) },
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val listState = rememberLazyListState()

  var showAddVehicleSheet by remember { mutableStateOf(false) }
  var editingVehicle by remember { mutableStateOf<VehicleEntity?>(null) }
  var deletingVehicle by remember { mutableStateOf<VehicleEntity?>(null) }
  var showAddExpenseDialog by remember { mutableStateOf(false) }
  var showAddReminderDialog by remember { mutableStateOf(false) }

  val activeVehicle = uiState.activeVehicle
  val activeSummary = uiState.activeVehicleSummary

  // Scroll to reminders section when triggered from Home quick insights tile
  LaunchedEffect(focusRemindersSignal) {
    if (focusRemindersSignal > 0) {
      val targetIndex =
        2 +
          uiState.vehicles.size.coerceAtLeast(1) +
          (if (activeVehicle != null) 1 else 0) +
          uiState.activeVehicleExpenses.size.coerceAtLeast(1)
      listState.animateScrollToItem(targetIndex)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.canvas),
  ) {
    // Top Header
    Surface(color = palette.surface) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "My Garage",
              style = MaterialTheme.typography.headlineMedium,
              color = palette.inkPrimary,
            )
            Text(
              text = "${uiState.vehicles.size} ${if (uiState.vehicles.size == 1) "vehicle" else "vehicles"} · Ownership & reminders",
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              onClick = {
                onUpdateThemeMode(if (palette.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
              },
              shape = CircleShape,
              color = palette.canvas,
              border = BorderStroke(1.dp, palette.hairline),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (palette.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                  contentDescription = if (palette.isDark) "Switch to Light Mode" else "Switch to Dark Mode",
                  tint = palette.inkPrimary,
                  modifier = Modifier.size(19.dp),
                )
              }
            }

            Button(
              onClick = { showAddVehicleSheet = true },
              modifier = Modifier.heightIn(min = 40.dp),
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.brandOrange,
                contentColor = Color.White,
              ),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add Vehicle", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
            }
          }
        }
        HorizontalDivider(color = palette.hairline)
      }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        top = 16.dp,
        bottom = bottomContentPadding + 24.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Section 1: Vehicles
      item(key = "vehicles_header") {
        GarageSectionHeader(
          title = "My Vehicles",
          subtitle = "Tap Switch to filter dashboard, charts & logs",
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      if (uiState.vehicles.isEmpty()) {
        item(key = "empty_vehicles") {
          GarageEmptyCard(
            title = "No vehicles in garage",
            subtitle = "Add your bike, scooter, car, EV, or CNG vehicle to start tracking.",
            actionLabel = "Add Vehicle",
            onAction = { showAddVehicleSheet = true },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      } else {
        items(
          items = uiState.vehicles,
          key = { "vehicle_${it.id}" },
        ) { vehicle ->
          val isActive = vehicle.id == activeVehicle?.id
          val summary = uiState.vehicleSummariesById[vehicle.id]
          val totalOwnershipSpend = (summary?.totalFuelSpendInr ?: 0.0) + (summary?.totalExpenseSpendInr ?: 0.0)

          VehicleGarageCard(
            vehicle = vehicle,
            isActive = isActive,
            totalSpendInr = totalOwnershipSpend,
            avgMileage = summary?.averageMileageKmPerL ?: 0.0,
            unitSettings = uiState.unitSettings,
            onSwitchClick = { onSelectVehicle(vehicle.id) },
            onEditClick = { editingVehicle = vehicle },
            onDeleteClick = { deletingVehicle = vehicle },
            canDelete = uiState.vehicles.size > 1,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      // Section 2: Maintenance & Ownership Expenses
      item(key = "expenses_header") {
        Spacer(modifier = Modifier.height(6.dp))
        GarageSectionHeader(
          title = "Maintenance & Expenses",
          subtitle = activeVehicle?.let { "For ${it.name}" } ?: "Select a vehicle",
          actionLabel = if (activeVehicle != null) "+ Add Expense" else null,
          onAction = { showAddExpenseDialog = true },
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      if (activeVehicle != null) {
        item(key = "ownership_cost_card") {
          OwnershipCostSummaryCard(
            fuelSpendInr = activeSummary.totalFuelSpendInr,
            expenseSpendInr = activeSummary.totalExpenseSpendInr,
            totalCostPerKmInr = activeSummary.totalCostPerKmInr,
            fuelType = activeVehicle.fuelType,
            unitSettings = uiState.unitSettings,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      if (uiState.activeVehicleExpenses.isEmpty()) {
        item(key = "empty_expenses") {
          val sym = uiState.unitSettings.currency.symbol.trim()
          val distUnit = UnitFormatter.distanceUnitLabel(uiState.unitSettings.efficiencyUnit)
          val isEv = activeVehicle?.fuelType == FuelType.EV
          GarageEmptyCard(
            title = "No maintenance expenses yet",
            subtitle = if (isEv) {
              "Log service bills, insurance, tyres, or tolls to see true $sym/$distUnit ownership cost."
            } else {
              "Log service bills, insurance, PUC, tyres, or tolls to see true $sym/$distUnit ownership cost."
            },
            actionLabel = if (activeVehicle != null) "+ Add Expense" else null,
            onAction = { showAddExpenseDialog = true },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      } else {
        items(
          items = uiState.activeVehicleExpenses,
          key = { "expense_${it.id}" },
        ) { expense ->
          ExpenseRowCard(
            expense = expense,
            unitSettings = uiState.unitSettings,
            onDelete = { onDeleteExpense(expense.id) },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      // Section 3: Service & Renewal Reminders
      item(key = "reminders_header") {
        Spacer(modifier = Modifier.height(6.dp))
        GarageSectionHeader(
          title = "Service & Renewal Reminders",
          subtitle = activeVehicle?.let { "Odometer & date alerts for ${it.name}" } ?: "Select a vehicle",
          actionLabel = if (activeVehicle != null) "+ Add Reminder" else null,
          onAction = { showAddReminderDialog = true },
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      if (uiState.activeVehicleReminders.isEmpty()) {
        item(key = "empty_reminders") {
          GarageEmptyCard(
            title = "No reminders scheduled",
            subtitle = if (activeVehicle?.fuelType == FuelType.EV) {
              "Set battery/brake check odometer targets or insurance renewal dates."
            } else {
              "Set oil-change odometer targets or insurance/PUC renewal dates."
            },
            actionLabel = if (activeVehicle != null) "+ Add Reminder" else null,
            onAction = { showAddReminderDialog = true },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      } else {
        items(
          items = uiState.activeVehicleReminders,
          key = { "reminder_${it.id}" },
        ) { reminder ->
          ReminderRowCard(
            reminder = reminder,
            currentOdometerKm = activeVehicle?.currentOdometerKm ?: 0.0,
            unitSettings = uiState.unitSettings,
            onToggleComplete = { onToggleReminderCompleted(reminder) },
            onDelete = { onDeleteReminder(reminder.id) },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      item(key = "profile_global_units") {
        ProfileAndUnitsCard(
          activeFuelType = activeVehicle?.fuelType ?: FuelType.PETROL,
          selectedUnit = uiState.unitSettings.efficiencyUnit,
          selectedCurrency = uiState.unitSettings.currency,
          selectedThemeMode = uiState.unitSettings.themeMode,
          onSelectUnit = onUpdateEfficiencyUnit,
          onSelectCurrency = onUpdateCurrency,
          onSelectThemeMode = onUpdateThemeMode,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      item(key = "offline_backup_restore") {
        OfflineBackupRestoreCard(
          onExportJsonBackup = onExportJsonBackup,
          onImportJsonBackup = onImportJsonBackup,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
    }
  }

  if (showAddVehicleSheet) {
    VehicleEditorBottomSheet(
      onSave = onAddVehicle,
      onDismiss = { showAddVehicleSheet = false },
    )
  }

  editingVehicle?.let { vehicle ->
    VehicleEditorBottomSheet(
      initialVehicle = vehicle,
      onSave = { name, reg, type, fuel, tank, odo, isDefault ->
        onUpdateVehicle(
          vehicle.copy(
            name = name,
            registrationNumber = reg,
            vehicleType = type,
            fuelType = fuel,
            tankCapacityLiters = tank,
            currentOdometerKm = odo,
            isDefault = isDefault,
          ),
        )
      },
      onDismiss = { editingVehicle = null },
    )
  }

  deletingVehicle?.let { vehicle ->
    AlertDialog(
      onDismissRequest = { deletingVehicle = null },
      containerColor = palette.surface,
      title = { Text("Delete ${vehicle.name}?") },
      text = {
        Text("This removes the vehicle and all of its fuel logs, expenses, and service reminders.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteVehicle(vehicle)
            deletingVehicle = null
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = MileoColors.AlertRed,
            contentColor = Color.White,
          ),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingVehicle = null }) {
          Text("Cancel")
        }
      },
    )
  }

  if (showAddExpenseDialog && activeVehicle != null) {
    AddExpenseDialog(
      vehicleId = activeVehicle.id,
      fuelType = activeVehicle.fuelType,
      currentOdometerKm = activeVehicle.currentOdometerKm,
      unitSettings = uiState.unitSettings,
      onSave = onAddExpense,
      onDismiss = { showAddExpenseDialog = false },
    )
  }

  if (showAddReminderDialog && activeVehicle != null) {
    AddReminderDialog(
      vehicleId = activeVehicle.id,
      fuelType = activeVehicle.fuelType,
      currentOdometerKm = activeVehicle.currentOdometerKm,
      unitSettings = uiState.unitSettings,
      onSave = onAddReminder,
      onDismiss = { showAddReminderDialog = false },
    )
  }
}

@Composable
private fun GarageSectionHeader(
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  val palette = MileoTheme.palette
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
        color = palette.inkPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
    }
    if (actionLabel != null && onAction != null) {
      TextButton(onClick = onAction) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          color = palette.brandOrange,
        )
      }
    }
  }
}

@Composable
private fun VehicleGarageCard(
  vehicle: VehicleEntity,
  isActive: Boolean,
  totalSpendInr: Double,
  avgMileage: Double,
  unitSettings: UserUnitSettings,
  onSwitchClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
  canDelete: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onSwitchClick),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(
      width = if (isActive) 1.5.dp else 1.dp,
      color = if (isActive) palette.brandOrange else palette.hairline,
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) palette.brandOrange else palette.orangeSoftBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = vehicleTypeIcon(vehicle.vehicleType),
            contentDescription = vehicle.vehicleType.label,
            tint = if (isActive) Color.White else palette.brandOrange,
            modifier = Modifier.size(24.dp),
          )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = vehicle.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${vehicle.registrationNumber} · ${vehicle.vehicleType.label} · ${vehicle.fuelType.label}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onSwitchClick),
          shape = RoundedCornerShape(50),
          color = if (isActive) palette.emeraldSoftBg else palette.orangeSoftBg,
        ) {
          Text(
            text = if (isActive) "Active" else "Switch",
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) MileoColors.EmeraldGreen else palette.brandOrange,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      HorizontalDivider(color = palette.hairline)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
        val convertedOdo = UnitFormatter.formatDistance(vehicle.currentOdometerKm, unitSettings.efficiencyUnit)
        val (capLabel, capValue) = when (vehicle.fuelType) {
          FuelType.EV -> {
            val dec = if (vehicle.tankCapacityLiters % 1.0 != 0.0) 1 else 0
            "BATTERY" to "${formatDecimal(vehicle.tankCapacityLiters, dec)} ${vehicle.fuelType.unit}"
          }
          FuelType.CNG -> {
            val dec = if (vehicle.tankCapacityLiters % 1.0 != 0.0) 1 else 0
            "CYLINDER" to "${formatDecimal(vehicle.tankCapacityLiters, dec)} ${vehicle.fuelType.unit}"
          }
          else -> "TANK" to "${formatDecimal(vehicle.tankCapacityLiters, 0)} ${vehicle.fuelType.unit}"
        }
        val avgDisplay = if (avgMileage > 0.0) {
          val (effVal, effUnit) = UnitFormatter.formatEfficiency(avgMileage, vehicle.fuelType, unitSettings.efficiencyUnit)
          "$effVal $effUnit"
        } else {
          "--"
        }

        GarageMetricTile("ODOMETER", "${formatGroupedNumber(convertedOdo)} $distUnit", modifier = Modifier.weight(1.1f))
        GarageMetricTile(capLabel, capValue, modifier = Modifier.weight(0.85f))
        GarageMetricTile("AVG", avgDisplay, modifier = Modifier.weight(1.05f))
        GarageMetricTile("TOTAL SPEND", UnitFormatter.formatCurrency(totalSpendInr, unitSettings.currency, 0), modifier = Modifier.weight(0.95f))

        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          IconButton(onClick = onEditClick, modifier = Modifier.size(40.dp)) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Edit vehicle",
              tint = palette.inkSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
          if (canDelete) {
            IconButton(onClick = onDeleteClick, modifier = Modifier.size(40.dp)) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete vehicle",
                tint = MileoColors.AlertRed,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GarageMetricTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Column(
    modifier = modifier.padding(end = 4.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = palette.inkMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
      color = palette.inkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun OwnershipCostSummaryCard(
  fuelSpendInr: Double,
  expenseSpendInr: Double,
  totalCostPerKmInr: Double,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val spendLabel = when (fuelType) {
    FuelType.EV -> "CHARGING SPEND"
    FuelType.CNG -> "CNG SPEND"
    else -> "FUEL SPEND"
  }
  val isImperial = unitSettings.efficiencyUnit.isImperialDistance
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  val costPerDistance = if (isImperial) totalCostPerKmInr / 0.621371 else totalCostPerKmInr

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(spendLabel, style = MaterialTheme.typography.labelSmall, color = palette.inkMuted)
        Text(
          UnitFormatter.formatCurrency(fuelSpendInr, unitSettings.currency, 0),
          style = MileoNumericStyles.RowAmount,
          color = palette.inkPrimary,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("MAINTENANCE", style = MaterialTheme.typography.labelSmall, color = palette.inkMuted)
        Text(
          UnitFormatter.formatCurrency(expenseSpendInr, unitSettings.currency, 0),
          style = MileoNumericStyles.RowAmount,
          color = palette.inkPrimary,
        )
      }
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = if (isImperial) "TOTAL COST/MI" else "TOTAL COST/KM",
          style = MaterialTheme.typography.labelSmall,
          color = palette.brandOrange,
        )
        Text(
          text = if (totalCostPerKmInr > 0.0) {
            "${UnitFormatter.formatCurrency(costPerDistance, unitSettings.currency, 2)}/$distUnit"
          } else {
            "${unitSettings.currency.symbol.trim()}--"
          },
          style = MileoNumericStyles.RowAmount,
          color = palette.brandOrange,
        )
      }
    }
  }
}

@Composable
private fun ExpenseRowCard(
  expense: ExpenseEntity,
  unitSettings: UserUnitSettings,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(palette.orangeSoftBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Build,
          contentDescription = null,
          tint = palette.brandOrange,
          modifier = Modifier.size(19.dp),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.canvas,
          ) {
            Text(
              text = expense.category.label.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkSecondary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(
            text = formatDateShort(expense.timestampEpochMs),
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = expense.title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = palette.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val meta = buildString {
          expense.odometerKm?.let {
            val converted = UnitFormatter.formatDistance(it, unitSettings.efficiencyUnit)
            append("${formatGroupedNumber(converted)} $distUnit")
          }
          if (expense.notes.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(expense.notes)
          }
        }
        if (meta.isNotBlank()) {
          Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      Text(
        text = UnitFormatter.formatCurrency(expense.amountInr, unitSettings.currency, 0),
        style = MileoNumericStyles.RowAmount,
        color = palette.inkPrimary,
      )

      IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete expense",
          tint = palette.inkMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun ReminderRowCard(
  reminder: ServiceReminderEntity,
  currentOdometerKm: Double,
  unitSettings: UserUnitSettings,
  onToggleComplete: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  var expanded by remember { mutableStateOf(false) }
  val kmRemaining = reminder.dueOdometerKm?.let { it - currentOdometerKm }
  val isKmOverdue = kmRemaining != null && kmRemaining <= 0.0
  val isDateOverdue = reminder.dueDateEpochMs != null && reminder.dueDateEpochMs < System.currentTimeMillis()
  val isUrgent = !reminder.isCompleted && (isKmOverdue || isDateOverdue)

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable { expanded = !expanded },
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(
      width = if (isUrgent) 1.25.dp else 1.dp,
      color = if (isUrgent) MileoColors.AlertRed.copy(alpha = 0.5f) else palette.hairline,
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
      IconButton(
        onClick = onToggleComplete,
        modifier = Modifier.size(36.dp),
      ) {
        Icon(
          imageVector = if (reminder.isCompleted) {
            Icons.Rounded.CheckCircle
          } else {
            Icons.Rounded.RadioButtonUnchecked
          },
          contentDescription = if (reminder.isCompleted) "Mark pending" else "Mark done",
          tint = if (reminder.isCompleted) MileoColors.EmeraldGreen else palette.brandOrange,
          modifier = Modifier.size(24.dp),
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = reminder.title,
          style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Bold,
            textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
          ),
          color = if (reminder.isCompleted) palette.inkMuted else palette.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(3.dp))

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (kmRemaining != null) {
            val convertedRemaining = UnitFormatter.formatDistance(kmRemaining, unitSettings.efficiencyUnit)
            val label = if (kmRemaining >= 0) {
              "${formatGroupedNumber(convertedRemaining)} $distUnit left"
            } else {
              "${formatGroupedNumber(abs(convertedRemaining))} $distUnit overdue"
            }
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (isKmOverdue && !reminder.isCompleted) palette.alertRedSoftBg else palette.canvas,
            ) {
              Text(
                text = label,
                style = MileoNumericStyles.BadgeNumber,
                color = if (isKmOverdue && !reminder.isCompleted) MileoColors.AlertRed else palette.inkSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
              )
            }
          }

          reminder.dueDateEpochMs?.let { dueEpoch ->
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (isDateOverdue && !reminder.isCompleted) palette.alertRedSoftBg else palette.canvas,
            ) {
              Text(
                text = formatDueDateCountdown(dueEpoch),
                style = MileoNumericStyles.BadgeNumber,
                color = if (isDateOverdue && !reminder.isCompleted) MileoColors.AlertRed else palette.inkSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
              )
            }
          }
        }

        if (reminder.notes.isNotBlank() && !expanded) {
          Spacer(modifier = Modifier.height(3.dp))
          Text(
            text = reminder.notes,
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete reminder",
          tint = palette.inkMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    if (expanded) {
      HorizontalDivider(color = palette.hairline)

      reminder.dueOdometerKm?.let { dueKm ->
        val startKm = reminder.startOdometerKm
          ?: reminder.intervalKm?.let { (dueKm - it).coerceAtLeast(0.0) }
          ?: 0.0
        val span = (dueKm - startKm).coerceAtLeast(1.0)
        val progress = ((currentOdometerKm - startKm) / span).toFloat().coerceIn(0f, 1f)
        val barColor = if (isKmOverdue && !reminder.isCompleted) {
          MileoColors.AlertRed
        } else {
          palette.brandOrange
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Interval Progress",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            Text(
              text = "${formatGroupedNumber(UnitFormatter.formatDistance(currentOdometerKm, unitSettings.efficiencyUnit))} / ${formatGroupedNumber(UnitFormatter.formatDistance(dueKm, unitSettings.efficiencyUnit))} $distUnit",
              style = MileoNumericStyles.BadgeNumber,
              color = palette.inkSecondary,
            )
          }
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(palette.hairline),
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(progress)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(barColor),
            )
          }
        }
      }

      if (reminder.notes.isNotBlank()) {
        Text(
          text = reminder.notes,
          style = MaterialTheme.typography.bodySmall,
          color = palette.inkSecondary,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onToggleComplete) {
          Text(
            text = if (reminder.isCompleted) "Reset" else "Mark Done",
            fontWeight = FontWeight.SemiBold,
            color = if (reminder.isCompleted) palette.inkSecondary else palette.brandOrange,
          )
        }
      }
    }
  }
}
}

@Composable
private fun GarageEmptyCard(
  title: String,
  subtitle: String,
  actionLabel: String?,
  onAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = palette.inkPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.inkMuted)
      if (actionLabel != null) {
        TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) {
          Text(actionLabel, color = palette.brandOrange)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddExpenseDialog(
  vehicleId: Long,
  fuelType: FuelType,
  currentOdometerKm: Double,
  unitSettings: UserUnitSettings,
  onSave: (ExpenseEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val currencySymbol = unitSettings.currency.symbol.trim()
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  val isImperial = unitSettings.efficiencyUnit.isImperialDistance
  val categories = remember(fuelType) {
    if (fuelType == FuelType.EV) {
      ExpenseCategory.entries.filter { it != ExpenseCategory.PUC }
    } else {
      ExpenseCategory.entries
    }
  }
  var category by remember(categories) { mutableStateOf(ExpenseCategory.SERVICE) }
  var title by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var odometerText by remember(currentOdometerKm, isImperial) {
    mutableStateOf(formatDecimal(UnitFormatter.formatDistance(currentOdometerKm, unitSettings.efficiencyUnit), 0))
  }
  var notes by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    title = { Text("Add Ownership Expense", style = MaterialTheme.typography.headlineSmall) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          categories.forEach { cat ->
            FilterChip(
              selected = cat == category,
              onClick = { category = cat },
              label = { Text(cat.label) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.orangeSoftBg,
                selectedLabelColor = palette.brandOrange,
              ),
            )
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = {
            title = it
            errorText = null
          },
          label = {
            Text(
              if (fuelType == FuelType.EV) {
                "Title (e.g. Brake Service / Tire Rotation)"
              } else {
                "Title (e.g. Periodic Oil Change)"
              },
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = amountText,
            onValueChange = {
              amountText = it
              errorText = null
            },
            label = { Text("Amount ($currencySymbol)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
          )
          OutlinedTextField(
            value = odometerText,
            onValueChange = { odometerText = it },
            label = { Text("Odo ($distUnit)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
          )
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes (optional)") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        errorText?.let {
          Text(it, style = MaterialTheme.typography.bodySmall, color = MileoColors.AlertRed)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val trimmedTitle = title.trim()
          val amount = amountText.toDoubleOrNull()
          val enteredOdo = odometerText.takeIf { it.isNotBlank() }?.toDoubleOrNull()
          val odoKm = enteredOdo?.let { if (isImperial) it / 0.621371 else it }
          when {
            trimmedTitle.isBlank() -> errorText = "Enter an expense title"
            amount == null || amount <= 0.0 -> errorText = "Enter a valid $currencySymbol amount"
            else -> {
              onSave(
                ExpenseEntity(
                  vehicleId = vehicleId,
                  category = category,
                  title = trimmedTitle,
                  amountInr = amount,
                  odometerKm = odoKm,
                  timestampEpochMs = System.currentTimeMillis(),
                  notes = notes.trim(),
                ),
              )
              onDismiss()
            }
          }
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.brandOrange,
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text("Save Expense")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddReminderDialog(
  vehicleId: Long,
  fuelType: FuelType,
  currentOdometerKm: Double,
  unitSettings: UserUnitSettings,
  onSave: (ServiceReminderEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  val isImperial = unitSettings.efficiencyUnit.isImperialDistance
  var title by remember { mutableStateOf("") }
  var dueOdometerText by remember(currentOdometerKm, isImperial) {
    val defaultDueKm = currentOdometerKm + 1000.0
    mutableStateOf(formatDecimal(UnitFormatter.formatDistance(defaultDueKm, unitSettings.efficiencyUnit), 0))
  }
  var dueInDays by remember { mutableStateOf<Int?>(30) }
  var notes by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.NotificationsActive,
          contentDescription = null,
          tint = palette.brandOrange,
        )
        Text("Add Service Reminder", style = MaterialTheme.typography.headlineSmall)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = {
            title = it
            errorText = null
          },
          label = {
            Text(
              if (fuelType == FuelType.EV) {
                "Reminder Title (e.g. Cabin Filter & Tire Rotation)"
              } else {
                "Reminder Title (e.g. Engine Oil & Filter)"
              },
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        OutlinedTextField(
          value = dueOdometerText,
          onValueChange = { dueOdometerText = it },
          label = { Text("Due Odometer $distUnit (optional)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        Text(
          text = "Due Date Preset",
          style = MaterialTheme.typography.labelLarge,
          color = palette.inkSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf(null to "No Date", 15 to "+15 Days", 30 to "+1 Month", 90 to "+3 Months", 180 to "+6 Months")
            .forEach { (days, label) ->
              FilterChip(
                selected = dueInDays == days,
                onClick = { dueInDays = days },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = palette.orangeSoftBg,
                  selectedLabelColor = palette.brandOrange,
                ),
              )
            }
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Checklist / Notes (optional)") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        errorText?.let {
          Text(it, style = MaterialTheme.typography.bodySmall, color = MileoColors.AlertRed)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val trimmedTitle = title.trim()
          val enteredDueOdo = dueOdometerText.takeIf { it.isNotBlank() }?.toDoubleOrNull()
          val dueOdoKm = enteredDueOdo?.let { if (isImperial) it / 0.621371 else it }
          val dueEpoch = dueInDays?.let { System.currentTimeMillis() + it * DAY_MS }
          when {
            trimmedTitle.isBlank() -> errorText = "Enter a reminder title"
            dueOdoKm == null && dueEpoch == null -> errorText = "Set a due odometer or due date"
            else -> {
              val computedInterval = dueOdoKm?.let { (it - currentOdometerKm).takeIf { d -> d > 0.0 } } ?: 5000.0
              onSave(
                ServiceReminderEntity(
                  vehicleId = vehicleId,
                  title = trimmedTitle,
                  dueOdometerKm = dueOdoKm,
                  dueDateEpochMs = dueEpoch,
                  startOdometerKm = currentOdometerKm,
                  intervalKm = computedInterval,
                  isCompleted = false,
                  notes = notes.trim(),
                ),
              )
              onDismiss()
            }
          }
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.brandOrange,
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text("Save Reminder")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileAndUnitsCard(
  activeFuelType: FuelType,
  selectedUnit: EfficiencyUnit,
  selectedCurrency: CurrencyOption,
  selectedThemeMode: AppThemeMode,
  onSelectUnit: (EfficiencyUnit) -> Unit,
  onSelectCurrency: (CurrencyOption) -> Unit,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Profile & Global Units",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = palette.inkPrimary,
      )
      Text(
        text = if (activeFuelType == FuelType.EV || activeFuelType == FuelType.CNG) {
          "Distance & Efficiency System (${activeFuelType.label})"
        } else {
          "Efficiency Unit"
        },
        style = MaterialTheme.typography.labelMedium,
        color = palette.inkSecondary,
      )
      if (activeFuelType == FuelType.EV || activeFuelType == FuelType.CNG) {
        val metricSelected = !selectedUnit.isImperialDistance
        val unitNoun = if (activeFuelType == FuelType.EV) "kWh" else "kg"
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            true to "Metric (km/$unitNoun)",
            false to "Imperial (mi/$unitNoun)",
          ).forEach { (isMetric, label) ->
            val isSelected = isMetric == metricSelected
            Surface(
              onClick = {
                onSelectUnit(if (isMetric) EfficiencyUnit.KM_PER_L else EfficiencyUnit.MPG_US)
              },
              shape = RoundedCornerShape(12.dp),
              color = if (isSelected) palette.brandOrange else palette.canvas,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = if (isSelected) Color.White else palette.inkPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          EfficiencyUnit.entries.forEach { unit ->
            val isSelected = unit == selectedUnit
            Surface(
              onClick = { onSelectUnit(unit) },
              shape = RoundedCornerShape(12.dp),
              color = if (isSelected) palette.brandOrange else palette.canvas,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
                Text(
                  text = unit.chipLabel,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = if (isSelected) Color.White else palette.inkPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
      }
      Text(
        text = "Appearance",
        style = MaterialTheme.typography.labelMedium,
        color = palette.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppThemeMode.entries.forEach { mode ->
          val isSelected = mode == selectedThemeMode
          Surface(
            onClick = { onSelectThemeMode(mode) },
            shape = RoundedCornerShape(12.dp),
            color = if (isSelected) palette.brandOrange else palette.canvas,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 42.dp),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) Color.White else palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
      Text(
        text = "Currency",
        style = MaterialTheme.typography.labelMedium,
        color = palette.inkSecondary,
      )
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 3,
      ) {
        CurrencyOption.entries.forEach { currency ->
          val isSelected = currency == selectedCurrency
          Surface(
            onClick = { onSelectCurrency(currency) },
            shape = RoundedCornerShape(12.dp),
            color = if (isSelected) palette.brandOrange else palette.canvas,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 42.dp),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
              Text(
                text = "${currency.code} (${currency.symbol.trim()})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) Color.White else palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun OfflineBackupRestoreCard(
  onExportJsonBackup: suspend () -> String,
  onImportJsonBackup: suspend (String) -> Result<Int>,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var statusMessage by remember { mutableStateOf<String?>(null) }

  val restoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val result = runCatching {
        val json = withContext(Dispatchers.IO) {
          context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Unable to read selected file")
        }
        onImportJsonBackup(json).getOrThrow()
      }
      statusMessage = result.fold(
        onSuccess = { count -> "Restored $count records from JSON backup." },
        onFailure = { err -> err.localizedMessage ?: "Failed to restore JSON backup." },
      )
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Offline Backup & Restore",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = palette.inkPrimary,
      )
      Text(
        text = "Export your entire garage, fuel logs, expenses, and reminders to a local JSON file or restore from a backup.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = {
            scope.launch {
              runCatching {
                val json = onExportJsonBackup()
                val file = withContext(Dispatchers.IO) {
                  File(context.cacheDir, "mileo_backup.json").apply { writeText(json) }
                }
                val uri = FileProvider.getUriForFile(
                  context,
                  "${context.packageName}.fileprovider",
                  file,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "application/json"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Export Mileo JSON Backup"))
              }.onFailure { err ->
                statusMessage = err.localizedMessage ?: "Failed to export JSON backup."
              }
            }
          },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.brandOrange,
            contentColor = Color.White,
          ),
        ) {
          Text("Export JSON")
        }
        OutlinedButton(
          onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Restore JSON")
        }
      }
      statusMessage?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.labelSmall,
          color = palette.inkSecondary,
        )
      }
    }
  }
}
