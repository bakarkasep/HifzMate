package lat.palm.hifzmate.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import lat.palm.hifzmate.AppContainer
import lat.palm.hifzmate.domain.logic.PrayerMethods
import lat.palm.hifzmate.ui.dashboard.DashboardViewModel
import lat.palm.hifzmate.ui.goals.GoalDetailViewModel
import lat.palm.hifzmate.ui.history.HistoryViewModel
import lat.palm.hifzmate.ui.home.OnboardingViewModel
import lat.palm.hifzmate.ui.profile.ProfileViewModel
import lat.palm.hifzmate.ui.report.ReportViewModel
import lat.palm.hifzmate.ui.revision.RevisionViewModel
import lat.palm.hifzmate.ui.stats.StatsViewModel
import lat.palm.hifzmate.ui.session.SessionViewModel
import lat.palm.hifzmate.ui.target.TargetViewModel

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(DashboardViewModel::class.java) -> {
                DashboardViewModel(
                    getDashboardStateUseCase = container.getDashboardStateUseCase,
                    userSettingsRepository = container.userSettingsRepository,
                    loadDisplayName = { container.userProfileDao.getProfile()?.displayName },
                    countDueRevisions = {
                        val today = container.clock.now().atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        container.revisionRepository.getPending(container.currentUserId())
                            .count { !it.scheduledDate.isAfter(today) }
                    },
                    deleteGoal = { container.deleteGoalUseCase(it) }
                ) as T
            }
            modelClass.isAssignableFrom(TargetViewModel::class.java) -> {
                TargetViewModel(
                    createGoalUseCase = container.createGoalUseCase,
                    changeGoalUseCase = container.changeGoalUseCase,
                    calculatePlanUseCase = container.calculatePlanUseCase,
                    userSettingsRepository = container.userSettingsRepository,
                    quranReader = container.quranReader,
                    goalRepository = container.goalRepository,
                    clock = container.clock,
                    currentUserId = { container.currentUserId() }
                ) as T
            }
            modelClass.isAssignableFrom(SessionViewModel::class.java) -> {
                SessionViewModel(
                    sessionRepository = container.sessionRepository,
                    quranReader = container.quranReader,
                    sessionRangeFormatter = container.sessionRangeFormatter,
                    clock = container.clock
                ) as T
            }
            modelClass.isAssignableFrom(HistoryViewModel::class.java) -> {
                HistoryViewModel(
                    goalRepository = container.goalRepository,
                    progressRepository = container.progressRepository,
                    sessionRangeFormatter = container.sessionRangeFormatter,
                    sessionRepository = container.sessionRepository,
                    revisionRepository = container.revisionRepository,
                    currentUserId = { container.currentUserId() }
                ) as T
            }
            modelClass.isAssignableFrom(ReportViewModel::class.java) -> {
                ReportViewModel(
                    sessionRepository = container.sessionRepository,
                    sessionRangeFormatter = container.sessionRangeFormatter,
                    reportSessionResultUseCase = container.reportSessionResultUseCase
                ) as T
            }
            modelClass.isAssignableFrom(ProfileViewModel::class.java) -> {
                ProfileViewModel(
                    userSettingsRepository = container.userSettingsRepository,
                    loadDisplayName = {
                        container.currentUserId()
                        container.userProfileDao.getProfile()?.displayName
                    },
                    saveDisplayName = { name ->
                        container.currentUserId()
                        val profile = container.userProfileDao.getProfile()
                        if (profile != null) {
                            container.userProfileDao.update(
                                profile.copy(
                                    displayName = name,
                                    updatedAt = container.clock.now().toEpochMilli()
                                )
                            )
                        }
                    },
                    loadCorrections = { container.prayerCorrectionStore.get() },
                    saveCorrections = { c ->
                        container.prayerCorrectionStore.save(c)
                        container.goalRepository.getAllActive().forEach {
                            container.recalculatePlanUseCase(it.id)
                        }
                    },
                    previewTimes = { loc, c ->
                        container.prayerTimeCalculator.calculate(
                            container.clock.now().atZone(loc.zoneId).toLocalDate(),
                            loc,
                            c.applyTo(PrayerMethods.KEMENAG)
                        )
                    }
                ) as T
            }
            modelClass.isAssignableFrom(RevisionViewModel::class.java) -> {
                RevisionViewModel(
                    createRevisionPlanUseCase = container.createRevisionPlanUseCase,
                    completeRevisionUseCase = container.completeRevisionUseCase,
                    revisionRepository = container.revisionRepository,
                    quranReader = container.quranReader,
                    sessionRangeFormatter = container.sessionRangeFormatter,
                    clock = container.clock,
                    currentUserId = { container.currentUserId() }
                ) as T
            }
            modelClass.isAssignableFrom(StatsViewModel::class.java) -> {
                StatsViewModel(
                    getDashboardStateUseCase = container.getDashboardStateUseCase,
                    progressRepository = container.progressRepository,
                    revisionRepository = container.revisionRepository,
                    clock = container.clock,
                    currentUserId = { container.currentUserId() }
                ) as T
            }
            modelClass.isAssignableFrom(GoalDetailViewModel::class.java) -> {
                GoalDetailViewModel(
                    goalRepository = container.goalRepository,
                    sessionRepository = container.sessionRepository,
                    reminderScheduleRepository = container.reminderScheduleRepository,
                    userSettingsRepository = container.userSettingsRepository,
                    getDashboardStateUseCase = container.getDashboardStateUseCase,
                    manageReminderScheduleUseCase = container.manageReminderScheduleUseCase,
                    recalculatePlanUseCase = container.recalculatePlanUseCase,
                    deleteGoalUseCase = container.deleteGoalUseCase,
                    sessionRangeFormatter = container.sessionRangeFormatter,
                    clock = container.clock
                ) as T
            }
            modelClass.isAssignableFrom(OnboardingViewModel::class.java) -> {
                OnboardingViewModel(
                    userSettingsRepository = container.userSettingsRepository,
                    loadDisplayName = {
                        container.currentUserId()
                        container.userProfileDao.getProfile()?.displayName
                    },
                    saveDisplayName = { name ->
                        container.currentUserId()
                        val profile = container.userProfileDao.getProfile()
                        if (profile != null) {
                            container.userProfileDao.update(
                                profile.copy(
                                    displayName = name,
                                    updatedAt = container.clock.now().toEpochMilli()
                                )
                            )
                        }
                    }
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
