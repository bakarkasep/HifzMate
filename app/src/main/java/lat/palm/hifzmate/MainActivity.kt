package lat.palm.hifzmate

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.palm.hifzmate.background.EXTRA_OPEN_REVISION
import lat.palm.hifzmate.background.EXTRA_SESSION_ID
import lat.palm.hifzmate.databinding.ActivityMainBinding
import lat.palm.hifzmate.ui.common.LocationPermissionRequester
import lat.palm.hifzmate.ui.common.PermissionDialogHelper

class MainActivity : AppCompatActivity(), LocationPermissionRequester {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission state is refreshed automatically in DashboardFragment.onResume() */ }

    private var pendingLocationCallback: ((Boolean) -> Unit)? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it }
        pendingLocationCallback?.invoke(granted)
        pendingLocationCallback = null
    }

    override fun requestLocationPermission(onResult: (Boolean) -> Unit) {
        pendingLocationCallback = onResult
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private val bottomBarDestinations = setOf(
        R.id.dashboardFragment,
        R.id.goalsFragment,
        R.id.historyFragment,
        R.id.statsFragment
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appbarLayout.setPadding(0, systemBars.top, 0, 0)
            binding.root.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController
        // Toolbar diatur manual (bukan setupWithNavController) agar ikon kiri tidak beranimasi
        // dan tidak bertabrakan dengan logo.
        binding.toolbar.setNavigationOnClickListener {
            val id = navController.currentDestination?.id
            if (id != R.id.homeFragment && id !in bottomBarDestinations) {
                navController.navigateUp()
            }
        }
        binding.toolbar.inflateMenu(R.menu.menu_main)
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_profile) {
                if (navController.currentDestination?.id != R.id.profileFragment) {
                    navController.navigate(R.id.profileFragment)
                }
                true
            } else {
                false
            }
        }

        setupBottomBar()
        setupExitConfirmation()
        handleNotificationExtra(intent)
        maybeShowNotificationPermissionDialog()
    }

    private fun maybeShowNotificationPermissionDialog() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        val prefs = getSharedPreferences("hifzmate_prefs", MODE_PRIVATE)
        // Pada pemakaian pertama, izin notifikasi diminta oleh layar sambutan.
        if (!prefs.getBoolean("onboarding_done", false)) return
        val dismissed = prefs.getBoolean("notif_dialog_dismissed", false)
        if (dismissed) return

        PermissionDialogHelper.showNotificationPermissionDialog(
            context = this,
            onAllow = {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onLater = {
                prefs.edit().putBoolean("notif_dialog_dismissed", true).apply()
            }
        )
    }

    private fun setupBottomBar() {
        val navOptions = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setPopUpTo(R.id.dashboardFragment, inclusive = false)
            .build()

        binding.navDashboard.setOnClickListener {
            if (navController.currentDestination?.id != R.id.dashboardFragment) {
                navController.navigate(R.id.dashboardFragment, null, navOptions)
            }
        }
        binding.navTarget.setOnClickListener {
            if (navController.currentDestination?.id != R.id.goalsFragment) {
                navController.navigate(R.id.goalsFragment, null, navOptions)
            }
        }
        binding.navHistory.setOnClickListener {
            if (navController.currentDestination?.id != R.id.historyFragment) {
                navController.navigate(R.id.historyFragment, null, navOptions)
            }
        }
        binding.navStats.setOnClickListener {
            if (navController.currentDestination?.id != R.id.statsFragment) {
                navController.navigate(R.id.statsFragment, null, navOptions)
            }
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            // Transisi halus antar layar; otomatis instan bila animasi sistem dimatikan.
            binding.navHostFragment.alpha = 0f
            binding.navHostFragment.animate().alpha(1f).setDuration(180L).start()
            val showBar = destination.id in bottomBarDestinations
            val visibility = if (showBar) View.VISIBLE else View.GONE
            binding.bottomActionBar.visibility = visibility
            binding.bottomBarDivider.visibility = visibility
            binding.toolbar.menu.findItem(R.id.action_profile)?.isVisible =
                destination.id != R.id.profileFragment && destination.id != R.id.tutorialFragment
            binding.toolbar.title = destination.label ?: getString(R.string.app_name)
            when {
                destination.id == R.id.homeFragment -> binding.toolbar.navigationIcon = null
                destination.id in bottomBarDestinations -> {
                    // Layar utama: tanpa tombol kembali, diganti logo aplikasi.
                    binding.toolbar.navigationIcon =
                        ContextCompat.getDrawable(this, R.drawable.ic_toolbar_logo)
                    binding.toolbar.navigationContentDescription = getString(R.string.app_name)
                }
                else -> {
                    binding.toolbar.navigationIcon =
                        ContextCompat.getDrawable(this, R.drawable.ic_arrow_back)?.mutate()
                            ?.apply { setTint(Color.WHITE) }
                    binding.toolbar.navigationContentDescription =
                        getString(R.string.b9_nav_back)
                }
            }

            if (showBar) {
                updateActiveTab(destination.id)
            }
        }
    }

    private fun setupExitConfirmation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val dest = navController.currentDestination?.id
                val wouldExit = dest == R.id.homeFragment || (dest in bottomBarDestinations &&
                    (dest == R.id.dashboardFragment || navController.previousBackStackEntry == null))
                if (wouldExit) {
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle(R.string.b9_exit_title)
                        .setMessage(R.string.b9_exit_message)
                        .setNegativeButton(R.string.b9_exit_cancel, null)
                        .setPositiveButton(R.string.b9_exit_confirm) { _, _ -> finish() }
                        .show()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })
    }

    private fun updateActiveTab(destinationId: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.green_text)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_primary)

        val tabs = listOf(
            Triple(R.id.dashboardFragment, binding.pillDashboard, binding.labelDashboard),
            Triple(R.id.goalsFragment, binding.pillTarget, binding.labelTarget),
            Triple(R.id.historyFragment, binding.pillHistory, binding.labelHistory),
            Triple(R.id.statsFragment, binding.pillStats, binding.labelStats)
        )

        for ((id, pill, label) in tabs) {
            val isActive = destinationId == id
            pill.setBackgroundResource(
                if (isActive) R.drawable.bg_icon_pill_active else R.drawable.bg_icon_pill
            )
            label.setTextColor(if (isActive) activeColor else inactiveColor)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationExtra(intent)
    }

    private fun handleNotificationExtra(intent: Intent?) {
        val openRevision = intent?.getBooleanExtra(EXTRA_OPEN_REVISION, false) == true
        val sessionId = intent?.getLongExtra(EXTRA_SESSION_ID, -1L) ?: -1L
        if (!openRevision && sessionId == -1L) return
        intent?.removeExtra(EXTRA_OPEN_REVISION)
        intent?.removeExtra(EXTRA_SESSION_ID)

        // Mulai dingin: layar awal (homeFragment) masih di dasar tumpukan. Pindah dulu ke Beranda
        // supaya layar tujuan berada di atas Beranda dan tombol kembali masuk akal.
        if (navController.currentDestination?.id == R.id.homeFragment) {
            val done = getSharedPreferences("hifzmate_prefs", MODE_PRIVATE)
                .getBoolean("onboarding_done", false)
            if (!done) return // belum selesai sambutan: abaikan, tampilkan sambutan
            navController.navigate(R.id.action_home_to_dashboard)
        }
        runCatching {
            if (openRevision) {
                navController.navigate(R.id.revisionFragment)
            } else {
                navController.navigate(R.id.sessionFragment, Bundle().apply {
                    putLong(EXTRA_SESSION_ID, sessionId)
                })
            }
        }
    }
}
