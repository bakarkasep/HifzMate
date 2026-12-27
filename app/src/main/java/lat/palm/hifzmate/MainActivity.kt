package lat.palm.hifzmate

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupWithNavController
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
        R.id.targetFragment,
        R.id.scheduleFragment,
        R.id.planFragment,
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
        val appBarConfig = AppBarConfiguration(navController.graph)
        binding.toolbar.setupWithNavController(navController, appBarConfig)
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
            if (navController.currentDestination?.id != R.id.targetFragment) {
                navController.navigate(R.id.targetFragment, null, navOptions)
            }
        }
        binding.navSchedule.setOnClickListener {
            if (navController.currentDestination?.id != R.id.scheduleFragment) {
                navController.navigate(R.id.scheduleFragment, null, navOptions)
            }
        }
        binding.navPlan.setOnClickListener {
            if (navController.currentDestination?.id != R.id.planFragment) {
                navController.navigate(R.id.planFragment, null, navOptions)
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
            val showBar = destination.id in bottomBarDestinations
            val visibility = if (showBar) View.VISIBLE else View.GONE
            binding.bottomActionBar.visibility = visibility
            binding.bottomBarDivider.visibility = visibility
            binding.toolbar.menu.findItem(R.id.action_profile)?.isVisible =
                destination.id != R.id.profileFragment
            binding.toolbar.post {
                val icon = binding.toolbar.navigationIcon
                if (icon is DrawerArrowDrawable) {
                    icon.color = Color.WHITE
                }
                icon?.setTint(Color.WHITE)
            }

            if (showBar) {
                updateActiveTab(destination.id)
            }
        }
    }

    private fun updateActiveTab(destinationId: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.green_primary)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_primary)

        val tabs = listOf(
            Triple(R.id.dashboardFragment, binding.pillDashboard, binding.labelDashboard),
            Triple(R.id.targetFragment, binding.pillTarget, binding.labelTarget),
            Triple(R.id.scheduleFragment, binding.pillSchedule, binding.labelSchedule),
            Triple(R.id.planFragment, binding.pillPlan, binding.labelPlan),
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
        val sessionId = intent?.getLongExtra(EXTRA_SESSION_ID, -1L) ?: -1L
        if (sessionId != -1L) {
            intent?.removeExtra(EXTRA_SESSION_ID)
            val args = Bundle().apply {
                putLong(EXTRA_SESSION_ID, sessionId)
            }
            navController.navigate(R.id.sessionFragment, args)
        }
    }
}
