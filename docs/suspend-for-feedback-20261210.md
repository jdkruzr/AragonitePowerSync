# Suspend Alexandria for BOOX Feedback, then resume

2026-12-10. Branch `feature/suspend-for-feedback`. PowerSync 0.4.0 (code 17), local
build. One owner-driven suspend → Feedback → resume round trip passed on one Tab XC
(details and limits below); nothing else is device-verified.

## Why

BOOX Feedback needs an Onyx account session, and the owner decided on 2026-10-15
not to relay it (Server `docs/boox-cloud-services-20261015.md`). The workaround was
Return to previous server, report, reconnect. That round trip needed a fresh
enrollment code, could switch the original Onyx sync flags back on, and gave no
guidance in between.

## Behavior

- **Manage connection → Suspend for BOOX Feedback** (connected, saved enrollment,
  file access). Runs the existing guarded return with two differences: both sync
  flags are always left off, and the journal ends in `suspended` instead of
  `restored`/`needs_signin`. The sealed profile is kept. The suspend intent is
  journaled with the first native mutation, so an interrupted suspension finished
  later from the attention screen (**Finish suspending**) still ends suspended.
- **Suspended screen**: sign in to BOOX (live signed-in/out status, button to
  native Settings), send Feedback, **Resume Alexandria**. PowerSync neither
  automates nor confirms Feedback.
- **Resume Alexandria**: refuses a different BOOX account; checks the enrollment
  with the Server (`GET /api/v1/boox/device/status`, companion token) before any
  native change; then runs the ordinary Connect sequence with the saved profile.
  A fresh baseline is captured (new Onyx tokens and any notes made meanwhile are
  expected), except that it keeps the flags saved before PowerSync first
  connected, so a later real Return still restores those.
- If either sync flag is found on at resume, the journal records
  `onyxSyncObservedDuringSuspension` and the completion notice says so.
- **Stay on previous server** ends the suspension in the journal only
  (`restored` or `needs_signin`); no native setting changes. Reconnecting later
  needs a new code, as after any Return.

## Evidence basis

- Server native sign-in compares `login_hash` and does not consume it
  (`internal/boox/service.go`, `/users/signin`); re-enrollment, revocation or a
  library generation change invalidate it. Resume connection already reuses it.
- The cluster ID is derived from the library ID, so the saved profile installs
  under the same identity.
- No Server, protocol, Hosting or Rhizome changes.

## Checks

`./gradlew :client:testReleaseUnitTest :client:lintRelease :client:assembleRelease`
with JDK 17: 78 unit tests, 0 failures; lint 0 errors / 12 existing warnings;
signed release assembly passes. New policy tests cover suspend/resume guards,
wrong-account refusal, interrupted suspension, failed-resume return, original-flag carry-over and the
sync-observed notice. These are policy tests, not a device round trip.

## Tab XC in-place install (2026-12-10)

TabXC / API 35 / firmware 4.3.1 (2026-12-07 build) / ksync 32230, previously on
published 0.3.3 (code 14). Signing certificate SHA-256 of the installed APK and
the new build match (`f61b1149…9aeb35`). `adb install -r` of APK SHA-256
`7efcc4e9e13c06b59f63148435228918533173e617dcb22c859dab9b46f35919` succeeds;
the device reports 0.4.0 / code 17. Host-side read-only snapshots before and
after are byte-identical: cluster configuration, system configuration (both sync
flags), the one signed-in native account row, 1,286 NoteModel identity/type/
status/owner lines, 388 Reader catalog lines and the marker hash. The app opens
to Connected with both domains enabled; Manage connection shows **Suspend for
BOOX Feedback** above Return. Only navigation was performed; no native operation
was started, and both configuration reads match again afterward. This device and
firmware/ksync pair have no earlier entry in these docs. Private evidence:
`artifacts/tabxc-suspend-20261210/`.

## Tab XC suspend (owner-driven, 2026-12-10 18:01 local)

Suspend completed: `en` selected, custom cluster entry and marker removed, both
sync flags false, no native account rows (the only row before was the enrolled
one), and all 1,286 NoteModel lines identical to the pre-install snapshot.

- **"Login expired" toast is native and expected on any return.** ksync logs the
  account out on cluster change (`logoutWhenChangeCurCluster`, reason 2) and its
  `devices/logout` call to `push.boox.com` is rejected as an invalid token.
- **Reader catalog went from 388 rows to 1.** Return repairs the catalog from the
  baseline saved at first connection, which predates the books received from
  Alexandria; rows added since are dropped by the native logout and not put back.
  This matches plain Return and is not new, but it empties the Library for the
  length of a suspension. The 388 pre-suspend UUIDs are saved for comparison
  after resume. Whether resume repopulates all of them through native Library
  sync is **not yet observed**.
