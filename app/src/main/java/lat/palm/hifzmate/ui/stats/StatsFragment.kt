package lat.palm.hifzmate.ui.stats

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentStatsBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.UiState

class StatsFragment : Fragment() {
    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: StatsViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnCatatMurajaah.setOnClickListener {
            findNavController().navigate(R.id.action_stats_to_revision)
        }

        viewModel.state.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> Unit
                is UiState.Error ->
                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                is UiState.Success -> render(state.data)
            }
        }
    }

    private fun render(d: StatsUiModel) {
        if (d.hasGoal) {
            binding.tvMasteredCount.text = d.masteredAyahCount.toString()
            binding.tvRemainingCount.text = d.remainingAyahCount.toString()
        } else {
            binding.tvMasteredCount.text = "-"
            binding.tvRemainingCount.text = "-"
        }
        binding.tvMasteredSub.text = getString(R.string.st_stats_mastered_sub, d.goals.size)
        binding.tvRemainingSub.text = getString(R.string.st_stats_remaining_sub)
        binding.tvStreakDays.text = getString(R.string.st_stats_days_format, d.streakDays)
        binding.tvStreakSub.text = getString(R.string.st_stats_best_format, d.bestStreakDays)
        binding.tvCompletion.text = d.completionPercent?.let { getString(R.string.st_percent_format, it) } ?: "-"
        binding.tvCompletionSub.text = getString(R.string.st_stats_completion_sub)
        binding.tvMurajaahSummary.text = getString(
            R.string.stats_murajaah_summary, d.overdue, d.today, d.upcoming, d.done
        )
        renderWeek(d)
        renderGoals(d)
    }

    private fun renderWeek(d: StatsUiModel) {
        val ctx = requireContext()
        val density = ctx.resources.displayMetrics.density
        val container = binding.weekChartContainer
        container.removeAllViews()
        val labels = resources.getStringArray(R.array.st_week_days)
        val max = (d.weekAyah.maxOrNull() ?: 0).coerceAtLeast(1)
        binding.tvWeekTotal.text = getString(R.string.st_stats_week_total, d.weekAyah.sum())
        val maxBarPx = (96 * density).toInt()
        val minBarPx = (4 * density).toInt()
        for (i in 0 until 7) {
            val value = d.weekAyah[i]
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = if (value > 0) value.toString() else ""
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                gravity = Gravity.CENTER
            })
            col.addView(android.view.View(ctx).apply {
                val h = if (value == 0) minBarPx else (maxBarPx * value / max).coerceAtLeast(minBarPx)
                layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), h).apply {
                    topMargin = (4 * density).toInt()
                    bottomMargin = (4 * density).toInt()
                }
                setBackgroundResource(R.drawable.bg_bar)
                alpha = if (i == d.todayIndexInWeek) 1f else if (value > 0) 0.85f else 0.35f
            })
            col.addView(TextView(ctx).apply {
                text = labels[i]
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, if (i == d.todayIndexInWeek) R.color.green_text else R.color.text_secondary))
                gravity = Gravity.CENTER
            })
            container.addView(col)
        }
    }

    private fun renderGoals(d: StatsUiModel) {
        val ctx = requireContext()
        val density = ctx.resources.displayMetrics.density
        binding.goalStatsContainer.removeAllViews()
        binding.tvGoalStatsEmpty.visibility = if (d.goals.isEmpty()) View.VISIBLE else View.GONE
        for (g in d.goals) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (14 * density).toInt() }
            }
            val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            head.addView(TextView(ctx).apply {
                text = g.title
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(ctx).apply {
                text = getString(R.string.st_stats_goal_progress, g.masteredAyahCount, g.totalAyahCount, g.progressPercent)
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.green_text))
            })
            row.addView(head)
            row.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = g.progressPercent
                progressTintList = ContextCompat.getColorStateList(ctx, R.color.green_button)
                progressBackgroundTintList = ContextCompat.getColorStateList(ctx, R.color.surface_variant)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, (8 * density).toInt()
                ).apply { topMargin = (6 * density).toInt() }
            })
            binding.goalStatsContainer.addView(row)
        }
    }

    // Dimuat ulang tiap layar tampil lagi, mis. setelah kembali dari layar Murajaah.
    override fun onResume() {
        super.onResume()
        viewModel.load()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
