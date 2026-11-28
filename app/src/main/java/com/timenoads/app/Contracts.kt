package com.timenoads.app

data class LocationInfo(val lat: Double, val lng: Double, val address: String?)

data class WatermarkData(
    val timeMillis: Long,
    val location: LocationInfo?,
    val showAddress: Boolean,
    val showCoords: Boolean,
)
