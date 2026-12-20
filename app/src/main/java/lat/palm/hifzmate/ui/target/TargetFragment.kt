package lat.palm.hifzmate.ui.target

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTargetBinding

class TargetFragment : Fragment() {
    private var _binding: FragmentTargetBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTargetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rgTargetType.setOnCheckedChangeListener { _, checkedId ->
            binding.layoutSurahInputs.visibility =
                if (checkedId == R.id.rbSurah) View.VISIBLE else View.GONE
            updateEstimate()
        }

        binding.btnSimpanTarget.setOnClickListener {
            val durasi = binding.etDurationMonths.text?.toString()?.toIntOrNull() ?: 6
            if (durasi <= 0) {
                Toast.makeText(requireContext(), "Tenggat harus lebih dari 0", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Target tersimpan ($durasi bulan)", Toast.LENGTH_SHORT).show()
                findNavController().navigate(R.id.action_target_to_schedule)
            }
        }
        updateEstimate()
    }

    private fun updateEstimate() {
        val cap = binding.etCapacity.text?.toString()?.toIntOrNull() ?: 15
        binding.tvTargetEstimate.text = "Estimasi kapasitas: $cap bobot ayat per sesi • Ayat tidak dipotong"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}