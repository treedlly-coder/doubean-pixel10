package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.Section
import com.github.bumblebee202111.doubean.data.Title
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.ui.Overview
import com.github.bumblebee202111.doubean.ui.MarkNotice
import com.github.bumblebee202111.doubean.ui.markHint
import org.junit.Assert.*
import org.junit.Test

class MarkRecoveryTest {
    private val book = Title("12","书",null,"",Section.BOOK)
    private val movie = Title("12","电影",null,"",Section.MOVIE)
    private val score = MarkDraft("collect",4)

    @Test fun expiredLoginSurvivesPanelRestartAndDoesNotStartAnotherRead() {
        val o = Overview()
        o.identify(AccountProfile("uid:alice"))
        val first = o.markSession
        assertTrue(o.mayReadMark(first))
        o.lostIdentity(first,"login")
        val after = o.markSession
        assertNotEquals(first,after)
        assertNull(o.profile)
        repeat(3) {
            assertFalse(o.mayReadMark(after))
            assertEquals(MarkNotice.LOGIN,o.markNotice)
        }
        o.dismissNotice(first)
        assertFalse(o.mayReadMark(after))
        o.dismissNotice(after)
        assertTrue(o.mayReadMark(after))
        o.lostIdentity(first,"account-changed")
        assertNull(o.markNotice)
        assertFalse(o.mayReadMark(first))
    }

    @Test fun changedOwnerCannotRecoverPreviousMarksByReopeningThePanel() {
        val o = Overview()
        o.identify(AccountProfile("uid:alice"))
        val first = o.markSession
        o.observed(book,PersonalRating(4,"collect","alice"))
        assertTrue(o.beginMark(first,book,score,"alice"))
        assertTrue(o.finishMark(first,book,score,SessionProblem("account-changed")))
        o.identify(AccountProfile("uid:bob"))
        assertEquals(MarkNotice.CHANGED,o.markNotice)
        assertFalse(o.mayReadMark(o.markSession))
        assertFalse(o.acceptMarkRead(first,book,score,"alice"))
        assertTrue(o.pending.isEmpty() && o.marks.isEmpty())
        o.clear()
        assertNull(o.markNotice)
    }

    @Test fun unidentifiedNumericShelfKeepsOnlyAnAnonymousReminder() {
        for (alias in listOf(null,"bob")) {
            val o = Overview()
            val first = o.markSession
            assertTrue(o.beginMark(first,book,score,"alice"))
            assertTrue(o.finishMark(first,book,score,SessionProblem("write-timeout")))
            o.accept(Section.BOOK,RecordPage(emptyList(),0,owner="456",verifiedAlias=alias))
            assertEquals(MarkNotice.CHECK,o.markNotice)
            assertTrue(o.pending.isEmpty() && o.marks.isEmpty())
            assertFalse(o.acceptMarkRead(first,book,score,"alice"))
            o.identify(AccountProfile("456",verifiedAlias=alias))
            assertEquals(MarkNotice.CHECK,o.markNotice)
            o.dismissNotice(o.markSession)
            assertTrue(o.mayReadMark(o.markSession))
        }
    }

    @Test fun aVerifiedAliasConflictInvalidatesEvenAnUnchangedNumericOwner() {
        val o = Overview()
        o.identify(AccountProfile("456",verifiedAlias="alice"))
        val old = o.markSession
        assertTrue(o.beginMark(old,book,score,"alice"))
        o.accept(Section.BOOK,RecordPage(emptyList(),0,owner="456",verifiedAlias="bob"))
        assertEquals("bob",o.profile?.markAlias)
        assertEquals(MarkNotice.CHANGED,o.markNotice)
        assertTrue(o.pending.isEmpty())
        assertFalse(o.acceptMarkRead(old,book,score,"alice"))
    }

    @Test fun lateAliasEvidenceAndAnonymousResponsesNeverAdoptAnotherUsersChoice() {
        for (owner in listOf("456","")) {
            val o = Overview()
            o.identify(AccountProfile("456"))
            val old = o.markSession
            assertTrue(o.beginMark(old,book,score,"alice"))
            o.accept(Section.BOOK,RecordPage(emptyList(),0,owner=owner,verifiedAlias="bob"))
            assertTrue(o.pending.isEmpty())
            assertEquals(MarkNotice.CHECK,o.markNotice)
            assertFalse(o.acceptMarkRead(old,book,score,"alice"))
            if (owner.isBlank()) assertTrue(o.shelves.isEmpty())
        }
    }

    @Test fun markReadFailureDoesNotClaimAWriteWasAttempted() {
        val offline = SessionProblem("network")
        assertEquals("网络异常，暂时无法读取标记。",offline.markHint(false,false))
        assertTrue(offline.markHint(true,false).contains("未提交"))
        assertFalse(offline.markHint(false,true).contains("未提交"))
        assertTrue(SessionProblem("write-denied").markHint(true,false).contains("拒绝保存"))
        assertTrue(SessionProblem("unconfirmed").markHint(true,true).contains("避免重复提交"))
    }

