package dev.aragonite.powersync.client;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SuspensionTest {
    private JSONObject connected() throws Exception {
        return new JSONObject().put("phase", "active").put("hasBaseline", true).put("hasProfile", true)
            .put("available", true).put("allFilesAccess", true).put("identityMatches", true).put("configurationMatches", true);
    }
    private JSONObject suspended() throws Exception {
        return new JSONObject().put("phase", "suspended").put("hasBaseline", true).put("hasProfile", true)
            .put("available", true).put("allFilesAccess", true).put("accountMatchesLibrary", true);
    }
    @Test public void onlyAnActiveSavedConnectionCanSuspend() throws Exception {
        assertTrue(Suspension.canSuspend(connected()));
        for (String key : new String[]{"hasBaseline", "hasProfile", "available", "allFilesAccess"})
            assertFalse(key, Suspension.canSuspend(connected().put(key, false)));
        assertFalse(Suspension.canSuspend(connected().put("endpointInterrupted", true)));
        for (String phase : new String[]{"not_configured", "prepared", "failed", "restore_requested", "restored", "needs_signin", "suspended"})
            assertFalse(phase, Suspension.canSuspend(connected().put("phase", phase)));
    }
    @Test public void resumeAcceptsSignedOutOrTheLibraryOwner() throws Exception {
        assertEquals(Suspension.Resume.READY, Suspension.resume(suspended().put("accountLoggedIn", false)));
        assertEquals(Suspension.Resume.READY, Suspension.resume(suspended().put("accountLoggedIn", true)));
    }
    @Test public void resumeRefusesEachUnsafeState() throws Exception {
        assertEquals(Suspension.Resume.OTHER_ACCOUNT, Suspension.resume(suspended().put("accountMatchesLibrary", false)));
        assertEquals(Suspension.Resume.NO_PROFILE, Suspension.resume(suspended().put("hasProfile", false)));
        assertEquals(Suspension.Resume.UNAVAILABLE, Suspension.resume(suspended().put("available", false)));
        assertEquals(Suspension.Resume.NO_ACCESS, Suspension.resume(suspended().put("allFilesAccess", false)));
        assertEquals(Suspension.Resume.CUSTOM_SELECTED, Suspension.resume(suspended().put("enrolledClusterSelected", true)));
        for (String phase : new String[]{"active", "restored", "needs_signin", "restore_requested", "failed"})
            assertEquals(phase, Suspension.Resume.NOT_SUSPENDED, Suspension.resume(suspended().put("phase", phase)));
    }
    @Test public void interruptedSuspensionStaysPendingUntilItFinishes() throws Exception {
        JSONObject journal = new JSONObject().put("phase", "restore_requested").put("intent", "suspend");
        assertTrue(Suspension.pending(journal)); assertTrue(Suspension.requested(journal));
        journal.put("phase", "suspended");
        assertFalse(Suspension.pending(journal)); assertTrue(Suspension.requested(journal));
        assertFalse(Suspension.pending(null)); assertFalse(Suspension.requested(new JSONObject().put("phase", "restore_requested")));
    }
    @Test public void failedResumeReturnsToSuspendedUntilItReachesActive() throws Exception {
        JSONObject journal = new JSONObject().put("phase", "failed").put("resumedFromSuspension", true).put("resumePending", true);
        assertTrue(Suspension.requested(journal)); assertTrue(Suspension.resumeInterrupted(journal));
        // Once the guarded return has started it is an ordinary pending suspension.
        journal.put("phase", "restore_requested").put("intent", "suspend");
        assertTrue(Suspension.requested(journal)); assertFalse(Suspension.resumeInterrupted(journal)); assertTrue(Suspension.pending(journal));
        // A resume that completed is a normal connection: Return is a real return.
        JSONObject done = new JSONObject().put("phase", "active").put("resumedFromSuspension", true);
        assertFalse(Suspension.requested(done)); assertFalse(Suspension.resumeInterrupted(done));
        done.put("phase", "restore_requested");
        assertFalse(Suspension.requested(done));
    }
    @Test public void resumedBaselineKeepsTheOriginalFlags() throws Exception {
        JSONObject original = new JSONObject().put("notes", "true").put("reader", "false");
        JSONObject paused = new JSONObject().put("notes", "false").put("reader", "false");
        JSONObject journal = new JSONObject().put("phase", "suspended").put("suspendedFlags", original);
        assertSame(original, Suspension.baselineFlags(journal, paused));
        // An ordinary connection, or an incomplete record, saves what is live.
        assertSame(paused, Suspension.baselineFlags(null, paused));
        assertSame(paused, Suspension.baselineFlags(new JSONObject().put("phase", "restored").put("suspendedFlags", original), paused));
        assertSame(paused, Suspension.baselineFlags(new JSONObject().put("phase", "suspended").put("suspendedFlags", new JSONObject().put("notes", "true")), paused));
    }
    @Test public void previousCloudSyncDuringSuspensionIsNoticed() throws Exception {
        assertFalse(Suspension.syncObserved(new JSONObject().put("notes", "false").put("reader", "false")));
        assertTrue(Suspension.syncObserved(new JSONObject().put("notes", "true").put("reader", "false")));
        assertTrue(Suspension.syncObserved(new JSONObject().put("notes", "false").put("reader", "true")));
        assertFalse(Suspension.syncObserved(null));
    }
}
