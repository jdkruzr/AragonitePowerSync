package dev.aragonite.powersync.client;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Native reads as the product UID. Optional private storage test uses isolated fixtures. */
public class NativeReadCompatibilityTest extends Instrumentation {
    private boolean enrollmentDiagnostic, stateFixture;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        enrollmentDiagnostic = arguments != null && "true".equals(arguments.getString("enrollmentDiagnostic"));
        stateFixture = arguments != null && "true".equals(arguments.getString("stateFixture"));
        start();
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (stateFixture) {
                testStateFixture();
                result.putString("stream", "Private state size boundaries and encrypted round trip passed\n");
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (enrollmentDiagnostic) {
                result.putString("stream", enrollmentDiagnostic());
                finish(Activity.RESULT_OK, result);
                return;
            }
            testNativeReads();
            testNativeServiceDescriptor();
            result.putString("stream", "Native reads and service descriptor: 2 checks passed\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            // Avoid dumping provider replies or account values into host logs.
            result.putString("stream", "Native compatibility check failed: " + failure.getClass().getSimpleName() + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }
    // Only synthetic data in a new cache directory. Never replace the real baseline.
    private void testStateFixture() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory(getTargetContext().getCacheDir().toPath(), "fixture").toFile();
        PrivateState store = new PrivateState(new android.content.ContextWrapper(getTargetContext()) {
            @Override public Context getApplicationContext() { return this; }
            @Override public java.io.File getFilesDir() { return dir; }
        });
        try {
            org.json.JSONObject row = new org.json.JSONObject().put("data", "");
            int count = 8 * 1024 * 1024 - row.toString().length();
            String payload = new String(new char[count]).replace('\0', 'x');
            store.write("baseline", row.put("data", payload));
            for (String name : new String[]{"baseline", "profile"}) {
                try {
                    store.write(name, row.put("data", name.equals("baseline") ? payload + "x" : payload));
                    throw new AssertionError("Oversize write accepted");
                } catch (UserError expected) {
                    if (expected.message != R.string.error_saved_state_too_large) throw expected;
                }
            }
            if (!payload.equals(store.read("baseline").getString("data"))) throw new AssertionError();
        } finally {
            store.delete("baseline");
            store.delete("profile");
            if (!dir.delete()) throw new AssertionError();
        }
    }

    /** Read only; emit aggregate facts, never saved credentials or provider rows. */
    private String enrollmentDiagnostic() throws Exception {
        TransitionController controller = new TransitionController(getTargetContext());
        org.json.JSONObject status = controller.status();
        org.json.JSONObject baseline = controller.state.read("baseline");
        org.json.JSONObject journal = controller.state.read("transition");
        StringBuilder report = new StringBuilder();
        for (String key : new String[]{"phase", "hasBaseline", "available", "accountLoggedIn", "identityMatches", "configurationMatches", "allFilesAccess", "flags"})
            report.append(key).append('=').append(status.opt(key)).append('\n');
        if (journal != null) report.append("transitionUpdatedAt=").append(journal.optLong("updatedAt")).append('\n');
        org.json.JSONObject installed = controller.state.read("installed-cluster");
        org.json.JSONObject profile = controller.state.read("profile");
        if (installed != null && profile != null) {
            String id = profile.getJSONObject("cluster").getString("clusterId");
            org.json.JSONObject actual = controller.nativeIO.read(NativeBridge.CLUSTER).getJSONObject("clusterMap").optJSONObject(id);
            if (actual != null) report.append("installedEntryDifferencePaths=").append(differencePaths(installed, actual, "")).append('\n');
        }
        if (baseline == null) return report.toString();
        report.append("notebookFingerprintMatches=").append(baseline.getString("fingerprint").equals(controller.nativeIO.fingerprint())).append('\n');
        org.json.JSONArray before = baseline.getJSONArray("catalog"), now = controller.nativeIO.catalog();
        report.append("currentCatalogBytes=").append(now.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length).append('\n');
        java.util.Set<String> present = new java.util.HashSet<>();
        for (int i = 0; i < now.length(); i++) present.add(now.getJSONObject(i).getString("uuid"));
        report.append("baselineCatalogDigest=").append(NativeBridge.hex(java.security.MessageDigest.getInstance("SHA-256").digest(NativeBridge.canonical(before).getBytes(java.nio.charset.StandardCharsets.UTF_8)))).append('\n');
        java.util.Map<Long, String> currentIds = new java.util.HashMap<>();
        for (int i = 0; i < now.length(); i++) currentIds.put(now.getJSONObject(i).getLong("id"), now.getJSONObject(i).getString("uuid"));
        int missing = 0, missingFile = 0, emptyPath = 0, cloudReferences = 0, fallbackFiles = 0, conflicts = 0;
        java.util.Map<Integer, Integer> sources = new java.util.TreeMap<>();
        for (int i = 0; i < before.length(); i++) {
            org.json.JSONObject row = before.getJSONObject(i);
            if (present.contains(row.getString("uuid"))) continue;
            missing++;
            if (currentIds.containsKey(row.getLong("id"))) conflicts++;
            if (!row.optString("cloudId").isEmpty() || !row.optString("uniqueCloudId").isEmpty()) cloudReferences++;
            if (new java.io.File(row.optString("nocasePath")).isFile()) fallbackFiles++;
            int source = row.optInt("fetchSource");
            sources.put(source, sources.getOrDefault(source, 0) + 1);
            String path = row.optString("nativeAbsolutePath", "");
            boolean exists = new java.io.File(path).isFile();
            if (!exists) missingFile++;
            if (path.isEmpty()) emptyPath++;

        }
        report.append("baselineBooks=").append(before.length()).append("; currentBooks=").append(now.length())
            .append("; missingRows=").append(missing).append("; missingFiles=").append(missingFile)
            .append("; emptyPaths=").append(emptyPath).append("; occupiedMissingIds=").append(conflicts).append('\n');
        report.append("missingRowsWithCloudReferences=").append(cloudReferences)
            .append("; existingFallbackPaths=").append(fallbackFiles)
            .append("; fetchSourceCounts=").append(sources).append('\n');
        return report.toString();
    }

    /** Differences contain schema paths only, never configuration values. */
    private static java.util.List<String> differencePaths(org.json.JSONObject expected, org.json.JSONObject actual, String prefix) throws Exception {
        java.util.Set<String> keys = new java.util.TreeSet<>();
        expected.keys().forEachRemaining(keys::add); actual.keys().forEachRemaining(keys::add);
        java.util.List<String> paths = new java.util.ArrayList<>();
        for (String key : keys) {
            Object a = expected.opt(key), b = actual.opt(key);
            String path = prefix + key;
            if (a instanceof org.json.JSONObject && b instanceof org.json.JSONObject)
                paths.addAll(differencePaths((org.json.JSONObject)a, (org.json.JSONObject)b, path + "."));
            else if (!NativeBridge.canonical(a).equals(NativeBridge.canonical(b))) paths.add(path);
        }
        return paths;
    }

    private static void assertTrue(boolean value) { if (!value) throw new AssertionError(); }
    private static void assertNotNull(Object value) { assertTrue(value != null); }
    private static void assertEquals(Object expected, Object actual) { assertTrue(expected.equals(actual)); }

    public void testNativeReads() throws Exception {
        Context context = getTargetContext();
        NativeBridge bridge = new NativeBridge(context);
        bridge.requireKsyncAvailable();
        assertNotNull(bridge.read(NativeBridge.CLUSTER).getJSONObject("clusterMap"));
        assertNotNull(bridge.read(NativeBridge.SYSTEM).getJSONObject("configMap"));
        assertTrue(bridge.flags().has("notes"));
        assertTrue(bridge.account().has("loggedIn"));
        assertEquals(64, bridge.fingerprint().length());
        assertNotNull(bridge.catalog());
        assertNotNull(new NativeAccountBackup(bridge).capture(bridge.account().optString("uid")));
        assertTrue(new TransitionController(context).status().getBoolean("available"));
    }

    public void testNativeServiceDescriptor() throws Exception {
        Context context = getTargetContext();
        CompletableFuture<IBinder> binder = new CompletableFuture<>();
        ServiceConnection connection = new ServiceConnection() {
            public void onServiceConnected(ComponentName name, IBinder service) { binder.complete(service); }
            public void onServiceDisconnected(ComponentName name) {}
            public void onNullBinding(ComponentName name) { binder.completeExceptionally(new IllegalStateException("Null native binding")); }
        };
        boolean bound = context.bindService(new Intent().setComponent(new ComponentName(
            "com.onyx.android.ksync", "com.onyx.android.ksync.service.KSyncService")), connection, Context.BIND_AUTO_CREATE);
        assertTrue(bound);
        try { assertEquals(NativeBridge.SERVICE, binder.get(15, TimeUnit.SECONDS).getInterfaceDescriptor()); }
        finally { context.unbindService(connection); }
    }
}
