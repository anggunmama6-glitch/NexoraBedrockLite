package com.nexora.bedrocklite.analysis

import com.nexora.bedrocklite.advisor.*
import com.nexora.bedrocklite.compat.*
import com.nexora.bedrocklite.device.Reliability
import org.junit.Assert.*
import org.junit.Test

class AnalysisTextTest {
    @Test fun everyEnumHasNonBlankText() {
        VibrantCompatState.entries.forEach { assertTrue(AnalysisText.compatState(it).isNotBlank() && AnalysisText.compatMeaning(it).isNotBlank()) }
        CompatNote.entries.forEach { assertTrue(AnalysisText.note(it).isNotBlank()) }
        EvidenceFreshness.entries.forEach { assertTrue(AnalysisText.freshness(it).isNotBlank()) }
        EvidenceOrigin.entries.forEach { assertTrue(AnalysisText.origin(it).isNotBlank()) }
        ThermalCondition.entries.forEach { assertTrue(AnalysisText.thermalCondition(it).isNotBlank()) }
        ThermalAction.entries.forEach { assertTrue(AnalysisText.thermalAction(it).isNotBlank()) }
        Reliability.entries.forEach { assertTrue(AnalysisText.reliability(it).isNotBlank()) }
    }
    @Test fun unknownStatesNeverClaimSupport() {
        listOf(VibrantCompatState.UNKNOWN, VibrantCompatState.INSUFFICIENT_EVIDENCE, VibrantCompatState.VERSION_NOT_VERIFIED, VibrantCompatState.GAME_NOT_INSTALLED).forEach {
            assertFalse(AnalysisText.compatState(it).startsWith("Didukung"))
            assertTrue(AnalysisText.compatMeaning(it).contains("tidak menyarankan"))
        }
    }
    @Test fun thermalDisclaimerStatesNotCelsius() = assertTrue(AnalysisText.THERMAL_DISCLAIMER.contains("BUKAN suhu"))
    @Test fun manualStepsStateNexoraCannotChangeMinecraft() = assertTrue(AnalysisText.MANUAL_STEPS.first().contains("tidak dapat mengubah pengaturan Minecraft"))
}
