package lat.palm.hifzmate.ui.dashboard

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentDashboardBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.DashboardUiModel
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import lat.palm.hifzmate.ui.common.UiState

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private var hideStreakBadge = false
    private var lastDashboard: DashboardUiModel? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBuatTarget.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_target)
        }
        binding.btnAturJadwal.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_schedule)
        }
        binding.btnLihatRencana.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_plan)
        }
        binding.btnRiwayat.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_history)
        }
        binding.btnStatistik.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_stats)
        }
        binding.btnBukaSesi.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_session)
        }
        binding.btnSetLocation.setOnClickListener {
            LocationDialogHelper.show(requireContext(), viewModel.currentLocation.value) { loc ->
                viewModel.saveLocation(loc)
                Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
            }
        }
        binding.tvToggleStreak.setOnClickListener {
            hideStreakBadge = !hideStreakBadge
            lastDashboard?.let { renderStreak(it) }
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> {
                    binding.tvDashboardData.text = getString(R.string.dashboard_loading)
                    binding.tvDashboardSubtitle.text = ""
                }
                is UiState.Error -> {
                    binding.tvDashboardData.text = getString(R.string.dashboard_data_error)
                    binding.tvDashboardSubtitle.text = state.message
                }
                is UiState.Success -> {
                    lastDashboard = state.data
                    renderDashboard(state.data)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadDashboardState()
    }

    private fun renderDashboard(d: DashboardUiModel) {
        val ctx = requireContext()

        if (!d.hasActiveGoal) {
            binding.tvTargetBannerLabel.text = getString(R.string.dashboard_no_target)
            binding.tvDashboardData.text = if (d.isDataError) {
                getString(R.string.dashboard_data_error)
            } else {
                getString(R.string.dashboard_no_target)
            }
            binding.tvDashboardSubtitle.text = if (d.isDataError) {
                getString(R.string.dashboard_data_error_desc)
            } else {
                getString(R.string.dashboard_no_target_desc)
            }
            binding.progressBar.progress = 0
            binding.tvTodayRange.text = getString(R.string.dashboard_no_session_range)
            binding.tvTodaySlot.text = getString(R.string.dashboard_no_slot_active)
            binding.cardRealismWarning.visibility = View.GONE
            binding.cardPermissionWarning.visibility = View.GONE
            binding.tvStreakBadge.visibility = View.GONE
            binding.tvToggleStreak.visibility = View.GONE
            binding.cardLocationWarning.visibility = if (d.locationRequired) View.VISIBLE else View.GONE
            return
        }

        binding.cardLocationWarning.visibility = View.GONE
        binding.tvTargetBannerLabel.text = getString(R.string.dashboard_active_target)
        binding.tvDashboardData.text = d.targetTitle
        binding.tvDashboardSubtitle.text = getString(
            R.string.dashboard_progress_format,
            d.masteredAyahCount,
            d.totalAyahCount,
            d.remainingAyahCount
        )
        binding.progressBar.progress = d.progressPercent

        renderStreak(d)

        val warningMessages = buildList {
            if (d.showNoActiveScheduleWarning) add(getString(R.string.dashboard_warning_no_schedule))
            if (d.showNoTimeLeftWarning) add(getString(R.string.dashboard_warning_no_time_left))
            val realism = ErrorStringMapper.formatWarnings(ctx, d.warnings)
            if (realism.isNotEmpty()) add(realism)
        }
        if (warningMessages.isNotEmpty()) {
            binding.cardRealismWarning.visibility = View.VISIBLE
            binding.tvRealismWarning.text = warningMessages.joinToString("\n")
        } else {
            binding.cardRealismWarning.visibility = View.GONE
        }

        val permissionMessages = buildList {
            if (d.showNotificationWarning) add(getString(R.string.warning_permissions_notif))
            if (d.showExactAlarmWarning) add(getString(R.string.warning_permissions_exact_alarm))
            if (d.showBatteryWarning) add(getString(R.string.dashboard_warning_battery))
        }
        if (permissionMessages.isNotEmpty()) {
            binding.cardPermissionWarning.visibility = View.VISIBLE
            binding.tvPermissionWarning.text = permissionMessages.joinToString("\n")
            binding.btnOpenPermissionSettings.setOnClickListener {
                openRelevantPermissionSettings(d)
            }
        } else {
            binding.cardPermissionWarning.visibility = View.GONE
        }

        binding.tvTodayRange.text = ErrorStringMapper.formatRange(ctx, d.nextSessionRanges)
        binding.tvTodaySlot.text = d.nextSessionSlotLabel?.let { label ->
            getString(R.string.dashboard_slot_format, label, d.nextSessionAyahCount)
        } ?: getString(R.string.dashboard_no_slot_active)
    }

    private fun renderStreak(d: DashboardUiModel) {
        if (!d.hasActiveGoal) {
            binding.tvStreakBadge.visibility = View.GONE
            binding.tvToggleStreak.visibility = View.GONE
            return
        }
        binding.tvToggleStreak.visibility = View.VISIBLE
        if (hideStreakBadge) {
            binding.tvStreakBadge.visibility = View.GONE
            binding.tvToggleStreak.text = getString(R.string.dashboard_streak_toggle_show)
        } else {
            binding.tvStreakBadge.visibility = View.VISIBLE
            binding.tvToggleStreak.text = getString(R.string.dashboard_streak_toggle_hide)
            binding.tvStreakBadge.text = if (d.streakDays > 0) {
                getString(R.string.dashboard_streak_format, d.streakDays)
            } else {
                getString(R.string.dashboard_streak_gentle_zero)
            }
        }
    }

    private fun openRelevantPermissionSettings(d: DashboardUiModel) {
        val pkg = requireContext().packageName
        val intent = when {
            d.showNotificationWarning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                }
            }
            d.showNotificationWarning -> {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$pkg")
                }
            }
            d.showExactAlarmWarning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$pkg")
                }
            }
            else -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        runCatching { startActivity(intent) }
            .onFailure {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:$pkg")
                        }
                    )
                }
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
