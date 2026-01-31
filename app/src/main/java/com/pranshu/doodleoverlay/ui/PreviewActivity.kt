package com.pranshu.doodleoverlay.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope

import com.pranshu.doodleoverlay.databinding.ActivityPreviewBinding
import com.pranshu.doodleoverlay.model.DoodleStyle
import com.pranshu.doodleoverlay.service.OverlayService
import com.pranshu.doodleoverlay.utils.ImageProcessor

import com.pranshu.doodleoverlay.utils.PermissionHelper
import kotlinx.coroutines.launch

/**
 * Preview Activity - Shows original and processed doodle
 * Allows adjustment of line thickness before starting overlay
 */
class PreviewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPreviewBinding
    private lateinit var imageProcessor: ImageProcessor
    
    private var originalBitmap: Bitmap? = null
    private var doodleBitmap: Bitmap? = null
    private var selectedStyle: DoodleStyle = DoodleStyle.MINIMAL
    private var currentThickness = 1

    companion object {
        const val EXTRA_IMAGE_URI = "extra_image_uri"
        const val EXTRA_STYLE = "extra_style"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        imageProcessor = ImageProcessor(this)
        
        // Get extras
        val imageUriString = intent.getStringExtra(EXTRA_IMAGE_URI)
        val styleName = intent.getStringExtra(EXTRA_STYLE)
        
        if (imageUriString == null) {
            Toast.makeText(this, "No image provided", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        selectedStyle = try {
            DoodleStyle.valueOf(styleName ?: "MINIMAL")
        } catch (e: Exception) {
            DoodleStyle.MINIMAL
        }

        setupUI()
        loadAndProcessImage(Uri.parse(imageUriString))
    }

    /**
     * Setup UI components
     */
    private fun setupUI() {
        // Thickness slider
        binding.thicknessSlider.max = 5
        binding.thicknessSlider.progress = selectedStyle.lineThickness
        currentThickness = selectedStyle.lineThickness
        
        binding.thicknessSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentThickness = progress.coerceAtLeast(1) // Minimum 1
                binding.thicknessValue.text = currentThickness.toString()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                // Reprocess with new thickness
                originalBitmap?.let { reprocessWithThickness() }
            }
        })

        // Toggle between original and doodle
        binding.showOriginalButton.setOnClickListener {
            toggleImageView(true)
        }

        binding.showDoodleButton.setOnClickListener {
            toggleImageView(false)
        }

        // Start overlay button
        binding.startOverlayButton.setOnClickListener {
            startOverlay()
        }

        // Back button
        binding.backButton.setOnClickListener {
            finish()
        }

        // Default to showing doodle
        toggleImageView(false)
    }

    /**
     * Load and process image
     */
    private fun loadAndProcessImage(uri: Uri) {
        showLoading(true)

        lifecycleScope.launch {
            try {
                // Load original bitmap
                val bitmap = imageProcessor.loadBitmapFromUri(uri)
                
                if (bitmap == null) {
                    Toast.makeText(
                        this@PreviewActivity,
                        "Failed to load image",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                    return@launch
                }

                // Resize to reasonable size
                originalBitmap = imageProcessor.resizeBitmap(bitmap, 1080)
                
                // Process to doodle
                doodleBitmap = imageProcessor.convertToDoodle(
                    originalBitmap!!,
                    selectedStyle,
                    currentThickness
                )

                // Display images
                binding.originalImageView.setImageBitmap(originalBitmap)
                binding.doodleImageView.setImageBitmap(doodleBitmap)

                showLoading(false)

            } catch (e: Exception) {
                e.printStackTrace()
                showLoading(false)
                Toast.makeText(
                    this@PreviewActivity,
                    "Error processing image: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
    }

    /**
     * Reprocess image with new thickness
     */
    private fun reprocessWithThickness() {
        showLoading(true)

        lifecycleScope.launch {
            try {
                doodleBitmap = imageProcessor.convertToDoodle(
                    originalBitmap!!,
                    selectedStyle,
                    currentThickness
                )

                binding.doodleImageView.setImageBitmap(doodleBitmap)
                showLoading(false)

            } catch (e: Exception) {
                e.printStackTrace()
                showLoading(false)
                Toast.makeText(
                    this@PreviewActivity,
                    "Error reprocessing: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * Toggle between showing original or doodle
     */
    private fun toggleImageView(showOriginal: Boolean) {
        if (showOriginal) {
            binding.originalImageView.visibility = View.VISIBLE
            binding.doodleImageView.visibility = View.GONE
            binding.showOriginalButton.isSelected = true
            binding.showDoodleButton.isSelected = false
        } else {
            binding.originalImageView.visibility = View.GONE
            binding.doodleImageView.visibility = View.VISIBLE
            binding.showOriginalButton.isSelected = false
            binding.showDoodleButton.isSelected = true
        }
    }

    /**
     * Start overlay service
     */
    private fun startOverlay() {
        // Check overlay permission
        if (!PermissionHelper.canDrawOverlays(this)) {
            showPermissionRequiredDialog()
            return
        }

        if (doodleBitmap == null) {
            Toast.makeText(this, "No doodle to display", Toast.LENGTH_SHORT).show()
            return
        }

        // Show instructions
        showOverlayInstructions()
    }

    /**
     * Show overlay instructions dialog
     */
    private fun showOverlayInstructions() {
        AlertDialog.Builder(this)
            .setTitle("Start Overlay")
            .setMessage("""
                The doodle overlay will now appear on your screen.
                
                Next steps:
                1. Open Instagram
                2. Go to a DM conversation
                3. Tap the 🎨 draw icon
                4. Manually trace the overlay with your finger
                
                Overlay controls:
                • Drag to move
                • Pinch to zoom
                • Use control panel to adjust opacity
                • Lock position when ready to trace
                
                Remember: You are tracing manually. 
                This app does NOT automate anything.
            """.trimIndent())
            .setPositiveButton("Start Overlay") { _, _ ->
                launchOverlay()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Launch overlay service
     */
    private fun launchOverlay() {
        // Set bitmap in service
        OverlayService.currentBitmap = doodleBitmap

        // Start service
        val serviceIntent = Intent(this, OverlayService::class.java)
        startService(serviceIntent)

        Toast.makeText(
            this,
            "Overlay started! Open Instagram DM draw tool",
            Toast.LENGTH_LONG
        ).show()

        // Minimize app so user can see overlay
        moveTaskToBack(true)
    }

    /**
     * Show permission required dialog
     */
    private fun showPermissionRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle("Permission Required")
            .setMessage(PermissionHelper.getOverlayPermissionExplanation())
            .setPositiveButton("Grant Permission") { _, _ ->
                PermissionHelper.requestOverlayPermission(this)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Show/hide loading indicator
     */
    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
        binding.startOverlayButton.isEnabled = !show
    }

    override fun onDestroy() {
        super.onDestroy()
        // Don't recycle bitmaps here - they're needed by the overlay service
    }
}
