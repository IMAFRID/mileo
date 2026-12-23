package com.mileo.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ElectricCar
import androidx.compose.material.icons.rounded.ElectricMoped
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.data.model.VehicleType
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme

/** Maps [VehicleType] to a crisp rounded icon. */
fun vehicleTypeIcon(vehicleType: VehicleType): ImageVector = when (vehicleType) {
  VehicleType.BIKE -> Icons.Rounded.TwoWheeler
  VehicleType.SCOOTER -> Icons.Rounded.ElectricMoped
  VehicleType.HYBRID -> Icons.Rounded.ElectricCar
  VehicleType.CAR, VehicleType.SUV -> Icons.Rounded.DirectionsCar
}

/**
 * Swiggy-style bottom sheet for fast multi-vehicle switching and quick vehicle creation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleSwitcherBottomSheet(
  vehicles: List<VehicleEntity>,
  activeVehicleId: Long?,
  onSelectVehicle: (Long) -> Unit,
  onAddVehicleClick: () -> Unit,
  onDismiss: () -> Unit,
  unitSettings: UserUnitSettings = UserUnitSettings(),
) {
  val palette = MileoTheme.palette
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.inkPrimary,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Switch Vehicle",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.inkPrimary,
          )
          Text(
            text = "All vehicle logs, charts & reminders update instantly",
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = palette.orangeSoftBg,
        ) {
          Text(
            text = "${vehicles.size} ${if (vehicles.size == 1) "Vehicle" else "Vehicles"}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.brandOrange,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      HorizontalDivider(color = palette.hairline)

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        vehicles.forEach { vehicle ->
          val isSelected = vehicle.id == activeVehicleId
          val vPalette = com.mileo.app.ui.theme.paletteForFuelType(vehicle.fuelType, palette.isDark)
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .clickable {
                onSelectVehicle(vehicle.id)
                onDismiss()
              },
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) vPalette.orangeSoftBg else palette.canvas,
            border = BorderStroke(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) vPalette.brandOrange else palette.hairline,
            ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (isSelected) vPalette.brandOrange else vPalette.orangeSoftBg),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = vehicleTypeIcon(vehicle.vehicleType),
                  contentDescription = vehicle.vehicleType.label,
                  tint = if (isSelected) Color.White else vPalette.brandOrange,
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
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = vehicle.registrationNumber,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = palette.inkSecondary,
                  )
                  Text("•", color = palette.inkMuted)
                  Text(
                    text = "${vehicle.vehicleType.label} · ${vehicle.fuelType.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted,
                  )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val convertedOdo = UnitFormatter.formatDistance(
                  vehicle.currentOdometerKm,
                  unitSettings.efficiencyUnit,
                )
                val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
                val capacityText = when (vehicle.fuelType) {
                  FuelType.EV -> {
                    val decimals = if (vehicle.tankCapacityLiters % 1.0 != 0.0) 1 else 0
                    "Battery ${formatDecimal(vehicle.tankCapacityLiters, decimals)} ${vehicle.fuelType.unit}"
                  }
                  FuelType.CNG -> "Cylinder ${formatDecimal(vehicle.tankCapacityLiters, 0)} ${vehicle.fuelType.unit}"
                  FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL ->
                    "Tank ${formatDecimal(vehicle.tankCapacityLiters, 0)} ${vehicle.fuelType.unit}"
                }
                Text(
                  text = "Odo ${formatGroupedNumber(convertedOdo)} $distUnit · $capacityText",
                  style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                  color = palette.inkMuted,
                )
              }

              if (isSelected) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = "Active vehicle",
                  tint = palette.brandOrange,
                  modifier = Modifier.size(24.dp),
                )
              }
            }
          }
        }
      }

      OutlinedButton(
        onClick = {
          onDismiss()
          onAddVehicleClick()
        },
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.25.dp, palette.brandOrange),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.brandOrange),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Add New Vehicle",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

/**
 * Reusable modal bottom sheet to add a new vehicle or edit an existing vehicle in the garage.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VehicleEditorBottomSheet(
  initialVehicle: VehicleEntity? = null,
  onSave: (
    name: String,
    registrationNumber: String,
    vehicleType: VehicleType,
    fuelType: FuelType,
    tankCapacityLiters: Double,
    currentOdometerKm: Double,
    isDefault: Boolean,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var name by remember(initialVehicle) { mutableStateOf(initialVehicle?.name.orEmpty()) }
  var regNumber by remember(initialVehicle) {
    mutableStateOf(initialVehicle?.registrationNumber.orEmpty())
  }
  var vehicleType by remember(initialVehicle) {
    mutableStateOf(initialVehicle?.vehicleType ?: VehicleType.BIKE)
  }
  var fuelType by remember(initialVehicle) {
    mutableStateOf(initialVehicle?.fuelType ?: FuelType.PETROL)
  }
  var tankCapacityText by remember(initialVehicle) {
    mutableStateOf(initialVehicle?.tankCapacityLiters?.let { formatDecimal(it, 1) } ?: "15.0")
  }
  var odometerText by remember(initialVehicle) {
    mutableStateOf(initialVehicle?.currentOdometerKm?.let { formatDecimal(it, 0) } ?: "0")
  }
  var isDefault by remember(initialVehicle) { mutableStateOf(initialVehicle?.isDefault ?: false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.inkPrimary,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (initialVehicle == null) "Add Vehicle" else "Edit Vehicle",
        style = MaterialTheme.typography.headlineMedium,
        color = palette.inkPrimary,
      )

      OutlinedTextField(
        value = name,
        onValueChange = {
          name = it
          validationError = null
        },
        label = { Text("Vehicle Name (e.g. Honda CB350 RS)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      OutlinedTextField(
        value = regNumber,
        onValueChange = {
          regNumber = it.uppercase()
          validationError = null
        },
        label = { Text("Registration Plate (e.g. KA 01 MG 4821)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      Text(
        text = "Vehicle Category",
        style = MaterialTheme.typography.labelLarge,
        color = palette.inkSecondary,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        VehicleType.entries.forEach { type ->
          val selected = type == vehicleType
          FilterChip(
            selected = selected,
            onClick = { vehicleType = type },
            label = { Text(type.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = palette.orangeSoftBg,
              selectedLabelColor = palette.brandOrange,
            ),
          )
        }
      }

      Text(
        text = "Fuel Type",
        style = MaterialTheme.typography.labelLarge,
        color = palette.inkSecondary,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FuelType.entries.forEach { type ->
          val selected = type == fuelType
          FilterChip(
            selected = selected,
            onClick = { fuelType = type },
            label = { Text(type.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = palette.orangeSoftBg,
              selectedLabelColor = palette.brandOrange,
            ),
          )
        }
      }

      val capacityFieldLabel = when (fuelType) {
        FuelType.EV -> "Battery (${fuelType.unit})"
        FuelType.CNG -> "Cylinder (${fuelType.unit})"
        FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Tank (${fuelType.unit})"
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = tankCapacityText,
          onValueChange = {
            tankCapacityText = it
            validationError = null
          },
          label = { Text(capacityFieldLabel) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        )
        OutlinedTextField(
          value = odometerText,
          onValueChange = {
            odometerText = it
            validationError = null
          },
          label = { Text("Odometer (km)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        )
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.canvas,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Set as Default Vehicle",
              style = MaterialTheme.typography.titleSmall,
              color = palette.inkPrimary,
            )
            Text(
              text = "Opens automatically when Mileo launches",
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }
          Switch(
            checked = isDefault,
            onCheckedChange = { isDefault = it },
            colors = SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = palette.brandOrange,
            ),
          )
        }
      }

      validationError?.let { error ->
        Text(
          text = error,
          style = MaterialTheme.typography.bodySmall,
          color = MileoColors.AlertRed,
        )
      }

      Button(
        onClick = {
          val trimmedName = name.trim()
          val trimmedReg = regNumber.trim()
          val tank = tankCapacityText.toDoubleOrNull()
          val odo = odometerText.toDoubleOrNull() ?: 0.0
          when {
            trimmedName.isBlank() -> validationError = "Please enter a vehicle name"
            trimmedReg.isBlank() -> validationError = "Please enter registration plate"
            tank == null || tank <= 0.0 -> validationError = when (fuelType) {
              FuelType.EV -> "Enter a valid battery capacity"
              FuelType.CNG -> "Enter a valid cylinder capacity"
              FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Enter a valid tank capacity"
            }
            odo < 0.0 -> validationError = "Odometer cannot be negative"
            else -> {
              onSave(trimmedName, trimmedReg, vehicleType, fuelType, tank, odo, isDefault)
              onDismiss()
            }
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.brandOrange,
          contentColor = Color.White,
        ),
      ) {
        Text(
          text = if (initialVehicle == null) "Save Vehicle" else "Update Vehicle",
          style = MileoNumericStyles.RowAmount.copy(color = Color.White),
        )
      }
    }
  }
}
