package lat.palm.hifzmate.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentPlanBinding
import lat.palm.hifzmate.ui.PlanSessionItem

class PlanFragment : Fragment() {
    private var _binding: FragmentPlanBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PlanSessionAdapter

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

        adapter.submitList(
            listOf(
                PlanSessionItem(1, "Slot Subuh", "Hari Ini", "Surah 93 (Ad-Duha), ayat 2 sampai 6", 14, "HARI_INI"),
                PlanSessionItem(2, "Slot Isya", "Hari Ini", "Surah 93 (Ad-Duha), ayat 7 sampai 11", 12, "MENDATANG"),
                PlanSessionItem(3, "Slot Subuh", "Besok", "Surah 94 (Asy-Syarh), ayat 1 sampai 8", 18, "MENDATANG"),
                PlanSessionItem(4, "Slot Isya", "Kemarin", "Surah 93 (Ad-Duha), ayat 1", 3, "SELESAI")
            )
        )

        binding.btnHitungUlang.setOnClickListener {
            Toast.makeText(requireContext(), "Rencana dihitung ulang", Toast.LENGTH_SHORT).show()
        }
        binding.btnUbahJadwal.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_schedule)
        }
        binding.btnMasukSesi.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_session)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}