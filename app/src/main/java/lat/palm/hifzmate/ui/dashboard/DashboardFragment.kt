package lat.palm.hifzmate.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentDashboardBinding
import lat.palm.hifzmate.ui.UiState

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private val viewModel: DashboardViewModel by viewModels { DashboardViewModelFactory() }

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

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Success -> {
                    val d = state.data
                    binding.tvDashboardData.text = "${d.targetTitle}\n${d.progressText}"
                    binding.progressBar.progress = d.progressPercent
                    binding.tvStreakBadge.text = "🔥 ${d.streakDays} Hari Istiqamah"
                    binding.cardRealismWarning.visibility =
                        if (d.showRealismWarning) View.VISIBLE else View.GONE
                    binding.tvRealismWarning.text = d.realismWarning
                    binding.tvTodayRange.text = d.todayRange
                    binding.tvTodaySlot.text = d.todaySlot
                }
                is UiState.Loading -> {
                    binding.tvDashboardData.text = "Memuat data..."
                }
                is UiState.Error -> {
                    binding.tvDashboardData.text = state.message
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}