    @Test fun uncertainResultsKeepOnlyAReadOnlyIntent() {
        for (code in listOf("check-denied","unconfirmed","write-timeout","unchanged","limited","site","redirect","parse","layout")) {
            val o = Overview()
            val session = o.markSession
            assertTrue(o.beginMark(session,book,score))
            val gate = MarkGate()
            assertTrue(gate.arm())
            assertTrue(gate.submitOnce())
            assertTrue(o.finishMark(session,book,score,gate.problem(code)))
            assertFalse(o.beginMark(session,book,MarkDraft("wish")))
            assertSame(score,o.pending[book.page])
            assertTrue(o.marks.isEmpty())
            assertTrue(o.acceptMarkRead(session,book,score))
            assertFalse(o.acceptMarkRead(session,book,score))
            assertTrue(o.pending.isEmpty())
        }
    }

    @Test fun knownRefusalAndSuccessfulCommitLeaveNothingPending() {
        val o = Overview()
        val session = o.markSession
        for (code in listOf("write-denied","denied","changed","refused","unsupported","form-expired")) {
            assertTrue(o.beginMark(session,book,score))
            assertTrue(o.finishMark(session,book,score,SessionProblem(code)))
            assertTrue(o.pending.isEmpty())
        }
        assertTrue(o.beginMark(session,book,score))
        assertTrue(o.finishMark(session,book,score))
        assertFalse(o.finishMark(session,book,score))
        assertTrue(o.pending.isEmpty())
        assertNotEquals(SessionProblem("write-denied").hint,SessionProblem("check-denied").hint)
        assertTrue(SessionProblem("write-timeout").hint.contains("超时"))
    }

    @Test fun interruptedWriteAndLateReadAreBoundToOnePageAndOneAttempt() {
        val o = Overview()
        val session = o.markSession
        assertTrue(o.beginMark(session,book,score))
        assertFalse(o.acceptMarkRead(session,book,null))
        assertTrue(o.beginMark(session,movie,score))
        assertTrue(o.acceptMarkRead(session,book,score))
        assertFalse(score.matches(PersonalRating(3,"collect")))
        assertTrue(score.matches(PersonalRating(4,"collect")))
        val replacement = score.copy()
        assertTrue(o.beginMark(session,book,replacement))
        assertFalse(o.acceptMarkRead(session,book,score))
        assertFalse(o.finishMark(session,book,score))
        assertSame(replacement,o.pending[book.page])
        assertSame(score,o.pending[movie.page])
    }

    @Test fun ownerChangeAndLogoutRejectEvenAnIdenticalLateResult() {
        val o = Overview()
        o.identify(AccountProfile("12"))
        val old = o.markSession
        assertTrue(o.beginMark(old,book,score))
        o.identify(AccountProfile("12","新昵称"))
        assertSame(score,o.pending[book.page])
        o.identify(AccountProfile("uid:12"))
        assertTrue(o.pending.isEmpty())
        val now = o.markSession
        assertTrue(o.beginMark(now,book,score))
        assertFalse(o.finishMark(old,book,score))
        assertFalse(o.acceptMarkRead(old,book,score))
        assertSame(score,o.pending[book.page])
        o.clear()
        assertFalse(o.beginMark(now,book,score))
        assertFalse(o.acceptMarkRead(now,book,null))
        assertTrue(o.pending.isEmpty())
    }

    @Test fun rotationKeepsOnlyAnAttemptThatMayHaveLeftTheDevice() {
        for (sent in listOf(false,true)) {
            val gate = MarkGate()
            val o = Overview()
            assertTrue(o.beginMark(o.markSession,book,score))
            assertTrue(gate.arm())
            if (sent) assertTrue(gate.submitOnce())
            gate.disarm()
            assertTrue(o.finishMark(o.markSession,book,score,gate.problem("cancelled")))
            assertEquals(sent, o.pending.containsKey(book.page))
        }
    }

    @Test fun verifiedAliasAllowsOnlyThePendingCheckAcrossProfileFormats() {
        val o = Overview()
        o.identify(AccountProfile("456",verifiedAlias="reader"))
        val session = o.markSession
        o.observed(movie,PersonalRating(4,"collect","reader"))
        assertTrue(o.beginMark(session,book,score,"reader"))
        o.identify(AccountProfile("uid:reader"))
        assertTrue(o.marks.isEmpty())
        assertSame(score, o.pending[book.page])
        assertFalse(o.finishMark(session,book,score))
        o.identify(AccountProfile("789",verifiedAlias="another"))
        assertTrue(o.pending.isEmpty())
    }

    @Test fun loginRequiredDropsOtherUnverifiedChoicesToo() {
        val o = Overview()
        val session = o.markSession
        assertTrue(o.beginMark(session,book,score))
        assertTrue(o.beginMark(session,movie,score))
        assertTrue(o.finishMark(session,movie,score,SessionProblem("login")))
        assertTrue(o.pending.isEmpty())
    }

