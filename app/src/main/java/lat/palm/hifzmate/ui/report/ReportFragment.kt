package lat.palm.hifzmate.ui.report

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
        binding.tvReportTargetRange.text = getString(R.string.mock_feature_notice_report)

        binding.rgReportStatus.setOnCheckedChangeListener { _, checkedId ->
            binding.cardPartialInput.visibility =
                if (checkedId == R.id.rbStatusPartial) View.VISIBLE else View.GONE
        }

        // Sesuai CATATAN_PP4: use case Lapor Hasil belum ada (PP-2).
        // Jangan tampilkan Toast "tersimpan" sebelum benar-benar menyimpan.
        binding.btnSubmitReport.isEnabled = false

        binding.btnCancelReport.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
