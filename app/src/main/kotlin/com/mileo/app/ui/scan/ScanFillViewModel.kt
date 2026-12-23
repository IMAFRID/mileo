package com.mileo.app.ui.scan

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.PreferencesStore
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.repository.MileoRepository
import com.mileo.app.di.OcrCoordinator
import com.mileo.app.domain.engine.MileageEngine
import com.mileo.app.domain.engine.StationRatingEngine
import com.mileo.app.ocr.DispenserOcrResult
import com.mileo.app.ocr.OcrConfidence
import com.mileo.app.ocr.OdometerOcrParser
import com.mileo.app.ocr.OdometerOcrResult
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.components.persistScanUriIfNeeded
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state for the dual-photo dispenser + odometer scan & fill-up checkout flow. */
data class ScanFillUiState(
  val vehicles: List<VehicleEntity> = emptyList(),
  val selectedVehicle: VehicleEntity? = null,
  val stations: List<FuelStationEntity> = emptyList(),
  val selectedStationId: Long? = null,
  val existingVehicleLogs: List<FuelLogEntity> = emptyList(),
  val previousOdometerKm: Double? = null,

  // Dispenser / Receipt scan & values
  val dispenserPhotoUri: String? = null,
  val isDispenserOcrRunning: Boolean = false,
  val dispenserOcrResult: DispenserOcrResult? = null,
  val totalAmountText: String = "",
  val pricePerLiterText: String = "",
  val litersText: String = "",
  val densityText: String = "",

  // Odometer scan & values
  val odometerPhotoUri: String? = null,
  val isOdometerOcrRunning: Boolean = false,
  val odometerOcrResult: OdometerOcrResult? = null,
  val odometerText: String = "",

  // Fill mode & notes
  val fillType: FillType = FillType.FULL_TANK,
  val notes: String = "",
  val stationNameOverride: String = "",
  val isMissedPreviousFill: Boolean = false,
  val useTripMeterMode: Boolean = false,
  val tripDistanceText: String = "",

  // Live derived previews
  val densityGrade: DensityGrade = DensityGrade.UNKNOWN,
  val odometerDeltaKm: Double? = null,
  val estimatedMileageKmPerL: Double? = null,
  val isEstimatedPartialMileage: Boolean = false,

  val validationError: String? = null,
  val isSaving: Boolean = false,
  val savedSuccessfully: Boolean = false,
)

/**
 * ViewModel orchestrating ML Kit dispenser/odometer OCR, live fuel math sync,
 * BIS density grading, live mileage preview, and Room persistence.
 */
