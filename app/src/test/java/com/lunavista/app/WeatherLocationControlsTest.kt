package com.lunavista.app

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.location.Location
import android.location.LocationManager
import android.location.LocationManager.GPS_PROVIDER
import android.location.LocationManager.NETWORK_PROVIDER
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherLocationControlsTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun deviceLocation(enabled: Boolean, hasFix: Boolean = enabled) = ui.runOnIdle {
        shadowOf(ui.activity.application).grantPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        val manager = requireNotNull(ui.activity.getSystemService(LocationManager::class.java))
        val gps = shadowOf(manager)
        gps.setLocationEnabled(enabled)
        gps.setProviderEnabled(NETWORK_PROVIDER, false)
        gps.setProviderEnabled(GPS_PROVIDER, enabled)
        if (hasFix) gps.simulateLocation(Location(GPS_PROVIDER).apply {
            latitude = 40.7128
            longitude = -74.0060
            accuracy = 10f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
    }

    @Test fun typingCancelsAnOutstandingLookup() {
        deviceLocation(true, hasFix = false)
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        ui.onNodeWithText("Finding location…", substring = true).assertExists()
        ui.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextReplacement("24.3")
        deviceLocation(true)
        ui.onNode(hasSetTextAction() and hasText("24.3")).assertExists()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        ui.runOnIdle {
            val gps = shadowOf(requireNotNull(ui.activity.getSystemService(LocationManager::class.java)))
            assertTrue(gps.getLocationRequests(GPS_PROVIDER).isEmpty())
        }
    }

    private fun checkRoundedDraft() {
        ui.onNode(hasSetTextAction() and hasText("40.7")).assertExists()
        ui.onNode(hasSetTextAction() and hasText("-74.0")).assertExists()
        ui.onNodeWithText("Use live weather").performScrollTo().assertIsEnabled()
        ui.runOnIdle { assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty()) }
    }

    @Test fun gpsFillsOnlyRoundedCoordinatesAndCancelDiscardsThem() {
        deviceLocation(true)
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Update location in background").assertIsOff()
        ui.onNodeWithText("Town · 0.1°").assertExists()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        checkRoundedDraft()

        ui.onNodeWithText("Cancel").performScrollTo().performClick()
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        ui.onNodeWithText("40.7").assertDoesNotExist()
        ui.onNodeWithText("-74.0").assertDoesNotExist()
        ui.runOnIdle { assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty()) }
    }

    @Test fun precisionCanBeIncreasedWithAFreshFixThenReducedLocally() {
        deviceLocation(true)
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        checkRoundedDraft()
        ui.onNodeWithText("Town · 0.1°").performScrollTo().performClick()
        ui.onNodeWithText("Full precision").performClick()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        ui.onNodeWithText("Weather area  40.7128, -74.006").assertExists()
        ui.onNodeWithText("Full precision").performScrollTo().performClick()
        ui.onNodeWithText("Region · 1°").performClick()
        ui.onNodeWithText("Weather area  41, -74").assertExists()
        ui.onNodeWithText("Use live weather").assertIsEnabled()
        ui.onNodeWithText("Cancel").performScrollTo().performClick()
        ui.runOnIdle { assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty()) }
    }

    @Test fun townCanUseAnAndroidEstimateAfterDowngradingPreciseAccess() {
        deviceLocation(true)
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Town · 0.1°").performScrollTo().performClick()
        ui.onNodeWithText("Full precision").performClick()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        ui.onNodeWithText("Weather area  40.7128, -74.006").assertExists()
        ui.onNodeWithText("Full precision").performScrollTo().performClick()
        ui.onNodeWithText("Town · 0.1°").performClick()
        ui.runOnIdle {
            shadowOf(ui.activity.application).denyPermissions(ACCESS_FINE_LOCATION)
            shadowOf(ui.activity.application).grantPermissions(ACCESS_COARSE_LOCATION)
        }
        // Android can recreate the editor when precise access is switched off.
        ui.activityRule.scenario.recreate()
        ui.runOnIdle {
            val gps = shadowOf(requireNotNull(ui.activity.getSystemService(LocationManager::class.java)))
            gps.setLocationEnabled(true)
            gps.setProviderEnabled(GPS_PROVIDER, true)
            gps.simulateLocation(Location(GPS_PROVIDER).apply {
                latitude = 40.762
                longitude = -73.972
                accuracy = 2_000f
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            ShadowSystemClock.advanceBy(Duration.ofMinutes(4))
        }
        ui.onNodeWithText("Town · 0.1°").assertExists()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        ui.onNodeWithText("Weather area  40.8, -74.0").assertExists()
        ui.onNodeWithText("4 min old at lookup", substring = true).assertExists()
        ui.onNodeWithText("Use live weather").performScrollTo().assertIsEnabled()
        ui.runOnIdle {
            assertTrue(!ui.activity.hasPreciseLocation())
            assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty())
        }
        deviceLocation(true)
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        checkRoundedDraft()
        ui.onNodeWithText("old at lookup", substring = true).assertDoesNotExist()
    }

    @Test fun foregroundGrantAloneCannotEnableBackgroundUpdates() {
        deviceLocation(true)
        ui.runOnIdle { shadowOf(ui.activity.application).denyPermissions(ACCESS_BACKGROUND_LOCATION) }
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        val follow = ui.onNodeWithText("Update location in background")
        follow.performScrollTo().performClick().assertIsOn()
        ui.onNodeWithText("App settings").assertExists()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        follow.performScrollTo().performClick().assertIsOff()
        checkRoundedDraft()
    }

    @Test fun fullPermissionStillNeedsExplicitOptInAndConfirmation() {
        deviceLocation(true)
        ui.runOnIdle { shadowOf(ui.activity.application).grantPermissions(ACCESS_BACKGROUND_LOCATION) }
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Town · 0.1°").performScrollTo().performClick()
        ui.onNodeWithText("Neighborhood · 0.01°").performClick()
        ui.onNodeWithText("Update location in background").performScrollTo().assertIsOff().performClick()
        ui.onNodeWithText("Weather area  40.71, -74.01").assertExists()
        ui.onNodeWithText("Use live weather").performScrollTo().assertIsEnabled()
        ui.onNodeWithText("Cancel").performScrollTo().performClick()
        ui.runOnIdle { assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty()) }
    }

    @Test fun stopFollowingKeepsWeatherAndClearingRemovesEveryPreference() {
        ui.runOnIdle {
            WeatherFeed.prefs(ui.activity).edit()
                .putString("latitude", "51.51").putString("longitude", "-0.13")
                .putString("precision", WeatherPrecision.NEIGHBORHOOD.name)
                .putBoolean("follow", true).putString("locationProblem", "PERMISSION")
                .putLong("attempt", System.currentTimeMillis()).apply()
        }
        ui.onNodeWithText("Manual fallback").assertExists()
        ui.onNodeWithText("Fine-tune weather").assertDoesNotExist()
        ui.onNodeWithText("Background access is off.", substring = true).assertExists()
        ui.onNodeWithText("Stop background location updates").performScrollTo().performClick()
        ui.onNodeWithText("Fixed location · Neighborhood · 0.01°").assertExists()
        ui.onNodeWithText("51.51, -0.13", substring = true).assertExists()
        ui.onNodeWithText("Turn off and clear").performScrollTo().performClick()
        ui.onNodeWithText("Manual fallback").assertDoesNotExist()
        ui.onNodeWithText("Fine-tune weather").assertExists()
        ui.onNodeWithText("Set up").assertExists()
        ui.runOnIdle { assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty()) }
    }

    @Test fun locationOffAllowsManualEntryAndRetryWithoutClosingSetup() {
        deviceLocation(false)
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        ui.onNodeWithText("Turn on device location or enter coordinates below.").assertExists()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        val fields = ui.onAllNodes(hasSetTextAction())
        fields[0].performScrollTo().performTextReplacement("51.5")
        fields[1].performScrollTo().performTextReplacement("-0.1")
        ui.onNodeWithText("Use live weather").assertIsEnabled()

        deviceLocation(true)
        ui.onNodeWithText("Use current location").performScrollTo().performClick()
        checkRoundedDraft()
        ui.onNodeWithText("Turn on device location or enter coordinates below.").assertDoesNotExist()
    }
}
