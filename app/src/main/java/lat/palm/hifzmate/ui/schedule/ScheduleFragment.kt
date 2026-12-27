package lat.palm.hifzmate.ui.schedule

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentScheduleBinding
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import lat.palm.hifzmate.ui.common.UiState
import java.util.Locale

class ScheduleFragment : Fragment() {
    private var _binding: FragmentScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScheduleViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private var currentData: ScheduleUiData? = null
    private var isBindingState = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnEditLocation.setOnClickListener {
            LocationDialogHelper.show(requireContext(), currentData?.location) { loc ->
                viewModel.saveLocation(loc)
                Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
            }
        }

        binding.switchSubuh.setOnCheckedChangeListener { _, isChecked ->
            if (!isBindingState) viewModel.setScheduleEnabled(currentData?.subuh, isChecked)
        }
        binding.switchIsya.setOnCheckedChangeListener { _, isChecked ->
            if (!isBindingState) viewModel.setScheduleEnabled(currentData?.isya, isChecked)
        }
        binding.switchCustom.setOnCheckedChangeListener { _, isChecked ->
            if (!isBindingState) viewModel.setScheduleEnabled(currentData?.custom, isChecked)
        }

        binding.btnRestoreDefault.setOnClickListener {
            viewModel.restoreDefaults()
        }

        binding.btnSimpanJadwal.setOnClickListener {
            findNavController().navigate(R.id.action_schedule_to_plan)
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> Unit
                is UiState.Error -> {
                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                }
                is UiState.Success -> {
                    currentData = state.data
                    render(state.data)
                }
            }
        }

        viewModel.actionEvent.observe(viewLifecycleOwner) { event ->
            when (event) {
                null -> Unit
                is ScheduleActionEvent.Saved -> {
                    Toast.makeText(requireContext(), R.string.schedule_saved, Toast.LENGTH_SHORT).show()
                    viewModel.clearEvent()
                }
                is ScheduleActionEvent.Restored -> {
                    Toast.makeText(requireContext(), R.string.schedule_restored, Toast.LENGTH_SHORT).show()
                    viewModel.clearEvent()
                }
                is ScheduleActionEvent.Failed -> {
                    Toast.makeText(requireContext(), R.string.schedule_err_unexpected, Toast.LENGTH_LONG).show()
                    viewModel.clearEvent()
                }
                is ScheduleActionEvent.Error -> {
                    val msg = getString(ErrorStringMapper.getScheduleErrorMessage(event.code))
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                    viewModel.clearEvent()
                }
            }
        }
    }

    private fun render(data: ScheduleUiData) {
        val loc = data.location
        binding.tvPrayerLocationStatus.text = if (loc != null) {
            getString(R.string.schedule_location_format, loc.cityName, loc.latitude, loc.longitude, loc.zoneId.id)
        } else {
            getString(R.string.location_not_set)
        }

        if (!data.hasActiveGoal) {
            binding.tvScheduleNoGoal.visibility = View.VISIBLE
            binding.cardSchedules.visibility = View.GONE
            binding.btnRestoreDefault.isEnabled = false
            binding.tvAllOffWarning.visibility = View.GONE
            return
        }

        binding.tvScheduleNoGoal.visibility = View.GONE
        binding.cardSchedules.visibility = View.VISIBLE
        binding.btnRestoreDefault.isEnabled = true

        isBindingState = true
        binding.switchSubuh.isEnabled = data.subuh != null
        binding.switchSubuh.isChecked = data.subuh?.isEnabled == true
        binding.tvSubuhTimeDesc.text = formatScheduleDesc(data.subuh)

        binding.switchIsya.isEnabled = data.isya != null
        binding.switchIsya.isChecked = data.isya?.isEnabled == true
        binding.tvIsyaTimeDesc.text = formatScheduleDesc(data.isya)

        binding.switchCustom.isEnabled = data.custom != null
        binding.switchCustom.isChecked = data.custom?.isEnabled == true
        binding.tvCustomTimeDesc.text = formatScheduleDesc(data.custom)
        isBindingState = false

        binding.tvAllOffWarning.visibility = if (data.allDisabledWarning) View.VISIBLE else View.GONE
    }

    private fun formatScheduleDesc(schedule: ReminderSchedule?): String {
        if (schedule == null) return "-"
        return when (schedule.kind) {
            ScheduleKind.PRAYER_BASED -> {
                getString(R.string.schedule_time_prayer_format, schedule.prayerKey?.name ?: schedule.label)
            }
            ScheduleKind.CUSTOM_TIME -> {
                val mins = schedule.timeOfDayMinutes ?: 0
                val timeStr = String.format(Locale.US, "%02d:%02d", mins / 60, mins % 60)
                getString(R.string.schedule_time_fixed_format, timeStr)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
