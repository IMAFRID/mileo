package com.mileo.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.mileo.app.data.model.FuelType
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoTheme

private val IndianPumpBrands = listOf(
  "IndianOil",
  "BPCL",
  "HPCL",
  "Shell",
  "Jio-BP",
  "Nayara",
  "Independent",
)

private val IndianEvChargerBrands = listOf(
  "Ather Grid",
  "Tata Power",
  "Zeon",
  "Statiq",
  "Jio-BP Pulse",
  "Independent",
)

private val IndianCngBrands = listOf(
  "MGL",
  "IGL",
  "GAIL",
  "Adani CNG",
  "IndianOil",
  "BPCL",
  "Independent",
)

/**
 * Shared quick-add Station / Charger dialog used by both Scan & Log and Pumps/Chargers screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddStationDialog(
  initialBrand: String? = null,
  fuelType: FuelType = FuelType.PETROL,
  onSave: (name: String, brand: String, area: String, notes: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val brandOptions = remember(fuelType) {
    when (fuelType) {
      FuelType.EV -> IndianEvChargerBrands
      FuelType.CNG -> IndianCngBrands
      FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> IndianPumpBrands
    }
  }
  val resolvedInitialBrand = remember(initialBrand, brandOptions) {
    brandOptions.firstOrNull { brand ->
      initialBrand != null && brand.equals(initialBrand.trim(), ignoreCase = true)
    } ?: initialBrand?.takeIf { it.isNotBlank() } ?: brandOptions.first()
  }

  var brand by remember(resolvedInitialBrand) { mutableStateOf(resolvedInitialBrand) }
  var name by remember { mutableStateOf("") }
  var area by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val dialogTitle = when (fuelType) {
    FuelType.EV -> "Add Charger"
    FuelType.CNG -> "Add CNG Station"
    FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Add Fuel Pump"
  }
  val namePlaceholder = when (fuelType) {
    FuelType.EV -> "Charger Name (e.g. $brand - Indiranagar)"
    FuelType.CNG -> "Station Name (e.g. $brand - Indiranagar)"
    FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Pump Name (e.g. $brand - Indiranagar)"
  }
  val notesPlaceholder = when (fuelType) {
    FuelType.EV -> "Notes (optional, e.g. 60 kW CCS2 fast charger)"
    FuelType.CNG -> "Notes (optional, e.g. High-pressure CNG dispenser)"
    FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Notes (optional, e.g. XP95 nozzle)"
  }
  val saveButtonLabel = when (fuelType) {
    FuelType.EV -> "Save Charger"
    FuelType.CNG -> "Save Station"
    FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Save Pump"
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    titleContentColor = palette.inkPrimary,
    textContentColor = palette.inkSecondary,
    title = {
      Text(
        text = dialogTitle,
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = if (fuelType == FuelType.EV) "Select Network" else "Select Brand",
          style = MaterialTheme.typography.labelLarge,
          color = palette.inkSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          brandOptions.forEach { option ->
            val selected = brand.equals(option, ignoreCase = true)
            FilterChip(
              selected = selected,
              onClick = { brand = option },
              label = { Text(option) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.orangeSoftBg,
                selectedLabelColor = palette.brandOrange,
              ),
            )
          }
        }

        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            errorText = null
          },
          label = { Text(namePlaceholder) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        OutlinedTextField(
          value = area,
          onValueChange = {
            area = it
            errorText = null
          },
          label = { Text("Locality / Road (e.g. 100ft Rd, Bengaluru)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text(notesPlaceholder) },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        )

        errorText?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MileoColors.AlertRed,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val trimmedName = name.trim()
          val trimmedArea = area.trim()
          when {
            trimmedName.isBlank() -> errorText = if (fuelType == FuelType.EV) {
              "Enter a charger name"
            } else {
              "Enter a station name"
            }
            trimmedArea.isBlank() -> errorText = "Enter locality or road name"
            else -> {
              onSave(trimmedName, brand.trim(), trimmedArea, notes.trim())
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
        Text(saveButtonLabel)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = palette.inkMuted)
      }
    },
  )
}
