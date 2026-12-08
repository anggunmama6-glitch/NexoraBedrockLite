package com.nexora.bedrocklite.recommend

import com.nexora.bedrocklite.advisor.MemoryPressure
import com.nexora.bedrocklite.advisor.ThermalAction
import com.nexora.bedrocklite.advisor.ThermalCondition
import com.nexora.bedrocklite.advisor.Urgency
import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.suitability.Adjustment
import com.nexora.bedrocklite.suitability.EvidenceConfidence
import com.nexora.bedrocklite.suitability.SuitabilityCategory
import com.nexora.bedrocklite.suitability.SuitabilityText
import com.nexora.bedrocklite.suitability.VibrantStance

object DefaultModules {
    fun all(): List<RecommendationModule> = listOf(
        GraphicsQualityModule, RenderDistanceModule, SimulationDistanceModule, ResourcePackModule, AvailableMemoryModule,
        ThermalModule, BackgroundAppsModule, PowerSavingModule, StabilityModule, VibrantSuitabilityModule,
    )
}

private fun AdvisorInput.memoryHigh() = memory.pressure == MemoryPressure.HIGH || memory.pressure == MemoryPressure.CRITICAL
private fun AdvisorInput.thermalElevated() =
    thermal.condition == ThermalCondition.SERIOUS || thermal.condition == ThermalCondition.CRITICAL
private fun AdvisorInput.confidenceOfCurrent() = suitability.current.confidence
private fun lowerOf(a: EvidenceConfidence, b: EvidenceConfidence) = if (a.ordinal <= b.ordinal) a else b

