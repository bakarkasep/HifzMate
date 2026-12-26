package lat.palm.hifzmate.ui.session

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.FragmentSessionBinding
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SessionFragment : Fragment() {
    private var _binding: FragmentSessionBinding? = null
    private val binding get() = _binding!!

    private var currentSessionId: Long = -1L
    private var currentRangeText: String = "Surah 93, ayat 1–6"
    private var currentStartAyah: Int = 1
    private var currentEndAyah: Int = 6

    private val timeFormatter = DateTimeFormatter.ofPattern("dd MMM, HH:mm")
        .withZone(ZoneId.systemDefault())

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSessionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        currentSessionId = arguments?.getLong(EXTRA_SESSION_ID, -1L) ?: -1L
        loadSessionData()

        binding.btnLapor.setOnClickListener {
            val args = Bundle().apply {
                putLong(EXTRA_SESSION_ID, currentSessionId)
                putString("range_text", currentRangeText)
                putInt("start_ayah", currentStartAyah)
                putInt("end_ayah", currentEndAyah)
            }
            findNavController().navigate(R.id.action_session_to_report, args)
        }
    }

    private fun loadSessionData() {
        val container = (requireActivity().application as HifzMateApp).container
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val session = if (currentSessionId != -1L) {
                    container.sessionRepository.getById(currentSessionId)
                } else {
                    container.sessionRepository.getNextSessions(java.time.Instant.now(), 1).firstOrNull()
                }

                if (session != null) {
                    currentSessionId = session.id
                    val ayahs = container.quranRepository.getAyahsInRange(
                        session.startAyahId,
                        session.endAyahId
                    )
                    val first = ayahs.firstOrNull()
                    val last = ayahs.lastOrNull()
                    val slotLabel = session.scheduleLabel.uppercase()
                    val deadline = timeFormatter.format(session.windowEndAt)

                    if (first != null && last != null) {
                        currentStartAyah = first.ayah_number
                        currentEndAyah = last.ayah_number
                        currentRangeText = if (first.surah_id == last.surah_id) {
                            "Surah ${first.surah_id}, ayat ${first.ayah_number} sampai ${last.ayah_number}"
                        } else {
                            "Surah ${first.surah_id}:${first.ayah_number} – Surah ${last.surah_id}:${last.ayah_number}"
                        }
                    }

                    val arabicText = ayahs.joinToString("  ") {
                        "${it.text_uthmani} ﴿${it.ayah_number}﴾"
                    }.ifEmpty { "Ayat tidak ditemukan di database." }

                    Triple("PENGINGAT • $slotLabel", "Batas akhir: $deadline", arabicText)
                } else {
                    // Fallback: load Surah 93 (Ad-Duha) ayat 1-6 from database
                    val ayahs = container.quranRepository.getAyahsBySurah(93).take(6)
                    currentStartAyah = ayahs.firstOrNull()?.ayah_number ?: 1
                    currentEndAyah = ayahs.lastOrNull()?.ayah_number ?: 6
                    currentRangeText = "Surah 93 (Ad-Duha), ayat $currentStartAyah sampai $currentEndAyah"
                    val arabicText = ayahs.joinToString("  ") {
                        "${it.text_uthmani} ﴿${it.ayah_number}﴾"
                    }.ifEmpty { "Belum ada data ayat di database." }
                    Triple("SESI HAFALAN • LATIHAN", "Batas akhir: Fleksibel", arabicText)
                }
            }.onSuccess { (slot, deadline, arabic) ->
                if (_binding != null) {
                    binding.tvSessionSlot.text = slot
                    binding.tvSessionMateri.text = currentRangeText
                    binding.tvSessionDeadline.text = deadline
                    binding.tvAyahText.text = arabic
                }
            }.onFailure { e ->
                if (_binding != null) {
                    binding.tvAyahText.text = "Gagal memuat ayat: ${e.message}"
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
