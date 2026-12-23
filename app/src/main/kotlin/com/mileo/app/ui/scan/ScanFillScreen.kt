package com.mileo.app.ui.scan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.mileo.app.MileoApplication
import com.mileo.app.camera.FuelCameraCaptureDialog
import com.mileo.app.data.model.AppThemeMode
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.ocr.DispenserOcrResult
import com.mileo.app.ocr.OcrConfidence
import com.mileo.app.ui.components.AddStationDialog
import com.mileo.app.ui.components.DensityBisGauge
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.components.formatGroupedNumber
import com.mileo.app.ui.components.vehicleTypeIcon
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme

private enum class ScanCaptureTarget {
  DISPENSER,
  ODOMETER,
}

/**
 * Swiggy-checkout-style dual-photo Scan & Log Fuel flow with live math sync,
 * BIS density gauge, odometer delta, and live mileage estimation before saving.
 */
@Composable
fun ScanFillScreen(
  initialVehicleId: Long?,
  onClose: () -> Unit,
  onSaved: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val container = remember(context) { MileoApplication.container(context) }
  val viewModel: ScanFillViewModel = viewModel(
    key = "scan_fill_${initialVehicleId ?: 0L}",
    factory = ScanFillViewModel.factory(
      repository = container.repository,
      ocrCoordinator = container.ocrCoordinator,
      initialVehicleId = initialVehicleId,
      preferencesStore = container.preferencesStore,
    ),
  )
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val unitSettings by container.preferencesStore.settings.collectAsStateWithLifecycle()

  LaunchedEffect(state.savedSuccessfully) {
    if (state.savedSuccessfully) {
      onSaved()
    }
  }

  val isDarkTheme = when (unitSettings.themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
  }

  MileoTheme(
    darkTheme = isDarkTheme,
    fuelType = state.selectedVehicle?.fuelType ?: FuelType.PETROL,
  ) {
    ScanFillContent(
      state = state,
      unitSettings = unitSettings,
      onClose = onClose,
      onSelectVehicle = viewModel::selectVehicle,
      onDispenserPhotoPicked = { uri -> viewModel.onDispenserPhotoSelected(context, uri) },
      onOdometerPhotoPicked = { uri -> viewModel.onOdometerPhotoSelected(context, uri) },
      onTotalAmountChanged = viewModel::onTotalAmountChanged,
      onPricePerLiterChanged = viewModel::onPricePerLiterChanged,
      onLitersChanged = viewModel::onLitersChanged,
      onDensityChanged = viewModel::onDensityChanged,
      onOdometerChanged = viewModel::onOdometerChanged,
      onToggleTripMeterMode = viewModel::onToggleTripMeterMode,
      onTripDistanceChanged = viewModel::onTripDistanceChanged,
      onApplyOdoCandidate = viewModel::applyOdometerCandidate,
      onSelectFillType = viewModel::selectFillType,
      onToggleMissedPreviousFill = viewModel::onToggleMissedPreviousFill,
      onSelectStation = viewModel::selectStation,
      onStationNameOverrideChanged = viewModel::onStationNameOverrideChanged,
      onAddQuickStation = viewModel::addQuickStation,
      onNotesChanged = viewModel::onNotesChanged,
      onSaveClick = viewModel::saveFillUp,
      modifier = modifier,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanFillContent(
  state: ScanFillUiState,
  unitSettings: UserUnitSettings = UserUnitSettings(),
  onClose: () -> Unit,
  onSelectVehicle: (Long) -> Unit,
  onDispenserPhotoPicked: (android.net.Uri) -> Unit,
  onOdometerPhotoPicked: (android.net.Uri) -> Unit,
  onTotalAmountChanged: (String) -> Unit,
  onPricePerLiterChanged: (String) -> Unit,
  onLitersChanged: (String) -> Unit,
  onDensityChanged: (String) -> Unit,
  onOdometerChanged: (String) -> Unit,
  onToggleTripMeterMode: (Boolean) -> Unit,
  onTripDistanceChanged: (String) -> Unit,
  onApplyOdoCandidate: (Double) -> Unit,
  onSelectFillType: (FillType) -> Unit,
  onToggleMissedPreviousFill: (Boolean) -> Unit,
  onSelectStation: (Long?) -> Unit,
  onStationNameOverrideChanged: (String) -> Unit,
  onAddQuickStation: (name: String, brand: String, area: String, notes: String) -> Unit,
  onNotesChanged: (String) -> Unit,
  onSaveClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  var activeCameraTarget by remember { mutableStateOf<ScanCaptureTarget?>(null) }
  var showNewStationDialog by remember { mutableStateOf(false) }
  var showVehicleMenu by remember { mutableStateOf(false) }

  val dispenserGalleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) onDispenserPhotoPicked(uri)
  }

  val odometerGalleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) onOdometerPhotoPicked(uri)
  }

  val activeVehicle = state.selectedVehicle
  val fuelType = activeVehicle?.fuelType ?: FuelType.PETROL
  val fuelUnit = fuelType.unit
  val currency = unitSettings.currency

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = palette.canvas,
    topBar = {
      Surface(color = palette.surface) {
        Column {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              IconButton(onClick = onClose) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Close",
                  tint = palette.inkPrimary,
                )
              }
              Column {
                Text(
                  text = if (fuelType == FuelType.EV) "Scan & Log Charge" else "Scan & Log Fill-Up",
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                  color = palette.inkPrimary,
                )
                Text(
                  text = when (fuelType) {
                    FuelType.EV -> "Dual-photo OCR · EV charging & odometer"
                    FuelType.CNG -> "Dual-photo OCR · CNG fill & odometer"
                    else -> "Dual-photo OCR + BIS density check"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.inkMuted,
                )
              }
            }

            if (activeVehicle != null) {
              Box {
                Surface(
                  modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = state.vehicles.size > 1) { showVehicleMenu = true },
                  shape = RoundedCornerShape(50),
                  color = palette.orangeSoftBg,
                  border = BorderStroke(1.dp, palette.brandOrange.copy(alpha = 0.4f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(
                      imageVector = vehicleTypeIcon(activeVehicle.vehicleType),
                      contentDescription = null,
                      tint = palette.brandOrange,
                      modifier = Modifier.size(15.dp),
                    )
                    Text(
                      text = activeVehicle.name,
                      style = MaterialTheme.typography.labelMedium,
                      color = palette.brandOrange,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.widthIn(max = 120.dp),
                    )
                    if (state.vehicles.size > 1) {
                      Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Change vehicle",
                        tint = palette.brandOrange,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }

                DropdownMenu(
                  expanded = showVehicleMenu,
                  onDismissRequest = { showVehicleMenu = false },
                ) {
                  state.vehicles.forEach { vehicle ->
                    DropdownMenuItem(
                      text = {
                        Text("${vehicle.name} (${vehicle.registrationNumber})")
                      },
                      onClick = {
                        onSelectVehicle(vehicle.id)
                        showVehicleMenu = false
                      },
                    )
                  }
                }
              }
            }
          }
          HorizontalDivider(color = palette.hairline)
        }
      }
    },
    bottomBar = {
      Surface(
        color = palette.surface,
        shadowElevation = 10.dp,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
        ) {
          HorizontalDivider(color = palette.hairline)
          state.validationError?.let { error ->
            Text(
              text = error,
              style = MaterialTheme.typography.bodySmall,
              color = MileoColors.AlertRed,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              val amt = state.totalAmountText.toDoubleOrNull()
              val ltrs = state.litersText.toDoubleOrNull()
              Text(
                text = if (amt != null && amt > 0.0) {
                  UnitFormatter.formatCurrency(amt, currency, 2)
                } else {
                  "Enter Bill"
                },
                style = MileoNumericStyles.BentoMetric,
                color = palette.inkPrimary,
              )
              Text(
                text = buildString {
                  if (ltrs != null && ltrs > 0.0) {
                    append("${formatDecimal(ltrs, 2)} $fuelUnit")
                  } else {
                    append("Step 1 & 2 ready")
                  }
                  state.estimatedMileageKmPerL?.let { est ->
                    val (effVal, effUnit) = UnitFormatter.formatEfficiency(
                      kmPerUnit = est,
                      fuelType = fuelType,
                      unit = unitSettings.efficiencyUnit,
                    )
                    append(" · ~$effVal $effUnit")
                  }
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = palette.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Button(
              onClick = onSaveClick,
              enabled = !state.isSaving,
              modifier = Modifier
                .height(50.dp)
                .weight(1.15f),
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.brandOrange,
                contentColor = Color.White,
              ),
            ) {
              if (state.isSaving) {
                CircularProgressIndicator(
                  color = Color.White,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(20.dp),
                )
              } else {
                Text(
                  text = if (fuelType == FuelType.EV) "Save Charge" else "Save Fill-Up",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Step 1: Fuel Dispenser / Receipt Scan
      item(key = "step_dispenser") {
        DispenserScanCard(
          state = state,
          fuelUnit = fuelUnit,
          fuelType = fuelType,
          unitSettings = unitSettings,
          onCameraClick = { activeCameraTarget = ScanCaptureTarget.DISPENSER },
          onGalleryClick = {
            dispenserGalleryLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          onTotalAmountChanged = onTotalAmountChanged,
          onPricePerLiterChanged = onPricePerLiterChanged,
          onLitersChanged = onLitersChanged,
          onDensityChanged = onDensityChanged,
        )
      }

      // Step 2: Odometer Scan & Live Mileage Preview
      item(key = "step_odometer") {
        OdometerScanCard(
          state = state,
          fuelType = fuelType,
          unitSettings = unitSettings,
          onCameraClick = { activeCameraTarget = ScanCaptureTarget.ODOMETER },
          onGalleryClick = {
            odometerGalleryLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          onOdometerChanged = onOdometerChanged,
          onToggleTripMeterMode = onToggleTripMeterMode,
          onTripDistanceChanged = onTripDistanceChanged,
          onApplyCandidate = onApplyOdoCandidate,
        )
      }

      // Step 3: Tank Mode, Fuel Pump Picker & Notes
      item(key = "step_pump_mode") {
        TankModeAndPumpCard(
          state = state,
          fuelType = fuelType,
          unitSettings = unitSettings,
          onSelectFillType = onSelectFillType,
          onToggleMissedPreviousFill = onToggleMissedPreviousFill,
          onSelectStation = onSelectStation,
          onStationNameOverrideChanged = onStationNameOverrideChanged,
          onNewPumpClick = { showNewStationDialog = true },
          onNotesChanged = onNotesChanged,
        )
      }
    }
  }

  activeCameraTarget?.let { target ->
    FuelCameraCaptureDialog(
      modeTitle = when {
        target == ScanCaptureTarget.ODOMETER -> "Scan Odometer"
        fuelType == FuelType.EV -> "Scan Charger / Receipt"
        else -> "Scan Pump / Receipt"
      },
      helperHint = when {
        target == ScanCaptureTarget.ODOMETER ->
          "Center your vehicle's odometer digits inside the orange guide"
        fuelType == FuelType.EV ->
          "Frame the EV charger display or printed charging receipt"
        else ->
          "Frame the 7-segment fuel dispenser or printed pump receipt"
      },
      onImageCaptured = { uri ->
        activeCameraTarget = null
        if (target == ScanCaptureTarget.DISPENSER) {
          onDispenserPhotoPicked(uri)
        } else {
          onOdometerPhotoPicked(uri)
        }
      },
      onDismiss = { activeCameraTarget = null },
    )
  }

  if (showNewStationDialog) {
    AddStationDialog(
      initialBrand = state.dispenserOcrResult?.detectedBrand,
      fuelType = fuelType,
      onSave = onAddQuickStation,
      onDismiss = { showNewStationDialog = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DispenserScanCard(
  state: ScanFillUiState,
  fuelUnit: String,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  onCameraClick: () -> Unit,
  onGalleryClick: () -> Unit,
  onTotalAmountChanged: (String) -> Unit,
  onPricePerLiterChanged: (String) -> Unit,
  onLitersChanged: (String) -> Unit,
  onDensityChanged: (String) -> Unit,
) {
  val palette = MileoTheme.palette
  val currency = unitSettings.currency
  val currencySymbol = currency.symbol.trim()
  val supportsDensity = fuelType != FuelType.EV && fuelType != FuelType.CNG

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      StepHeaderRow(
        stepNumber = "1",
        title = when (fuelType) {
          FuelType.EV -> "Charging Station / Receipt"
          FuelType.CNG -> "CNG Dispenser / Receipt"
          else -> "Fuel Dispenser / Receipt"
        },
        subtitle = when (fuelType) {
          FuelType.EV -> "Auto-reads $currencySymbol amount, rate & energy (kWh)"
          FuelType.CNG -> "Auto-reads $currencySymbol amount, rate & CNG (kg)"
          else -> "Auto-reads $currencySymbol amount, rate, liters & density"
        },
      )

      ScanActionButtonsRow(
        onCameraClick = onCameraClick,
        onGalleryClick = onGalleryClick,
      )

      if (state.isDispenserOcrRunning) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          LinearProgressIndicator(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(4.dp)),
            color = palette.brandOrange,
            trackColor = palette.orangeSoftBg,
          )
          Text(
            text = if (fuelType == FuelType.EV) {
              "Running on-device ML Kit OCR on charger/receipt image..."
            } else {
              "Running on-device ML Kit OCR on dispenser image..."
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }
      }

      if (!state.dispenserPhotoUri.isNullOrBlank()) {
        DispenserPreviewBanner(
          photoUri = state.dispenserPhotoUri,
          ocrResult = state.dispenserOcrResult,
          fuelUnit = fuelUnit,
          supportsDensity = supportsDensity,
          unitSettings = unitSettings,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = state.totalAmountText,
          onValueChange = onTotalAmountChanged,
          label = { Text("Total Amount ($currencySymbol)") },
          placeholder = { Text("200.00") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        )
        OutlinedTextField(
          value = state.pricePerLiterText,
          onValueChange = onPricePerLiterChanged,
          label = {
            Text(
              when (fuelType) {
                FuelType.EV, FuelType.CNG -> "Rate ($currencySymbol/${fuelType.unit})"
                else -> "Price / $fuelUnit ($currencySymbol)"
              },
            )
          },
          placeholder = {
            Text(
              when (fuelType) {
                FuelType.EV -> "15.00"
                FuelType.CNG -> "85.00"
                else -> "103.50"
              },
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        )
      }

      val quantityLabel = when (fuelType) {
        FuelType.EV -> "Energy (kWh)"
        FuelType.CNG -> "CNG (kg)"
        else -> "Volume ($fuelUnit)"
      }
      val quantityPlaceholder = when (fuelType) {
        FuelType.EV -> "24.50"
        FuelType.CNG -> "8.40"
        else -> "1.93"
      }

      if (supportsDensity) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = state.litersText,
            onValueChange = onLitersChanged,
            label = { Text(quantityLabel) },
            placeholder = { Text(quantityPlaceholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
          )
          OutlinedTextField(
            value = state.densityText,
            onValueChange = onDensityChanged,
            label = { Text("Density (kg/m³)") },
            placeholder = { Text("742.5") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
          )
        }

        // Live BIS Density Grade Pill
        DensityGradePillBanner(
          grade = state.densityGrade,
          densityText = state.densityText,
          fuelType = fuelType,
        )

        val densityVal = state.densityText.toDoubleOrNull()
        val minBis = fuelType.minDensityKgM3
        val maxBis = fuelType.maxDensityKgM3
        val optMin = fuelType.optimalMinKgM3
        val optMax = fuelType.optimalMaxKgM3
        if (densityVal != null && minBis != null && maxBis != null && optMin != null && optMax != null) {
          DensityBisGauge(
            densityKgM3 = densityVal,
            minSpec = minBis,
            maxSpec = maxBis,
            optimalMin = optMin,
            optimalMax = optMax,
          )
        }
      } else {
        OutlinedTextField(
          value = state.litersText,
          onValueChange = onLitersChanged,
          label = { Text(quantityLabel) },
          placeholder = { Text(quantityPlaceholder) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DispenserPreviewBanner(
  photoUri: String,
  ocrResult: DispenserOcrResult?,
  fuelUnit: String,
  supportsDensity: Boolean,
  unitSettings: UserUnitSettings,
) {
  val palette = MileoTheme.palette
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.canvas,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AsyncImage(
        model = photoUri,
        contentDescription = "Captured fuel dispenser photo",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(72.dp)
          .clip(RoundedCornerShape(10.dp)),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (ocrResult != null) {
          val badgeLabel = if (ocrResult.consistencyVerified) {
            "Consistency Verified ✓"
          } else {
            ocrResult.confidence.label
          }
          val (badgeBg, badgeFg) = when {
            ocrResult.consistencyVerified || ocrResult.confidence == OcrConfidence.HIGH ->
              palette.emeraldSoftBg to palette.emerald
            ocrResult.confidence == OcrConfidence.MEDIUM ->
              palette.orangeSoftBg to palette.brandOrange
            else -> palette.alertRedSoftBg to palette.alertRed
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = badgeBg,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (ocrResult.consistencyVerified || ocrResult.confidence == OcrConfidence.HIGH) {
                  Icons.Rounded.Verified
                } else {
                  Icons.Rounded.WarningAmber
                },
                contentDescription = null,
                tint = badgeFg,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeFg,
              )
            }
          }

          val chips = buildList {
            ocrResult.totalAmountInr?.let { add(UnitFormatter.formatCurrency(it, unitSettings.currency, 2)) }
            ocrResult.pricePerLiterInr?.let {
              add("${UnitFormatter.formatCurrency(it, unitSettings.currency, 2)}/$fuelUnit")
            }
            ocrResult.liters?.let { add("${formatDecimal(it, 2)} $fuelUnit") }
            if (supportsDensity) {
              ocrResult.densityKgM3?.let { add("${formatDecimal(it, 1)} kg/m³") }
            }
            ocrResult.detectedBrand?.let { add(it) }
          }
          if (chips.isNotEmpty()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              chips.forEach { chip ->
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = palette.surface,
                ) {
                  Text(
                    text = chip,
                    style = MileoNumericStyles.BadgeNumber,
                    color = palette.inkSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                  )
                }
              }
            }
          } else {
            Text(
              text = ocrResult.warnings.firstOrNull() ?: "Photo saved — enter numbers below.",
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OdometerScanCard(
  state: ScanFillUiState,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  onCameraClick: () -> Unit,
  onGalleryClick: () -> Unit,
  onOdometerChanged: (String) -> Unit,
  onToggleTripMeterMode: (Boolean) -> Unit,
  onTripDistanceChanged: (String) -> Unit,
  onApplyCandidate: (Double) -> Unit,
) {
  val palette = MileoTheme.palette
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      StepHeaderRow(
        stepNumber = "2",
        title = "Vehicle Odometer",
        subtitle = state.previousOdometerKm?.let {
          "Last recorded: ${formatGroupedNumber(UnitFormatter.formatDistance(it, unitSettings.efficiencyUnit))} $distUnit"
        } ?: "First baseline odometer reading",
      )

      ScanActionButtonsRow(
        onCameraClick = onCameraClick,
        onGalleryClick = onGalleryClick,
      )

      if (state.isOdometerOcrRunning) {
        LinearProgressIndicator(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)),
          color = palette.brandOrange,
          trackColor = palette.orangeSoftBg,
        )
      }

      if (!state.odometerPhotoUri.isNullOrBlank()) {
        val odoOcr = state.odometerOcrResult
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.canvas,
          border = BorderStroke(1.dp, palette.hairline),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AsyncImage(
              model = state.odometerPhotoUri,
              contentDescription = "Captured odometer photo",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(10.dp)),
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Text(
                text = odoOcr?.odometerKm?.let {
                  "Detected ${formatGroupedNumber(UnitFormatter.formatDistance(it, unitSettings.efficiencyUnit))} $distUnit (${odoOcr.confidence.label})"
                } ?: (odoOcr?.warning ?: "Enter reading manually below"),
                style = MaterialTheme.typography.labelLarge,
                color = palette.inkPrimary,
              )

              val candidates = odoOcr?.candidateReadings.orEmpty()
              if (candidates.size > 1) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  candidates.take(4).forEach { cand ->
                    Surface(
                      modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onApplyCandidate(cand) },
                      shape = RoundedCornerShape(6.dp),
                      color = palette.orangeSoftBg,
                    ) {
                      Text(
                        text = "${formatGroupedNumber(UnitFormatter.formatDistance(cand, unitSettings.efficiencyUnit))} $distUnit",
                        style = MileoNumericStyles.BadgeNumber,
                        color = palette.brandOrange,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = !state.useTripMeterMode,
          onClick = { onToggleTripMeterMode(false) },
          label = { Text("Total Odometer") },
        )
        FilterChip(
          selected = state.useTripMeterMode,
          onClick = { onToggleTripMeterMode(true) },
          label = { Text("Trip Meter (+$distUnit)") },
        )
      }

      if (state.useTripMeterMode) {
        OutlinedTextField(
          value = state.tripDistanceText,
          onValueChange = onTripDistanceChanged,
          label = {
            Text(
              if (fuelType == FuelType.EV) {
                "Trip Distance Since Last Charge ($distUnit)"
              } else {
                "Trip Distance Since Last Fill ($distUnit)"
              },
            )
          },
          placeholder = { Text("e.g. 245.5") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        )
      }

      OutlinedTextField(
        value = state.odometerText,
        onValueChange = onOdometerChanged,
        label = { Text("Current Odometer ($distUnit)") },
        placeholder = {
          Text(
            state.previousOdometerKm?.let {
              formatDecimal(UnitFormatter.formatDistance(it, unitSettings.efficiencyUnit) + 250, 0)
            } ?: "3500",
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      // Live +Delta & Estimated Mileage Preview
      val deltaKm = state.odometerDeltaKm
      val estMileage = state.estimatedMileageKmPerL
      if (deltaKm != null || estMileage != null) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.emeraldSoftBg,
          border = BorderStroke(1.dp, MileoColors.EmeraldGreen.copy(alpha = 0.35f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = MileoColors.EmeraldGreen,
                modifier = Modifier.size(20.dp),
              )
              Column {
                Text(
                  text = if (state.isEstimatedPartialMileage) {
                    if (fuelType == FuelType.EV) {
                      "ESTIMATED EFFICIENCY (PARTIAL)"
                    } else {
                      "ESTIMATED MILEAGE (PARTIAL)"
                    }
                  } else {
                    if (fuelType == FuelType.EV) {
                      "LIVE EFFICIENCY PREVIEW"
                    } else {
                      "LIVE MILEAGE PREVIEW"
                    }
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MileoColors.EmeraldGreen,
                )
                deltaKm?.let { delta ->
                  val convertedDelta = UnitFormatter.formatDistance(delta, unitSettings.efficiencyUnit)
                  val actionWord = if (fuelType == FuelType.EV) "charge" else "refuel"
                  Text(
                    text = "+${formatGroupedNumber(convertedDelta)} $distUnit since last $actionWord",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = palette.inkSecondary,
                  )
                }
              }
            }
            if (estMileage != null) {
              val (effVal, effUnit) = UnitFormatter.formatEfficiency(
                kmPerUnit = estMileage,
                fuelType = fuelType,
                unit = unitSettings.efficiencyUnit,
              )
              Text(
                text = "$effVal $effUnit",
                style = MileoNumericStyles.BentoMetric,
                color = MileoColors.EmeraldGreen,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TankModeAndPumpCard(
  state: ScanFillUiState,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  onSelectFillType: (FillType) -> Unit,
  onToggleMissedPreviousFill: (Boolean) -> Unit,
  onSelectStation: (Long?) -> Unit,
  onStationNameOverrideChanged: (String) -> Unit,
  onNewPumpClick: () -> Unit,
  onNotesChanged: (String) -> Unit,
) {
  val palette = MileoTheme.palette
  val efficiencyUnitLabel = UnitFormatter.formatEfficiency(
    kmPerUnit = 0.0,
    fuelType = fuelType,
    unit = unitSettings.efficiencyUnit,
  ).second

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      StepHeaderRow(
        stepNumber = "3",
        title = when (fuelType) {
          FuelType.EV -> "Charge Mode & Charging Station"
          FuelType.CNG -> "Tank Mode & CNG Pump"
          else -> "Tank Mode & Fuel Pump"
        },
        subtitle = if (fuelType == FuelType.EV) {
          "Full charge gives exact $efficiencyUnitLabel; partial charges auto-accumulate"
        } else {
          "Full tank gives exact $efficiencyUnitLabel; partial fills auto-accumulate"
        },
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FillTypeChoiceChip(
          title = if (fuelType == FuelType.EV) "Full Charge" else "Full Tank",
          subtitle = if (fuelType == FuelType.EV) "100% / Cutoff" else "Exact Mileage",
          selected = state.fillType == FillType.FULL_TANK,
          onClick = { onSelectFillType(FillType.FULL_TANK) },
          modifier = Modifier.weight(1f),
        )
        FillTypeChoiceChip(
          title = if (fuelType == FuelType.EV) "Partial Charge" else "Partial Fill",
          subtitle = if (fuelType == FuelType.EV) {
            "Top-up session"
          } else {
            "e.g. ${UnitFormatter.formatCurrency(200.0, unitSettings.currency, 0)} top-up"
          },
          selected = state.fillType == FillType.PARTIAL,
          onClick = { onSelectFillType(FillType.PARTIAL) },
          modifier = Modifier.weight(1f),
        )
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.canvas,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onToggleMissedPreviousFill(!state.isMissedPreviousFill) },
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = if (fuelType == FuelType.EV) {
              "Missed previous charge? (Skip spike)"
            } else {
              "Missed previous fill-up? (Skip spike)"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.inkPrimary,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = state.isMissedPreviousFill,
            onCheckedChange = onToggleMissedPreviousFill,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = when (fuelType) {
            FuelType.EV -> "Charging Station"
            FuelType.CNG -> "Select CNG Station"
            else -> "Select Fuel Station"
          },
          style = MaterialTheme.typography.titleSmall,
          color = palette.inkPrimary,
        )
        Surface(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onNewPumpClick),
          shape = RoundedCornerShape(50),
          color = palette.orangeSoftBg,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              tint = palette.brandOrange,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = if (fuelType == FuelType.EV) {
                "New Charger"
              } else {
                state.dispenserOcrResult?.detectedBrand?.let { "New $it Pump" } ?: "New Pump"
              },
              style = MaterialTheme.typography.labelMedium,
              color = palette.brandOrange,
            )
          }
        }
      }

      val filteredStations = remember(state.stations, fuelType) {
        val evRegex = Regex("\\b(ev|ather|tata power|zeon|statiq|pulse|grid)\\b")
        val cngRegex = Regex("\\b(cng|igl|mgl|gail|adani)\\b")
        val matched = state.stations.filter { st ->
          val hay = "${st.name} ${st.brand}".lowercase()
          val isEvStation = evRegex.containsMatchIn(hay)
          val isCngStation = cngRegex.containsMatchIn(hay)
          when (fuelType) {
            FuelType.EV -> isEvStation
            FuelType.CNG -> isCngStation
            else -> !isEvStation && !isCngStation
          }
        }
        matched.ifEmpty { state.stations }
      }

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(
          items = filteredStations,
          key = { it.id },
        ) { station ->
          val selected = station.id == state.selectedStationId
          FilterChip(
            selected = selected,
            onClick = { onSelectStation(station.id) },
            leadingIcon = {
              Icon(
                imageVector = when {
                  selected -> Icons.Rounded.CheckCircle
                  fuelType == FuelType.EV -> Icons.Rounded.EvStation
                  else -> Icons.Rounded.LocalGasStation
                },
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = {
              Text(
                text = station.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = palette.orangeSoftBg,
              selectedLabelColor = palette.brandOrange,
              selectedLeadingIconColor = palette.brandOrange,
            ),
          )
        }
      }

      OutlinedTextField(
        value = state.stationNameOverride,
        onValueChange = onStationNameOverrideChanged,
        label = {
          Text(
            if (fuelType == FuelType.EV) {
              "Charging Station (manual override)"
            } else {
              "Fuel Station Name (manual override)"
            },
          )
        },
        placeholder = {
          Text(
            when (fuelType) {
              FuelType.EV -> "e.g. Ather Grid, Tata Power, Zeon..."
              FuelType.CNG -> "e.g. MGL, IGL, GAIL..."
              else -> "e.g. Shell, IndianOil, BPCL..."
            },
          )
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      val quickBrands = when (fuelType) {
        FuelType.EV -> listOf("Ather Grid", "Tata Power", "Zeon", "Statiq", "Jio-BP Pulse")
        FuelType.CNG -> listOf("MGL", "IGL", "GAIL", "Adani CNG", "IndianOil")
        else -> listOf("Shell", "IndianOil", "BPCL", "HPCL", "Nayara", "Jio-BP")
      }
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(quickBrands) { brand ->
          FilterChip(
            selected = state.stationNameOverride.equals(brand, ignoreCase = true),
            onClick = { onStationNameOverrideChanged(brand) },
            label = { Text(brand) },
          )
        }
      }

      OutlinedTextField(
        value = state.notes,
        onValueChange = onNotesChanged,
        label = {
          Text(
            if (fuelType == FuelType.EV) {
              "Trip / Charging Notes (optional)"
            } else {
              "Trip / Fuel Notes (optional)"
            },
          )
        },
        placeholder = {
          Text(
            if (fuelType == FuelType.EV) {
              "e.g. Fast DC top-up, smooth regen"
            } else {
              "e.g. Morning highway run, smooth throttle"
            },
          )
        },
        maxLines = 2,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )
    }
  }
}

@Composable
private fun FillTypeChoiceChip(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) palette.orangeSoftBg else palette.canvas,
    border = BorderStroke(
      width = if (selected) 1.5.dp else 1.dp,
      color = if (selected) palette.brandOrange else palette.hairline,
    ),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = if (selected) palette.brandOrange else palette.inkPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
    }
  }
}

@Composable
private fun StepHeaderRow(
  stepNumber: String,
  title: String,
  subtitle: String,
) {
  val palette = MileoTheme.palette
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier
        .size(28.dp)
        .clip(CircleShape)
        .background(palette.brandOrange),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = stepNumber,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
      )
    }
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = palette.inkPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
    }
  }
}

@Composable
private fun ScanActionButtonsRow(
  onCameraClick: () -> Unit,
  onGalleryClick: () -> Unit,
) {
  val palette = MileoTheme.palette
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Button(
      onClick = onCameraClick,
      modifier = Modifier
        .weight(1f)
        .height(44.dp),
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = palette.brandOrange,
        contentColor = Color.White,
      ),
    ) {
      Icon(
        imageVector = Icons.Rounded.CameraAlt,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text("Camera Scan")
    }

    OutlinedButton(
      onClick = onGalleryClick,
      modifier = Modifier
        .weight(1f)
        .height(44.dp),
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, palette.hairline),
    ) {
      Icon(
        imageVector = Icons.Rounded.PhotoLibrary,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text("Gallery")
    }
  }
}

@Composable
private fun DensityGradePillBanner(
  grade: DensityGrade,
  densityText: String,
  fuelType: FuelType,
) {
  val palette = MileoTheme.palette
  if (fuelType.minDensityKgM3 == null || fuelType.maxDensityKgM3 == null) {
    return
  }

  val (bg, fg) = when (grade) {
    DensityGrade.PURE_OPTIMAL -> palette.emeraldSoftBg to palette.emerald
    DensityGrade.ACCEPTABLE -> palette.orangeSoftBg to MileoColors.WarmAmber
    DensityGrade.SUSPECT_LOW, DensityGrade.SUSPECT_HIGH -> palette.alertRedSoftBg to palette.alertRed
    DensityGrade.UNKNOWN -> palette.canvas to palette.inkMuted
  }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = bg,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (densityText.isBlank()) {
          "BIS ${fuelType.label}: ${formatDecimal(fuelType.minDensityKgM3, 0)}–${formatDecimal(fuelType.maxDensityKgM3, 0)} kg/m³"
        } else {
          "BIS Purity: ${grade.label}"
        },
        style = MaterialTheme.typography.labelMedium,
        color = fg,
      )
      if (densityText.isNotBlank()) {
        Text(
          text = "$densityText kg/m³",
          style = MileoNumericStyles.BadgeNumber,
          color = fg,
        )
      }
    }
  }
}
