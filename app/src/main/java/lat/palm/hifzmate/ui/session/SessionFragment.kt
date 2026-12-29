package lat.palm.hifzmate.ui.session

import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.FragmentSessionBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.UiState

class SessionFragment : Fragment() {
    private var _binding: FragmentSessionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SessionViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private var arabicTextSizeSp = 24f
    private var loadedSessionId = -1L
    private var timerRunning = true
    private var timerElapsedMs = 0L

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSessionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sessionId = arguments?.getLong(EXTRA_SESSION_ID, -1L) ?: -1L
        viewModel.loadSession(sessionId)

        // Pulihkan penghitung waktu dan ukuran huruf setelah rotasi layar.
        savedInstanceState?.let {
            timerRunning = it.getBoolean(STATE_TIMER_RUNNING, true)
            timerElapsedMs = it.getLong(STATE_TIMER_ELAPSED, 0L)
            arabicTextSizeSp = it.getFloat(STATE_ARABIC_SIZE, 24f)
            binding.tvQuranText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSizeSp)
        }

        binding.btnFontSmaller.setOnClickListener {
            arabicTextSizeSp = (arabicTextSizeSp - 2f).coerceAtLeast(16f)
            binding.tvQuranText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSizeSp)
        }
        binding.btnFontLarger.setOnClickListener {
            arabicTextSizeSp = (arabicTextSizeSp + 2f).coerceAtMost(40f)
            binding.tvQuranText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSizeSp)
        }

        binding.btnTimerToggle.setOnClickListener {
            SoundEffects.play(requireContext(), SoundEffects.Sfx.TAP)
            if (timerRunning) {
                timerElapsedMs = SystemClock.elapsedRealtime() - binding.chronoSession.base
                binding.chronoSession.stop()
                binding.btnTimerToggle.setText(R.string.st_session_timer_resume)
            } else {
                binding.chronoSession.base = SystemClock.elapsedRealtime() - timerElapsedMs
                binding.chronoSession.start()
                binding.btnTimerToggle.setText(R.string.st_session_timer_pause)
            }
            timerRunning = !timerRunning
        }

        binding.btnLapor.setOnClickListener {
            if (loadedSessionId != -1L) {
                findNavController().navigate(
                    R.id.action_session_to_report,
                    Bundle().apply { putLong(EXTRA_SESSION_ID, loadedSessionId) }
                )
            }
        }

        viewModel.sessionState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> {
                    binding.tvSessionMateri.text = getString(R.string.session_loading)
                    binding.tvSessionDeadline.text = ""
                    binding.tvSessionAyahCount.text = ""
                    binding.tvQuranText.text = ""
                }
                is UiState.Error -> {
                    binding.tvSessionMateri.text = state.message
                    binding.tvSessionDeadline.text = ""
                    binding.tvSessionAyahCount.text = ""
                    binding.tvQuranText.text = ""
                }
                is UiState.Success -> {
                    val data = state.data
                    if (data == null) {
                        binding.tvSessionHeader.text = getString(R.string.session_materi_header)
                        binding.tvSessionMateri.text = getString(R.string.session_empty_title)
                        binding.tvSessionDeadline.text = ""
                        binding.tvSessionAyahCount.text = ""
                        binding.tvSessionHint.text = getString(R.string.session_empty_desc)
                        binding.tvQuranText.text = ""
                        binding.btnLapor.isEnabled = false
                        loadedSessionId = -1L
                    } else {
                        loadedSessionId = data.sessionId
                        binding.tvSessionHeader.text = getString(
                            R.string.session_header_format,
                            data.scheduleLabel
                        )
                        binding.tvSessionMateri.text = ErrorStringMapper.formatRange(requireContext(), data.ranges)
                        binding.tvSessionDeadline.text = getString(
                            R.string.session_deadline_format,
                            data.deadlineText
                        )
                        binding.tvSessionHint.text = getString(R.string.st_session_hint)
                        binding.tvSessionAyahCount.text = getString(
                            R.string.st_session_ayah_count, data.ranges.sumOf { it.ayahCount }
                        )
                        binding.tvQuranText.text = data.quranText
                        binding.btnLapor.isEnabled = true
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val b = _binding ?: return
        b.chronoSession.base = SystemClock.elapsedRealtime() - timerElapsedMs
        if (timerRunning) b.chronoSession.start()
        b.btnTimerToggle.setText(
            if (timerRunning) R.string.st_session_timer_pause else R.string.st_session_timer_resume
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_TIMER_RUNNING, timerRunning)
        outState.putLong(STATE_TIMER_ELAPSED, timerElapsedMs)
        outState.putFloat(STATE_ARABIC_SIZE, arabicTextSizeSp)
    }

    override fun onPause() {
        _binding?.let { b ->
            if (timerRunning) {
                timerElapsedMs = SystemClock.elapsedRealtime() - b.chronoSession.base
                b.chronoSession.stop()
            }
        }
        super.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val STATE_TIMER_RUNNING = "timer_running"
        const val STATE_TIMER_ELAPSED = "timer_elapsed"
        const val STATE_ARABIC_SIZE = "arabic_size"
    }
}
