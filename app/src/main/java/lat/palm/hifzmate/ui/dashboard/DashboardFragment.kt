package lat.palm.hifzmate.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentDashboardBinding
import lat.palm.hifzmate.ui.common.UiState

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by viewModels {
        DashboardViewModelFactory()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.loadDashboardData()
        observeUiState()

        // Tombol Navigasi Dashboard
        binding.btnBuatTarget.setOnClickListener { findNavController().navigate(R.id.action_dashboard_to_target) }
        binding.btnAturJadwal.setOnClickListener { findNavController().navigate(R.id.action_dashboard_to_schedule) }
        binding.btnLihatRencana.setOnClickListener { findNavController().navigate(R.id.action_dashboard_to_plan) }
        binding.btnRiwayat.setOnClickListener { findNavController().navigate(R.id.action_dashboard_to_history) }
        binding.btnStatistik.setOnClickListener { findNavController().navigate(R.id.action_dashboard_to_stats) }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is UiState.Loading -> {
                            binding.progressBar.visibility = View.VISIBLE
                            binding.tvDashboardData.text = "Memuat..."
                        }
                        is UiState.Success -> {
                            binding.progressBar.visibility = View.GONE
                            binding.tvDashboardData.text = state.data
                        }
                        is UiState.Error -> {
                            binding.progressBar.visibility = View.GONE
                            binding.tvDashboardData.text = "Error: ${state.message}"
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}