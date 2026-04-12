package com.ghostgps.app

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * MockLocationManager — the heart of Ghost GPS.
 *
 * This class registers a "test provider" with Android's LocationManager,
 * then continuously pushes fake Location objects so every app on the device
 * reads your chosen coordinates instead of the real GPS.
 *
 * Requirements:
 *   - Developer Options → "Select mock location app" must point to this app.
 *   - ACCESS_FINE_LOCATION permission must be granted.
 */
class MockLocationManager(private val context: Context) {

    companion object {
        private const val TAG = "MockLocationManager"
        private const val PROVIDER = LocationManager.GPS_PROVIDER
    }

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var isProviderAdded = false

    /**
     * Register our mock/test provider with the system.
     * Call this ONCE before pushing locations.
     */
    fun start(): Boolean {
        return try {
            // Remove any existing test provider first
            try {
                locationManager.removeTestProvider(PROVIDER)
            } catch (_: Exception) { }

            // Add our test provider
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ uses ProviderProperties
                locationManager.addTestProvider(
                    PROVIDER,
                    false,  // requiresNetwork
                    false,  // requiresSatellite
                    false,  // requiresCell
                    false,  // hasMonetaryCost
                    true,   // supportsAltitude
                    true,   // supportsSpeed
                    true,   // supportsBearing
                    ProviderProperties.POWER_USAGE_LOW,
                    ProviderProperties.ACCURACY_FINE
                )
            } else {
                @Suppress("DEPRECATION")
                locationManager.addTestProvider(
                    PROVIDER,
                    false, false, false, false,
                    true, true, true,
                    android.location.Criteria.POWER_LOW,
                    android.location.Criteria.ACCURACY_FINE
                )
            }

            locationManager.setTestProviderEnabled(PROVIDER, true)
            isProviderAdded = true
            Log.d(TAG, "Mock provider registered successfully")
            true

        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException — is this app selected as the mock location app?", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add test provider", e)
            false
        }
    }

    /**
     * Push a fake location into the system.
     * Call this repeatedly (e.g. every 500ms) to keep the mock active.
     *
     * @param latitude  Target latitude
     * @param longitude Target longitude
     * @param accuracy  GPS accuracy in meters (lower = more precise)
     */
    fun pushLocation(latitude: Double, longitude: Double, accuracy: Float = 3.0f) {
        if (!isProviderAdded) {
            Log.w(TAG, "Provider not added yet. Call start() first.")
            return
        }

        try {
            val mockLocation = Location(PROVIDER).apply {
                this.latitude = latitude
                this.longitude = longitude
                this.accuracy = accuracy
                this.altitude = 10.0  // slight altitude so it looks real
                this.speed = 0.0f
                this.bearing = 0.0f
                this.time = System.currentTimeMillis()
                this.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }

            locationManager.setTestProviderLocation(PROVIDER, mockLocation)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to push mock location", e)
        }
    }

    /**
     * Clean up — remove the test provider.
     * Call this when the user stops spoofing.
     */
    fun stop() {
        try {
            if (isProviderAdded) {
                locationManager.setTestProviderEnabled(PROVIDER, false)
                locationManager.removeTestProvider(PROVIDER)
                isProviderAdded = false
                Log.d(TAG, "Mock provider removed")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removing test provider", e)
        }
    }
}