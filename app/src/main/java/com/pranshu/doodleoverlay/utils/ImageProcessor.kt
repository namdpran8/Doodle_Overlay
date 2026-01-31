package com.pranshu.doodleoverlay.utils // Updated to match your project structure

import android.content.Context
// ... rest of imports
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import com.pranshu.doodleoverlay.model.DoodleStyle
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Image processor using OpenCV to convert images into traceable doodles
 * Handles edge detection, noise reduction, and line art generation
 */
class ImageProcessor(private val context: Context) {

    init {
        // Initialize OpenCV
        if (!OpenCVLoader.initDebug()) {
            throw RuntimeException("Failed to initialize OpenCV")
        }
    }

    /**
     * Load bitmap from URI
     */
    suspend fun loadBitmapFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Convert image to doodle/line art
     * @param inputBitmap Original image
     * @param style Doodle style to apply
     * @param customThickness Optional custom line thickness (overrides style default)
     * @return Processed doodle bitmap with transparent background
     */
    suspend fun convertToDoodle(
        inputBitmap: Bitmap,
        style: DoodleStyle,
        customThickness: Int? = null
    ): Bitmap = withContext(Dispatchers.Default) {

        android.util.Log.d("ImageProcessor", "Starting conversion - Input size: ${inputBitmap.width}x${inputBitmap.height}")
        android.util.Log.d("ImageProcessor", "Style: ${style.displayName}, Thresholds: ${style.cannyThreshold1}, ${style.cannyThreshold2}")

        // Convert Android Bitmap to OpenCV Mat
        val inputMat = Mat()
        Utils.bitmapToMat(inputBitmap, inputMat)

        // Step 1: Convert to grayscale
        val grayMat = Mat()
        Imgproc.cvtColor(inputMat, grayMat, Imgproc.COLOR_BGR2GRAY)

        // Step 1.5: Apply histogram equalization to improve contrast
        val equalizedMat = Mat()
        Imgproc.equalizeHist(grayMat, equalizedMat)

        // Step 2: Apply Gaussian blur to reduce noise
        val blurredMat = Mat()
        val kernelSize = Size(style.blurKernelSize.toDouble(), style.blurKernelSize.toDouble())
        Imgproc.GaussianBlur(equalizedMat, blurredMat, kernelSize, 0.0)

        // Step 3: Canny edge detection
        val edgesMat = Mat()
        Imgproc.Canny(
            blurredMat,
            edgesMat,
            style.cannyThreshold1,
            style.cannyThreshold2
        )

        // Count edge pixels for debugging
        val edgeCount = Core.countNonZero(edgesMat)
        android.util.Log.d("ImageProcessor", "Edge pixels found: $edgeCount")

        // Step 4: Invert edges (we want black lines on white background)
        val invertedMat = Mat()
        Core.bitwise_not(edgesMat, invertedMat)

        // Step 5: Apply line thickness if needed
        val thickness = customThickness ?: style.lineThickness
        android.util.Log.d("ImageProcessor", "Applying thickness: $thickness")

        val thickenedMat = if (thickness > 1) {
            val result = Mat()
            val kernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(thickness.toDouble(), thickness.toDouble())
            )
            Imgproc.morphologyEx(invertedMat, result, Imgproc.MORPH_CLOSE, kernel)
            result
        } else {
            invertedMat
        }

        // Step 6: Create transparent background
        // Convert to RGBA and make white pixels transparent, black pixels opaque
        val rgbaMat = Mat()
        Imgproc.cvtColor(thickenedMat, rgbaMat, Imgproc.COLOR_GRAY2RGBA)

        // Split into RGBA channels
        val channels = mutableListOf<Mat>()
        Core.split(rgbaMat, channels)

        // Create alpha channel: fully opaque (255) where lines are, transparent (0) where white
        val alphaMat = Mat()
        // Threshold to ensure clean binary alpha
        Imgproc.threshold(channels[0], alphaMat, 250.0, 255.0, Imgproc.THRESH_BINARY_INV)

        // Set all line pixels to black for visibility
        channels[0].setTo(Scalar(0.0)) // B channel
        channels[1].setTo(Scalar(0.0)) // G channel
        channels[2].setTo(Scalar(0.0)) // R channel
        channels[3] = alphaMat           // Alpha channel

        // Merge back
        Core.merge(channels, rgbaMat)

        // Convert back to Android Bitmap
        val outputBitmap = Bitmap.createBitmap(
            rgbaMat.cols(),
            rgbaMat.rows(),
            Bitmap.Config.ARGB_8888
        )
        Utils.matToBitmap(rgbaMat, outputBitmap)

        android.util.Log.d("ImageProcessor", "Output bitmap created: ${outputBitmap.width}x${outputBitmap.height}")

        // Clean up
        inputMat.release()
        grayMat.release()
        equalizedMat.release()
        blurredMat.release()
        edgesMat.release()
        invertedMat.release()
        thickenedMat.release()
        rgbaMat.release()
        channels.forEach { it.release() }
        alphaMat.release()

        outputBitmap
    }

    /**
     * Resize bitmap to fit screen while maintaining aspect ratio
     * @param maxDimension Maximum width or height
     */
    fun resizeBitmap(bitmap: Bitmap, maxDimension: Int = 1080): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        if (width <= maxDimension && height <= maxDimension) {
            return bitmap
        }

        val ratio = minOf(
            maxDimension.toFloat() / width,
            maxDimension.toFloat() / height
        )

        val newWidth = (width * ratio).toInt()
        val newHeight = (height * ratio).toInt()

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}