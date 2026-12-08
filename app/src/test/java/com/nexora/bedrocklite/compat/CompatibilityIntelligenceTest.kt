package com.nexora.bedrocklite.compat

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilityIntelligenceTest {
    private val today = LocalDate.of(2026, 12, 8)
    private val src = "https://example.invalid/release-notes"

    private fun install(version: String? = "1.21.80.3", hint: InstallerHint = InstallerHint.GOOGLE_PLAY) =
        MinecraftInstall(MINECRAFT_PACKAGE, version, 1L, hint)

    private fun entry(
        prefix: String = "1.21", claim: Boolean? = true, source: String? = src, verifiedOn: String? = "2026-10-01",
        evidence: String? = "catatan rilis", verifiedVersion: String? = null,
    ) = VersionEntry(prefix, claim, null, source, verifiedOn, evidence, verifiedVersion)

    private fun intel(vararg e: VersionEntry, maxAge: Long = 365) =
        CompatibilityIntelligence(CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, "2026-10-01", e.toList()), { today }, maxAge)

    @Test fun notInstalled() {
        assertEquals(VibrantCompatState.GAME_NOT_INSTALLED, intel().assess(null).state)
    }
    @Test fun unreadableVersionIsVersionNotVerified() {
        val v = intel(entry()).assess(install(version = null))
        assertEquals(VibrantCompatState.VERSION_NOT_VERIFIED, v.state)
        assertTrue(CompatNote.VERSION_UNREADABLE in v.notes)
    }
    @Test fun emptyDatabaseIsUnknownNeverSupported() {
        val v = intel().assess(install())
        assertEquals(VibrantCompatState.UNKNOWN, v.state)
        assertFalse(v.allowsEnableRecommendation)
        assertTrue(CompatNote.DATABASE_EMPTY in v.notes)
    }
    @Test fun versionMissingFromNonEmptyDatabaseIsVersionNotVerified() {
        val v = intel(entry(prefix = "1.20")).assess(install("1.21.80.3"))
        assertEquals(VibrantCompatState.VERSION_NOT_VERIFIED, v.state)
        assertTrue(CompatNote.VERSION_NOT_IN_DATABASE in v.notes)
    }
    @Test fun entryWithoutClaimIsUnknown() {
        val v = intel(entry(claim = null, source = null, verifiedOn = null, evidence = null)).assess(install())
        assertEquals(VibrantCompatState.UNKNOWN, v.state)
        assertTrue(CompatNote.ENTRY_WITHOUT_CLAIM in v.notes)
    }
    @Test fun completePositiveClaimIsVerifiedSupported() {
        val v = intel(entry()).assess(install())
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, v.state)
        assertEquals(EvidenceOrigin.DATABASE, v.origin)
        assertEquals(EvidenceFreshness.CURRENT, v.freshness)
        assertEquals(68L, v.evidenceAgeDays)
        assertTrue(v.allowsEnableRecommendation)
    }
    @Test fun positiveClaimWithoutEvidenceTextIsInsufficient() {
        val v = intel(entry(evidence = null)).assess(install())
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, v.state)
        assertTrue(CompatNote.EVIDENCE_TEXT_MISSING in v.notes)
        assertFalse(v.allowsEnableRecommendation)
    }
    @Test fun positiveClaimWithoutSourceIsInsufficient() {
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, intel(entry(source = null)).assess(install()).state)
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, intel(entry(source = "http://insecure")).assess(install()).state)
    }
    @Test fun positiveClaimWithoutDateIsInsufficientAndUndated() {
        val v = intel(entry(verifiedOn = null)).assess(install())
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, v.state)
        assertEquals(EvidenceFreshness.UNDATED, v.freshness)
    }
    @Test fun futureDatedEvidenceIsInsufficient() {
        val v = intel(entry(verifiedOn = "2027-01-01")).assess(install())
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, v.state)
        assertEquals(EvidenceFreshness.INVALID_FUTURE, v.freshness)
        assertTrue(CompatNote.EVIDENCE_DATE_IN_FUTURE in v.notes)
    }
    @Test fun outdatedEvidenceIsFlaggedButStateKept() {
        val v = intel(entry(verifiedOn = "2025-01-01")).assess(install())
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, v.state)
        assertEquals(EvidenceFreshness.OUTDATED, v.freshness)
        assertTrue(v.needsRecheck)
        assertTrue(CompatNote.EVIDENCE_OUTDATED in v.notes)
    }
    @Test fun evidenceAgeBoundary() {
        // tepat 365 hari = masih CURRENT, 366 = OUTDATED
        assertEquals(EvidenceFreshness.CURRENT, intel(entry(verifiedOn = "2025-12-08")).assess(install()).freshness)
        assertEquals(EvidenceFreshness.OUTDATED, intel(entry(verifiedOn = "2025-12-07")).assess(install()).freshness)
    }
    @Test fun evidenceDatedToday() {
        val v = intel(entry(verifiedOn = "2026-12-08")).assess(install())
        assertEquals(0L, v.evidenceAgeDays)
        assertEquals(EvidenceFreshness.CURRENT, v.freshness)
    }
    @Test fun negativeClaimIsNotSupported() {
        val v = intel(entry(claim = false)).assess(install())
        assertEquals(VibrantCompatState.NOT_SUPPORTED, v.state)
        assertFalse(v.allowsEnableRecommendation)
    }
    @Test fun negativeClaimDoesNotExtendToNewerVersionThanVerified() {
        val v = intel(entry(claim = false, verifiedVersion = "1.21.50")).assess(install("1.21.80.3"))
        assertEquals(VibrantCompatState.VERSION_NOT_VERIFIED, v.state)
        assertTrue(CompatNote.INSTALLED_NEWER_THAN_VERIFIED in v.notes)
    }
    @Test fun negativeClaimAppliesAtOrBelowVerifiedVersion() {
        assertEquals(VibrantCompatState.NOT_SUPPORTED, intel(entry(claim = false, verifiedVersion = "1.21.80.3")).assess(install("1.21.80.3")).state)
        assertEquals(VibrantCompatState.NOT_SUPPORTED, intel(entry(claim = false, verifiedVersion = "1.21.90")).assess(install("1.21.80.3")).state)
    }
    @Test fun positiveClaimOnNewerVersionKeepsStateButNeedsRecheck() {
        val v = intel(entry(verifiedVersion = "1.21.50")).assess(install("1.21.80.3"))
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, v.state)
        assertTrue(v.needsRecheck)
    }
    @Test fun unparsableVersionComparisonIsReportedNotGuessed() {
        val v = intel(entry(verifiedVersion = "1.21.50")).assess(install("1.21.80-beta"))
        assertTrue(CompatNote.VERSION_COMPARE_UNAVAILABLE in v.notes)
        assertFalse(v.needsRecheck)
    }
    @Test fun userConfirmationNeedsExactInstalledVersion() {
        val i = intel()
        assertEquals(VibrantCompatState.USER_CONFIRMED_SUPPORTED, i.assess(install("1.21.80.3"), "1.21.80.3").state)
        assertEquals(EvidenceOrigin.USER_CONFIRMATION, i.assess(install("1.21.80.3"), "1.21.80.3").origin)
        assertEquals(VibrantCompatState.UNKNOWN, i.assess(install("1.21.80.3"), "1.21.70.1").state)
    }
    @Test fun userConfirmationIsNotOfficialVerification() {
        val v = intel().assess(install(), "1.21.80.3")
        assertTrue(v.state != VibrantCompatState.VERIFIED_SUPPORTED)
    }
    @Test fun databaseNegativeBeatsUserConfirmation() {
        val v = intel(entry(claim = false)).assess(install(), "1.21.80.3")
        assertEquals(VibrantCompatState.NOT_SUPPORTED, v.state)
        assertTrue(CompatNote.USER_CONFIRMATION_CONFLICTS_WITH_DATABASE in v.notes)
    }
    @Test fun databasePositiveOverridesUserConfirmationLabel() {
        val v = intel(entry()).assess(install(), "1.21.80.3")
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, v.state)
        assertTrue(CompatNote.USER_CONFIRMATION_OVERRIDDEN_BY_DATABASE in v.notes)
    }
    @Test fun nonStoreInstallIsNotedButNotBlocking() {
        val v = intel(entry()).assess(install(hint = InstallerHint.OTHER_INSTALLER))
        assertTrue(CompatNote.NON_STORE_INSTALL in v.notes)
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, v.state)
    }
    @Test fun longestPrefixWinsAndRespectsDotBoundary() {
        val i = intel(entry(prefix = "1.21", claim = true), entry(prefix = "1.21.80", claim = false))
        assertEquals(VibrantCompatState.NOT_SUPPORTED, i.assess(install("1.21.80.3")).state)
        assertEquals(VibrantCompatState.VERIFIED_SUPPORTED, i.assess(install("1.21.70.1")).state)
        assertNull(i.findEntry("1.210.0"))
    }
    @Test fun legacyEvidenceMappingGatesRecommendation() {
        val ok = intel(entry()).assess(install())
        assertEquals(VibrantEvidence.SUPPORTED_VERIFIED, CompatibilityIntelligence.toLegacyEvidence(ok, false))
        assertEquals(VibrantEvidence.INSUFFICIENT_DATA, CompatibilityIntelligence.toLegacyEvidence(ok, true))
        val unk = intel().assess(install())
        assertEquals(VibrantEvidence.UNVERIFIED, CompatibilityIntelligence.toLegacyEvidence(unk, false))
        val user = intel().assess(install(), "1.21.80.3")
        assertEquals(VibrantEvidence.SUPPORTED_USER_CONFIRMED, CompatibilityIntelligence.toLegacyEvidence(user, false))
        assertEquals(VibrantEvidence.NOT_INSTALLED, CompatibilityIntelligence.toLegacyEvidence(intel().assess(null), false))
        assertEquals(VibrantEvidence.NOT_SUPPORTED, CompatibilityIntelligence.toLegacyEvidence(intel(entry(claim = false)).assess(install()), true))
        // INSUFFICIENT_EVIDENCE database tidak pernah menjadi bukti dukungan
        assertEquals(VibrantEvidence.UNVERIFIED, CompatibilityIntelligence.toLegacyEvidence(intel(entry(evidence = null)).assess(install()), false))
    }
    @Test fun unknownNeverAllowsEnable() {
        for (s in VibrantCompatState.entries) {
            val expected = s == VibrantCompatState.VERIFIED_SUPPORTED || s == VibrantCompatState.USER_CONFIRMED_SUPPORTED
            assertEquals(s.name, expected, s.allowsEnableRecommendation)
        }
    }
}