// ------------------------------------------------------------------------------------------------
object GraphicsQualityModule : RecommendationModule {
    override val category = RecommendationCategory.GRAPHICS_QUALITY
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val out = mutableListOf<DetailedRecommendation>()
        val s = input.suitability.current
        val kind = input.activeProfile.kind
        val calm = !input.memoryHigh() && !input.thermalElevated() && input.thermal.condition != ThermalCondition.MODERATE
        val canRaise = kind == ProfileKind.PERFORMANCE && s.category == SuitabilityCategory.RECOMMENDED && calm &&
            input.compat.state.allowsEnableRecommendation
        if (canRaise) {
            out += DetailedRecommendation(
                id = "gfx.can_raise_quality", category = category,
                title = "Perangkat tampak mampu menaikkan kualitas grafis",
                explanation = "Profil Performance memangkas beberapa efek visual. Dari bukti yang terbaca, perangkat ini kemungkinan mampu menjalankan profil Balanced.",
                reason = "Kelayakan Vibrant Visuals berstatus Direkomendasikan dan kondisi termal serta memori sedang tenang.",
                evidence = listOf("Kelayakan: ${SuitabilityText.category(s.category)} (keyakinan ${SuitabilityText.confidence(s.confidence)})", "Termal dan memori tidak menekan"),
                expectedBenefit = "Tampilan lebih kaya tanpa menurunkan stabilitas, menurut perkiraan.",
                potentialDownside = "Beban grafis naik; jika frame turun, kembalilah ke Performance. Tidak ada angka FPS yang dijanjikan.",
                confidence = lowerOf(s.confidence, EvidenceConfidence.MEDIUM),
                userAction = "Pilih profil Balanced di Nexora lalu atur nilainya secara manual di Minecraft.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.INFO,
                suggestedProfile = ProfileKind.BALANCED,
            )
        }
        val heavy = s.category == SuitabilityCategory.BORDERLINE || s.category == SuitabilityCategory.NOT_RECOMMENDED
        if (kind == ProfileKind.VISUAL_PRIORITY && heavy) {
            out += DetailedRecommendation(
                id = "gfx.visual_priority_too_heavy", category = category,
                title = "Profil Visual Priority mungkin terlalu berat sekarang",
                explanation = "Visual Priority memakai pengaturan paling kaya. Kondisi perangkat saat ini membuat hasilnya belum pasti lancar.",
                reason = "Kelayakan: ${SuitabilityText.category(s.category)}.",
                evidence = listOf("Kelayakan: ${SuitabilityText.category(s.category)}") + s.risks.take(3).map(SuitabilityText::risk),
                expectedBenefit = "Frame pacing lebih stabil dengan profil Balanced.",
                potentialDownside = "Beberapa efek visual (mis. daun fancy, resolusi tekstur maksimum) lebih sederhana. Tidak ada yang dimatikan otomatis.",
                confidence = lowerOf(s.confidence, EvidenceConfidence.MEDIUM),
                userAction = "Pilih Balanced di Nexora, lalu ubah pengaturan di Minecraft sendiri bila setuju.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.ADVICE,
                suggestedProfile = ProfileKind.BALANCED,
            )
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object RenderDistanceModule : RecommendationModule {
    override val category = RecommendationCategory.RENDER_DISTANCE
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val out = mutableListOf<DetailedRecommendation>()
        val current = input.activeProfile.settings.renderDistanceChunks
        val s = input.suitability.current
        val limit = BuiltInProfiles.maxRecommendedRenderDistance(input.tier)
        val floor = BuiltInProfiles.renderDistanceFor(ProfileKind.PERFORMANCE, input.tier)
        val tr = input.tradeoff

        if (tr != null && tr.smootherAtLower && current >= tr.fromRenderDistance) {
            val strong = tr.sessionsFrom >= 3 && tr.sessionsTo >= 3
            out += DetailedRecommendation(
                id = "rd.observed_lower_is_smoother", category = category,
                title = "Render distance ${tr.toRenderDistance} terasa lebih mulus menurut catatanmu",
                explanation = "Di benchmark manual, sesi dengan render distance ${tr.toRenderDistance} kamu nilai lebih mulus daripada ${tr.fromRenderDistance}.",
                reason = "Perbandingan pengamatan yang kamu isi sendiri (bukan hasil ukur Nexora).",
                evidence = listOfNotNull(
                    "${tr.sessionsFrom} sesi di ${tr.fromRenderDistance} chunk vs ${tr.sessionsTo} sesi di ${tr.toRenderDistance} chunk",
                    tr.observedFpsGain?.let { "Selisih FPS yang kamu catat: sekitar $it" },
                ),
                expectedBenefit = "Gameplay lebih mulus seperti yang kamu amati.",
                potentialDownside = "Jarak pandang lebih dekat.",
                confidence = if (strong) EvidenceConfidence.HIGH else EvidenceConfidence.MEDIUM,
                userAction = "Atur render distance ke ${tr.toRenderDistance} chunk di Minecraft (Pengaturan > Video).",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.ADVICE,
                suggestedValue = tr.toRenderDistance,
                manualSteps = listOf("Buka Minecraft > Pengaturan > Video", "Ubah Render Distance menjadi ${tr.toRenderDistance}", "Mainkan beberapa menit lalu catat hasilnya di Nexora"),
            )
            return out
        }
        if (tr != null && !tr.smootherAtLower && current > tr.toRenderDistance) {
            out += DetailedRecommendation(
                id = "rd.observed_not_the_bottleneck", category = category,
                title = "Menurunkan render distance belum terbukti membantu",
                explanation = "Catatanmu tidak menunjukkan sesi di render distance ${tr.toRenderDistance} lebih mulus daripada ${tr.fromRenderDistance}.",
                reason = "Pengamatan manual tidak menunjukkan perbaikan.",
                evidence = listOf("${tr.sessionsFrom} sesi vs ${tr.sessionsTo} sesi (angka isian pengguna)"),
                expectedBenefit = "Menghindari kehilangan jarak pandang tanpa manfaat.",
                potentialDownside = "Penyebab lain (termal, memori, resource pack, efek Vibrant) belum tertangani.",
                confidence = EvidenceConfidence.MEDIUM,
                userAction = "Tidak ada. Pertimbangkan faktor lain di daftar rekomendasi.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = Urgency.INFO,
            )
            return out
        }

        if (current > limit) {
            out += DetailedRecommendation(
                id = "rd.above_device_limit", category = category,
                title = "Render distance $current melebihi batas wajar untuk kelas perangkat",
                explanation = "Profil aktif memakai $current chunk, sedangkan titik awal heuristik Nexora untuk kelas perangkat ini adalah sekitar $limit.",
                reason = "Render distance besar menambah jumlah chunk yang dimuat dan digambar.",
                evidence = listOf("Profil aktif: $current chunk", "Batas heuristik untuk kelas ${input.tier}: $limit (bukan angka resmi)"),
                expectedBenefit = "Beban CPU/GPU/memori lebih ringan; efek pada FPS tidak dijanjikan.",
                potentialDownside = "Jarak pandang lebih dekat.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Turunkan render distance menjadi sekitar $limit di Minecraft.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.ADVICE, suggestedValue = limit,
                manualSteps = listOf("Buka Minecraft > Pengaturan > Video", "Ubah Render Distance menjadi $limit"),
            )
        } else if (Adjustment.LOWER_RENDER_DISTANCE in s.adjustments && current > floor) {
            val target = maxOf(floor, (current * 3) / 4)
            if (target < current) {
                out += DetailedRecommendation(
                    id = "rd.lower_for_conditions", category = category,
                    title = "Turunkan render distance sedikit ke $target",
                    explanation = "Kondisi saat ini (${s.risks.firstOrNull()?.let(SuitabilityText::risk) ?: "faktor performa"}) membuat render distance lebih rendah layak dicoba sebelum mengorbankan Vibrant Visuals.",
                    reason = "Menurunkan jarak pandang adalah penyesuaian dengan biaya visual paling kecil dibanding mematikan efek.",
                    evidence = s.risks.take(3).map(SuitabilityText::risk).ifEmpty { listOf("Kelayakan: ${SuitabilityText.category(s.category)}") },
                    expectedBenefit = "Beban rendering dan pemuatan chunk berkurang.",
                    potentialDownside = "Jarak pandang lebih dekat. Besaran perbaikan tidak bisa diukur Nexora; catat di benchmark manual.",
                    confidence = lowerOf(s.confidence, EvidenceConfidence.MEDIUM),
                    userAction = "Atur render distance ke $target di Minecraft, lalu bandingkan lewat benchmark manual.",
                    mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.ADVICE, suggestedValue = target,
                    manualSteps = listOf("Buka Minecraft > Pengaturan > Video", "Ubah Render Distance menjadi $target"),
                )
            }
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object SimulationDistanceModule : RecommendationModule {
    override val category = RecommendationCategory.SIMULATION_DISTANCE
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val s = input.suitability.current
        val trigger = Adjustment.LOWER_SIMULATION_DISTANCE in s.adjustments || input.memoryHigh() || input.thermalElevated()
        if (!trigger) return emptyList()
        return listOf(
            DetailedRecommendation(
                id = "sim.lower", category = category,
                title = "Pertimbangkan menurunkan simulation distance",
                explanation = "Simulation distance menentukan seberapa jauh dunia disimulasikan (mob, tanaman, mesin). Menurunkannya mengurangi kerja prosesor tanpa mengubah tampilan jarak jauh.",
                reason = when {
                    input.thermalElevated() -> "Status termal tinggi: mengurangi beban prosesor membantu perangkat mendingin."
                    input.memoryHigh() -> "Memori tersedia menipis."
                    else -> "RAM total kecil."
                },
                evidence = listOf("Penyesuaian disarankan oleh analisis kelayakan: ${SuitabilityText.category(s.category)}"),
                expectedBenefit = "Beban CPU lebih ringan; dampak nyata tidak diukur Nexora.",
                potentialDownside = "Area jauh berhenti 'hidup' (tanaman tumbuh, mob bergerak) lebih dekat dari sebelumnya.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Turunkan satu atau dua tingkat Simulation Distance di Minecraft (Pengaturan > Video).",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.INFO,
                manualSteps = listOf("Buka Minecraft > Pengaturan > Video", "Turunkan Simulation Distance satu atau dua tingkat"),
            )
        )
    }
}

// ------------------------------------------------------------------------------------------------
object ResourcePackModule : RecommendationModule {
    override val category = RecommendationCategory.RESOURCE_PACKS
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val out = mutableListOf<DetailedRecommendation>()
        val p = input.resourcePacks
        val profileTex = input.activeProfile.settings.maxTextureResolution
        val maxTex = BuiltInProfiles.maxRecommendedTexture(input.tier)
        if (profileTex > maxTex) {
            out += DetailedRecommendation(
                id = "pack.profile_texture_above_device", category = category,
                title = "Resolusi tekstur profil melebihi batas wajar perangkat",
                explanation = "Profil aktif mengizinkan tekstur hingga ${profileTex}px, sedangkan titik awal heuristik untuk kelas ${input.tier} adalah ${maxTex}px.",
                reason = "Tekstur lebih besar memakan lebih banyak memori dan waktu muat.",
                evidence = listOf("Profil: ${profileTex}px", "Batas heuristik: ${maxTex}px (bukan angka resmi)"),
                expectedBenefit = "Pemakaian memori lebih ringan.",
                potentialDownside = "Tekstur kurang tajam.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Pilih resource pack dengan resolusi sampai ${maxTex}px.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.INFO, suggestedValue = maxTex,
            )
        }
        if (p != null && p.highImpactPacks > 0) {
            out += DetailedRecommendation(
                id = "pack.high_estimated_impact", category = category,
                title = "${p.highImpactPacks} resource pack berdampak tinggi (perkiraan)",
                explanation = "Analisis berkas menunjukkan pack beresolusi tinggi atau sangat besar. Ini perkiraan dari isi berkas, bukan biaya GPU yang terukur.",
                reason = "Tekstur besar menambah beban memori dan pemuatan; efek nyata pada FPS hanya bisa dipastikan lewat benchmark manualmu.",
                evidence = listOfNotNull("Dianalisis: ${p.analyzedPacks} pack, dampak tinggi: ${p.highImpactPacks}", p.maxTextureEdge?.let { "Tekstur terbesar yang terbaca: ${it}px" }),
                expectedBenefit = "Waktu muat dan pemakaian memori bisa berkurang bila memakai pack lebih kecil.",
                potentialDownside = "Tampilan lebih sederhana. Nexora tidak menghapus atau mengubah pack apa pun.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Nonaktifkan pack berat itu di Minecraft atau coba versi beresolusi lebih rendah, lalu bandingkan lewat benchmark manual.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS, urgency = Urgency.ADVICE,
            )
        }
        if (p != null && p.unknownImpactPacks > 0 && p.analyzedPacks > 0 && p.highImpactPacks == 0) {
            out += DetailedRecommendation(
                id = "pack.unknown_impact", category = category,
                title = "${p.unknownImpactPacks} pack belum bisa dinilai dampaknya",
                explanation = "Tekstur dari pack ini tidak cukup terbaca, jadi Nexora tidak menebak dampaknya.",
                reason = "Sampel tekstur kurang atau arsip tidak terbaca penuh.",
                evidence = listOf("Dianalisis: ${p.analyzedPacks} pack, tidak diketahui: ${p.unknownImpactPacks}"),
                expectedBenefit = "Tidak ada; hanya informasi.",
                potentialDownside = "Tidak ada.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Tidak ada.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = Urgency.INFO,
            )
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object AvailableMemoryModule : RecommendationModule {
    override val category = RecommendationCategory.AVAILABLE_MEMORY
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        if (!input.memoryHigh()) return emptyList()
        val critical = input.memory.pressure == MemoryPressure.CRITICAL
        return listOf(
            DetailedRecommendation(
                id = if (critical) "mem.critical" else "mem.high", category = category,
                title = if (critical) "Memori tersedia sangat sedikit" else "Memori tersedia menipis",
                explanation = "Saat memori menipis, Android bisa menutup aplikasi (termasuk game) atau membuat game tersendat saat memuat chunk dan tekstur.",
                reason = "Pembacaan memori sistem saat ini.",
                evidence = listOfNotNull(input.memory.availablePercent?.let { "RAM tersedia sekitar $it% dari total" }, "Cuplikan sesaat dari Android; bisa berubah cepat"),
                expectedBenefit = "Risiko game ditutup sistem dan tersendat berkurang.",
                potentialDownside = "Aplikasi yang kamu tutup harus dibuka ulang.",
                confidence = EvidenceConfidence.MEDIUM,
                userAction = "Tutup aplikasi yang tidak dipakai, lalu ukur ulang di Nexora.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.ANDROID_SETTINGS,
                urgency = if (critical) Urgency.WARNING else Urgency.ADVICE,
                manualSteps = listOf("Buka layar aplikasi terbaru", "Geser tutup aplikasi yang tidak dipakai", "Kembali ke Nexora dan ketuk Ukur ulang"),
            )
        )
    }
}

// ------------------------------------------------------------------------------------------------
object ThermalModule : RecommendationModule {
    override val category = RecommendationCategory.THERMAL
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val t = input.thermal
        val note = "Status termal Android adalah tingkat pembatasan dari sistem, bukan suhu dalam derajat."
        return when (t.condition) {
            ThermalCondition.NORMAL -> emptyList()
            ThermalCondition.UNAVAILABLE -> listOf(
                DetailedRecommendation(
                    id = "thermal.unavailable", category = category,
                    title = "Status termal tidak tersedia",
                    explanation = "Nexora tidak bisa memantau pembatasan termal di perangkat ini, jadi tidak memberi saran termal.",
                    reason = if (t.unavailableReason == com.nexora.bedrocklite.advisor.ThermalUnavailableReason.API_TOO_OLD) "API status termal membutuhkan Android 10 ke atas." else "Android tidak memberi pembacaan.",
                    evidence = listOf(note),
                    expectedBenefit = "Tidak ada; hanya informasi.", potentialDownside = "Tidak ada.",
                    confidence = EvidenceConfidence.HIGH,
                    userAction = "Perhatikan sendiri: bila perangkat terasa panas dan frame turun, istirahat sebentar.",
                    mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = Urgency.INFO,
                )
            )
            ThermalCondition.MODERATE -> if (t.action == ThermalAction.REDUCE_GRAPHICS_LOAD) listOf(
                rec("thermal.moderate_sustained", "Perangkat membatasi performa cukup lama",
                    "Status sedang sudah bertahan sekitar ${(t.elevatedForMillis ?: 0) / 60000} menit.",
                    "Turunkan beban grafis sedikit (mis. render distance) agar perangkat bisa mendingin sambil tetap bermain.",
                    Urgency.ADVICE, t, note)
            ) else listOf(
                rec("thermal.moderate", "Perangkat mulai membatasi performa",
                    "Android melaporkan pembatasan termal tingkat sedang. Belum mendesak.",
                    "Pantau saja; bila frame mulai turun, kurangi render distance.", Urgency.INFO, t, note)
            )
            ThermalCondition.SERIOUS -> if (t.action == ThermalAction.TAKE_A_BREAK) listOf(
                rec("thermal.serious_sustained", "Perangkat panas dan tidak kunjung pulih",
                    "Pembatasan serius sudah bertahan lama; menurunkan grafis saja mungkin tidak cukup.",
                    "Ambil jeda beberapa menit sampai status kembali normal.", Urgency.WARNING, t, note)
            ) else listOf(
                rec("thermal.serious", "Perangkat panas: kurangi beban grafis",
                    "Android membatasi performa secara serius; pengalaman bermain sudah terpengaruh.",
                    "Turunkan render distance, kurangi kecerahan layar, atau istirahat sebentar.", Urgency.WARNING, t, note)
            )
            ThermalCondition.CRITICAL -> listOf(
                rec("thermal.critical", "Perangkat sangat panas: berhenti dulu",
                    "Sistem sudah melakukan pembatasan maksimal dan bisa menutup aplikasi atau mematikan perangkat.",
                    "Hentikan permainan, lepas casing, dan biarkan perangkat dingin sebelum lanjut.", Urgency.WARNING, t, note)
            )
        }
    }

    private fun rec(id: String, title: String, explanation: String, action: String, urgency: Urgency,
                    t: com.nexora.bedrocklite.advisor.ThermalGuidance, note: String) = DetailedRecommendation(
        id = id, category = RecommendationCategory.THERMAL, title = title, explanation = explanation,
        reason = "Status termal Android saat ini: ${t.rawStatus?.let(com.nexora.bedrocklite.advisor.ThermalGuidanceEngine::statusName) ?: "-"}.",
        evidence = listOf(note, "Nexora tidak menampilkan suhu derajat karena Android tidak menyediakannya lewat API ini"),
        expectedBenefit = "Perangkat lebih cepat mendingin dan performa lebih stabil.",
        potentialDownside = "Kualitas visual atau waktu bermain berkurang sementara.",
        confidence = EvidenceConfidence.HIGH, userAction = action,
        mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = urgency,
        suggestedProfile = if (t.condition == ThermalCondition.SERIOUS || t.condition == ThermalCondition.CRITICAL) ProfileKind.PERFORMANCE else null,
    )
}

// ------------------------------------------------------------------------------------------------
object BackgroundAppsModule : RecommendationModule {
    override val category = RecommendationCategory.BACKGROUND_APPS
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val smallRam = input.lowRamDevice == true || input.suitability.current.factors.any {
            it.code == com.nexora.bedrocklite.suitability.FactorCode.RAM_VERY_LOW || it.code == com.nexora.bedrocklite.suitability.FactorCode.RAM_LOW
        }
        if (!smallRam || input.memoryHigh()) return emptyList()   // kasus memori menipis ditangani AvailableMemoryModule
        return listOf(
            DetailedRecommendation(
                id = "bg.small_ram_habit", category = category,
                title = "Perangkat RAM kecil: tutup aplikasi berat sebelum bermain",
                explanation = "Dengan RAM kecil, aplikasi lain yang berjalan di latar belakang berebut memori dengan game.",
                reason = "RAM total perangkat tergolong kecil menurut heuristik Nexora.",
                evidence = listOf(if (input.lowRamDevice == true) "Perangkat dilabeli produsen sebagai RAM rendah" else "RAM total kecil menurut klasifikasi Nexora"),
                expectedBenefit = "Memori lebih lega untuk Minecraft.",
                potentialDownside = "Aplikasi yang ditutup perlu dibuka ulang. Nexora tidak pernah menutup aplikasi lain.",
                confidence = EvidenceConfidence.LOW,
                userAction = "Sebelum bermain, tutup aplikasi besar (media sosial, browser, unduhan).",
                mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = Urgency.INFO,
            )
        )
    }
}

// ------------------------------------------------------------------------------------------------
object PowerSavingModule : RecommendationModule {
    override val category = RecommendationCategory.POWER_SAVING
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        if (input.powerSave != true) return emptyList()
        return listOf(
            DetailedRecommendation(
                id = "power.saver_on", category = category,
                title = "Mode hemat daya sedang aktif",
                explanation = "Mode hemat daya Android dapat membatasi performa CPU/GPU dan latar belakang demi baterai.",
                reason = "Android melaporkan mode hemat daya aktif.",
                evidence = listOf("PowerManager.isPowerSaveMode = aktif (dibaca sekarang)"),
                expectedBenefit = "Performa bisa lebih stabil tanpa pembatasan hemat daya.",
                potentialDownside = "Baterai habis lebih cepat dan perangkat bisa lebih hangat.",
                confidence = EvidenceConfidence.MEDIUM,
                userAction = "Matikan mode hemat daya saat bermain (lokasi menu berbeda tiap merek).",
                mode = ExecutionMode.MANUAL, target = ActionTarget.ANDROID_SETTINGS, urgency = Urgency.ADVICE,
                manualSteps = listOf("Buka Pengaturan > Baterai", "Matikan Penghemat Baterai / Hemat Daya"),
            )
        )
    }
}

// ------------------------------------------------------------------------------------------------
object StabilityModule : RecommendationModule {
    override val category = RecommendationCategory.STABILITY
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val out = mutableListOf<DetailedRecommendation>()
        val critical = input.memory.pressure == MemoryPressure.CRITICAL
        if (critical || input.thermal.condition == ThermalCondition.CRITICAL) {
            out += DetailedRecommendation(
                id = "stability.crash_risk", category = category,
                title = "Risiko game ditutup sistem tinggi",
                explanation = "Memori sangat sedikit atau perangkat sangat panas: sistem bisa menghentikan aplikasi untuk melindungi perangkat.",
                reason = if (critical) "Memori kritis." else "Status termal kritis.",
                evidence = listOf(if (critical) "Pembacaan memori menunjukkan tekanan kritis" else "Status termal Android: kritis"),
                expectedBenefit = "Menghindari kehilangan progres karena game tertutup mendadak.",
                potentialDownside = "Sesi bermain tertunda.",
                confidence = EvidenceConfidence.MEDIUM,
                userAction = "Simpan permainan, kurangi beban (tutup aplikasi lain / biarkan dingin) sebelum melanjutkan.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.USER_BEHAVIOR, urgency = Urgency.WARNING,
                suggestedProfile = ProfileKind.PERFORMANCE,
            )
        }
        if (input.suitability.current.category == SuitabilityCategory.INSUFFICIENT_DATA) {
            out += DetailedRecommendation(
                id = "stability.limited_data", category = category,
                title = "Data perangkat belum cukup untuk saran yang andal",
                explanation = "Sebagian besar informasi perangkat tidak terbaca, jadi Nexora memilih tidak menebak.",
                reason = "Kelayakan: Data belum cukup.",
                evidence = input.suitability.current.missing.take(4).map { "Belum terbaca: ${SuitabilityText.missing(it)}" }.ifEmpty { listOf("Sinyal inti perangkat kurang") },
                expectedBenefit = "Saran yang lebih tepat setelah data terbaca.",
                potentialDownside = "Tidak ada.",
                confidence = EvidenceConfidence.HIGH,
                userAction = "Ketuk Ukur ulang di Nexora; lihat halaman Perangkat untuk alasan data yang tidak terbaca.",
                mode = ExecutionMode.MANUAL, target = ActionTarget.NEXORA_APP, urgency = Urgency.INFO,
            )
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object VibrantSuitabilityModule : RecommendationModule {
    override val category = RecommendationCategory.VIBRANT_SUITABILITY
    override fun evaluate(input: AdvisorInput): List<DetailedRecommendation> {
        val rep = input.suitability
        val cur = rep.current
        val verdict = input.compat
        val common = listOf(
            "Kelayakan: ${SuitabilityText.category(cur.category)} (keyakinan ${SuitabilityText.confidence(cur.confidence)})",
            "Status versi game: ${verdict.state}",
        )
        fun item(id: String, title: String, explanation: String, urgency: Urgency, action: String, profile: ProfileKind? = null,
                 benefit: String = "Keputusan yang lebih terinformasi.", downside: String = "Tidak ada perubahan otomatis; semuanya manual.") =
            DetailedRecommendation(
                id = id, category = category, title = title, explanation = explanation,
                reason = SuitabilityText.categoryMeaning(cur.category), evidence = common, expectedBenefit = benefit, potentialDownside = downside,
                confidence = cur.confidence, userAction = action, mode = ExecutionMode.MANUAL, target = ActionTarget.MINECRAFT_SETTINGS,
                urgency = urgency, suggestedProfile = profile,
            )

        val out = mutableListOf<DetailedRecommendation>()
        when (rep.stance) {
            VibrantStance.PRESERVE -> out += item("vibrant.preserve", "Pertahankan Vibrant Visuals",
                "Bukti yang terbaca mendukung mempertahankan Vibrant Visuals. Ini perkiraan, bukan jaminan FPS.", Urgency.INFO,
                "Tidak ada penyesuaian khusus. Catat hasil di benchmark manual untuk memperkuat bukti.")
            VibrantStance.PRESERVE_WITH_ADJUSTMENTS -> out += item("vibrant.preserve_adjust", "Pertahankan Vibrant Visuals dengan penyesuaian",
                "Vibrant Visuals layak dipertahankan; lakukan penyesuaian berikut lebih dulu: " + cur.adjustments.joinToString("; ") { SuitabilityText.adjustment(it) }, Urgency.INFO,
                "Terapkan penyesuaian di atas secara manual.")
            VibrantStance.TRY_ADJUSTMENTS_FIRST -> out += item("vibrant.try_adjust_first", "Coba penyesuaian dulu sebelum mematikan Vibrant Visuals",
                "Hasilnya di batas. Coba: " + cur.adjustments.joinToString("; ") { SuitabilityText.adjustment(it) }, Urgency.ADVICE,
                "Terapkan satu penyesuaian per kali lalu catat hasilnya di benchmark manual.")
            VibrantStance.NOT_ADVISED_RIGHT_NOW -> out += item("vibrant.defer", "Tunda Vibrant Visuals sampai kondisi pulih",
                "Saat ini kondisi sementara (mis. perangkat panas atau memori menipis) membuatnya tidak lancar. Di awal sesi yang segar hasilnya diperkirakan ${SuitabilityText.category(rep.freshSession.category)}.", Urgency.ADVICE,
                "Perbaiki kondisi sementara itu (dinginkan perangkat, tutup aplikasi), lalu ukur ulang.")
            VibrantStance.NOT_ADVISED_ON_THIS_DEVICE -> out += item("vibrant.not_advised", "Vibrant Visuals tidak disarankan di perangkat ini",
                "Nexora menilai kecil kemungkinan lancar. Ini perkiraan; keputusan akhir ada padamu.", Urgency.WARNING,
                "Jika kamu tetap mencobanya dan tidak lancar, matikan sendiri di pengaturan Minecraft.", profile = ProfileKind.PERFORMANCE,
                downside = "Nexora tidak mematikan apa pun otomatis.")
            VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE -> out += when (verdict.state) {
                VibrantCompatState.GAME_NOT_INSTALLED -> item("vibrant.no_game", "Minecraft belum terpasang", "Pasang Minecraft Bedrock resmi agar Nexora bisa memeriksa versinya.", Urgency.INFO, "Pasang Minecraft Bedrock resmi.")
                VibrantCompatState.NOT_SUPPORTED -> item("vibrant.not_in_version", "Database menyatakan fitur tidak tersedia di versi ini", "Nexora tidak menyarankan mengaktifkannya.", Urgency.ADVICE, "Perbarui Minecraft bila versi lebih baru tersedia, lalu cek lagi.")
                VibrantCompatState.INSUFFICIENT_EVIDENCE -> item("vibrant.evidence_incomplete", "Bukti dukungan di database belum lengkap", "Entri database untuk versi ini tidak punya sumber, tanggal, atau bukti yang lengkap, jadi tidak dianggap terverifikasi.", Urgency.INFO, "Tidak ada. Kamu bisa mengujinya sendiri dan menandainya di halaman Kompatibilitas.")
                else -> item("vibrant.unverified", "Dukungan Vibrant Visuals belum terverifikasi untuk versi ini", "Tidak ada bukti ya atau tidak. Nexora tidak menganggapnya didukung dan tidak menyarankan mengaktifkannya.", Urgency.INFO, "Jika opsinya muncul di Minecraft-mu, uji sendiri lalu tandai di halaman Kompatibilitas.")
            }
        }
        if (verdict.needsRecheck && rep.stance != VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE) {
            out += item("vibrant.evidence_stale", "Bukti kompatibilitas perlu diperiksa ulang",
                "Bukti di database sudah lama atau versi game terpasang lebih baru dari yang diverifikasi.", Urgency.INFO,
                "Tidak ada tindakan wajib; perhatikan bahwa status bisa sudah berubah.")
        }
        return out
    }
}
