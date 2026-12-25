package gr.corolla.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingLogicTest {

    @Test
    fun onboardingStepsHaveSequentialIndices() {
        val steps = OnboardingStep.values()
        assertEquals(5, steps.size)
        for (i in steps.indices) {
            assertEquals(i, steps[i].index)
            assertEquals(steps[i], OnboardingStep.fromIndex(i))
        }
        assertEquals(OnboardingStep.WELCOME, OnboardingStep.fromIndex(-3))
        assertEquals(OnboardingStep.BLUETOOTH, OnboardingStep.fromIndex(99))
    }

    @Test
    fun schedulePreviewSummaryAdaptsToFuelAndTiming() {
        val petrol = OnboardingLogic.buildSchedulePreviewSummary(FuelType.PETROL, TimingType.CHAIN)
        assertTrue(petrol.contains("Λάδια"))
        assertTrue(petrol.contains("ΚΕΚ"))
        assertFalse(petrol.contains("ιμάντα χρονισμού"))

        val lpgBelt = OnboardingLogic.buildSchedulePreviewSummary(FuelType.PETROL_LPG, TimingType.BELT)
        assertTrue(lpgBelt.contains("LPG"))
        assertTrue(lpgBelt.contains("δεξαμενή 10ετίας"))
        assertTrue(lpgBelt.contains("ιμάντα χρονισμού"))

        val diesel = OnboardingLogic.buildSchedulePreviewSummary(FuelType.DIESEL, TimingType.CHAIN)
        assertTrue(diesel.contains("DPF"))

        val hybrid = OnboardingLogic.buildSchedulePreviewSummary(FuelType.HYBRID, TimingType.CHAIN)
        assertTrue(hybrid.contains("υβριδικής μπαταρίας"))

        val ev = OnboardingLogic.buildSchedulePreviewSummary(FuelType.ELECTRIC, TimingType.BELT)
        assertTrue(ev.contains("χωρίς λάδια & ΚΕΚ"))
        assertFalse(ev.contains(", ΚΕΚ"))
        assertFalse(ev.contains("ιμάντα χρονισμού"))
    }

    @Test
    fun evaluateReadinessComputesExactCountsAcrossApiLevels() {
        // API 33/34: all 5 permissions + BT device -> silentAutoStartReady = true
        val fullReady = OnboardingLogic.evaluateReadiness(
            hasFineLocation = true,
            hasBgLocation = true,
            hasBluetoothConnect = true,
            needsBluetoothPerm = true,
            hasNotifications = true,
            needsNotifPerm = true,
            ignoringBatteryOpt = true,
            hasCarBtDevice = true
        )
        assertEquals(5, fullReady.grantedCount)
        assertEquals(5, fullReady.totalCount)
        assertTrue(fullReady.silentAutoStartReady)

        // Missing background location -> not ready for silent auto-start
        val missingBg = OnboardingLogic.evaluateReadiness(
            hasFineLocation = true,
            hasBgLocation = false,
            hasBluetoothConnect = true,
            needsBluetoothPerm = true,
            hasNotifications = true,
            needsNotifPerm = true,
            ignoringBatteryOpt = true,
            hasCarBtDevice = true
        )
        assertEquals(4, missingBg.grantedCount)
        assertEquals(5, missingBg.totalCount)
        assertFalse(missingBg.silentAutoStartReady)
        assertTrue(missingBg.summaryText.contains("Να επιτρέπεται πάντα"))

        // Permissions ready, missing car BT device -> not yet silentAutoStartReady
        val missingBtDevice = OnboardingLogic.evaluateReadiness(
            hasFineLocation = true,
            hasBgLocation = true,
            hasBluetoothConnect = true,
            needsBluetoothPerm = true,
            hasNotifications = true,
            needsNotifPerm = true,
            ignoringBatteryOpt = true,
            hasCarBtDevice = false
        )
        assertEquals(5, missingBtDevice.grantedCount)
        assertFalse(missingBtDevice.silentAutoStartReady)
        assertTrue(missingBtDevice.summaryText.contains("Bluetooth"))

        // API 29/30 (no BLUETOOTH_CONNECT or POST_NOTIFICATIONS runtime perms): total = 3
        val legacyReady = OnboardingLogic.evaluateReadiness(
            hasFineLocation = true,
            hasBgLocation = true,
            hasBluetoothConnect = false,
            needsBluetoothPerm = false,
            hasNotifications = false,
            needsNotifPerm = false,
            ignoringBatteryOpt = true,
            hasCarBtDevice = true
        )
        assertEquals(3, legacyReady.grantedCount)
        assertEquals(3, legacyReady.totalCount)
        assertTrue(legacyReady.silentAutoStartReady)
    }
}
