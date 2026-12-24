package lat.palm.hifzmate.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentPlanBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.UiState

class PlanFragment : Fragment() {
    private var _binding: FragmentPlanBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PlanSessionAdapter

    private val viewModel: PlanViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = PlanSessionAdapter()
        binding.rvPlanSessions.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPlanSessions.adapter = adapter
        binding.cardPlanWarning.visibility = View.GONE

        binding.btnHitungUlang.setOnClickListener {
            viewModel.recalculatePlan()
        }
        binding.btnUbahJadwal.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_schedule)
        }
        binding.btnMasukSesi.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_session)
        }

        viewModel.sessionsState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> {
                    binding.tvPlanSummary.text = getString(R.string.plan_loading)
                }
                is UiState.Error -> {
                    binding.tvPlanSummary.text = state.message
                    adapter.submitList(emptyList())
                }
                is UiState.Success -> {
                    val list = state.data
                    adapter.submitList(list)
                    binding.tvPlanSummary.text = if (list.isEmpty()) {
                        getString(R.string.plan_empty)
                    } else {
                        getString(R.string.plan_summary_format, list.size)
                    }
                }
            }
        }

        viewModel.recalculateDone.observe(viewLifecycleOwner) { ok ->
            when (ok) {
                null -> Unit
                true -> {
                    Toast.makeText(requireContext(), R.string.plan_recalculated, Toast.LENGTH_SHORT).show()
                    viewModel.clearRecalculateEvent()
                }
                false -> {
                    Toast.makeText(requireContext(), R.string.plan_recalc_failed, Toast.LENGTH_SHORT).show()
                    viewModel.clearRecalculateEvent()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadPlan()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
