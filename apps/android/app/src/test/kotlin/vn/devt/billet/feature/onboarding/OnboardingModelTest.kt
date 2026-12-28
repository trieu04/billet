package vn.devt.billet.feature.onboarding

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.model.Settings

class OnboardingModelTest {
    private val fresh = Profile("1")

    @Test
    fun introIsForEmptyAccountsOnly() {
        fun shown(profile: Profile = fresh, done: Boolean = false, sharing: Boolean = false) =
            shouldShowIntro(profile, done, sharing)
        assertTrue(shown())
        assertFalse(shown(fresh.copy(settings = Settings(introCompletedAt = "2026-12-18T02:00:00Z"))))
        assertFalse(shown(fresh.copy(expenseCount = 1)))
        assertFalse(shown(done = true))
        assertFalse(shown(sharing = true))
    }

    @Test
    fun checklistFollowsProgress() {
        val all = ChecklistItem.entries.toSet()
        val first = setOf(ChecklistItem.FirstMoment)
        fun view(
            done: Set<ChecklistItem>,
            dismissed: Boolean = false,
            celebrated: Boolean = false,
            closedAt: String? = null,
        ) = checklistView(done, dismissed, celebrated, closedAt?.let(Instant::parse), Instant.parse("2026-12-18T05:00:00Z"))

        assertEquals(ChecklistView.Full, view(emptySet()))
        assertEquals(ChecklistView.Collapsed, view(first))
        assertEquals(ChecklistView.Celebrate, view(all))
        assertEquals(ChecklistView.Hidden, view(all, celebrated = true))
        assertEquals(ChecklistView.BudgetInvite, view(first, dismissed = true))
        assertEquals(ChecklistView.Hidden, view(first, dismissed = true, closedAt = "2026-12-10T00:00:00Z"))
        assertEquals(ChecklistView.BudgetInvite, view(first, dismissed = true, closedAt = "2026-11-17T00:00:00Z"))
        assertEquals(ChecklistView.Hidden, view(first + ChecklistItem.Budget, dismissed = true))
    }
}
