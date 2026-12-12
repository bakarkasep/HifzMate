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

        binding.btnSimpanTarget.setOnClickListener {
            val namaTarget = binding.etNamaTarget.text.toString()
            val jumlahJuz = binding.etJumlahJuz.text.toString()

            if (namaTarget.isEmpty() || jumlahJuz.isEmpty()) {
                Toast.makeText(requireContext(), "Harap isi semua kolom", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Target '$namaTarget' berhasil dibuat!", Toast.LENGTH_SHORT).show()
                // Pindah ke halaman Rencana setelah simpan
                findNavController().navigate(R.id.action_target_to_plan)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}