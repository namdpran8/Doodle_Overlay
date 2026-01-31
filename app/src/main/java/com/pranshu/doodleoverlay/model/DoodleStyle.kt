package com.pranshu.doodleoverlay.model


/**
 * Represents different doodle processing styles
 * Each style applies different edge detection and line thickness parameters
 */
enum class DoodleStyle(
    val displayName: String,
    val cannyThreshold1: Double,
    val cannyThreshold2: Double,
    val blurKernelSize: Int,
    val lineThickness: Int
) {
    MINIMAL(
        displayName = "Minimal",
        cannyThreshold1 = 20.0,
        cannyThreshold2 = 60.0,
        blurKernelSize = 3,
        lineThickness = 2
    ),

    ONE_LINE(
        displayName = "One-Line Art",
        cannyThreshold1 = 10.0,
        cannyThreshold2 = 40.0,
        blurKernelSize = 3,
        lineThickness = 2
    ),

    BOLD(
        displayName = "Bold",
        cannyThreshold1 = 15.0,
        cannyThreshold2 = 50.0,
        blurKernelSize = 3,
        lineThickness = 3
    )
}