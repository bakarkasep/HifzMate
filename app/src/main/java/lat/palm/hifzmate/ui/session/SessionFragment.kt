package lat.palm.hifzmate.ui.session

import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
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

        binding.btnFontSmaller.setOnClickListener {
            arabicTextSizeSp = (arabicTextSizeSp - 2f).coerceAtLeast(16f)
            binding.tvQuranText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSizeSp)
        }
        binding.btnFontLarger.setOnClickListener {
            arabicTextSizeSp = (arabicTextSizeSp + 2f).coerceAtMost(40f)
            binding.tvQuranText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSizeSp)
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
                    binding.tvQuranText.text = ""
                }
                is UiState.Error -> {
                    binding.tvSessionMateri.text = state.message
                    binding.tvSessionDeadline.text = ""
                    binding.tvQuranText.text = ""
                }
                is UiState.Success -> {
                    val data = state.data
                    if (data == null) {
                        binding.tvSessionHeader.text = getString(R.string.session_materi_header)
                        binding.tvSessionMateri.text = getString(R.string.session_empty_title)
                        binding.tvSessionDeadline.text = getString(R.string.session_empty_desc)
                        binding.tvQuranText.text = ""
                        binding.btnLapor.isEnabled = false
                        loadedSessionId = -1L
                    } else {
                        loadedSessionId = data.sessionId
                        binding.tvSessionHeader.text = getString(
                            R.string.session_header_format,
                            data.scheduleLabel.uppercase()
                        )
                        binding.tvSessionMateri.text = ErrorStringMapper.formatRange(requireContext(), data.ranges)
                        binding.tvSessionDeadline.text = getString(
                            R.string.session_deadline_format,
                            data.deadlineText
                        )
                        binding.tvQuranText.text = data.quranText
                        binding.btnLapor.isEnabled = true
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
