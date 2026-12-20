package lat.palm.hifzmate.ui.history

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import lat.palm.hifzmate.databinding.FragmentHistoryBinding
import lat.palm.hifzmate.ui.HistoryReportItem

class HistoryFragment : Fragment() {
    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val adapter = HistoryAdapter()
        binding.rvHistoryList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvHistoryList.adapter = adapter

        adapter.submitList(
            listOf(
                HistoryReportItem(1, "Surah 93 (Ad-Duha), ayat 2–6", "Slot Subuh • 12 Des 2026", "BERHASIL", "5 ayat dikuasai (MASTERED)"),
                HistoryReportItem(2, "Surah 93 (Ad-Duha), ayat 7–11", "Slot Isya • 11 Des 2026", "SEBAGIAN", "3 dari 5 ayat dikuasai"),
                HistoryReportItem(3, "Surah 94 (Asy-Syarh), ayat 1–4", "Slot Subuh • 10 Des 2026", "REVOKED", "Dibatalkan karena koreksi")
            )
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}