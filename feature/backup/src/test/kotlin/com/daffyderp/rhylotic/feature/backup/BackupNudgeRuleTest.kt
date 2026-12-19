package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.feature.backup.BackupNudgeRule.DAY
import com.daffyderp.rhylotic.feature.backup.BackupNudgeRule.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupNudgeRuleTest {
    private val now = 1797595200000L

    @Test fun remindsRarelyAndOnlyWhenItMatters() {
        assertNull(BackupNudgeRule.kind(BackupSettings(), now, 0, notes = 0)) // nothing to lose yet
        assertEquals(Kind.NEVER, BackupNudgeRule.kind(BackupSettings(), now, 0, notes = 3))
        assertNull(BackupNudgeRule.kind(BackupSettings(lastBackupAt = now - 13 * DAY), now, 0, 3))
        assertEquals(Kind.STALE, BackupNudgeRule.kind(BackupSettings(lastBackupAt = now - 15 * DAY), now, 0, 3))
        assertEquals(Kind.FAILING, BackupNudgeRule.kind(BackupSettings(autoDaily = true, lastBackupAt = now - DAY, lastError = "The folder is gone"), now, 0, 3))
        // Dismissed: quiet until the time runs out.
        assertNull(BackupNudgeRule.kind(BackupSettings(), now, now + DAY, 3))
        assertEquals(Kind.NEVER, BackupNudgeRule.kind(BackupSettings(), now + 2 * DAY, now + DAY, 3))
    }

    @Test fun saysHowLongAgoInPlainWords() {
        assertEquals("Last backup 15 days ago.", BackupNudgeRule.message(Kind.STALE, BackupSettings(lastBackupAt = now - 15 * DAY), now))
        assertEquals("5 weeks ago", BackupNudgeRule.ago(35 * DAY))
        assertEquals("4 months ago", BackupNudgeRule.ago(125 * DAY))
        assertEquals("The daily backup didn't work: no folder", BackupNudgeRule.message(Kind.FAILING, BackupSettings(lastError = "no folder"), now))
    }
}
