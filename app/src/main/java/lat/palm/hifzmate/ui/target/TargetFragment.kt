package lat.palm.hifzmate.ui.target

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTargetBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import java.util.Locale

class TargetFragment : Fragment() {
    private var _binding: FragmentTargetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TargetViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTargetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rgTargetType.setOnCheckedChangeListener { _, checkedId ->
            val isSurah = checkedId == R.id.rbSurah
            binding.layoutSurahInputs.visibility = if (isSurah) View.VISIBLE else View.GONE
            binding.layoutUnitInputs.visibility = if (isSurah) View.GONE else View.VISIBLE
            clearErrors()
            updateEstimate()
        }

        binding.etCapacity.doAfterTextChanged { updateEstimate() }

        binding.btnTargetLocation.setOnClickListener {
            LocationDialogHelper.show(requireContext(), viewModel.currentLocation.value) { loc ->
                viewModel.saveLocation(loc)
                Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnSimpanTarget.setOnClickListener { submitIfValid() }

        viewModel.currentLocation.observe(viewLifecycleOwner) { loc ->
            binding.tvTargetLocationStatus.text = if (loc != null) {
                getString(R.string.schedule_location_format, loc.cityName, loc.latitude, loc.longitude, loc.zoneId.id)
            } else {
                getString(R.string.location_not_set)
            }
        }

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
                    val msg = resolveErrorMessage(state.messageResOrText)
                    when (state.field) {
                        TargetField.TITLE -> binding.tilTargetTitle.error = msg
                        TargetField.SURAH -> binding.tilSurahNumber.error = msg
                        TargetField.AYAH_START -> binding.tilAyahStart.error = msg
                        TargetField.AYAH_END -> binding.tilAyahEnd.error = msg
                        TargetField.START_UNIT -> binding.tilStartUnit.error = msg
                        TargetField.END_UNIT -> binding.tilEndUnit.error = msg
                    }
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

    private fun submitIfValid() {
        clearErrors()
        var valid = true

        val title = binding.etTargetTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.tilTargetTitle.error = getString(R.string.target_err_title)
            valid = false
        }

        val duration = binding.etDurationMonths.text?.toString()?.trim()?.toIntOrNull()
        if (duration == null || duration <= 0) {
            binding.tilDurationMonths.error = getString(R.string.target_err_duration)
            valid = false
        }

        val capacity = binding.etCapacity.text?.toString()?.trim()?.toDoubleOrNull()
        if (capacity == null || capacity <= 0.0) {
            binding.tilCapacity.error = getString(R.string.target_err_capacity)
            valid = false
        }

        if (binding.rbSurah.isChecked) {
            val surahNum = binding.etSurahNumber.text?.toString()?.trim()?.toIntOrNull()
            val ayahStart = binding.etAyahStart.text?.toString()?.trim()?.toIntOrNull()
            val ayahEnd = binding.etAyahEnd.text?.toString()?.trim()?.toIntOrNull()

            if (surahNum == null || surahNum !in 1..114) {
                binding.tilSurahNumber.error = getString(R.string.target_err_surah)
                valid = false
            }
            if (ayahStart == null || ayahStart <= 0) {
                binding.tilAyahStart.error = getString(R.string.target_err_ayah_start)
                valid = false
            }
            if (ayahEnd == null || ayahEnd <= 0) {
                binding.tilAyahEnd.error = getString(R.string.target_err_ayah_end)
                valid = false
            } else if (ayahStart != null && ayahEnd < ayahStart) {
                binding.tilAyahEnd.error = getString(R.string.target_err_ayah_order)
                valid = false
            }

            if (valid && surahNum != null && ayahStart != null && ayahEnd != null && duration != null && capacity != null) {
                viewModel.submitTarget(
                    title = title,
                    mode = TargetMode.SURAH,
                    firstValue = ayahStart,
                    secondValue = ayahEnd,
                    surahNumber = surahNum,
                    durationMonths = duration,
                    capacity = capacity
                )
            }
        } else {
            val isJuz = binding.rbJuz.isChecked
            val maxUnit = if (isJuz) 30 else 604
            val unitLabel = getString(if (isJuz) R.string.target_type_juz else R.string.target_type_page)
            val startUnit = binding.etStartUnit.text?.toString()?.trim()?.toIntOrNull()
            val endUnit = binding.etEndUnit.text?.toString()?.trim()?.toIntOrNull()

            if (startUnit == null || startUnit !in 1..maxUnit) {
                binding.tilStartUnit.error = getString(R.string.target_err_unit_range, unitLabel, maxUnit)
                valid = false
            }
            if (endUnit == null || endUnit !in 1..maxUnit) {
                binding.tilEndUnit.error = getString(R.string.target_err_unit_range, unitLabel, maxUnit)
                valid = false
            } else if (startUnit != null && endUnit < startUnit) {
                binding.tilEndUnit.error = getString(R.string.target_err_unit_order, unitLabel)
                valid = false
            }

            if (valid && startUnit != null && endUnit != null && duration != null && capacity != null) {
                viewModel.submitTarget(
                    title = title,
                    mode = if (isJuz) TargetMode.JUZ else TargetMode.PAGE,
                    firstValue = startUnit,
                    secondValue = endUnit,
                    surahNumber = null,
                    durationMonths = duration,
                    capacity = capacity
                )
            }
        }
    }

    private fun clearErrors() {
        binding.tilTargetTitle.error = null
        binding.tilStartUnit.error = null
        binding.tilEndUnit.error = null
        binding.tilSurahNumber.error = null
        binding.tilAyahStart.error = null
        binding.tilAyahEnd.error = null
        binding.tilDurationMonths.error = null
        binding.tilCapacity.error = null
    }

    private fun resolveErrorMessage(msg: TargetErrorMessage): String {
        return when (msg) {
            is TargetErrorMessage.Res -> getString(msg.resId)
            is TargetErrorMessage.SurahMaxAyah ->
                getString(R.string.target_err_surah_max_ayah, msg.surahNum, msg.maxAyah)
            is TargetErrorMessage.Text -> msg.value
        }
    }

    private fun updateEstimate() {
        val cap = binding.etCapacity.text?.toString()?.trim()?.toDoubleOrNull()
        binding.tvTargetEstimate.text = if (cap != null && cap > 0.0) {
            val formatted = if (cap % 1.0 == 0.0) {
                cap.toInt().toString()
            } else {
                String.format(Locale.US, "%.1f", cap)
            }
            getString(R.string.target_estimate_format, formatted)
        } else {
            getString(R.string.target_estimate_empty)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
