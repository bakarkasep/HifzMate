package lat.palm.hifzmate.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentPlanBinding
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.ui.common.PlanSessionItem
import lat.palm.hifzmate.ui.common.SurahNames
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class PlanFragment : Fragment() {
    private var _binding: FragmentPlanBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PlanSessionAdapter

    private val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())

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

        binding.btnHitungUlang.setOnClickListener {
            loadPlanSessions(showRefreshMessage = true)
        }
        binding.btnUbahJadwal.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_schedule)
        }
        binding.btnMasukSesi.setOnClickListener {
            findNavController().navigate(R.id.action_plan_to_session)
        }
    }

    override fun onResume() {
        super.onResume()
        loadPlanSessions(showRefreshMessage = false)
    }

    private fun loadPlanSessions(showRefreshMessage: Boolean) {
        val container = (requireActivity().application as HifzMateApp).container
        val today = LocalDate.now()
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val now = Instant.now()
                val sessions = container.sessionRepository.getNextSessions(now, 50)
                sessions.map { s ->
                    val ayahs = container.quranRepository.getAyahsInRange(s.startAyahId, s.endAyahId)
                    val first = ayahs.firstOrNull()
                    val last = ayahs.lastOrNull()
                    val rangeLabel = if (first != null && last != null) {
                        val firstName = SurahNames.get(first.surah_id)
                        if (first.surah_id == last.surah_id) {
                            "Surah ${first.surah_id} ($firstName), ayat ${first.ayah_number}–${last.ayah_number}"
                        } else {
                            val lastName = SurahNames.get(last.surah_id)
                            "Surah ${first.surah_id} ($firstName):${first.ayah_number} – Surah ${last.surah_id} ($lastName):${last.ayah_number}"
                        }
                    } else {
                        "Ayat ID ${s.startAyahId}–${s.endAyahId}"
                    }

                    val dateLabel = when (s.sessionDate) {
                        today -> "Hari Ini"
                        today.plusDays(1) -> "Besok"
                        today.minusDays(1) -> "Kemarin"
                        else -> dateFormatter.format(s.sessionDate)
                    }

                    val statusLabel = when (s.status) {
                        SessionStatus.COMPLETED -> "SELESAI"
                        SessionStatus.MISSED, SessionStatus.FAILED -> "TERLEWAT"
                        SessionStatus.SCHEDULED, SessionStatus.NOTIFIED -> if (s.sessionDate == today) "HARI_INI" else "MENDATANG"
                        SessionStatus.PARTIAL -> "SEBAGIAN"
                        SessionStatus.SUPERSEDED -> "MENDATANG"
                    }

                    PlanSessionItem(
                        id = s.id.toInt(),
                        slotName = s.scheduleLabel,
                        dateLabel = dateLabel,
                        surahRange = rangeLabel,
                        wordWeight = s.plannedWeight.toInt(),
                        status = statusLabel
                    )
                }
            }.onSuccess { items ->
                if (_binding == null) return@onSuccess
                adapter.submitList(items)
                if (showRefreshMessage) {
                    Toast.makeText(
                        requireContext(),
                        if (items.isEmpty()) "Belum ada sesi rencana di database." else "Rencana diperbarui (${items.size} sesi)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure { e ->
                if (_binding == null) return@onFailure
                adapter.submitList(emptyList())
                Toast.makeText(
                    requireContext(),
                    "Gagal memuat rencana: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
