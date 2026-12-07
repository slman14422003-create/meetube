package com.liskovsoft.appupdatechecker2.core;

import com.liskovsoft.appupdatechecker2.ReleaseNotes;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * NEWTUBE(update-flow): the update screen shows each version's notes on their own, in the user's
 * language, and the download size when the manifest carries it. The manifest below is the shape
 * tools/update_manifest.py writes (keys in no particular order, as JSONObject iterates them).
 */
public class UpdateManifestTest {
    private static final String MANIFEST = "{"
            + "\"1.10.3\": {\"versionCode\": 11003, \"changelog\": [\"Dislike counts are now opt-in.\"],"
            + "  \"changelog_es\": [\"El contador de «no me gusta» ahora es opcional.\"]},"
            + "\"package\": {"
            + "  \"downloadUrlList_arm64-v8a\": [\"https://example.org/NewTube_1.10.5_arm64-v8a.apk\"],"
            + "  \"downloadSize_arm64-v8a\": 41234567,"
            + "  \"downloadUrlList\": [\"https://example.org/NewTube_1.10.5_universal.apk\"],"
            + "  \"downloadSize\": 68860517},"
            + "\"1.10.5\": {\"versionCode\": 11005, \"changelog\": [\"Updates show their progress.\", \"What's new after updating.\"]},"
            + "\"1.10.4\": {\"versionCode\": 11004, \"changelog\": [\"Text follows your phone's font size.\"],"
            + "  \"changelog_es\": [\"El texto sigue el tamaño de letra del móvil.\"]}"
            + "}";

    private static UpdateManifest parse(String abi, String language) throws JSONException {
        return UpdateManifest.parse(new JSONObject(MANIFEST), abi, language);
    }

    @Test
    public void releasesAreNewestFirst() throws JSONException {
        UpdateManifest manifest = parse("arm64-v8a", "en");

        assertEquals(Arrays.asList(11005, 11004, 11003), codes(manifest.releases));
        assertEquals("1.10.5", manifest.latest().versionName);
    }

    @Test
    public void newerThanTheInstalledVersionOnly() throws JSONException {
        UpdateManifest manifest = parse("arm64-v8a", "en");

        assertEquals(Arrays.asList(11005, 11004), codes(manifest.newerThan(11003)));
        assertEquals(Collections.emptyList(), codes(manifest.newerThan(11005)));
        assertEquals("1.10.3", manifest.find(11003).versionName);
        assertNull(manifest.find(11002)); // no longer listed
    }

    @Test
    public void notesInTheUsersLanguageElseEnglish() throws JSONException {
        UpdateManifest manifest = parse("arm64-v8a", "es");

        assertEquals(Collections.singletonList("El texto sigue el tamaño de letra del móvil."), manifest.find(11004).lines);
        // 1.10.5 has no Spanish list
        assertEquals(Arrays.asList("Updates show their progress.", "What's new after updating."), manifest.find(11005).lines);
    }

    @Test
    public void abiListAndItsSize() throws JSONException {
        UpdateManifest manifest = parse("arm64-v8a", "en");

        assertEquals(Collections.singletonList("https://example.org/NewTube_1.10.5_arm64-v8a.apk"), manifest.downloadUrls);
        assertEquals(41234567L, manifest.downloadSize);
    }

    @Test
    public void otherAbisTakeTheUniversalApk() throws JSONException {
        UpdateManifest manifest = parse("x86_64", "en");

        assertEquals(Collections.singletonList("https://example.org/NewTube_1.10.5_universal.apk"), manifest.downloadUrls);
        assertEquals(68860517L, manifest.downloadSize);
    }

    @Test
    public void sizeIsUnknownInOlderManifests() throws JSONException {
        JSONObject jo = new JSONObject("{\"package\": {\"downloadUrlList\": [\"https://example.org/a.apk\"]},"
                + "\"1.10.4\": {\"versionCode\": 11004, \"changelog\": [\"Check for updates works.\"]}}");

        UpdateManifest manifest = UpdateManifest.parse(jo, "arm64-v8a", "en");

        assertEquals(-1L, manifest.downloadSize);
        assertTrue(manifest.newerThan(11003).size() == 1);
    }