- Two UI defects found and fixed in a second in-place install (APK SHA-256
  `4c05e1f5…1fd3f856`, configuration unchanged across it): the screen stayed on
  Manage connection after suspending instead of showing the steps, and content
  drew under the Android 15 status bar. Screenshots before/after are in the
  evidence directory.

**After the owner signed in and sent Feedback (reported successful):** `en` still
selected, both flags still false, marker still absent, the library owner's UID
signed in on `en` (plus one signed-out child row), NoteModel lines unchanged,
Reader still 1 row. The cluster list again contained the PowerSync entry,
byte-identical to the one removed at suspend and not selected: ksync wrote its
cached list back. Connect refused any pre-existing entry, so Resume would have
stopped before changing anything. Resume now accepts exactly that case (resumed
from suspension, entry unselected and matching the installed definition); every
other pre-existing entry is still refused. Third in-place install carries this.

**Resume (owner-driven, about 18:17 local):** PowerSync reports Connected. The
whole native cluster configuration is byte-identical to the pre-suspend
snapshot, the marker has the same hash, both flags are true, the owner UID is
signed in on the Alexandria cluster, and all 1,286 NoteModel lines are present
with none added. The same native "login expired" toast appeared (cluster-change
logout of the Onyx session). The signed-out child account row seen before
resume did not stop the baseline capture.

**Library did not repopulate by itself.** The Reader catalog stayed at 1 of 388
rows for more than three minutes after resume. The native Library then showed
its own prompt, "Enable automatic reading data synchronization?". After the
owner tapped **Enable Now**, ksync logged `ReaderLibraryReplicator: restart
replicator` and all 388 pre-suspend UUIDs were present about 20 seconds later
(0 missing, 0 extra). Before/after comparison on this firmware: Onyx system
configuration and Android system/secure/global settings are unchanged by the
tap. Static reading of the Library app (Note Air 5C decompile, not this build)
agrees: the button sets the reader flag PowerSync already set, restarts the
Library replicator and requests a full Library sync; the prompt is driven by a
marker in the Library app's private storage that PowerSync cannot reach.
PowerSync does not send that restart itself yet.

**Library replicator restart added (same day).** After a connection reaches
`active`, PowerSync now asks ksync to restart its Library replicator; failure is
logged and journaled (`libraryRestart`) and never fails the connection.
Troubleshooting gains **Restart Library sync** for a connected tablet with
reading sync on. The call goes through ksync's own client classes loaded from
the installed ksync package, so the method is resolved by name and no
transaction number is assumed; a build without it is refused with a message
pointing at the native prompt. On the Tab XC the Troubleshooting button produced
the same ksync log line as the native prompt (`ReaderLibraryReplicator: restart
replicator`), with cluster/system configuration unchanged and 388 rows before
and after. **Not yet observed:** the automatic restart after a real resume
repopulating an emptied Library; that needs another suspend/resume cycle.

Transaction numbers: in every ksync-side interface copy pulled so far (Lumi,
Go 6 II, Note Air 5C, Note Mini C, Palma 2 Pro, Palma 3, TUCP 32174, Tab XC
32230; 107 methods each) the Library restart is 16 and the calls PowerSync
already hardcodes are login 65, cluster switch 80, cluster refresh 81. One older
96-method copy bundled in the BOOX keyboard app has the restart at 13 and
unrelated cloud-file methods at 65/80/81, so the layout has changed before. The
existing switch/login/refresh calls still use fixed numbers.

Verified here: one suspend → Feedback → resume round trip on one Tab XC.
Reported by the owner, not observed by PowerSync: that Feedback was sent.
Not checked: page/stroke content, reading positions, or that a new edit reaches
Alexandria after resume.

## Not verified / limits

- One device, one round trip. Other models, a signed-out original state with
  cached master login (Lumi), the failed-resume return and an interrupted
  suspend have not been exercised on hardware.
- After resume the Library stays empty until the native prompt is accepted or
  the Library replicator is otherwise restarted.
- BOOX sign-in stays manual except the cached master login already qualified on
  Lumi. Whether native sign-in itself turns sync on is unobserved; the resume
  notice exists for that reason.
- Resume is an ordinary reconnect of a briefly offline device. It says nothing
  about the unresolved stale-join reactivation defect; keep suspensions short.
- A resume that fails after its first native change lands in the existing
  failed state, marked `resumePending`. Resume connection continues it. The
  return offered there (**Go back to suspended**) ends in `suspended` again:
  flags off, enrollment kept. The mark is cleared in the same journal write
  that reaches `active`, after which Return is an ordinary return.
- Spanish strings are Claude-drafted, like the rest of that catalog.
