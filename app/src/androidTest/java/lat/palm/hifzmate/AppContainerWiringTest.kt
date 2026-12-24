package lat.palm.hifzmate

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Memastikan perakitan AppContainer lengkap: semua use case PP-2 dan graph latar belakang PP-3
 * bisa dibuat tanpa error dan memakai satu instance penjadwal yang sama.
 * Tes ini tidak menjalankan alur bisnis dan tidak mengubah isi database.
 */
@RunWith(AndroidJUnit4::class)
class AppContainerWiringTest {

    @Test
    fun container_buildsAllUseCases_andBackgroundGraph() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val c = AppContainer(ctx)

        assertNotNull(c.calculatePlanUseCase)
        assertNotNull(c.createGoalUseCase)
        assertNotNull(c.changeGoalUseCase)
        assertNotNull(c.recalculatePlanUseCase)
        assertNotNull(c.markMissedSessionsUseCase)
        assertNotNull(c.manageReminderScheduleUseCase)
        assertNotNull(c.getDashboardStateUseCase)
        assertNotNull(c.reportSessionResultUseCase)
        assertNotNull(c.memorizationRecordRepository)
        assertNotNull(c.memorizedAyahRepository)

        val graph = c.backgroundGraph
        assertNotNull(graph)
        assertSame(c.reminderScheduler, graph!!.scheduler)
        assertSame(c.goalRepository, graph.goals)
        assertSame(c.sessionRepository, graph.sessions)
    }
}
