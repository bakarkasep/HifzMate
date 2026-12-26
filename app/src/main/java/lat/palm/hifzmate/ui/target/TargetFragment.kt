package lat.palm.hifzmate.ui.target

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTargetBinding
import lat.palm.hifzmate.ui.common.SurahNames

class TargetFragment : Fragment() {
    private var _binding: FragmentTargetBinding? = null
    private val binding get() = _binding!!

    private val juzOptions = (1..30).map { it.toString() }
    private val pageOptions = (1..604).map { it.toString() }
    private val durationOptions = listOf("1", "2", "3", "4", "6", "9", "12", "18", "24")
    private val capacityOptions = listOf("5", "10", "15", "20", "25", "30")

    private data class SurahInJuz(
        val surahId: Int,
        val name: String,
        val firstAyah: Int,
        val lastAyah: Int,
        val totalAyahInSurah: Int
    ) {
        val label: String
            get() = "$surahId. $name (ayat $firstAyah–$lastAyah)"
    }

    private var surahsInSelectedJuz: List<SurahInJuz> = emptyList()
    private var selectedSurah: SurahInJuz? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTargetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupStaticDropdowns()
        setupUnitDropdowns(isPage = false)
        setupSurahJuzDropdown()

        binding.rgTargetType.setOnCheckedChangeListener { _, checkedId ->
            val isSurahMode = checkedId == R.id.rbSurah
            binding.layoutUnitInputs.visibility = if (isSurahMode) View.GONE else View.VISIBLE
            binding.layoutSurahInputs.visibility = if (isSurahMode) View.VISIBLE else View.GONE

            when (checkedId) {
                R.id.rbJuz -> setupUnitDropdowns(isPage = false)
                R.id.rbPage -> setupUnitDropdowns(isPage = true)
                R.id.rbSurah -> {
                    val currentJuz = binding.etSurahJuz.text?.toString()?.toIntOrNull() ?: 30
                    loadSurahsForJuz(currentJuz)
                }
            }
            updateEstimate()
        }

        binding.etSurahJuz.setOnItemClickListener { _, _, position, _ ->
            val juz = juzOptions.getOrNull(position)?.toIntOrNull() ?: return@setOnItemClickListener
            loadSurahsForJuz(juz)
        }

        binding.etSurahNumber.setOnItemClickListener { _, _, position, _ ->
            val surah = surahsInSelectedJuz.getOrNull(position) ?: return@setOnItemClickListener
            selectSurah(surah)
        }

        binding.etAyahStart.setOnItemClickListener { _, _, _, _ ->
            val surah = selectedSurah ?: return@setOnItemClickListener
            val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: surah.firstAyah
            val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: surah.lastAyah
            if (end < start) {
                binding.etAyahEnd.setText(start.toString(), false)
            }
            updateSurahInfoText()
            updateEstimate()
        }

        binding.etAyahEnd.setOnItemClickListener { _, _, _, _ ->
            val surah = selectedSurah ?: return@setOnItemClickListener
            val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: surah.firstAyah
            val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: surah.lastAyah
            if (end < start) {
                binding.etAyahStart.setText(end.toString(), false)
            }
            updateSurahInfoText()
            updateEstimate()
        }

        binding.etCapacity.setOnItemClickListener { _, _, _, _ ->
            updateEstimate()
        }

