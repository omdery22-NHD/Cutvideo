package com.timestamp.pro

enum class StampCorner { BOTTOM_RIGHT, BOTTOM_LEFT, TOP_RIGHT, TOP_LEFT }

data class TimestampConfig(
    val enabled: Boolean = true,
    val dateTimeText: String = "",
    val addressText: String = "",
    val lat: Double = -6.3949,
    val lon: Double = 107.4687,
    val speedKmh: Float = 0f,
    val corner: StampCorner = StampCorner.BOTTOM_RIGHT
)
