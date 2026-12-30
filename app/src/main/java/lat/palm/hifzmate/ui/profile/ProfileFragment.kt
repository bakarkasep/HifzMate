package lat.palm.hifzmate.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.DialogThirdPartyLicensesBinding
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.ui.common.ThemeMode
import lat.palm.hifzmate.databinding.FragmentProfileBinding
import lat.palm.hifzmate.domain.model.PrayerCorrections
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
                    setCorrections(p.corrections)
                }
            }
        }

        viewModel.saveSuccess.observe(viewLifecycleOwner) { ok ->
            if (ok) {
                Toast.makeText(requireContext(), "Profil berhasil disimpan", Toast.LENGTH_SHORT).show()
            }
        }

        setupCorrectionRows()
        val themeButtons = mapOf(
            ThemeMode.SYSTEM to R.id.btnThemeSystem,
            ThemeMode.LIGHT to R.id.btnThemeLight,
            ThemeMode.DARK to R.id.btnThemeDark
        )
        binding.switchSfx.isChecked = SoundEffects.isEnabled(requireContext())
        binding.switchSfx.setOnCheckedChangeListener { _, checked ->
            SoundEffects.setEnabled(requireContext(), checked)
            if (checked) SoundEffects.play(requireContext(), SoundEffects.Sfx.TAP) // contoh bunyinya
        }
        binding.toggleTheme.check(themeButtons.getValue(ThemeMode.load(requireContext())))
        binding.toggleTheme.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = themeButtons.entries.firstOrNull { it.value == checkedId }?.key ?: return@addOnButtonCheckedListener
            if (mode != ThemeMode.load(requireContext())) {
                ThemeMode.save(requireContext(), mode)
                ThemeMode.apply(mode)
            }
        }
        val ctx = requireContext()
        val versionName = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull() ?: "-"
        binding.tvAboutVersion.text = getString(R.string.about_version, versionName)
        binding.btnOpenTanzil.setOnClickListener {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net")))
            }
        }
        binding.btnThirdPartyLicenses.setOnClickListener { showThirdPartyLicenses() }
        binding.btnReplayTutorial.setOnClickListener {
            findNavController().navigate(R.id.tutorialFragment)
        }
        viewModel.prayerPreview.observe(viewLifecycleOwner) { text ->
            binding.tvPrayerPreview.text = if (text == null) {
                getString(R.string.pc_preview_none)
            } else {
                getString(R.string.pc_preview_format, text)
            }
        }
        viewModel.correctionsSaved.observe(viewLifecycleOwner) { ok ->
            if (ok == null) return@observe
            Toast.makeText(
                requireContext(),
                if (ok) R.string.pc_saved else R.string.pc_save_failed,
                Toast.LENGTH_LONG
            ).show()
            viewModel.clearCorrectionsEvent()
        }
        binding.btnSaveCorrections.setOnClickListener {
            viewModel.saveCorrectionValues(currentCorrections())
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

    private fun showThirdPartyLicenses() {
        val ctx = requireContext()
        val content = runCatching {
            LICENSE_ASSETS.joinToString("\n\n----------\n\n") { path ->
                path + "\n\n" + ctx.assets.open(path).bufferedReader().use { it.readText() }
            }
        }.getOrElse { getString(R.string.about_licenses_error) }

        val dialogBinding = DialogThirdPartyLicensesBinding.inflate(layoutInflater)
        dialogBinding.tvLicenses.text = content

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.about_licenses_button)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.about_licenses_close, null)
            .show()
    }

    // Urutan: Subuh, Dzuhur, Ashar, Maghrib, Isya.
    private val correctionValues = intArrayOf(0, 0, 0, 0, 0)
    private val correctionLabels = ArrayList<TextView>()

    private fun currentCorrections() = PrayerCorrections(
        fajr = correctionValues[0],
        dhuhr = correctionValues[1],
        asr = correctionValues[2],
        maghrib = correctionValues[3],
        isha = correctionValues[4]
    )

    private fun setCorrections(c: PrayerCorrections) {
        correctionValues[0] = c.fajr
        correctionValues[1] = c.dhuhr
        correctionValues[2] = c.asr
        correctionValues[3] = c.maghrib
        correctionValues[4] = c.isha
        refreshCorrectionLabels()
    }

    private fun refreshCorrectionLabels() {
        for (i in correctionValues.indices) {
            correctionLabels.getOrNull(i)?.text =
                getString(R.string.pc_minutes_format, correctionValues[i])
        }
        viewModel.updatePreview(currentCorrections())
    }

    private fun setupCorrectionRows() {
        val ctx = requireContext()
        val names = intArrayOf(R.string.pc_fajr, R.string.pc_dhuhr, R.string.pc_asr, R.string.pc_maghrib, R.string.pc_isha)
        binding.correctionContainer.removeAllViews()
        correctionLabels.clear()
        for (i in names.indices) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val name = TextView(ctx).apply {
                setText(names[i])
                textSize = 15f
                setTextColor(ctx.getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val minus = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "−"
                contentDescription = getString(R.string.pc_minus_desc)
                setOnClickListener {
                    correctionValues[i] = (correctionValues[i] - 1).coerceAtLeast(-PrayerCorrections.MAX_MINUTES)
                    refreshCorrectionLabels()
                }
            }
            val value = TextView(ctx).apply {
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(ctx.getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(
                    (84 * resources.displayMetrics.density).toInt(),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val plus = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "+"
                contentDescription = getString(R.string.pc_plus_desc)
                setOnClickListener {
                    correctionValues[i] = (correctionValues[i] + 1).coerceAtMost(PrayerCorrections.MAX_MINUTES)
                    refreshCorrectionLabels()
                }
            }
            correctionLabels.add(value)
            row.addView(name)
            row.addView(minus)
            row.addView(value)
            row.addView(plus)
            binding.correctionContainer.addView(row)
        }
        refreshCorrectionLabels()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        val LICENSE_ASSETS = listOf(
            "licenses/NOTICE",
            "licenses/OFL-Amiri.txt",
            "licenses/OFL-PlusJakartaSans.txt"
        )
    }
}
