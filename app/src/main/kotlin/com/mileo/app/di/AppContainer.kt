package com.mileo.app.di

import android.content.Context
import android.net.Uri
import com.mileo.app.data.local.MileoDatabase
import com.mileo.app.data.model.PreferencesStore
import com.mileo.app.data.repository.MileoRepository
import com.mileo.app.data.repository.RoomMileoRepository
import com.mileo.app.ocr.DispenserOcrResult
import com.mileo.app.ocr.MlKitOcrEngine
import com.mileo.app.ocr.OdometerOcrResult

/**
 * OCR coordinator abstraction so ViewModels can invoke on-device ML Kit OCR cleanly and remain
 * unit-testable with fake implementations.
 */
interface OcrCoordinator {
  val isAvailable: Boolean
    get() = false

  suspend fun recognizeDispenser(imageUri: Uri): DispenserOcrResult = DispenserOcrResult()

  suspend fun recognizeOdometer(
    imageUri: Uri,
    previousOdometerKm: Double? = null,
  ): OdometerOcrResult = OdometerOcrResult()
}

/** Default no-op [OcrCoordinator] for previews or non-ML unit tests. */
object NoOpOcrCoordinator : OcrCoordinator

/** Production [OcrCoordinator] backed by [MlKitOcrEngine]. */
class MlKitOcrCoordinator(
  private val engine: MlKitOcrEngine,
) : OcrCoordinator {
  override val isAvailable: Boolean = true

  override suspend fun recognizeDispenser(imageUri: Uri): DispenserOcrResult =
    engine.recognizeDispenser(imageUri)

  override suspend fun recognizeOdometer(
    imageUri: Uri,
    previousOdometerKm: Double?,
  ): OdometerOcrResult = engine.recognizeOdometer(imageUri, previousOdometerKm)
}

/**
 * Manual dependency injection container shared across [com.mileo.app.MileoApplication],
 * [com.mileo.app.MainActivity], and ViewModels.
 */
class AppContainer(context: Context) {

  private val appContext: Context = context.applicationContext

  val database: MileoDatabase by lazy {
    MileoDatabase.getInstance(appContext)
  }

  val repository: MileoRepository by lazy {
    RoomMileoRepository(database)
  }

  val preferencesStore: PreferencesStore by lazy {
    PreferencesStore(appContext)
  }

  val ocrEngine: MlKitOcrEngine by lazy {
    MlKitOcrEngine(appContext)
  }

  @Volatile
  var ocrCoordinator: OcrCoordinator = MlKitOcrCoordinator(ocrEngine)
}
