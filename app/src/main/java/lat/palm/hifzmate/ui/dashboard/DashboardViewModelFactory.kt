package lat.palm.hifzmate.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase

class DashboardViewModelFactory(
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val userSettingsRepository: UserSettingsRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return DashboardViewModel(
            getDashboardStateUseCase = getDashboardStateUseCase,
            userSettingsRepository = userSettingsRepository
        ) as T
    }
}
