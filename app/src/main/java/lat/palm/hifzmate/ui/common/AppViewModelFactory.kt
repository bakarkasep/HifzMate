package lat.palm.hifzmate.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import lat.palm.hifzmate.AppContainer
import lat.palm.hifzmate.ui.dashboard.DashboardViewModel
import lat.palm.hifzmate.ui.history.HistoryViewModel
import lat.palm.hifzmate.ui.profile.ProfileViewModel

class AppViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(DashboardViewModel::class.java) -> {
                DashboardViewModel(
                    getDashboardStateUseCase = container.getDashboardStateUseCase,
                    userSettingsRepository = container.userSettingsRepository
                ) as T
            }
            modelClass.isAssignableFrom(HistoryViewModel::class.java) -> {
                HistoryViewModel(
                    goalRepository = container.goalRepository,
                    progressRepository = container.progressRepository,
                    sessionRangeFormatter = container.sessionRangeFormatter
                ) as T
            }
            modelClass.isAssignableFrom(ProfileViewModel::class.java) -> {
                ProfileViewModel(
                    userProfileDao = container.userProfileDao
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
