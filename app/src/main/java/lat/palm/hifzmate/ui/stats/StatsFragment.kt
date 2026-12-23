package lat.palm.hifzmate.ui.stats

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentStatsBinding

class StatsFragment : Fragment() {
    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvMasteredCount.text = "-"
        binding.tvRemainingCount.text = "-"
        binding.tvMurajaahSummary.text = getString(R.string.mock_feature_notice_stats)

        // Sesuai CATATAN_PP4: logika domain Statistik & Murajaah belum tersedia.
        binding.btnCatatMurajaah.isEnabled = false
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
