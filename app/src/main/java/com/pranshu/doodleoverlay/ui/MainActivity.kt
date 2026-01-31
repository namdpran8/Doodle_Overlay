package com.pranshu.doodleoverlay.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider

import com.pranshu.doodleoverlay.databinding.ActivityMainBinding
import com.pranshu.doodleoverlay.model.DoodleStyle
import com.pranshu.doodleoverlay.utils.PermissionHelper
import java.io.File

/**
 * Main Activity - Home screen
 * Allows users to upload images and select doodle style
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedStyle = DoodleStyle.MINIMAL
    private var selectedImageUri: Uri? = null
    private var tempCameraImageUri: Uri? = null

    // Image picker launcher
    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            handleImageSelected(it)
        }
    }

    // Camera launcher
    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempCameraImageUri?.let {
                handleImageSelected(it)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        checkPermissions()
    }

    /**
     * Setup UI components and listeners
     */
    private fun setupUI() {
        // Upload from gallery button
        binding.uploadButton.setOnClickListener {
            if (PermissionHelper.hasStoragePermission(this)) {
                openImagePicker()
            } else {
                PermissionHelper.requestStoragePermission(this)
            }
        }

        // Take photo button
        binding.cameraButton.setOnClickListener {
            if (PermissionHelper.hasCameraPermission(this)) {
                openCamera()
            } else {
                PermissionHelper.requestCameraPermission(this)
            }
        }

        // Style selector buttons
        binding.styleMinimal.setOnClickListener {
            selectStyle(DoodleStyle.MINIMAL)
        }

        binding.styleOneLine.setOnClickListener {
            selectStyle(DoodleStyle.ONE_LINE)
        }

        binding.styleBold.setOnClickListener {
            selectStyle(DoodleStyle.BOLD)
        }

        // Default style selection
        selectStyle(DoodleStyle.MINIMAL)

        // Info button
        binding.infoButton.setOnClickListener {
            showInfoDialog()
        }
    }

    /**
     * Check and request overlay permission
     */
    private fun checkPermissions() {
        if (!PermissionHelper.canDrawOverlays(this)) {
            showOverlayPermissionDialog()
        }
    }

    /**
     * Show overlay permission explanation dialog
     */
    private fun showOverlayPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle("Overlay Permission Required")
            .setMessage(PermissionHelper.getOverlayPermissionExplanation())
            .setPositiveButton("Grant Permission") { _, _ ->
                PermissionHelper.requestOverlayPermission(this)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    /**
     * Select doodle style and update UI
     */
    private fun selectStyle(style: DoodleStyle) {
        selectedStyle = style

        // Reset all button states
        binding.styleMinimal.isSelected = false
        binding.styleOneLine.isSelected = false
        binding.styleBold.isSelected = false

        // Highlight selected button
        when (style) {
            DoodleStyle.MINIMAL -> binding.styleMinimal.isSelected = true
            DoodleStyle.ONE_LINE -> binding.styleOneLine.isSelected = true
            DoodleStyle.BOLD -> binding.styleBold.isSelected = true
        }
    }

    /**
     * Open image picker
     */
    private fun openImagePicker() {
        imagePickerLauncher.launch("image/*")
    }

    /**
     * Open camera to take photo
     */
    private fun openCamera() {
        val photoFile = File.createTempFile(
            "doodle_temp_",
            ".jpg",
            cacheDir
        )

        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            photoFile
        )

        tempCameraImageUri = uri
        cameraLauncher.launch(uri)
    }

    /**
     * Handle image selection
     */
    private fun handleImageSelected(uri: Uri) {
        selectedImageUri = uri

        // Navigate to preview activity
        val intent = Intent(this, PreviewActivity::class.java).apply {
            putExtra(PreviewActivity.EXTRA_IMAGE_URI, uri.toString())
            putExtra(PreviewActivity.EXTRA_STYLE, selectedStyle.name)
        }
        startActivity(intent)
    }

    /**
     * Show app info dialog
     */
    private fun showInfoDialog() {
        AlertDialog.Builder(this)
            .setTitle("About Doodle Overlay")
            .setMessage("""
                This app helps you trace images in Instagram DMs.
                
                How it works:
                1. Upload an image
                2. Choose a doodle style
                3. Preview and adjust
                4. Start overlay
                5. Open Instagram DM draw tool
                6. Trace the overlay manually
                
                IMPORTANT:
                • This overlay is visual assistance ONLY
                • You manually trace with your finger
                • No automation or touch simulation
                • Not affiliated with Instagram/Meta
                
                For non-commercial/fun use only.
            """.trimIndent())
            .setPositiveButton("Got it!", null)
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            PermissionHelper.REQUEST_STORAGE_PERMISSION -> {
                if (grantResults.isNotEmpty() && grantResults[0] ==
                    PackageManager.PERMISSION_GRANTED) {
                    openImagePicker()
                } else {
                    Toast.makeText(this, "Storage permission denied", Toast.LENGTH_SHORT).show()
                }
            }

            PermissionHelper.REQUEST_CAMERA_PERMISSION -> {
                if (grantResults.isNotEmpty() && grantResults[0] ==
                    PackageManager.PERMISSION_GRANTED) {
                    openCamera()
                } else {
                    Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PermissionHelper.REQUEST_OVERLAY_PERMISSION) {
            if (PermissionHelper.canDrawOverlays(this)) {
                Toast.makeText(this, "Overlay permission granted!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    "Overlay permission is required to use this app",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}