Download **PowerSync-0.4.0.apk** below. This release adds **Suspend for BOOX Feedback**: step off Alexandria to send a BOOX Feedback report, then come back with one tap and no new enrollment code. It also includes the Android 11 and older-firmware support from the unpublished 0.3.4 and 0.3.5 builds.

## Changes since 0.3.3

- **Suspend for BOOX Feedback.** BOOX Feedback needs a BOOX account session, which a tablet connected to Alexandria does not have. **Manage connection → Suspend for BOOX Feedback** returns the tablet to its previous server with notebook and reading sync held off, and keeps the saved enrollment. The suspended screen lists the steps: sign in to your BOOX account, send Feedback, then **Resume Alexandria**. PowerSync does not send or confirm the Feedback report itself.
- **Resume without a new code.** Resume checks the saved enrollment with your Alexandria Server before changing anything on the tablet, refuses if a different BOOX account is signed in, then reconnects. If a resume fails partway, the way back leads to the suspended state with sync still off, not to BOOX cloud sync. **Stay on previous server** ends the suspension without reconnecting; reconnecting later then needs a new code.
- **Library sync restart.** After connecting, PowerSync asks the BOOX sync service to restart Library sync, and **Troubleshooting → Restart Library sync** does the same by hand. On firmware without that call PowerSync says so and the native Library prompt remains the way to do it.
- **Android 11 and later** (was Android 13), and the native endpoint layouts seen on Palma firmware 4.1.1 and 4.2 are recognized.
- **Layout fix on Android 15:** the screen no longer draws under the status bar.
- Diagnostics log the installed BOOX sync service's APK hash. English and Spanish text for all of the above.

## What to expect

- BOOX shows a **“login expired”** message when suspending and when resuming. It comes from the BOOX sync service signing out on a server change and is expected.
- **The Library looks nearly empty while suspended**, as it does after Return to previous server. Notebooks are not affected. After resuming, books return once Library sync restarts; if they have not, tap **Enable Now** on the BOOX Library's own sync prompt or use **Troubleshooting → Restart Library sync**.
- Keep suspensions short, and leave BOOX cloud sync off in between.

## Testing status

One complete suspend → Feedback → resume round trip was run on one Tab XC (Android 15, firmware 4.3.1): the native configuration matched before and after and all notebook entries were kept. The manual Library restart was observed working there. **Not yet observed:** the automatic restart refilling the Library after a resume, a failed resume or interrupted suspension on real hardware, and other models. See [design, evidence and limits](https://github.com/jdkruzr/AragonitePowerSync/blob/v0.4.0/docs/suspend-for-feedback-20261210.md).

## Installation and build

Install over the existing PowerSync app. The application ID and original signing certificate are unchanged, preserving app data and configuration.

This is the exact signed APK from [GitHub Actions run #4](https://github.com/jdkruzr/AragonitePowerSync/actions/runs/48700081232), source commit `fa0af42fd7c2c8da69a52fb4395aadf0816f9e4e`.

- 78 release unit tests passed; lint passed with zero errors and 12 warnings.
- Version **0.4.0**, version code **17**, application ID `dev.aragonite.powersync.client`.
- Signing certificate SHA-256: `f61b114923bef983aa12e876ea12bbc52f017363ef7103a96c2f978dc19aeb35`.
- `SHA256SUMS`, `source-commit.txt` and `signing-certificate.txt` accompany the APK.

## Known issue

The separate stale-device reconciliation issue remains: joining a device with old native state can reactivate previously deleted notebooks. See the [TUCP incident](https://github.com/jdkruzr/AragonitePowerSync/blob/v0.4.0/docs/tucp-compatibility-20261019.md).
