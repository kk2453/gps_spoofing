package com.ghostgps.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.ghostgps.app.databinding.ActivityMainBinding
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // Target location (default: New Delhi)
    private var targetLat: Double = 28.6139
    private var targetLng: Double = 77.2090
    private var accuracy: Float = 3.0f

    private var isSpoofing = false
    private var targetMarker: Marker? = null

    // ── Permission launchers ──────────────────────────────────────

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (!fineGranted) {
            Toast.makeText(this, "Location permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional — service works without it */ }

    // ── Lifecycle ─────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure osmdroid BEFORE inflating layout
        Configuration.getInstance().load(
            applicationContext,
            getSharedPreferences("osmdroid", MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = packageName

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupMap()
        setupUI()
        requestPermissions()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    // ── Map Setup (OpenStreetMap) ─────────────────────────────────

    private fun setupMap() {
        val map = binding.mapView

        // Use the default OpenStreetMap tile source (free, no API key)
        map.setTileSource(TileSourceFactory.MAPNIK)

        // Enable multi-touch zoom
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)

        // Set initial position
        val startPoint = GeoPoint(targetLat, targetLng)
        map.controller.setZoom(15.0)
        map.controller.setCenter(startPoint)

        // Dark mode — invert map tile colors for the Ghost GPS vibe
        val invertMatrix = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        map.overlayManager.tilesOverlay.setColorFilter(
            ColorMatrixColorFilter(invertMatrix)
        )

        // Place initial marker
        placeMarker(startPoint)

        // Tap on map → set target location
        val mapEventsReceiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                targetLat = p.latitude
                targetLng = p.longitude
                placeMarker(p)
                updateCoordinateDisplay()
                if (isSpoofing) updateServiceCoordinates()
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean {
                return singleTapConfirmedHelper(p)
            }
        }
        map.overlays.add(0, MapEventsOverlay(mapEventsReceiver))
    }

    private fun placeMarker(point: GeoPoint) {
        val map = binding.mapView

        // Remove old marker
        targetMarker?.let { map.overlays.remove(it) }

        // Create new marker
        targetMarker = Marker(map).apply {
            position = point
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "Ghost Location"
            snippet = "${String.format("%.4f", point.latitude)}, ${String.format("%.4f", point.longitude)}"
        }

        map.overlays.add(targetMarker)
        map.invalidate()
    }

    // ── UI Setup ──────────────────────────────────────────────────

    private fun setupUI() {
        // Spoof toggle button
        binding.btnSpoof.setOnClickListener {
            if (isSpoofing) stopSpoofing() else startSpoofing()
        }

        // Accuracy slider
        binding.sliderAccuracy.addOnChangeListener { _, value, _ ->
            accuracy = value
            binding.tvAccuracy.text = "${value.toInt()}m"
        }

        // Manual coordinate input
        binding.btnApplyCoords.setOnClickListener {
            val latText = binding.etLat.text.toString().toDoubleOrNull()
            val lngText = binding.etLng.text.toString().toDoubleOrNull()

            if (latText != null && lngText != null) {
                targetLat = latText
                targetLng = lngText
                val point = GeoPoint(targetLat, targetLng)
                placeMarker(point)
                updateCoordinateDisplay()
                binding.mapView.controller.animateTo(point)
                if (isSpoofing) updateServiceCoordinates()
            } else {
                Toast.makeText(this, "Invalid coordinates", Toast.LENGTH_SHORT).show()
            }
        }

        updateCoordinateDisplay()
    }

    private fun updateCoordinateDisplay() {
        val latDir = if (targetLat >= 0) "N" else "S"
        val lngDir = if (targetLng >= 0) "E" else "W"
        binding.tvCoordinates.text =
            "${String.format("%.4f", Math.abs(targetLat))}°$latDir, " +
                    "${String.format("%.4f", Math.abs(targetLng))}°$lngDir"
    }

    private fun updateUIState() {
        if (isSpoofing) {
            binding.btnSpoof.text = "⏹  STOP SPOOFING"
            binding.btnSpoof.setBackgroundColor(
                ContextCompat.getColor(this, R.color.red_accent)
            )
            binding.tvStatus.text = "SPOOFING ACTIVE"
            binding.tvStatus.setTextColor(
                ContextCompat.getColor(this, R.color.ghost_green)
            )
            binding.statusDot.setBackgroundColor(
                ContextCompat.getColor(this, R.color.ghost_green)
            )
        } else {
            binding.btnSpoof.text = "▶  START SPOOFING"
            binding.btnSpoof.setBackgroundColor(
                ContextCompat.getColor(this, R.color.ghost_green)
            )
            binding.tvStatus.text = "INACTIVE"
            binding.tvStatus.setTextColor(
                ContextCompat.getColor(this, R.color.red_accent)
            )
            binding.statusDot.setBackgroundColor(
                ContextCompat.getColor(this, R.color.red_accent)
            )
        }
    }

    // ── Spoofing Controls ─────────────────────────────────────────

    private fun startSpoofing() {
        if (!isMockLocationEnabled()) {
            showMockLocationDialog()
            return
        }

        val intent = Intent(this, MockLocationService::class.java).apply {
            putExtra(MockLocationService.EXTRA_LAT, targetLat)
            putExtra(MockLocationService.EXTRA_LNG, targetLng)
            putExtra(MockLocationService.EXTRA_ACCURACY, accuracy)
        }

        startForegroundService(intent)
        isSpoofing = true
        updateUIState()
        Toast.makeText(this, "👻 Spoofing started!", Toast.LENGTH_SHORT).show()
    }

    private fun stopSpoofing() {
        val intent = Intent(this, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_STOP
        }
        startService(intent)
        isSpoofing = false
        updateUIState()
        Toast.makeText(this, "Spoofing stopped", Toast.LENGTH_SHORT).show()
    }

    private fun updateServiceCoordinates() {
        val intent = Intent(this, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_UPDATE
            putExtra(MockLocationService.EXTRA_LAT, targetLat)
            putExtra(MockLocationService.EXTRA_LNG, targetLng)
            putExtra(MockLocationService.EXTRA_ACCURACY, accuracy)
        }
        startService(intent)
    }

    // ── Mock Location Check ───────────────────────────────────────

    private fun isMockLocationEnabled(): Boolean {
        return try {
            val lm = getSystemService(LOCATION_SERVICE) as android.location.LocationManager
            lm.addTestProvider(
                "gps_test_check",
                false, false, false, false,
                true, true, true,
                android.location.Criteria.POWER_LOW,
                android.location.Criteria.ACCURACY_FINE
            )
            lm.removeTestProvider("gps_test_check")
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun showMockLocationDialog() {
        AlertDialog.Builder(this, R.style.Theme_GhostGPS_Dialog)
            .setTitle("Mock Location Required")
            .setMessage(
                "To spoof your GPS, you need to:\n\n" +
                        "1. Open Developer Options\n" +
                        "2. Find \"Select mock location app\"\n" +
                        "3. Choose \"Ghost GPS\"\n\n" +
                        "Open Developer Options now?"
            )
            .setPositiveButton("Open Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ── Permissions ───────────────────────────────────────────────

    private fun requestPermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        locationPermissionLauncher.launch(perms.toTypedArray())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}