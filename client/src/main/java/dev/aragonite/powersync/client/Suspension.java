package dev.aragonite.powersync.client;

import org.json.JSONObject;

/**
 * Policy for a temporary return to the previous server (for example to send BOOX Feedback)
 * that keeps the saved enrollment. Sync stays off for the whole suspension.
 */
final class Suspension {
    enum Resume { READY, NOT_SUSPENDED, NO_PROFILE, UNAVAILABLE, NO_ACCESS, CUSTOM_SELECTED, OTHER_ACCOUNT }

    static boolean canSuspend(JSONObject status) {
        return "active".equals(status.optString("phase")) && status.optBoolean("hasBaseline")
            && status.optBoolean("hasProfile") && status.optBoolean("available")
            && status.optBoolean("allFilesAccess") && !status.optBoolean("endpointInterrupted");
    }

    /** A suspension that was requested but whose return has not finished. */
    static boolean pending(JSONObject journal) {
        return journal != null && "suspend".equals(journal.optString("intent"))
            && !"suspended".equals(journal.optString("phase"));
    }

    /** A return from here must end suspended: sync off, enrollment kept. */
    static boolean requested(JSONObject journal) {
        return journal != null && ("suspend".equals(journal.optString("intent")) || journal.optBoolean("resumePending"));
    }

    /** Resume Alexandria started changing native settings and has not reached an active connection. */
    static boolean resumeInterrupted(JSONObject journal) {
        return journal != null && journal.optBoolean("resumePending") && !"suspend".equals(journal.optString("intent"));
    }

    static Resume resume(JSONObject status) {
        if (!"suspended".equals(status.optString("phase"))) return Resume.NOT_SUSPENDED;
        if (!status.optBoolean("hasProfile")) return Resume.NO_PROFILE;
        if (!status.optBoolean("available")) return Resume.UNAVAILABLE;
        if (!status.optBoolean("allFilesAccess")) return Resume.NO_ACCESS;
        if (status.optBoolean("enrolledClusterSelected")) return Resume.CUSTOM_SELECTED;
        // Signed out is fine; a different BOOX account would join someone else's library.
        if (!status.optBoolean("accountMatchesLibrary")) return Resume.OTHER_ACCOUNT;
        return Resume.READY;
    }

    static boolean syncObserved(JSONObject flags) {
        return flags != null && ("true".equals(flags.optString("notes")) || "true".equals(flags.optString("reader")));
    }

    /**
     * The flags a later real return should restore. A resumed connection keeps the flags
     * saved before PowerSync first connected, not the paused values seen while suspended.
     */
    static JSONObject baselineFlags(JSONObject previousJournal, JSONObject live) {
        if (previousJournal != null && "suspended".equals(previousJournal.optString("phase"))) {
            JSONObject saved = previousJournal.optJSONObject("suspendedFlags");
            if (saved != null && saved.has("notes") && saved.has("reader")) return saved;
        }
        return live;
    }
}
