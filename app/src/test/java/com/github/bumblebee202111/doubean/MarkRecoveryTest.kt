package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.Section
import com.github.bumblebee202111.doubean.data.Title
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.ui.Overview
import org.junit.Assert.*
import org.junit.Test

class MarkRecoveryTest {
    private val book = Title("12","书",null,"",Section.BOOK)
    private val movie = Title("12","电影",null,"",Section.MOVIE)
    private val score = MarkDraft("collect",4)

    @Test fun uncertainResultsKeepOnlyAReadOnlyIntent() {
        for (code in listOf("check-denied","unconfirmed","write-timeout","unchanged","limited","site","redirect","parse","layout")) {
            val o = Overview()
            val session = o.markSession
            assertTrue(o.beginMark(session,book,score))
            assertTrue(o.finishMark(session,book,score,SessionProblem(code)))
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

    @Test fun loginRequiredDropsOtherUnverifiedChoicesToo() {
        val o = Overview()
        val session = o.markSession
        assertTrue(o.beginMark(session,book,score))
        assertTrue(o.beginMark(session,movie,score))
        assertTrue(o.finishMark(session,movie,score,SessionProblem("login")))
        assertTrue(o.pending.isEmpty())
    }
}