    @Test(expected = JSONException.class)
    public void aManifestWithoutVersionsIsAnError() throws JSONException {
        UpdateManifest.parse(new JSONObject("{\"package\": {\"downloadUrl\": \"https://example.org/a.apk\"}}"), "arm64-v8a", "en");
    }

    private static final String MULTI = "{\"package\": {"
            + "\"downloadUrlList_arm64-v8a\": [\"https://example.org/a64.apk\"], \"downloadSize_arm64-v8a\": 40,"
            + "\"downloadUrlList_armeabi-v7a\": [\"https://example.org/a32.apk\"], \"downloadSize_armeabi-v7a\": 30,"
            + "\"downloadUrlList\": [\"https://example.org/universal.apk\"], \"downloadSize\": 70},"
            + "\"1.0.0\": {\"versionCode\": 1, \"changelog\": [\"x\"]}}";

    private static UpdateManifest multi(String... abis) throws JSONException {
        return UpdateManifest.parse(new JSONObject(MULTI), Arrays.asList(abis), "en");
    }

    @Test
    public void firstSupportedAbiWithAListWins() throws JSONException {
        assertEquals("arm64-v8a", multi("arm64-v8a", "armeabi-v7a", "armeabi").abi);
        assertEquals("armeabi-v7a", multi("armeabi-v7a", "armeabi").abi);
        assertEquals(30L, multi("armeabi-v7a", "armeabi").downloadSize);
    }

    @Test
    public void x86_64WalksOnToArm64() throws JSONException {
        UpdateManifest manifest = multi("x86_64", "arm64-v8a", "armeabi-v7a");

        assertEquals("arm64-v8a", manifest.abi);
        assertEquals(Collections.singletonList("https://example.org/a64.apk"), manifest.downloadUrls);
        assertEquals(40L, manifest.downloadSize);
    }

    @Test
    public void aDeviceWith64BitNeverGetsArmeabiV7a() throws JSONException {
        JSONObject jo = new JSONObject(MULTI);
        jo.getJSONObject("package").remove("downloadUrlList_arm64-v8a");

        UpdateManifest manifest = UpdateManifest.parse(jo, Arrays.asList("arm64-v8a", "armeabi-v7a"), "en");

        assertNull(manifest.abi);
        assertEquals(Collections.singletonList("https://example.org/universal.apk"), manifest.downloadUrls);
        assertEquals(70L, manifest.downloadSize);
    }

    @Test
    public void unknownAbisFallBackToUniversalThenDownloadUrl() throws JSONException {
        assertEquals(Collections.singletonList("https://example.org/universal.apk"), multi("riscv64").downloadUrls);

        JSONObject jo = new JSONObject("{\"package\": {\"downloadUrl\": \"https://example.org/one.apk\"},"
                + "\"1.0.0\": {\"versionCode\": 1, \"changelog\": [\"x\"]}}");
        assertEquals(Collections.singletonList("https://example.org/one.apk"),
                UpdateManifest.parse(jo, Arrays.asList("arm64-v8a"), "en").downloadUrls);
    }

    @Test
    public void abiChoiceKeepsTheUniversalApkAsFallback() throws JSONException {
        UpdateManifest manifest = multi("arm64-v8a");

        assertEquals(Collections.singletonList("https://example.org/universal.apk"), manifest.fallbackUrls);
        assertEquals(70L, manifest.fallbackSize);
        assertTrue(multi("riscv64").fallbackUrls.isEmpty());
    }

    private static List<Integer> codes(List<ReleaseNotes> releases) {
        Integer[] codes = new Integer[releases.size()];

        for (int i = 0; i < codes.length; i++) {
            codes[i] = releases.get(i).versionCode;
        }

        return Arrays.asList(codes);
    }
}
