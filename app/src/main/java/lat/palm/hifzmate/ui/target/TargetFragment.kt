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
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTargetBinding
import lat.palm.hifzmate.domain.logic.ScheduleValidator
import lat.palm.hifzmate.domain.model.CreateGoalError
import lat.palm.hifzmate.domain.model.GoalPlanResult
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.ui.common.SurahNames
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Layar Target satu layar: satu surah dan ayat (dari-sampai), tanggal selesai, waktu hafalan,
 * lalu pratinjau rencana. Logika (validasi, hitung rencana, simpan) ada di [TargetViewModel].
 */
class TargetFragment : Fragment() {
    private var _binding: FragmentTargetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TargetViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private val quranReader
        get() = (requireActivity().application as HifzMateApp).container.quranReader

    private val idLocale: Locale = Locale.forLanguageTag("id-ID")

    private val surahLabels = (1..114).map { "$it. ${SurahNames.get(it)}" }

    private var startSurah = DEFAULT_SURAH
    private var startAyah = 1
    private var startAyahCount = 0
    private var endSurah = DEFAULT_SURAH
    private var endAyah = 1
    private var endAyahCount = 0

    private var mode = TargetMode.SURAH
    private var startJuz = DEFAULT_JUZ
    private var endJuz = DEFAULT_JUZ

