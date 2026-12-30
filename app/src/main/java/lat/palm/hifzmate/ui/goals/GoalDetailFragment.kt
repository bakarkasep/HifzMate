package lat.palm.hifzmate.ui.goals

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentGoalDetailBinding
import lat.palm.hifzmate.databinding.ItemScheduleRowBinding
import lat.palm.hifzmate.domain.logic.TargetSchedules
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper

class GoalDetailFragment : Fragment() {
    private var _binding: FragmentGoalDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: GoalDetailViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private var currentTitle: String = ""
    private var isBinding = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGoalDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnAddSchedule.setOnClickListener { showAddScheduleDialog() }
        binding.btnRecalculate.setOnClickListener { viewModel.recalculate() }
        binding.btnDeleteGoal.setOnClickListener { confirmDelete() }

        viewModel.state.observe(viewLifecycleOwner) { ui ->
            if (ui != null) render(ui)
        }
        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                null -> return@observe
                GoalDetailEvent.Deleted -> {
                    Toast.makeText(requireContext(), R.string.mt_deleted, Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                }
                GoalDetailEvent.Gone -> {
                    Toast.makeText(requireContext(), R.string.mt_goal_gone, Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                }
                GoalDetailEvent.Recalculated ->
                    Toast.makeText(requireContext(), R.string.mt_recalculated, Toast.LENGTH_SHORT).show()
                GoalDetailEvent.Failed ->
                    Toast.makeText(requireContext(), R.string.mt_failed, Toast.LENGTH_LONG).show()
                is GoalDetailEvent.ScheduleRejected -> Toast.makeText(
                    requireContext(),
                    ErrorStringMapper.getScheduleErrorMessage(event.code),
                    Toast.LENGTH_LONG
                ).show()
            }
            viewModel.clearEvent()
        }
    }

    override fun onResume() {
        super.onResume()
        val goalId = arguments?.getLong("goalId", -1L) ?: -1L
        viewModel.load(goalId)
    }

    private fun render(ui: GoalDetailUi) {
        val ctx = requireContext()
        currentTitle = ui.title
        binding.tvDetailTitle.text = ui.title
        binding.tvDetailDeadline.text = getString(R.string.mt_deadline_format, ui.deadlineText)
        binding.progressDetail.progress = ui.progressPercent
        binding.tvDetailPercent.text = getString(R.string.st_percent_format, ui.progressPercent)
        binding.tvDetailProgress.text = getString(
            R.string.dashboard_progress_format,
            ui.masteredAyahCount,
            ui.totalAyahCount,
            ui.remainingAyahCount
        )
        binding.tvDetailLocationNote.visibility = if (ui.needsLocation) View.VISIBLE else View.GONE

        isBinding = true
        binding.scheduleContainer.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        for (row in ui.schedules) {
            val item = ItemScheduleRowBinding.inflate(inflater, binding.scheduleContainer, false)
            item.tvScheduleLabel.text = row.label
            item.switchSchedule.isChecked = row.enabled
            item.switchSchedule.setOnCheckedChangeListener { _, checked ->
                if (!isBinding) viewModel.setScheduleEnabled(row.id, checked)
            }
            item.btnScheduleRemove.setOnClickListener { viewModel.removeSchedule(row.id) }
            binding.scheduleContainer.addView(item.root)
        }
        isBinding = false
        binding.tvNoSchedules.visibility = if (ui.schedules.isEmpty()) View.VISIBLE else View.GONE

        binding.sessionContainer.removeAllViews()
        for (s in ui.sessions) {
            val tv = TextView(ctx).apply {
                text = getString(
                    R.string.mt_session_row_format,
                    s.dateText,
                    s.slotLabel,
                    ErrorStringMapper.formatRange(ctx, s.ranges)
                )
                setTextColor(ctx.getColor(R.color.text_primary))
                textSize = 14f
                val pad = (10 * ctx.resources.displayMetrics.density).toInt()
                setPadding(0, pad, 0, pad)
            }
            binding.sessionContainer.addView(tv)
        }
        binding.tvNoSessions.visibility = if (ui.sessions.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showAddScheduleDialog() {
        val options = arrayOf(
            getString(R.string.mt_add_subuh),
            getString(R.string.mt_add_dhuhr),
            getString(R.string.mt_add_asr),
            getString(R.string.mt_add_maghrib),
            getString(R.string.mt_add_isha),
            getString(R.string.mt_add_free)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.mt_add_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> viewModel.addSchedule(TargetSchedules.subuh())
                    1 -> viewModel.addSchedule(TargetSchedules.dzuhur())
                    2 -> viewModel.addSchedule(TargetSchedules.ashar())
                    3 -> viewModel.addSchedule(TargetSchedules.maghrib())
                    4 -> viewModel.addSchedule(TargetSchedules.isya())
                    else -> TimePickerDialog(
                        requireContext(),
                        { _, hour, minute ->
                            viewModel.addSchedule(TargetSchedules.freeHour(hour * 60 + minute))
                        },
                        5, 0, true
                    ).show()
                }
            }
            .setNegativeButton(R.string.mt_cancel, null)
            .show()
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.mt_delete_title)
            .setMessage(getString(R.string.mt_delete_message, currentTitle))
            .setPositiveButton(R.string.mt_delete_confirm) { _, _ -> viewModel.deleteGoal() }
            .setNegativeButton(R.string.mt_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
