package lat.palm.hifzmate.ui.celebration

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
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.databinding.FragmentCelebrationBinding

/**
 * Layar syukur sesudah laporan disimpan dan ada ayat baru yang dikuasai (atau target selesai).
 * Hanya menampilkan angka dari hasil laporan; tidak menulis data apa pun.
 */
class CelebrationFragment : Fragment() {
    private var _binding: FragmentCelebrationBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCelebrationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState == null) SoundEffects.play(requireContext(), SoundEffects.Sfx.CHIME)
        val newAyah = arguments?.getInt(ARG_NEW_AYAH, 0) ?: 0
        val goalDone = arguments?.getBoolean(ARG_GOAL_DONE, false) ?: false

        binding.tvCelebrateTitle.text = getString(R.string.st_celebrate_title)
        binding.tvCelebrateChip.text = getString(
            if (goalDone) R.string.st_celebrate_chip_goal else R.string.st_celebrate_chip_session
        )
        binding.tvCelebrateMessage.text = getString(
            if (goalDone) R.string.st_celebrate_msg_goal else R.string.st_celebrate_msg
        )
        binding.tvCelebrateAyah.text = getString(R.string.st_session_ayah_count, newAyah)

        // Sapaan memakai nama panggilan bila ada; gagal membaca tidak mengganggu layar.
        viewLifecycleOwner.lifecycleScope.launch {
            val name = runCatching {
                (requireActivity().application as HifzMateApp).container.userProfileDao.getProfile()?.displayName
            }.getOrNull()?.trim()?.ifBlank { null }
            if (name != null && _binding != null) {
                binding.tvCelebrateTitle.text = getString(R.string.st_celebrate_title_named, name)
            }
        }

        binding.btnCelebrateContinue.setOnClickListener {
            val nav = findNavController()
            // Bila Beranda tidak ada di tumpukan (mis. dibuka dari notifikasi), buka langsung.
            if (!nav.popBackStack(R.id.dashboardFragment, false)) nav.navigate(R.id.dashboardFragment)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_NEW_AYAH = "newAyah"
        const val ARG_GOAL_DONE = "goalDone"
    }
}
