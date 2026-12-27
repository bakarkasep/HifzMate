package lat.palm.hifzmate.ui.goals

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentGoalsBinding
import lat.palm.hifzmate.databinding.ItemGoalRowBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.UiState
import lat.palm.hifzmate.ui.dashboard.DashboardViewModel

/** Daftar semua target aktif. Ketuk satu target untuk mengelola jadwal, rencana, atau menghapusnya. */
class GoalsFragment : Fragment() {
    private var _binding: FragmentGoalsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGoalsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnGoalsAdd.setOnClickListener {
            findNavController().navigate(R.id.action_goals_to_target)
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> Unit
                is UiState.Error -> {
                    binding.goalRowContainer.removeAllViews()
                    binding.tvGoalsEmpty.visibility = View.VISIBLE
                    binding.tvGoalsEmpty.text = state.message
                }
                is UiState.Success -> {
                    binding.goalRowContainer.removeAllViews()
                    val cards = state.data.cards
                    binding.tvGoalsEmpty.text = getString(R.string.mt_dashboard_empty)
                    binding.tvGoalsEmpty.visibility = if (cards.isEmpty()) View.VISIBLE else View.GONE
                    val inflater = LayoutInflater.from(requireContext())
                    for (card in cards) {
                        val row = ItemGoalRowBinding.inflate(inflater, binding.goalRowContainer, false)
                        row.tvRowTitle.text = card.title
                        row.tvRowDeadline.text = getString(R.string.mt_deadline_format, card.deadlineText)
                        row.progressRow.progress = card.progressPercent
                        row.tvRowProgress.text = getString(
                            R.string.dashboard_progress_format,
                            card.masteredAyahCount,
                            card.totalAyahCount,
                            card.remainingAyahCount
                        )
                        row.root.setOnClickListener {
                            findNavController().navigate(
                                R.id.goalDetailFragment,
                                Bundle().apply { putLong("goalId", card.goalId) }
                            )
                        }
                        binding.goalRowContainer.addView(row.root)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadDashboardState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
