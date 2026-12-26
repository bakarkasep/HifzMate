package lat.palm.hifzmate.ui.report

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.FragmentReportBinding
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import java.time.Instant

class ReportFragment : Fragment() {
    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!

    private var startAyah: Int = 1
    private var endAyah: Int = 6
    private var sessionId: Long = -1L
    private var selectedStatusId: Int = R.id.rbStatusSuccess

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sessionId = arguments?.getLong(EXTRA_SESSION_ID, -1L) ?: -1L
        startAyah = arguments?.getInt("start_ayah", 1) ?: 1
        endAyah = arguments?.getInt("end_ayah", 6) ?: 6
        val rangeText = arguments?.getString("range_text") ?: "Surah 93 (Ad-Duha), ayat $startAyah sampai $endAyah"

        binding.tvReportTargetRange.text = "Materi: $rangeText"
        binding.etPartialEndAyah.setText(startAyah.toString())

        // RadioButton berada di dalam CardView sehingga RadioGroup tidak bisa membatasi
        // pilihan secara otomatis. Kelola pilihan tunggal secara eksplisit.
        selectStatus(R.id.rbStatusSuccess)
        binding.rbStatusSuccess.setOnClickListener { selectStatus(R.id.rbStatusSuccess) }
        binding.rbStatusPartial.setOnClickListener { selectStatus(R.id.rbStatusPartial) }
        binding.rbStatusMissed.setOnClickListener { selectStatus(R.id.rbStatusMissed) }

        binding.btnSubmitReport.setOnClickListener {
            val (statusLabel, eventType, ayahDelta) = when (selectedStatusId) {
                R.id.rbStatusSuccess -> Triple(
                    "Berhasil penuh",
                    ProgressEventType.SESSION_REPORTED,
                    (endAyah - startAyah + 1).coerceAtLeast(0)
                )
                R.id.rbStatusPartial -> {
                    val lastAyah = binding.etPartialEndAyah.text?.toString()?.toIntOrNull()
                    if (lastAyah == null || lastAyah < startAyah || lastAyah > endAyah) {
                        Toast.makeText(
                            requireContext(),
                            "Nomor ayat harus antara $startAyah dan $endAyah",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    Triple(
                        "Berhasil sebagian (s.d. ayat $lastAyah)",
                        ProgressEventType.SESSION_REPORTED,
                        (lastAyah - startAyah + 1).coerceAtLeast(0)
                    )
                }
                R.id.rbStatusMissed -> Triple(
                    "Belum menghafal",
                    ProgressEventType.SESSION_MISSED,
                    0
                )
                else -> Triple("Belum dipilih", ProgressEventType.SESSION_REPORTED, 0)
            }

            val container = (requireActivity().application as HifzMateApp).container
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching {
                    val goal = container.goalRepository.getActive()
                    if (goal != null) {
                        val existing = container.progressRepository.getByGoal(goal.id).firstOrNull()
                        val prevTotal = existing?.memorizedTotal ?: 0
                        val newTotal = prevTotal + ayahDelta
                        val remainingAyah = ((existing?.remainingAyah ?: goal.totalAyah) - ayahDelta).coerceAtLeast(0)
                        val remainingSessions = ((existing?.remainingSessions ?: 0) - 1).coerceAtLeast(0)
                        container.progressRepository.append(
                            ProgressEvent(
                                goalId = goal.id,
                                sessionId = sessionId.takeIf { it != -1L },
                                type = eventType,
                                eventAt = Instant.now(),
                                memorizedTotal = newTotal,
                                remainingAyah = remainingAyah,
                                remainingSessions = remainingSessions,
                                newAyahDelta = ayahDelta,
                                idealWeight = existing?.idealWeight ?: 0.0,
                                calcVersion = goal.calcVersion,
                                note = "$statusLabel • $rangeText",
                                newStatus = statusLabel
                            )
                        )
                    }
                }
                if (_binding != null) {
                    Toast.makeText(requireContext(), "Laporan disimpan: $statusLabel", Toast.LENGTH_SHORT).show()
                    findNavController().navigate(R.id.action_report_to_dashboard)
                }
            }
        }

        binding.btnCancelReport.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    private fun selectStatus(id: Int) {
        selectedStatusId = id
        binding.rbStatusSuccess.isChecked = id == R.id.rbStatusSuccess
        binding.rbStatusPartial.isChecked = id == R.id.rbStatusPartial
        binding.rbStatusMissed.isChecked = id == R.id.rbStatusMissed
        binding.cardPartialInput.visibility =
            if (id == R.id.rbStatusPartial) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
