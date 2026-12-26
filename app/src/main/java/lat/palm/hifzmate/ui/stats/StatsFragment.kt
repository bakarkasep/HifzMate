package lat.palm.hifzmate.ui.stats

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
                is UiState.Success -> {
                    val d = state.data
                    if (d.hasGoal) {
                        binding.tvMasteredCount.text = d.masteredAyahCount.toString()
                        binding.tvRemainingCount.text = d.remainingAyahCount.toString()
                    } else {
                        binding.tvMasteredCount.text = "-"
                        binding.tvRemainingCount.text = getString(R.string.stats_no_goal)
                    }
                    binding.tvMurajaahSummary.text = getString(
                        R.string.stats_murajaah_summary, d.overdue, d.today, d.upcoming, d.done
                    )
                }
            }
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
