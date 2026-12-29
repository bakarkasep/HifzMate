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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.FragmentDashboardBinding
import lat.palm.hifzmate.databinding.ItemDashboardGoalBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.LocationDialogHelper
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase
import lat.palm.hifzmate.ui.common.UiState

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnAddGoal.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_target)
        }
        binding.cardRevisionEntry.setOnClickListener {
            findNavController().navigate(R.id.revisionFragment)
        }
        binding.btnDeleteBrokenGoals.setOnClickListener {
            val ids = (viewModel.uiState.value as? UiState.Success)?.data?.errorGoalIds.orEmpty()
            if (ids.isEmpty()) return@setOnClickListener
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.b5_broken_dialog_title)
                .setMessage(R.string.b5_broken_dialog_msg)
                .setNegativeButton(R.string.b5_cancel, null)
                .setPositiveButton(R.string.b5_broken_delete) { _, _ -> viewModel.deleteBrokenGoals(ids) }
                .show()
        }
        binding.btnSetLocation.setOnClickListener {
            LocationDialogHelper.show(requireContext(), viewModel.currentLocation.value) { loc ->
                viewModel.saveLocation(loc)
                Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> Unit
                is UiState.Error -> {
                    binding.goalCardContainer.removeAllViews()
                    binding.tvDashboardEmpty.visibility = View.VISIBLE
                    binding.tvDashboardEmpty.text = getString(R.string.dashboard_data_error)
                }
                is UiState.Success -> render(state.data)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadDashboardState()
    }

    private fun render(d: DashboardScreenUi) {
        val ctx = requireContext()

        binding.tvDashboardDate.text = LocalDate.now().format(
            DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.forLanguageTag("id-ID"))
        )
        binding.tvDashboardHeader.text = d.displayName
            ?.let { getString(R.string.st_greeting_named, it) }
            ?: getString(R.string.mt_dashboard_title)
        binding.tvRevisionEntrySub.text = if (d.dueRevisionCount > 0) {
            getString(R.string.st_revision_sub, d.dueRevisionCount)
        } else {
            getString(R.string.st_revision_none)
        }

        binding.cardLocationWarning.visibility = if (d.locationRequired) View.VISIBLE else View.GONE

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

        binding.goalCardContainer.removeAllViews()
        binding.cardHero.visibility = if (d.cards.isEmpty()) View.GONE else View.VISIBLE
        binding.rowSectionGoals.visibility = if (d.cards.isEmpty()) View.GONE else View.VISIBLE
        binding.tvGoalCountInfo.text = getString(
            R.string.st_goal_count, d.cards.size, CreateGoalUseCase.MAX_ACTIVE_GOALS
        )
        val sessionCount = d.cards.count { it.nextSessionId != null }
        binding.tvHeroTitle.text = if (sessionCount == 0 && d.dueRevisionCount == 0) {
            getString(R.string.st_hero_calm)
        } else {
            getString(R.string.st_hero_title, sessionCount, d.dueRevisionCount)
        }
        val slots = d.cards.mapNotNull { it.nextSessionSlotLabel }.distinct()
        binding.tvHeroSub.text = if (slots.isEmpty()) {
            getString(R.string.st_hero_sub_none)
        } else {
            slots.joinToString(" · ")
        }
        binding.btnDeleteBrokenGoals.visibility =
            if (d.errorGoalIds.isEmpty()) View.GONE else View.VISIBLE
        if (d.cards.isNotEmpty() && d.errorGoalIds.isNotEmpty()) {
            // Sebagian target tampil, sebagian gagal dimuat: beri tahu, jangan diam-diam hilang.
            binding.tvDashboardEmpty.visibility = View.VISIBLE
            binding.tvDashboardEmpty.text = getString(R.string.b5_broken_some)
        }
        if (d.cards.isEmpty()) {
            binding.tvDashboardEmpty.visibility = View.VISIBLE
            binding.tvDashboardEmpty.text = getString(
                if (d.isDataError) R.string.dashboard_data_error_desc else R.string.mt_dashboard_empty
            )
            return
        }
        if (d.errorGoalIds.isEmpty()) binding.tvDashboardEmpty.visibility = View.GONE

        val inflater = LayoutInflater.from(ctx)
        for (card in d.cards) {
            val item = ItemDashboardGoalBinding.inflate(inflater, binding.goalCardContainer, false)
            item.tvGoalTitle.text = card.title
            item.tvGoalProgress.text = getString(
                R.string.dashboard_progress_format,
                card.masteredAyahCount,
                card.totalAyahCount,
                card.remainingAyahCount
            )
            item.progressGoal.progress = card.progressPercent
            item.tvGoalPercent.text = getString(R.string.st_percent_format, card.progressPercent)

            val warningMessages = buildList {
                if (card.showNoActiveScheduleWarning) add(getString(R.string.dashboard_warning_no_schedule))
                if (card.showNoTimeLeftWarning) add(getString(R.string.dashboard_warning_no_time_left))
                val realism = ErrorStringMapper.formatWarnings(ctx, card.warnings)
                if (realism.isNotEmpty()) add(realism)
            }
            if (warningMessages.isNotEmpty()) {
                item.tvGoalWarning.visibility = View.VISIBLE
                item.tvGoalWarning.text = warningMessages.joinToString("\n")
            } else {
                item.tvGoalWarning.visibility = View.GONE
            }

            item.tvGoalRange.text = ErrorStringMapper.formatRange(ctx, card.nextSessionRanges)
            item.tvGoalSlot.text = card.nextSessionSlotLabel?.let { label ->
                getString(R.string.dashboard_slot_format, label, card.nextSessionAyahCount)
            } ?: getString(R.string.dashboard_no_slot_active)

            val sessionId = card.nextSessionId
            item.btnGoalOpenSession.isEnabled = sessionId != null
            item.btnGoalOpenSession.setOnClickListener {
                if (sessionId != null) {
                    findNavController().navigate(
                        R.id.action_dashboard_to_session,
                        Bundle().apply { putLong(EXTRA_SESSION_ID, sessionId) }
                    )
                }
            }
            item.btnGoalManage.setOnClickListener {
                findNavController().navigate(
                    R.id.goalDetailFragment,
                    Bundle().apply { putLong("goalId", card.goalId) }
                )
            }
            binding.goalCardContainer.addView(item.root)
        }
    }

    private fun openRelevantPermissionSettings(d: DashboardScreenUi) {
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