        binding.btnSimpanTarget.setOnClickListener {
            val durasi = binding.etDurationMonths.text?.toString()?.toIntOrNull() ?: 6
            if (durasi <= 0) {
                Toast.makeText(requireContext(), "Tenggat harus lebih dari 0", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val cap = (binding.etCapacity.text?.toString()?.toIntOrNull() ?: 15).toDouble()
            val container = (requireActivity().application as HifzMateApp).container
            binding.btnSimpanTarget.isEnabled = false

            viewLifecycleOwner.lifecycleScope.launch {
                runCatching {
                    val userId = container.currentUserId()
                    val now = java.time.Instant.now()
                    val today = java.time.LocalDate.now()
                    val deadline = today.plusMonths(durasi.toLong())

                    val targetData = when (binding.rgTargetType.checkedRadioButtonId) {
                        R.id.rbSurah -> {
                            val juz = binding.etSurahJuz.text?.toString()?.toIntOrNull() ?: 30
                            val s = selectedSurah
                            val startA = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: (s?.firstAyah ?: 1)
                            val endA = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: (s?.lastAyah ?: 1)
                            val surahId = s?.surahId ?: 93
                            val ayahs = container.quranRepository.getAyahsBySurah(surahId)
                                .filter { it.ayah_number in startA..endA }
                            val name = SurahNames.get(surahId)
                            Triple("Surah $surahId ($name), ayat $startA–$endA", juz to juz, ayahs)
                        }
                        R.id.rbPage -> {
                            val p1 = binding.etStartUnit.text?.toString()?.toIntOrNull() ?: 1
                            val p2 = binding.etEndUnit.text?.toString()?.toIntOrNull() ?: p1
                            val minP = minOf(p1, p2)
                            val maxP = maxOf(p1, p2)
                            val ayahs = (minP..maxP).flatMap { container.quranRepository.getAyahsByPage(it) }
                            val minJ = ayahs.minOfOrNull { it.juz } ?: 1
                            val maxJ = ayahs.maxOfOrNull { it.juz } ?: minJ
                            Triple("Halaman $minP–$maxP", minJ to maxJ, ayahs)
                        }
                        else -> {
                            val j1 = binding.etStartUnit.text?.toString()?.toIntOrNull() ?: 30
                            val j2 = binding.etEndUnit.text?.toString()?.toIntOrNull() ?: j1
                            val minJ = minOf(j1, j2)
                            val maxJ = maxOf(j1, j2)
                            val ayahs = (minJ..maxJ).flatMap { container.quranRepository.getAyahsByJuz(it) }
                            val title = if (minJ == maxJ) "Juz $minJ" else "Juz $minJ–$maxJ"
                            Triple(title, minJ to maxJ, ayahs)
                        }
                    }

                    val (title, juzRange, ayahs) = targetData
                    require(ayahs.isNotEmpty()) { "Data ayat tidak ditemukan untuk target tersebut." }

                    val prevGoal = container.goalRepository.getActive()
                    if (prevGoal != null) {
                        container.goalRepository.archive(prevGoal.id, now)
                    }

                    val newGoal = lat.palm.hifzmate.domain.model.MemorizationGoal(
                        id = 0,
                        userId = userId,
                        previousGoalId = prevGoal?.id,
                        title = title,
                        startJuz = juzRange.first,
                        endJuz = juzRange.second,
                        startAyahId = ayahs.first().id,
                        endAyahId = ayahs.last().id,
                        startDate = today,
                        deadlineDate = deadline,
                        totalAyah = ayahs.size,
                        totalWeight = ayahs.sumOf { it.word_count.coerceAtLeast(1) }.toDouble(),
                        capacityPerSession = cap,
                        status = lat.palm.hifzmate.domain.model.GoalStatus.ACTIVE,
                        calcVersion = 1,
                        isUnrealistic = false,
                        reminderConfigured = false,
                        createdAt = now,
                        updatedAt = now,
                        completedAt = null
                    )

                    val goalId = container.goalRepository.insert(newGoal)
                    val savedGoal = newGoal.copy(id = goalId)
                    container.reminderScheduleRepository.ensureDefaults(goalId)
                    val schedules = container.reminderScheduleRepository.getAll(goalId)

                    lat.palm.hifzmate.ui.common.SessionGeneratorHelper.regenerateSessions(
                        container = container,
                        goal = savedGoal,
                        schedules = schedules,
                        eventType = lat.palm.hifzmate.domain.model.ProgressEventType.GOAL_CREATED,
                        note = "Target dibuat: $title (${ayahs.size} ayat, $durasi bulan)"
                    )
                    title
                }.onSuccess { title ->
                    if (_binding == null) return@onSuccess
                    binding.btnSimpanTarget.isEnabled = true
                    Toast.makeText(
                        requireContext(),
                        "Target tersimpan: $title",
                        Toast.LENGTH_SHORT
                    ).show()
                    findNavController().navigate(R.id.action_target_to_schedule)
                }.onFailure { e ->
                    if (_binding == null) return@onFailure
                    binding.btnSimpanTarget.isEnabled = true
                    Toast.makeText(
                        requireContext(),
                        "Gagal menyimpan target: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        updateEstimate()
    }

    private fun setupStaticDropdowns() {
        val ctx = requireContext()
        binding.etDurationMonths.setAdapter(
            ArrayAdapter(ctx, android.R.layout.simple_dropdown_item_1line, durationOptions)
        )
        binding.etDurationMonths.setText("6", false)

        binding.etCapacity.setAdapter(
            ArrayAdapter(ctx, android.R.layout.simple_dropdown_item_1line, capacityOptions)
        )
        binding.etCapacity.setText("15", false)
    }

    private fun setupUnitDropdowns(isPage: Boolean) {
        val ctx = requireContext()
        val options = if (isPage) pageOptions else juzOptions
        val adapter = ArrayAdapter(ctx, android.R.layout.simple_dropdown_item_1line, options)
        binding.etStartUnit.setAdapter(adapter)
        binding.etEndUnit.setAdapter(adapter)

        val defaultVal = if (isPage) "1" else "30"
        binding.etStartUnit.setText(defaultVal, false)
        binding.etEndUnit.setText(defaultVal, false)
    }

    private fun setupSurahJuzDropdown() {
        val ctx = requireContext()
        binding.etSurahJuz.setAdapter(
            ArrayAdapter(ctx, android.R.layout.simple_dropdown_item_1line, juzOptions)
        )
        binding.etSurahJuz.setText("30", false)
    }

    private fun loadSurahsForJuz(juz: Int) {
        val container = (requireActivity().application as HifzMateApp).container
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val ayahs = container.quranRepository.getAyahsByJuz(juz)
                val allSurahs = container.quranRepository.getAllSurahs().associateBy { it.id }
                ayahs.groupBy { it.surah_id }
                    .toSortedMap()
                    .map { (surahId, list) ->
                        val minAyah = list.minOf { it.ayah_number }
                        val maxAyah = list.maxOf { it.ayah_number }
                        val total = allSurahs[surahId]?.ayah_count ?: maxAyah
                        SurahInJuz(
                            surahId = surahId,
                            name = SurahNames.get(surahId),
                            firstAyah = minAyah,
                            lastAyah = maxAyah,
                            totalAyahInSurah = total
                        )
                    }
            }.onSuccess { list ->
                if (_binding == null) return@onSuccess
                surahsInSelectedJuz = list
                val labels = list.map { it.label }
                binding.etSurahNumber.setAdapter(
                    ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, labels)
                )
                val defaultSurah = list.firstOrNull { it.surahId == 93 } ?: list.firstOrNull()
                if (defaultSurah != null) {
                    selectSurah(defaultSurah)
                }
            }.onFailure { e ->
                if (_binding == null) return@onFailure
                binding.tvSurahAyahInfo.text = "Gagal memuat surah Juz $juz: ${e.message}"
            }
        }
    }

    private fun selectSurah(surah: SurahInJuz) {
        selectedSurah = surah
        binding.etSurahNumber.setText(surah.label, false)

        val ayahOptions = (surah.firstAyah..surah.lastAyah).map { it.toString() }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, ayahOptions)
        binding.etAyahStart.setAdapter(adapter)
        binding.etAyahEnd.setAdapter(adapter)
        binding.etAyahStart.setText(surah.firstAyah.toString(), false)
        binding.etAyahEnd.setText(surah.lastAyah.toString(), false)

        updateSurahInfoText()
        updateEstimate()
    }

    private fun updateSurahInfoText() {
        val surah = selectedSurah ?: return
        val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: surah.firstAyah
        val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: surah.lastAyah
        val selectedCount = (end - start + 1).coerceAtLeast(0)
        binding.tvSurahAyahInfo.text =
            "${surah.name}: total ${surah.totalAyahInSurah} ayat (di Juz ini ayat ${surah.firstAyah}–${surah.lastAyah}) • Dipilih $selectedCount ayat"
    }

    private fun updateEstimate() {
        val cap = binding.etCapacity.text?.toString()?.toIntOrNull() ?: 15
        if (binding.rgTargetType.checkedRadioButtonId == R.id.rbSurah && selectedSurah != null) {
            val s = selectedSurah!!
            val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: s.firstAyah
            val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: s.lastAyah
            val count = (end - start + 1).coerceAtLeast(1)
            binding.tvTargetEstimate.text =
                "Estimasi: ${s.name} ayat $start–$end ($count ayat) • Kapasitas $cap bobot/sesi"
        } else {
            binding.tvTargetEstimate.text = "Estimasi kapasitas: $cap bobot ayat per sesi • Ayat tidak dipotong"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
