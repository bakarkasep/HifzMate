package lat.palm.hifzmate.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.databinding.FragmentProfileBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.UiState

class ProfileFragment : Fragment() {
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel.profileState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is UiState.Loading -> {
                    binding.btnSaveProfile.isEnabled = false
                }
                is UiState.Error -> {
                    binding.btnSaveProfile.isEnabled = true
                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                }
                is UiState.Success -> {
                    binding.btnSaveProfile.isEnabled = true
                    val p = state.data
                    binding.etDisplayName.setText(p.displayName.orEmpty())
                    binding.etCityName.setText(p.cityName.orEmpty())
                    binding.etLatitude.setText(p.latitude?.toString().orEmpty())
                    binding.etLongitude.setText(p.longitude?.toString().orEmpty())
                    binding.etPrayerMethod.setText(p.prayerMethodKey)
                }
            }
        }

        viewModel.saveSuccess.observe(viewLifecycleOwner) { ok ->
            if (ok) {
                Toast.makeText(requireContext(), "Profil berhasil disimpan", Toast.LENGTH_SHORT).show()
            }
        }

        // Domain baru mendukung metode KEMENAG saja, jadi kolom ini hanya informasi.
        binding.etPrayerMethod.isEnabled = false

        binding.btnSaveProfile.setOnClickListener {
            val latText = binding.etLatitude.text?.toString()?.trim().orEmpty()
            val lonText = binding.etLongitude.text?.toString()?.trim().orEmpty()
            val lat = if (latText.isEmpty()) null else latText.toDoubleOrNull()
            val lon = if (lonText.isEmpty()) null else lonText.toDoubleOrNull()

            if ((latText.isNotEmpty() && (lat == null || lat !in -90.0..90.0)) ||
                (lonText.isNotEmpty() && (lon == null || lon !in -180.0..180.0))
            ) {
                Toast.makeText(requireContext(), "Koordinat tidak valid", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if ((lat == null) != (lon == null)) {
                Toast.makeText(requireContext(), "Isi latitude dan longitude sekaligus", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            viewModel.saveProfile(
                displayName = binding.etDisplayName.text?.toString()?.trim(),
                cityName = binding.etCityName.text?.toString()?.trim(),
                latitude = lat,
                longitude = lon
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