    @Test fun firstProfileKeepsOnlyProvenSameAccountAndInvalidatesOldCallbacks() {
        for (profile in listOf(AccountProfile("uid:reader"), AccountProfile("456", verifiedAlias = "reader"))) {
            val o = Overview()
            val first = o.markSession
            assertTrue(o.beginMark(first,book,score,"reader"))
            assertTrue(o.finishMark(first,book,score,SessionProblem("write-timeout")))
            assertTrue(o.beginMark(first,movie,score))
            o.identify(profile)
            o.accept(Section.BOOK,RecordPage(emptyList(),0,owner=profile.owner))
            assertSame(score,o.pending[book.page])
            assertNull(o.pending[movie.page])
            assertFalse(o.finishMark(first,book,score))
            assertFalse(o.acceptMarkRead(first,book,score,"reader"))
            assertFalse(o.beginMark(o.markSession,book,MarkDraft("do")))
            assertTrue(o.acceptMarkRead(o.markSession,book,score,"reader"))
            assertTrue(o.pending.isEmpty())
        }
    }

    @Test fun directMobileListPropagatesOnlyVerifiedOwnerEvidence() {
        val o = Overview()
        assertTrue(o.beginMark(o.markSession,book,score,"reader"))
        assertTrue(o.finishMark(o.markSession,book,score,SessionProblem("check-denied")))
        val page=org.json.JSONObject("""{"owner":"456","verifiedAlias":"reader","rows":[]}""")
        o.accept(Section.BOOK,AccountData.rows(page,Section.BOOK,0))
        assertTrue(o.mayReadMark(o.markSession))
        assertSame(score,o.pending[book.page])
        assertTrue(o.acceptMarkRead(o.markSession,book,score,"reader"))
    }

    @Test fun noImplicitAliasFromNameOrSimilarNumericId() {
        val raw=org.json.JSONObject("""{"owner":"456","alias":"reader","profile":{"name":"reader"}}""")
        for (profile in listOf(AccountProfile("uid:other"), requireNotNull(AccountData.profile(raw)),
                AccountProfile("456"), AccountProfile(""))) {
            val o = Overview()
            val old = o.markSession
            assertTrue(o.beginMark(old,book,score,"456"))
            assertTrue(o.beginMark(old,movie,score,"reader"))
            o.observed(book,PersonalRating(4,"collect"))
            o.identify(profile)
            assertTrue(o.pending.isEmpty() && o.marks.isEmpty())
            assertFalse(o.acceptMarkRead(old,book,score,"456"))
        }
        assertEquals("reader",AccountData.profile(raw.put("verifiedAlias","reader"))?.markAlias)
        raw.put("verifiedAlias","../reader")
        assertNull(AccountData.profile(raw)?.markAlias)
    }

    @Test fun webSwitchCannotReplayOrConsumeLaterUsersAttempt() {
        val o = Overview()
        o.identify(AccountProfile("uid:alice"))
        val old = o.markSession
        o.observed(book,PersonalRating(3,"collect","alice"))
        assertTrue(o.beginMark(old,book,score,"alice"))
        assertTrue(o.finishMark(old,book,score,SessionProblem("check-denied")))
        o.clear()  // opening an interactive first-party page
        o.identify(AccountProfile("uid:bob"))
        val current = o.markSession
        assertTrue(o.marks.isEmpty() && o.pending.isEmpty())
        assertFalse(o.acceptMarkRead(old,book,null,"alice"))
        assertTrue(o.beginMark(current,book,score,"bob"))
        assertFalse(o.finishMark(old,book,score))
        assertFalse(o.acceptMarkRead(old,book,score,"alice"))
        assertSame(score,o.pending[book.page])
        assertFalse(o.acceptMarkRead(current,book,score,"alice"))
        assertTrue(o.marks.isEmpty() && o.pending.isEmpty())
    }

    @Test fun interruptedPreflightAndPostAreDifferentEvenOnSameTransportError() {
        val gate=MarkGate()
        assertFalse(gate.submitOnce())
        assertTrue(gate.arm())
        val o=Overview()
        for (code in listOf("network","layout","timeout","redirect","site","limited","parse")) {
            assertTrue(o.beginMark(o.markSession,book,score,"reader"))
            val error = gate.problem(code)
            assertEquals(code,error.code)
            assertFalse(error.needsCheck)
            assertTrue(o.finishMark(o.markSession,book,score,error))
            assertTrue(o.pending.isEmpty())
        }
        gate.disarm()
        assertFalse(gate.submitOnce())
        val sent=MarkGate()
        assertTrue(sent.arm())
        assertTrue(sent.submitOnce())
        sent.disarm()
        assertFalse(sent.submitOnce())
        assertFalse(sent.arm())
        assertEquals("unconfirmed",sent.problem("network").code)
        assertEquals("write-timeout",sent.problem("timeout").code)
        for (code in listOf("network","timeout","check-denied","site","limited","layout","unchanged"))
            assertTrue(sent.problem(code).needsCheck)
        for (code in listOf("refused","write-denied","write-limited","login"))
            assertFalse(sent.problem(code).needsCheck)
    }
}
