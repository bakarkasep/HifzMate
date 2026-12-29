package lat.palm.hifzmate.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentHomeBinding
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.LocationDialogHelper

/**
 * Layar sambutan (onboarding) yang tampil sekali: sapaan, nama, lokasi, izin notifikasi.
 * Setelah selesai, kunci `onboarding_done` disimpan dan layar ini dilewati pada pembukaan berikutnya.
 */
class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: OnboardingViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private var step = 0
    private val totalSteps = 4

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshNotificationState() }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val prefs = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) {
            // Jangan navigasi bila layar lain sudah ditumpuk (mis. dari ketukan notifikasi).
            if (findNavController().currentDestination?.id == R.id.homeFragment) {
                findNavController().navigate(R.id.action_home_to_dashboard)
            }
            return
        }

        step = savedInstanceState?.getInt(STATE_STEP, 0) ?: 0

        binding.btnObStart.setOnClickListener { showStep(1) }

        binding.btnObNameNext.setOnClickListener {
            viewModel.saveName(binding.etObName.text?.toString())
            showStep(2)
        }
        binding.btnObNameSkip.setOnClickListener { showStep(2) }

        binding.btnObLocation.setOnClickListener {
            LocationDialogHelper.show(requireContext(), viewModel.location.value) { loc ->
                viewModel.saveLocation(loc)
                Toast.makeText(requireContext(), R.string.location_saved, Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnObLocationNext.setOnClickListener { showStep(3) }

        binding.btnObNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        binding.btnObTutorial.setOnClickListener {
            findNavController().navigate(R.id.action_home_to_tutorial)
        }
        binding.btnObFinish.setOnClickListener {
            prefs.edit().putBoolean(KEY_DONE, true).apply()
            findNavController().navigate(R.id.action_home_to_dashboard)
        }

        viewModel.name.observe(viewLifecycleOwner) { name ->
            if (binding.etObName.text.isNullOrEmpty() && !name.isNullOrEmpty()) {
                binding.etObName.setText(name)
            }
        }
        viewModel.location.observe(viewLifecycleOwner) { loc ->
            val text = loc?.let {
                getString(R.string.ob_location_set, it.cityName ?: "%.3f, %.3f".format(it.latitude, it.longitude))
            }
            binding.tvObLocationStatus.visibility = if (text == null) View.GONE else View.VISIBLE
            binding.tvObLocationStatus.text = text.orEmpty()
            binding.btnObLocationNext.setText(
                if (loc == null) R.string.ob_btn_skip else R.string.ob_btn_next
            )
        }

        showStep(step)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) refreshNotificationState()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, step)
    }

    private fun showStep(n: Int) {
        step = n.coerceIn(0, totalSteps - 1)
        binding.stepWelcome.visibility = if (step == 0) View.VISIBLE else View.GONE
        binding.stepName.visibility = if (step == 1) View.VISIBLE else View.GONE
        binding.stepLocation.visibility = if (step == 2) View.VISIBLE else View.GONE
        binding.stepNotif.visibility = if (step == 3) View.VISIBLE else View.GONE
        binding.tvObStep.visibility = if (step == 0) View.INVISIBLE else View.VISIBLE
        binding.tvObStep.text = getString(R.string.ob_step_format, step, totalSteps - 1)
        updateDots()
        if (step == 3) refreshNotificationState()
    }

    private fun updateDots() {
        val dots = listOf(binding.dotOb0, binding.dotOb1, binding.dotOb2, binding.dotOb3)
        val density = resources.displayMetrics.density
        dots.forEachIndexed { i, dot ->
            val active = i == step
            dot.setBackgroundResource(if (active) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive)
            dot.layoutParams = dot.layoutParams.apply {
                width = ((if (active) 32 else 8) * density).toInt()
            }
        }
    }

    private fun refreshNotificationState() {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        binding.btnObNotif.visibility = if (granted) View.GONE else View.VISIBLE
        binding.tvObNotifDone.visibility = if (granted) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val PREFS = "hifzmate_prefs"
        const val KEY_DONE = "onboarding_done"
        private const val STATE_STEP = "ob_step"
    }
}
