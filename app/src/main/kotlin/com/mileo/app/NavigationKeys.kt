package com.mileo.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data class ScanFill(val vehicleId: Long? = null) : NavKey

@Serializable data class AllLogs(val vehicleId: Long) : NavKey
