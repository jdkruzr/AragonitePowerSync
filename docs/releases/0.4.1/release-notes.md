Download **PowerSync-0.4.1.apk** and install it over your existing PowerSync app. If you saw **“Saved state too large”** while suspended, open PowerSync and tap **Resume Alexandria** again. Keep your app data and enrollment intact.

## What changed

PowerSync saves encrypted recovery information before changing servers. On devices with large Reader libraries, the catalog metadata alone could exceed the old 1 MiB limit and prevent connection or resume. The recovery file now allows up to 8 MiB of plaintext. Other saved data keeps its 1 MiB write limit.

On a Palma 3 running BOOX firmware 4.3.1, a local 0.4.1 build resumed successfully with all 388 Reader entries present. Both notebook and Reader sync showed push and pull activity. A separate device test verified an encrypted 8 MiB round trip and confirmed that an oversized write left the previous file intact.

## Before switching servers

- While suspended, check that native notebook and reading sync stay off if you want to avoid exchanging data with the previous server.
- Avoid downgrading with an active connection. Earlier versions cannot read encrypted recovery files over 2 MiB.
- Joining a device with stale native state can still reactivate deleted notebooks. See the [TUCP incident](https://github.com/jdkruzr/AragonitePowerSync/blob/v0.4.1/docs/tucp-compatibility-20261019.md).

## Build and verification

[Release build #5](https://github.com/jdkruzr/AragonitePowerSync/actions/runs/51145993813) produced the signed APK for Android 11 or later (version code 18). All 78 release unit tests passed. Lint reported 0 errors and 12 warnings.

The application ID and signing certificate are unchanged. The release includes the SHA-256 checksum, source commit and signing report.
