package lat.palm.hifzmate.ui.report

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
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.FragmentReportBinding
import lat.palm.hifzmate.ui.celebration.CelebrationFragment
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper

/**
 * Layar Lapor Hasil. Tampilan memakai desain baru; penyimpanan, perubahan status sesi,
 * pencatatan ayat dikuasai, event progres, dan hitung ulang rencana dikerjakan
 * oleh ReportSessionResultUseCase (lewat [ReportViewModel]).
 */
class ReportFragment : Fragment() {
    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ReportViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sessionId = arguments?.getLong(EXTRA_SESSION_ID, -1L) ?: -1L
        binding.btnSubmitReport.isEnabled = false
        if (sessionId == -1L) {
            binding.tvReportTargetRange.text = getString(R.string.report_session_loading_failed)
        } else {
            viewModel.load(sessionId)
        }

        // RadioButton berada di dalam CardView, jadi pilihan tunggal diatur manual.
        selectStatus(R.id.rbStatusSuccess)
        binding.rbStatusSuccess.setOnClickListener { selectStatus(R.id.rbStatusSuccess) }
        binding.rbStatusPartial.setOnClickListener { selectStatus(R.id.rbStatusPartial) }
        binding.rbStatusMissed.setOnClickListener { selectStatus(R.id.rbStatusMissed) }
        binding.cardStatusSuccess.setOnClickListener { selectStatus(R.id.rbStatusSuccess) }
        binding.cardStatusPartial.setOnClickListener { selectStatus(R.id.rbStatusPartial) }
        binding.cardStatusMissed.setOnClickListener { selectStatus(R.id.rbStatusMissed) }
        binding.btnFromMinus.setOnClickListener { bump(binding.etPartialFromAyah, -1) }
        binding.btnFromPlus.setOnClickListener { bump(binding.etPartialFromAyah, 1) }
        binding.btnToMinus.setOnClickListener { bump(binding.etPartialToAyah, -1) }
        binding.btnToPlus.setOnClickListener { bump(binding.etPartialToAyah, 1) }

        binding.btnCancelReport.setOnClickListener { findNavController().popBackStack() }
        binding.btnSubmitReport.setOnClickListener { submit() }

        viewModel.session.observe(viewLifecycleOwner) { info ->
            if (info == null) {
                binding.tvReportTargetRange.text = getString(R.string.report_session_loading_failed)
                binding.btnSubmitReport.isEnabled = false
            } else {
                binding.tvReportTargetRange.text = getString(
                    R.string.report_session_range_format,
                    ErrorStringMapper.formatRange(requireContext(), info.ranges)
                )
                binding.btnSubmitReport.isEnabled = viewModel.submitState.value !is ReportSubmitState.Saving
                binding.tvPartialHelp.text = if (info.usesRealAyahNumbers) {
                    getString(R.string.rp_hint_single, info.firstLabel, info.lastLabel)
                } else {
                    getString(R.string.rp_hint_multi, info.lastLabel)
                }
                // Isian awal: seluruh sesi, supaya pengguna tinggal mengubah bagian yang berbeda.
                if (binding.etPartialFromAyah.text.isNullOrEmpty()) {
                    binding.etPartialFromAyah.setText(info.firstLabel.toString())
                }
            }
        }

        viewModel.submitState.observe(viewLifecycleOwner) { state ->
            binding.btnSubmitReport.isEnabled =
                state !is ReportSubmitState.Saving && viewModel.session.value != null
            when (state) {
                is ReportSubmitState.Idle, is ReportSubmitState.Saving -> Unit
                is ReportSubmitState.Done -> {
                    val r = state.result
                    val message = when {
                        r.replanFailed -> getString(R.string.report_saved_followup_failed)
                        r.goalCompleted -> getString(R.string.report_saved_goal_completed)
                        else -> getString(R.string.report_saved, r.newlyMasteredCount)
                    }
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                    viewModel.resetSubmitState()
                    if (!r.replanFailed && (r.newlyMasteredCount > 0 || r.goalCompleted)) {
                        findNavController().navigate(
                            R.id.action_report_to_celebration,
                            Bundle().apply {
                                putInt(CelebrationFragment.ARG_NEW_AYAH, r.newlyMasteredCount)
                                putBoolean(CelebrationFragment.ARG_GOAL_DONE, r.goalCompleted)
                            }
                        )
                    } else {
                        SoundEffects.play(requireContext(), SoundEffects.Sfx.TAP)
                        findNavController().navigate(R.id.action_report_to_dashboard)
                    }
                }
                is ReportSubmitState.Rejected -> {
                    Toast.makeText(
                        requireContext(),
                        ErrorStringMapper.getReportErrorMessage(state.result.error),
                        Toast.LENGTH_LONG
                    ).show()
                    viewModel.resetSubmitState()
                }
                is ReportSubmitState.Failed -> {
                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                    viewModel.resetSubmitState()
                }
            }
        }
    }

    private fun selectStatus(checkedId: Int) {
        binding.rbStatusSuccess.isChecked = checkedId == R.id.rbStatusSuccess
        binding.rbStatusPartial.isChecked = checkedId == R.id.rbStatusPartial
        binding.rbStatusMissed.isChecked = checkedId == R.id.rbStatusMissed
        binding.cardPartialInput.visibility =
            if (checkedId == R.id.rbStatusPartial) View.VISIBLE else View.GONE
        highlight(binding.cardStatusSuccess, checkedId == R.id.rbStatusSuccess)
        highlight(binding.cardStatusPartial, checkedId == R.id.rbStatusPartial)
        highlight(binding.cardStatusMissed, checkedId == R.id.rbStatusMissed)
    }

    private fun highlight(card: com.google.android.material.card.MaterialCardView, selected: Boolean) {
        val ctx = requireContext()
        card.strokeColor = androidx.core.content.ContextCompat.getColor(
            ctx, if (selected) R.color.green_text else R.color.divider_green
        )
        card.strokeWidth = ((if (selected) 2 else 1) * ctx.resources.displayMetrics.density).toInt()
        card.setCardBackgroundColor(
            androidx.core.content.ContextCompat.getColor(
                ctx, if (selected) R.color.surface_variant else R.color.surface_card
            )
        )
    }

    /** Tombol -/+ pada isian ayat; batas sebenarnya tetap diperiksa saat menyimpan. */
    private fun bump(field: android.widget.EditText, delta: Int) {
        val current = field.text?.toString()?.trim()?.toIntOrNull() ?: return
        field.setText((current + delta).coerceAtLeast(1).toString())
    }

    private fun submit() {
        val choice = when {
            binding.rbStatusPartial.isChecked -> {
                val info = viewModel.session.value ?: return
                val from = binding.etPartialFromAyah.text?.toString()?.trim()?.toIntOrNull()
                val to = binding.etPartialToAyah.text?.toString()?.trim()?.toIntOrNull()
                val startId = from?.let { info.ayahIdForLabel(it) }
                val endId = to?.let { info.ayahIdForLabel(it) }
                if (startId == null || endId == null || startId > endId) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.rp_err_partial, info.firstLabel, info.lastLabel),
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                ReportChoice.Partial(startId, endId)
            }
            binding.rbStatusMissed.isChecked -> ReportChoice.Failed
            else -> ReportChoice.Completed
        }
        viewModel.submit(choice)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
