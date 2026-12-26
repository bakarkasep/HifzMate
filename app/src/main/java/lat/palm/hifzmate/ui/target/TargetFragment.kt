package lat.palm.hifzmate.ui.target

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTargetBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import lat.palm.hifzmate.ui.common.SurahNames

/**
 * Layar Target. Tampilan memakai desain baru (dropdown juz/halaman/surah),
 * sedangkan seluruh logika (validasi, hitung rencana, simpan, ganti target)
 * tetap lewat [TargetViewModel] dan use case domain.
 */
class TargetFragment : Fragment() {
    private var _binding: FragmentTargetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TargetViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private val quranReader
        get() = (requireActivity().application as HifzMateApp).container.quranReader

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
            if (end < start) binding.etAyahEnd.setText(start.toString(), false)
            updateSurahInfoText()
            updateEstimate()
        }

        binding.etAyahEnd.setOnItemClickListener { _, _, _, _ ->
            val surah = selectedSurah ?: return@setOnItemClickListener
            val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: surah.firstAyah
            val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: surah.lastAyah
            if (end < start) binding.etAyahStart.setText(end.toString(), false)
            updateSurahInfoText()
            updateEstimate()
        }

        binding.etCapacity.setOnItemClickListener { _, _, _, _ -> updateEstimate() }

        binding.btnSimpanTarget.setOnClickListener { submit() }

        viewModel.targetState.observe(viewLifecycleOwner) { state ->
            binding.btnSimpanTarget.isEnabled = state !is TargetResultState.Loading
            when (state) {
                is TargetResultState.Idle, is TargetResultState.Loading -> Unit
                is TargetResultState.Created -> {
                    Toast.makeText(requireContext(), R.string.target_created, Toast.LENGTH_SHORT).show()
                    viewModel.resetState()
                    findNavController().navigate(R.id.action_target_to_schedule)
                }
                is TargetResultState.Changed -> {
                    Toast.makeText(requireContext(), R.string.target_changed, Toast.LENGTH_SHORT).show()
                    viewModel.resetState()
                    findNavController().navigate(R.id.action_target_to_schedule)
                }
                is TargetResultState.LocationRequired -> {
                    Toast.makeText(requireContext(), R.string.dashboard_warning_location, Toast.LENGTH_LONG).show()
                    viewModel.resetState()
                    LocationDialogHelper.show(requireContext(), null) { loc ->
                        viewModel.saveLocation(loc)
                        Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
                    }
                }
                is TargetResultState.RequiresConfirmation -> {
                    val preview = state.preview
                    val warningText = ErrorStringMapper.formatWarnings(requireContext(), preview.plan.warnings)
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.target_confirm_title)
                        .setMessage(
                            getString(
                                R.string.target_confirm_body,
                                preview.sessionCount,
                                preview.remainingAyahCount,
                                warningText
                            )
                        )
                        .setNegativeButton(R.string.target_confirm_cancel) { _, _ -> viewModel.resetState() }
                        .setPositiveButton(R.string.target_confirm_continue) { _, _ ->
                            viewModel.confirmCreateGoal(state.title, state.request)
                        }
                        .show()
                }
                is TargetResultState.RequiresChangeConfirmation -> {
                    val preview = state.preview
                    val warningText = ErrorStringMapper.formatWarnings(requireContext(), preview.calculation.plan.warnings)
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.target_confirm_title)
                        .setMessage(
                            getString(
                                R.string.target_confirm_body,
                                preview.calculation.sessionCount,
                                preview.calculation.remainingAyahCount,
                                warningText
                            )
                        )
                        .setNegativeButton(R.string.target_confirm_cancel) { _, _ -> viewModel.resetState() }
                        .setPositiveButton(R.string.target_confirm_continue) { _, _ ->
                            viewModel.confirmChangeGoal(preview)
                        }
                        .show()
                }
                is TargetResultState.PlanRejected -> {
                    val msg = ErrorStringMapper.formatGoalPlanError(requireContext(), state.result)
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                    viewModel.resetState()
                }
                is TargetResultState.FieldError -> {
                    // Desain baru tidak punya TextInputLayout per kolom, jadi pesan ditampilkan sebagai toast.
                    Toast.makeText(requireContext(), resolveErrorMessage(state.messageResOrText), Toast.LENGTH_LONG).show()
                    viewModel.resetState()
                }
                is TargetResultState.Error -> {
                    Toast.makeText(requireContext(), resolveErrorMessage(state.messageRes), Toast.LENGTH_LONG).show()
                    viewModel.resetState()
                }
            }
        }

        updateEstimate()
    }

    private fun submit() {
        val duration = binding.etDurationMonths.text?.toString()?.trim()?.toIntOrNull()
        if (duration == null || duration <= 0) {
            Toast.makeText(requireContext(), R.string.target_err_duration, Toast.LENGTH_SHORT).show()
            return
        }
        val capacity = binding.etCapacity.text?.toString()?.trim()?.toDoubleOrNull()
        if (capacity == null || capacity <= 0.0) {
            Toast.makeText(requireContext(), R.string.target_err_capacity, Toast.LENGTH_SHORT).show()
            return
        }

        when (binding.rgTargetType.checkedRadioButtonId) {
            R.id.rbSurah -> {
                val surah = selectedSurah
                val start = binding.etAyahStart.text?.toString()?.trim()?.toIntOrNull()
                val end = binding.etAyahEnd.text?.toString()?.trim()?.toIntOrNull()
                if (surah == null || start == null || end == null) {
                    Toast.makeText(requireContext(), R.string.target_err_surah, Toast.LENGTH_SHORT).show()
                    return
                }
                viewModel.submitTarget(
                    title = "Surah ${surah.surahId} (${SurahNames.get(surah.surahId)}), ayat $start–$end",
                    mode = TargetMode.SURAH,
                    firstValue = start,
                    secondValue = end,
                    surahNumber = surah.surahId,
                    durationMonths = duration,
                    capacity = capacity
                )
            }
            else -> {
                val isJuz = binding.rbJuz.isChecked
                val first = binding.etStartUnit.text?.toString()?.trim()?.toIntOrNull()
                val second = binding.etEndUnit.text?.toString()?.trim()?.toIntOrNull()
                val maxUnit = if (isJuz) 30 else 604
                val unitLabel = getString(if (isJuz) R.string.target_type_juz else R.string.target_type_page)
                if (first == null || first !in 1..maxUnit || second == null || second !in 1..maxUnit) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.target_err_unit_range, unitLabel, maxUnit),
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                if (second < first) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.target_err_unit_order, unitLabel),
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                val title = when {
                    isJuz && first == second -> "Juz $first"
                    isJuz -> "Juz $first–$second"
                    first == second -> "Halaman $first"
                    else -> "Halaman $first–$second"
                }
                viewModel.submitTarget(
                    title = title,
                    mode = if (isJuz) TargetMode.JUZ else TargetMode.PAGE,
                    firstValue = first,
                    secondValue = second,
                    surahNumber = null,
                    durationMonths = duration,
                    capacity = capacity
                )
            }
        }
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
        val options = if (isPage) pageOptions else juzOptions
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, options)
        binding.etStartUnit.setAdapter(adapter)
        binding.etEndUnit.setAdapter(adapter)
        val defaultVal = if (isPage) "1" else "30"
        binding.etStartUnit.setText(defaultVal, false)
        binding.etEndUnit.setText(defaultVal, false)
    }

    private fun setupSurahJuzDropdown() {
        binding.etSurahJuz.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, juzOptions)
        )
        binding.etSurahJuz.setText("30", false)
    }

    /** Daftar surah dalam satu juz, dibaca lewat QuranReader (lapisan domain). */
    private fun loadSurahsForJuz(juz: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val firstId = quranReader.getFirstAyahIdOfJuz(juz) ?: error("Juz $juz tidak ditemukan")
                val lastId = quranReader.getLastAyahIdOfJuz(juz) ?: error("Juz $juz tidak ditemukan")
                quranReader.getAyahsInRange(firstId, lastId)
                    .groupBy { it.surahId }
                    .toSortedMap()
                    .map { (surahId, list) ->
                        val minAyah = list.minOf { it.ayahNumber }
                        val maxAyah = list.maxOf { it.ayahNumber }
                        SurahInJuz(
                            surahId = surahId,
                            name = SurahNames.get(surahId),
                            firstAyah = minAyah,
                            lastAyah = maxAyah,
                            totalAyahInSurah = quranReader.getSurahAyahCount(surahId) ?: maxAyah
                        )
                    }
            }.onSuccess { list ->
                if (_binding == null) return@onSuccess
                surahsInSelectedJuz = list
                binding.etSurahNumber.setAdapter(
                    ArrayAdapter(
                        requireContext(),
                        android.R.layout.simple_dropdown_item_1line,
                        list.map { it.label }
                    )
                )
                val defaultSurah = list.firstOrNull { it.surahId == 93 } ?: list.firstOrNull()
                if (defaultSurah != null) selectSurah(defaultSurah)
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
        val s = selectedSurah
        if (binding.rgTargetType.checkedRadioButtonId == R.id.rbSurah && s != null) {
            val start = binding.etAyahStart.text?.toString()?.toIntOrNull() ?: s.firstAyah
            val end = binding.etAyahEnd.text?.toString()?.toIntOrNull() ?: s.lastAyah
            val count = (end - start + 1).coerceAtLeast(1)
            binding.tvTargetEstimate.text =
                "Estimasi: ${s.name} ayat $start–$end ($count ayat) • Kapasitas $cap bobot/sesi"
        } else {
            binding.tvTargetEstimate.text = "Estimasi kapasitas: $cap bobot ayat per sesi • Ayat tidak dipotong"
        }
    }

    private fun resolveErrorMessage(msg: TargetErrorMessage): String {
        return when (msg) {
            is TargetErrorMessage.Res -> getString(msg.resId)
            is TargetErrorMessage.SurahMaxAyah ->
                getString(R.string.target_err_surah_max_ayah, msg.surahNum, msg.maxAyah)
            is TargetErrorMessage.Text -> msg.value
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