    private var deadline: LocalDate = LocalDate.now().plusDays(DEFAULT_DAYS)
    private var prayers: Set<PrayerKey> = emptySet()
    private var useCustomTimes = false
    private val customMinutes = mutableListOf<Int>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTargetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val surahAdapter = { ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, surahLabels) }
        binding.etStartSurah.setAdapter(surahAdapter())

        binding.etStartSurah.setOnItemClickListener { _, _, position, _ -> pickStartSurah(position + 1) }

        binding.etStartAyah.setOnItemClickListener { _, _, position, _ ->
            startAyah = position + 1
            if (endSurah == startSurah && endAyah < startAyah) {
                endAyah = startAyah
                binding.etEndAyah.setText(endAyah.toString(), false)
            }
            refreshPreview()
        }
        binding.etEndAyah.setOnItemClickListener { _, _, position, _ ->
            endAyah = position + 1
            refreshPreview()
        }
        binding.btnToSurahEnd.setOnClickListener {
            if (endAyahCount > 0) {
                endAyah = endAyahCount
                binding.etEndAyah.setText(endAyah.toString(), false)
                refreshPreview()
            }
        }

        // Mode Juz: dropdown "Dari juz" / "Sampai juz" (1..30) beserta informasi rentang nyata.
        val juzLabels = (1..30).map { getString(R.string.target_form_juz_item, it) }
        val juzAdapter = { ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, juzLabels) }
        binding.etStartJuz.setAdapter(juzAdapter())
        binding.etEndJuz.setAdapter(juzAdapter())
        binding.etStartJuz.setText(juzLabels[startJuz - 1], false)
        binding.etEndJuz.setText(juzLabels[endJuz - 1], false)
        binding.etStartJuz.setOnItemClickListener { _, _, position, _ ->
            startJuz = position + 1
            if (endJuz < startJuz) {
                endJuz = startJuz
                binding.etEndJuz.setText(juzLabels[endJuz - 1], false)
            }
            onJuzChanged()
        }
        binding.etEndJuz.setOnItemClickListener { _, _, position, _ ->
            endJuz = position + 1
            onJuzChanged()
        }
        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            mode = if (checkedId == R.id.btnModeJuz) TargetMode.JUZ else TargetMode.SURAH
            binding.layoutSurahMode.visibility = if (mode == TargetMode.SURAH) View.VISIBLE else View.GONE
            binding.layoutJuzMode.visibility = if (mode == TargetMode.JUZ) View.VISIBLE else View.GONE
            if (mode == TargetMode.JUZ) updateJuzInfo()
            refreshPreview()
        }

        updateDateTexts()
        binding.btnPickDate.setOnClickListener { pickDate() }

        binding.cgTimeChoice.setOnCheckedStateChangeListener { _, _ ->
            readTimeChips()
            refreshPreview()
        }
        readTimeChips()
        binding.btnAddTime.setOnClickListener { addTime() }

        binding.btnSetLocation.setOnClickListener { showLocationDialog() }
        binding.btnSimpanTarget.setOnClickListener { submit() }

        viewModel.currentLocation.observe(viewLifecycleOwner) { refreshPreview() }
        viewModel.preview.observe(viewLifecycleOwner) { render(it) }
        viewModel.targetState.observe(viewLifecycleOwner) { handleState(it) }

        pickStartSurah(DEFAULT_SURAH)
    }

    // ---------------------------------------------------------------- surah & ayat

    private suspend fun ayahCountOf(surah: Int): Int =
        runCatching { quranReader.getSurahAyahCount(surah) }.getOrNull() ?: 1

    private fun ayahAdapter(count: Int) = ArrayAdapter(
        requireContext(),
        android.R.layout.simple_dropdown_item_1line,
        (1..count).map { it.toString() }
    )

    /** Memilih surah: ayat awal 1, ayat akhir = akhir surah (bisa diubah). Satu target = satu surah. */
    private fun pickStartSurah(surah: Int) {
        startSurah = surah
        startAyah = 1
        endSurah = surah
        binding.etStartSurah.setText(surahLabels[surah - 1], false)
        viewLifecycleOwner.lifecycleScope.launch {
            val count = ayahCountOf(surah)
            if (_binding == null) return@launch
            startAyahCount = count
            endAyahCount = count
            endAyah = count
            binding.etStartAyah.setAdapter(ayahAdapter(count))
            binding.etStartAyah.setText("1", false)
            binding.etEndAyah.setAdapter(ayahAdapter(count))
            binding.etEndAyah.setText(count.toString(), false)
            refreshPreview()
        }
    }

    // ---------------------------------------------------------------- juz

    private fun onJuzChanged() {
        updateJuzInfo()
        refreshPreview()
    }

    /** Menampilkan ayat pertama dan terakhir yang sebenarnya untuk rentang juz terpilih. */
    private fun updateJuzInfo() {
        val from = startJuz
        val to = endJuz
        viewLifecycleOwner.lifecycleScope.launch {
            val firstId = runCatching { quranReader.getFirstAyahIdOfJuz(from) }.getOrNull()
            val lastId = runCatching { quranReader.getLastAyahIdOfJuz(to) }.getOrNull()
            val first = firstId?.let { runCatching { quranReader.getAyahById(it) }.getOrNull() }
            val last = lastId?.let { runCatching { quranReader.getAyahById(it) }.getOrNull() }
            if (_binding == null || from != startJuz || to != endJuz) return@launch
            binding.tvJuzInfo.text =
                if (first != null && last != null) {
                    getString(
                        R.string.target_form_juz_info,
                        SurahNames.get(first.surahId), first.ayahNumber,
                        SurahNames.get(last.surahId), last.ayahNumber
                    )
                } else {
                    ""
                }
        }
    }

    // ---------------------------------------------------------------- tanggal & waktu

    private fun updateDateTexts() {
        binding.btnPickDate.text = deadline.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", idLocale))
        val days = ChronoUnit.DAYS.between(LocalDate.now(), deadline).toInt()
        binding.tvDaysLeft.text =
            if (days <= 0) getString(R.string.target_form_days_today)
            else getString(R.string.target_form_days_left, days)
    }

    private fun pickDate() {
        val todayMs = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val deadlineMs = deadline.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val constraints = CalendarConstraints.Builder()
            .setStart(todayMs)
            .setValidator(DateValidatorPointForward.from(todayMs))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.target_form_pick_date)
            .setSelection(maxOf(deadlineMs, todayMs))
            .setCalendarConstraints(constraints)
            .build()
        picker.addOnPositiveButtonClickListener { ms ->
            deadline = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            updateDateTexts()
            refreshPreview()
        }
        picker.show(childFragmentManager, "deadline")
    }

    /** Membaca chip waktu: beberapa waktu salat boleh dipilih bersamaan dengan jam sendiri. */
    private fun readTimeChips() {
        val ids = binding.cgTimeChoice.checkedChipIds
        prayers = buildSet {
            if (R.id.chipSubuh in ids) add(PrayerKey.FAJR)
            if (R.id.chipDhuhr in ids) add(PrayerKey.DHUHR)
            if (R.id.chipAsr in ids) add(PrayerKey.ASR)
            if (R.id.chipMaghrib in ids) add(PrayerKey.MAGHRIB)
            if (R.id.chipIsha in ids) add(PrayerKey.ISHA)
        }
        useCustomTimes = R.id.chipCustom in ids
        binding.layoutCustomTimes.visibility = if (useCustomTimes) View.VISIBLE else View.GONE
    }

    private fun addTime() {
        val max = ScheduleValidator.MAX_ACTIVE_SCHEDULES
        if (customMinutes.size >= max) {
            Toast.makeText(requireContext(), getString(R.string.target_form_max_times, max), Toast.LENGTH_SHORT).show()
            return
        }
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(8)
            .setMinute(0)
            .setTitleText(R.string.target_form_time_title)
            .build()
        picker.addOnPositiveButtonClickListener {
            val minutes = picker.hour * 60 + picker.minute
            if (minutes !in customMinutes) {
                customMinutes.add(minutes)
                customMinutes.sort()
                renderCustomChips()
                refreshPreview()
            }
        }
        picker.show(childFragmentManager, "time")
    }

    private fun renderCustomChips() {
        binding.cgCustomTimes.removeAllViews()
        for (minutes in customMinutes.toList()) {
            val chip = Chip(requireContext()).apply {
                text = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
                isCloseIconVisible = true
                setOnCloseIconClickListener {
                    customMinutes.remove(minutes)
                    renderCustomChips()
                    refreshPreview()
                }
            }
            binding.cgCustomTimes.addView(chip)
        }
    }

    // ---------------------------------------------------------------- pratinjau & simpan

    private fun currentInput() = TargetFormInput(
        startSurah = startSurah,
        startAyah = startAyah,
        endSurah = endSurah,
        endAyah = endAyah,
        deadline = deadline,
        prayers = prayers,
        customMinutes = if (useCustomTimes) customMinutes.toList() else emptyList(),
        mode = mode,
        startJuz = startJuz,
        endJuz = endJuz
    )

    private fun refreshPreview() {
        if (_binding == null || startAyahCount == 0 || endAyahCount == 0) return
        binding.tvPreviewMain.text = getString(R.string.target_form_preview_loading)
        binding.tvPreviewDetail.text = ""
        binding.tvPreviewWarning.visibility = View.GONE
        binding.btnSetLocation.visibility = View.GONE
        viewModel.updatePreview(currentInput())
    }

    private fun formatPages(v: Double) = String.format(idLocale, "%.1f", v)

    private fun render(state: TargetPreviewState) {
        if (_binding == null) return
        binding.tvPreviewWarning.visibility = View.GONE
        binding.btnSetLocation.visibility = View.GONE
        when (state) {
            is TargetPreviewState.None -> {
                binding.tvPreviewMain.text = ""
                binding.tvPreviewDetail.text = ""
            }
            is TargetPreviewState.Ready -> {
                binding.tvPreviewMain.text =
                    if (state.maxPages > 0.0) {
                        getString(
                            R.string.target_form_preview_main,
                            state.sessionCount,
                            formatPages(state.averagePages),
                            formatPages(state.maxPages)
                        )
                    } else {
                        getString(R.string.target_form_preview_main_nopage, state.sessionCount, state.ayahCount)
                    }
                val first = state.firstSessionAt
                binding.tvPreviewDetail.text =
                    if (first != null) {
                        getString(
                            R.string.target_form_preview_first,
                            DateTimeFormatter.ofPattern("EEEE, d MMM yyyy HH:mm", idLocale)
                                .withZone(state.zone)
                                .format(first)
                        )
                    } else {
                        getString(R.string.target_form_preview_ayah, state.ayahCount)
                    }
                val warning = ErrorStringMapper.formatWarnings(requireContext(), state.warnings)
                if (warning.isNotBlank()) {
                    binding.tvPreviewWarning.text = warning
                    binding.tvPreviewWarning.visibility = View.VISIBLE
                }
            }
            is TargetPreviewState.Rejected -> {
                val r = state.result
                binding.tvPreviewDetail.text = ""
                if (r is GoalPlanResult.Rejected && r.code == CreateGoalError.LOCATION_REQUIRED) {
                    binding.tvPreviewMain.text = getString(R.string.target_form_need_location)
                    binding.btnSetLocation.visibility = View.VISIBLE
                } else {
                    binding.tvPreviewMain.text = ErrorStringMapper.formatGoalPlanError(requireContext(), r)
                }
            }
            is TargetPreviewState.Invalid -> {
                binding.tvPreviewMain.text = resolveErrorMessage(state.message)
                binding.tvPreviewDetail.text = ""
            }
        }
    }

    private fun buildTitle(): String {
        if (mode == TargetMode.JUZ) {
            return if (startJuz == endJuz) {
                getString(R.string.target_title_juz_single, startJuz)
            } else {
                getString(R.string.target_title_juz_range, startJuz, endJuz)
            }
        }
        val first = SurahNames.get(startSurah)
        return if (startSurah == endSurah) {
            when {
                startAyah == 1 && endAyah == endAyahCount -> first
                startAyah == endAyah -> "$first ayat $startAyah"
                else -> "$first ayat $startAyah–$endAyah"
            }
        } else {
            "$first $startAyah – ${SurahNames.get(endSurah)} $endAyah"
        }
    }

    private fun submit() {
        if (startAyahCount == 0 || endAyahCount == 0) return
        viewModel.submitTarget(buildTitle(), currentInput())
    }

    private fun showLocationDialog() {
        LocationDialogHelper.show(requireContext(), viewModel.currentLocation.value) { loc ->
            viewModel.saveLocation(loc)
            Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleState(state: TargetResultState) {
        binding.btnSimpanTarget.isEnabled = state !is TargetResultState.Loading
        when (state) {
            is TargetResultState.Idle, is TargetResultState.Loading -> Unit
            is TargetResultState.Created -> {
                Toast.makeText(requireContext(), R.string.target_created, Toast.LENGTH_SHORT).show()
                SoundEffects.play(requireContext(), SoundEffects.Sfx.TAP)
                viewModel.resetState()
                findNavController().navigate(R.id.action_target_to_dashboard)
            }
            is TargetResultState.Changed -> {
                Toast.makeText(requireContext(), R.string.target_changed, Toast.LENGTH_SHORT).show()
                SoundEffects.play(requireContext(), SoundEffects.Sfx.TAP)
                viewModel.resetState()
                findNavController().navigate(R.id.action_target_to_dashboard)
            }
            is TargetResultState.LocationRequired -> {
                Toast.makeText(requireContext(), R.string.target_form_need_location, Toast.LENGTH_LONG).show()
                viewModel.resetState()
                showLocationDialog()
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
                Toast.makeText(requireContext(), resolveErrorMessage(state.messageResOrText), Toast.LENGTH_LONG).show()
                viewModel.resetState()
            }
            is TargetResultState.Error -> {
                Toast.makeText(requireContext(), resolveErrorMessage(state.messageRes), Toast.LENGTH_LONG).show()
                viewModel.resetState()
            }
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

    private companion object {
        const val DEFAULT_SURAH = 93
        const val DEFAULT_DAYS = 30L
        const val DEFAULT_JUZ = 30
    }
}
