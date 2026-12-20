package lat.palm.hifzmate.ui.report

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentReportBinding

class ReportFragment : Fragment() {
    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rgReportStatus.setOnCheckedChangeListener { _, checkedId ->
            binding.cardPartialInput.visibility =
                if (checkedId == R.id.rbStatusPartial) View.VISIBLE else View.GONE
        }

        binding.btnSubmitReport.setOnClickListener {
            val status = when (binding.rgReportStatus.checkedRadioButtonId) {
                R.id.rbStatusSuccess -> "Berhasil penuh"
                R.id.rbStatusPartial -> "Berhasil sebagian"
                R.id.rbStatusMissed -> "Belum menghafal"
                else -> "Belum dipilih"
            }
            Toast.makeText(requireContext(), "Laporan disimpan: $status", Toast.LENGTH_SHORT).show()
            findNavController().navigate(R.id.action_report_to_dashboard)
        }

        binding.btnCancelReport.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}