class ScanFillViewModel(
  private val repository: MileoRepository,
  private val ocrCoordinator: OcrCoordinator,
  private val initialVehicleId: Long?,
  private val preferencesStore: PreferencesStore? = null,
) : ViewModel() {

  private val chosenVehicleId = MutableStateFlow(initialVehicleId)
  private val _uiState = MutableStateFlow(ScanFillUiState())
  val uiState: StateFlow<ScanFillUiState> = _uiState.asStateFlow()

  private var allLogsCache: List<FuelLogEntity> = emptyList()

  init {
    viewModelScope.launch {
      combine(
        repository.observeVehicles(),
        repository.observeStations(),
        repository.observeAllFuelLogs(),
        chosenVehicleId,
      ) { vehicles, stations, logs, activeId ->
        Triple(vehicles, stations, logs to activeId)
      }.collect { (vehicles, stations, logsAndId) ->
        val (logs, activeId) = logsAndId
        allLogsCache = logs

        val activeVehicle = vehicles.firstOrNull { it.id == activeId }
          ?: vehicles.firstOrNull { it.isDefault }
          ?: vehicles.firstOrNull()

        val vehicleLogs = if (activeVehicle != null) {
          logs.filter { it.vehicleId == activeVehicle.id }
            .sortedWith(compareBy<FuelLogEntity> { it.odometerKm }.thenBy { it.timestampEpochMs })
        } else {
          emptyList()
        }

        val lastOdo = maxOf(
          activeVehicle?.currentOdometerKm ?: 0.0,
          vehicleLogs.lastOrNull()?.odometerKm ?: 0.0,
        ).takeIf { activeVehicle != null }

        _uiState.update { current ->
          val resolvedStationId = if (current.stationNameOverride.isNotBlank()) {
            null
          } else {
            current.selectedStationId?.takeIf { sid ->
              stations.any { it.id == sid }
            } ?: vehicleLogs.lastOrNull()?.stationId?.takeIf { sid ->
              stations.any { it.id == sid }
            } ?: stations.firstOrNull()?.id
          }

          // Pre-fill latest price per liter only if user hasn't entered or scanned anything yet
          val defaultPriceText = if (current.pricePerLiterText.isBlank() && current.dispenserPhotoUri == null) {
            vehicleLogs.lastOrNull()?.pricePerLiterInr?.let { formatDecimal(it, 2) }.orEmpty()
          } else {
            current.pricePerLiterText
          }

          recomputePreviews(
            current.copy(
              vehicles = vehicles,
              selectedVehicle = activeVehicle,
              stations = stations,
              selectedStationId = resolvedStationId,
              existingVehicleLogs = vehicleLogs,
              previousOdometerKm = lastOdo,
              pricePerLiterText = defaultPriceText,
            ),
          )
        }
      }
    }
  }

  fun selectVehicle(vehicleId: Long) {
    if (chosenVehicleId.value == vehicleId) return
    chosenVehicleId.value = vehicleId
    _uiState.update {
      it.copy(
        selectedStationId = null,
        stationNameOverride = "",
        pricePerLiterText = "",
        densityText = "",
        dispenserPhotoUri = null,
        dispenserOcrResult = null,
        validationError = null,
      )
    }
  }

  fun selectStation(stationId: Long?) {
    _uiState.update {
      it.copy(
        selectedStationId = stationId,
        stationNameOverride = if (stationId != null) "" else it.stationNameOverride,
        validationError = null,
      )
    }
  }

  fun selectFillType(fillType: FillType) {
    _uiState.update { state ->
      recomputePreviews(state.copy(fillType = fillType, validationError = null))
    }
  }

  fun onNotesChanged(notes: String) {
    _uiState.update { it.copy(notes = notes) }
  }

  fun onStationNameOverrideChanged(name: String) {
    _uiState.update {
      it.copy(
        stationNameOverride = name,
        selectedStationId = if (name.isNotBlank()) null else it.selectedStationId,
        validationError = null,
      )
    }
  }

  fun onToggleMissedPreviousFill(missed: Boolean) {
    _uiState.update { state ->
      recomputePreviews(state.copy(isMissedPreviousFill = missed, validationError = null))
    }
  }

  fun onToggleTripMeterMode(useTrip: Boolean) {
    _uiState.update { state ->
      val updated = state.copy(useTripMeterMode = useTrip, validationError = null)
      if (useTrip) {
        val tripKm = updated.tripDistanceText.toDoubleOrNull()
        val prevOdo = updated.previousOdometerKm
        val resolved = if (tripKm != null && prevOdo != null) {
          OdometerOcrParser.resolveWithTripMeter(tripKm, prevOdo)
        } else {
          null
        }
        if (resolved != null) {
          recomputePreviews(updated.copy(odometerText = formatDecimal(resolved, 1)))
        } else {
          updated
        }
      } else {
        updated
      }
    }
  }

  fun onTripDistanceChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      val tripKm = sanitized.toDoubleOrNull()
      val prevOdo = state.previousOdometerKm
      val resolved = if (tripKm != null && prevOdo != null) {
        OdometerOcrParser.resolveWithTripMeter(tripKm, prevOdo)
      } else {
        null
      }
      val updated = if (resolved != null) {
        state.copy(
          tripDistanceText = sanitized,
          odometerText = formatDecimal(resolved, 1),
          validationError = null,
        )
      } else {
        state.copy(tripDistanceText = sanitized, validationError = null)
      }
      recomputePreviews(updated)
    }
  }

  fun onTotalAmountChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      val amount = sanitized.toDoubleOrNull()
      val price = state.pricePerLiterText.toDoubleOrNull()
      val liters = state.litersText.toDoubleOrNull()

      var nextLiters = state.litersText
      var nextPrice = state.pricePerLiterText
      if (amount != null && amount > 0.0) {
        if (price != null && price > 0.0) {
          nextLiters = formatDecimal(amount / price, 2)
        } else if (liters != null && liters > 0.0) {
          nextPrice = formatDecimal(amount / liters, 2)
        }
      }

      recomputePreviews(
        state.copy(
          totalAmountText = sanitized,
          litersText = nextLiters,
          pricePerLiterText = nextPrice,
          validationError = null,
        ),
      )
    }
  }

  fun onPricePerLiterChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      val price = sanitized.toDoubleOrNull()
      val amount = state.totalAmountText.toDoubleOrNull()
      val liters = state.litersText.toDoubleOrNull()

      var nextLiters = state.litersText
      var nextAmount = state.totalAmountText
      if (price != null && price > 0.0) {
        if (amount != null && amount > 0.0) {
          nextLiters = formatDecimal(amount / price, 2)
        } else if (liters != null && liters > 0.0) {
          nextAmount = formatDecimal(liters * price, 2)
        }
      }

      recomputePreviews(
        state.copy(
          pricePerLiterText = sanitized,
          litersText = nextLiters,
          totalAmountText = nextAmount,
          validationError = null,
        ),
      )
    }
  }

  fun onLitersChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      val liters = sanitized.toDoubleOrNull()
      val price = state.pricePerLiterText.toDoubleOrNull()
      val amount = state.totalAmountText.toDoubleOrNull()
      val nextAmount = if (liters != null && liters > 0.0 && price != null && price > 0.0) {
        formatDecimal(liters * price, 2)
      } else {
        state.totalAmountText
      }
      val nextPrice = if ((price == null || price <= 0.0) && liters != null && liters > 0.0 && amount != null && amount > 0.0) {
        formatDecimal(amount / liters, 2)
      } else {
        state.pricePerLiterText
      }

      recomputePreviews(
        state.copy(
          litersText = sanitized,
          totalAmountText = nextAmount,
          pricePerLiterText = nextPrice,
          validationError = null,
        ),
      )
    }
  }

  fun onDensityChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      recomputePreviews(state.copy(densityText = sanitized, validationError = null))
    }
  }

  fun onOdometerChanged(raw: String) {
    val sanitized = sanitizeDecimalInput(raw)
    _uiState.update { state ->
      recomputePreviews(state.copy(odometerText = sanitized, validationError = null))
    }
  }

  fun applyOdometerCandidate(readingKm: Double) {
    onOdometerChanged(formatDecimal(readingKm, 0))
  }

  fun onDispenserPhotoSelected(context: Context, uri: Uri) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          dispenserPhotoUri = uri.toString(),
          isDispenserOcrRunning = true,
          validationError = null,
        )
      }
      val persistedUri = withContext(Dispatchers.IO) {
        persistScanUriIfNeeded(context, uri)
      }
      val result = runCatching {
        withContext(Dispatchers.IO) {
          ocrCoordinator.recognizeDispenser(persistedUri)
        }
      }.getOrElse {
        DispenserOcrResult(
          confidence = OcrConfidence.LOW,
          warnings = listOf("Unable to read image; enter values manually."),
        )
      }

      _uiState.update { state ->
        val amountText = result.totalAmountInr?.let { formatDecimal(it, 2) } ?: state.totalAmountText
        val priceText = result.pricePerLiterInr?.let { formatDecimal(it, 2) } ?: state.pricePerLiterText
        val litersText = result.liters?.let { formatDecimal(it, 2) }
          ?: run {
            val amt = amountText.toDoubleOrNull()
            val prc = priceText.toDoubleOrNull()
            if (amt != null && prc != null && prc > 0.0) formatDecimal(amt / prc, 2) else state.litersText
          }
        val densityText = result.densityKgM3?.let { formatDecimal(it, 1) } ?: state.densityText

        // Auto-match detected brand to an existing station if available
        val matchedStationId = result.detectedBrand?.let { brand ->
          state.stations.firstOrNull { station ->
            station.brand.contains(brand, ignoreCase = true) ||
              station.name.contains(brand, ignoreCase = true)
          }?.id
        } ?: state.selectedStationId

        recomputePreviews(
          state.copy(
            dispenserPhotoUri = persistedUri.toString(),
            isDispenserOcrRunning = false,
            dispenserOcrResult = result,
            totalAmountText = amountText,
            pricePerLiterText = priceText,
            litersText = litersText,
            densityText = densityText,
            selectedStationId = matchedStationId,
          ),
        )
      }
    }
  }

  fun onOdometerPhotoSelected(context: Context, uri: Uri) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          odometerPhotoUri = uri.toString(),
          isOdometerOcrRunning = true,
          validationError = null,
        )
      }
      val persistedUri = withContext(Dispatchers.IO) {
        persistScanUriIfNeeded(context, uri)
      }
      val prevOdo = _uiState.value.previousOdometerKm
      val result = runCatching {
        withContext(Dispatchers.IO) {
          ocrCoordinator.recognizeOdometer(persistedUri, previousOdometerKm = prevOdo)
        }
      }.getOrElse {
        OdometerOcrResult(
          confidence = OcrConfidence.LOW,
          warning = "Unable to read odometer image; enter km manually.",
        )
      }

      _uiState.update { state ->
        val nextOdoText = result.odometerKm?.let { formatDecimal(it, 0) } ?: state.odometerText
        recomputePreviews(
          state.copy(
            odometerPhotoUri = persistedUri.toString(),
            isOdometerOcrRunning = false,
            odometerOcrResult = result,
            odometerText = nextOdoText,
          ),
        )
      }
    }
  }

  fun addQuickStation(name: String, brand: String, area: String, notes: String) {
    viewModelScope.launch {
      val newId = repository.upsertStation(
        FuelStationEntity(
          name = name.trim(),
          brand = brand.trim(),
          area = area.trim(),
          notes = notes.trim(),
        ),
      )
      _uiState.update { it.copy(selectedStationId = newId, stationNameOverride = "") }
    }
  }

  fun saveFillUp() {
    val state = _uiState.value
    val vehicle = state.selectedVehicle
    if (vehicle == null) {
      _uiState.update { it.copy(validationError = "Please add or select a vehicle first.") }
      return
    }

    val amount = state.totalAmountText.toDoubleOrNull()
    val price = state.pricePerLiterText.toDoubleOrNull()
    val liters = state.litersText.toDoubleOrNull()
    val unitSettings = preferencesStore?.settings?.value
    val efficiencyUnit = unitSettings?.efficiencyUnit ?: EfficiencyUnit.KM_PER_L
    val odometerRaw = state.odometerText.toDoubleOrNull()
    val odometer = odometerRaw?.let { UnitFormatter.distanceToKm(it, efficiencyUnit) }
    val supportsDensity = vehicle.fuelType.minDensityKgM3 != null
    val density = if (supportsDensity) state.densityText.takeIf { it.isNotBlank() }?.toDoubleOrNull() else null
    val currencySymbol = unitSettings?.currency?.symbol?.trim() ?: "₹"
    val distUnit = UnitFormatter.distanceUnitLabel(efficiencyUnit)

    when {
      amount == null || amount <= 0.0 -> {
        _uiState.update { it.copy(validationError = "Enter a valid total amount in $currencySymbol.") }
        return
      }
      price == null || price <= 0.0 -> {
        _uiState.update {
          it.copy(
            validationError = "Enter a valid rate per ${vehicle.fuelType.unit} ($currencySymbol/${vehicle.fuelType.unit}).",
          )
        }
        return
      }
      liters == null || liters <= 0.0 -> {
        _uiState.update {
          it.copy(
            validationError = when (vehicle.fuelType) {
              FuelType.EV -> "Enter a valid energy amount in kWh."
              FuelType.CNG -> "Enter a valid CNG quantity in kg."
              else -> "Enter a valid fuel volume in ${vehicle.fuelType.unit}."
            },
          )
        }
        return
      }
      odometer == null || odometer <= 0.0 -> {
        _uiState.update { it.copy(validationError = "Enter a valid odometer reading in $distUnit.") }
        return
      }
      state.densityText.isNotBlank() && supportsDensity && density == null -> {
        _uiState.update { it.copy(validationError = "Enter a valid numeric density or clear the field.") }
        return
      }
    }

    val ocrSummary = buildString {
      append("AMT $currencySymbol${formatDecimal(amount, 2)} | ${formatDecimal(liters, 2)} ${vehicle.fuelType.unit} | $currencySymbol${formatDecimal(price, 2)}/${vehicle.fuelType.unit}")
      if (density != null) {
        append(" | ${formatDecimal(density, 1)} kg/m³")
      }
      state.dispenserOcrResult?.detectedBrand?.takeIf { it.isNotBlank() }?.let {
        append(" | $it")
      }
    }

    _uiState.update { it.copy(isSaving = true, validationError = null) }
    viewModelScope.launch {
      runCatching {
        repository.addFuelLog(
          FuelLogEntity(
            vehicleId = vehicle.id,
            stationId = state.selectedStationId,
            timestampEpochMs = System.currentTimeMillis(),
            odometerKm = odometer,
            totalAmountInr = amount,
            pricePerLiterInr = price,
            liters = liters,
            densityKgM3 = density,
            fillType = state.fillType,
            dispenserPhotoUri = state.dispenserPhotoUri,
            odometerPhotoUri = state.odometerPhotoUri,
            ocrSummary = ocrSummary,
            notes = state.notes.trim(),
            isMissedPreviousFill = state.isMissedPreviousFill,
            stationNameOverride = state.stationNameOverride.trim().ifBlank { null },
          ),
        )
      }.onSuccess {
        _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isSaving = false,
            validationError = err.localizedMessage
              ?: if (vehicle.fuelType == FuelType.EV) "Failed to save charge session" else "Failed to save fill-up",
          )
        }
      }
    }
  }

  private fun recomputePreviews(state: ScanFillUiState): ScanFillUiState {
    val fuelType = state.selectedVehicle?.fuelType ?: FuelType.PETROL
    val densityVal = if (fuelType.minDensityKgM3 != null) state.densityText.toDoubleOrNull() else null
    val densityGrade = StationRatingEngine.evaluateDensityGrade(densityVal, fuelType)

    val effUnit = preferencesStore?.settings?.value?.efficiencyUnit ?: EfficiencyUnit.KM_PER_L
    val odoVal = state.odometerText.toDoubleOrNull()?.let { UnitFormatter.distanceToKm(it, effUnit) }
    val prevOdo = state.previousOdometerKm
    val deltaKm = if (odoVal != null && prevOdo != null && odoVal > prevOdo) {
      odoVal - prevOdo
    } else {
      null
    }

    val litersVal = state.litersText.toDoubleOrNull()
    val priceVal = state.pricePerLiterText.toDoubleOrNull() ?: 0.0
    val amountVal = state.totalAmountText.toDoubleOrNull() ?: 0.0

    var estMileage: Double? = null
    var isEstimatedPartial = false
    if (odoVal != null && litersVal != null && litersVal > 0.0 && state.selectedVehicle != null) {
      val syntheticLog = FuelLogEntity(
        id = Long.MAX_VALUE,
        vehicleId = state.selectedVehicle.id,
        stationId = state.selectedStationId,
        timestampEpochMs = System.currentTimeMillis(),
        odometerKm = odoVal,
        totalAmountInr = amountVal,
        pricePerLiterInr = priceVal,
        liters = litersVal,
        densityKgM3 = densityVal,
        fillType = state.fillType,
        isMissedPreviousFill = state.isMissedPreviousFill,
      )
      val analysis = MileageEngine.analyze(state.existingVehicleLogs + syntheticLog)
      val point = analysis.series.firstOrNull { it.logId == Long.MAX_VALUE }
      if (point != null) {
        estMileage = point.mileageKmPerL
        isEstimatedPartial = point.isEstimatedPartial
      }
    }

    return state.copy(
      densityGrade = densityGrade,
      odometerDeltaKm = deltaKm,
      estimatedMileageKmPerL = estMileage,
      isEstimatedPartialMileage = isEstimatedPartial,
    )
  }

  private fun sanitizeDecimalInput(input: String): String {
    val sb = StringBuilder()
    var hasDot = false
    for (ch in input) {
      when {
        ch.isDigit() -> sb.append(ch)
        ch == '.' && !hasDot -> {
          hasDot = true
          sb.append(ch)
        }
      }
    }
    return sb.toString()
  }

  companion object {
    fun factory(
      repository: MileoRepository,
      ocrCoordinator: OcrCoordinator,
      initialVehicleId: Long?,
      preferencesStore: PreferencesStore? = null,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        ScanFillViewModel(
          repository = repository,
          ocrCoordinator = ocrCoordinator,
          initialVehicleId = initialVehicleId,
          preferencesStore = preferencesStore,
        )
      }
    }
  }
}
