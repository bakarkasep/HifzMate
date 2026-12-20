package lat.palm.hifzmate.ui.schedule

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentScheduleBinding

class ScheduleFragment : Fragment() {
    private var _binding: FragmentScheduleBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnRestoreDefault.setOnClickListener {
            binding.switchSubuh.isChecked = true
            binding.switchIsya.isChecked = true
            Toast.makeText(requireContext(), "Jadwal bawaan dipulihkan", Toast.LENGTH_SHORT).show()
        }

        binding.btnSimpanJadwal.setOnClickListener {
            if (!binding.switchSubuh.isChecked && !binding.switchIsya.isChecked && !binding.switchCustom.isChecked) {
                Toast.makeText(
                    requireContext(),
                    "Semua pengingat mati. Tidak akan diaktifkan otomatis.",
                    Toast.LENGTH_LONG
                ).show()
            }
            findNavController().navigate(R.id.action_schedule_to_plan)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}