package com.liskovsoft.appupdatechecker2.core;

import com.liskovsoft.appupdatechecker2.ReleaseNotes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * NEWTUBE(update-flow): the update manifest, parsed without touching Android APIs (so it can be
 * unit-tested). Format - see {@link AppVersionChecker}: a "package" object with the download links
 * ("downloadUrlList_&lt;abi&gt;", "downloadUrlList" or "downloadUrl") and, optionally, the size in
 * bytes of the file each list points to ("downloadSize_&lt;abi&gt;", "downloadSize"); then one
 * object per version name with its "versionCode" and "changelog" / "changelog_&lt;language&gt;".
 * Every top-level key other than "package" is read as a version, so new fields go inside "package".
 */
public final class UpdateManifest {
    private static final String PACKAGE = "package";
    public final JSONObject packageInfo;
    /** Every listed version, newest first. Never empty. */
    public final List<ReleaseNotes> releases;
    public final List<String> downloadUrls;
    /** Bytes of the file {@link #downloadUrls} point to, or -1 when the manifest doesn't say. */
    public final long downloadSize;
    /** The ABI whose list {@link #downloadUrls} came from, or null when it is the universal one. */
    public final String abi;
    /** The universal APK's links, to fall back to when the ABI's own fail; empty when already on them. */
    public final List<String> fallbackUrls;
    public final long fallbackSize;

    private UpdateManifest(JSONObject packageInfo, List<ReleaseNotes> releases, List<String> downloadUrls, long downloadSize,
                           String abi, List<String> fallbackUrls, long fallbackSize) {
        this.packageInfo = packageInfo;
        this.releases = Collections.unmodifiableList(releases);
        this.downloadUrls = Collections.unmodifiableList(downloadUrls);
        this.downloadSize = downloadSize;
        this.abi = abi;
        this.fallbackUrls = Collections.unmodifiableList(fallbackUrls);
        this.fallbackSize = fallbackSize > 0 ? fallbackSize : -1;
    }

    private static boolean is64Bit(String abi) {
        return "arm64-v8a".equals(abi) || "x86_64".equals(abi) || "mips64".equals(abi);
    }

    private static boolean is32BitArm(String abi) {
        return "armeabi-v7a".equals(abi) || "armeabi".equals(abi);
    }

    /**
     * @param abi the device's primary ABI (its own download list wins over the universal one)
     * @param language changelog language code; English when the manifest has no list in it
     */
    public static UpdateManifest parse(JSONObject jo, String abi, String language) throws JSONException {
        return parse(jo, abi == null ? Collections.<String>emptyList() : Collections.singletonList(abi), language);
    }

    /**
     * @param abis the device's ABIs, most preferred first (Build.SUPPORTED_ABIS): the first one with its own
     *             download list wins, then the universal list, then "downloadUrl". A device that runs
     *             64-bit code is never given a 32-bit ARM APK, even when it is the only one listed.
     */
    public static UpdateManifest parse(JSONObject jo, List<String> abis, String language) throws JSONException {
        JSONObject packageInfo = jo.getJSONObject(PACKAGE);
        List<ReleaseNotes> releases = new ArrayList<>();

        for (Iterator<String> keys = jo.keys(); keys.hasNext(); ) {
            String versionName = keys.next();
            if (PACKAGE.equals(versionName)) {
                continue;
            }

            JSONObject versionInfo = jo.getJSONObject(versionName);
            JSONArray changelog = versionInfo.optJSONArray("changelog_" + language);
            if (changelog == null) {
                changelog = versionInfo.optJSONArray("changelog");
            }

            releases.add(new ReleaseNotes(versionName, versionInfo.getInt("versionCode"), toStrings(changelog)));
        }

        if (releases.isEmpty()) {
            throw new JSONException("No versions in the update manifest");
        }

        Collections.sort(releases, (first, second) -> Integer.compare(second.versionCode, first.versionCode));

        boolean runs64Bit = false;
        for (String candidate : abis) {
            runs64Bit |= is64Bit(candidate);
        }

        String chosenAbi = null;
        for (String candidate : abis) {
            if (candidate == null || runs64Bit && is32BitArm(candidate)) {
                continue;
            }
            JSONArray list = packageInfo.optJSONArray("downloadUrlList_" + candidate);
            if (list != null && list.length() > 0) {
                chosenAbi = candidate;
                break;
            }
        }

        List<String> universalUrls;
        long universalSize = packageInfo.optLong("downloadSize", -1);
        if (packageInfo.has("downloadUrlList")) {
            universalUrls = toStrings(packageInfo.getJSONArray("downloadUrlList"));
        } else if (packageInfo.has("downloadUrl")) {
            universalUrls = Collections.singletonList(packageInfo.getString("downloadUrl"));
        } else {
            universalUrls = new ArrayList<>();
        }

        if (chosenAbi != null) {
            long size = packageInfo.optLong("downloadSize_" + chosenAbi, -1);
            return new UpdateManifest(packageInfo, releases, toStrings(packageInfo.getJSONArray("downloadUrlList_" + chosenAbi)),
                    size > 0 ? size : -1, chosenAbi, universalUrls, universalSize);
        }

        if (universalUrls.isEmpty()) {
            throw new JSONException("No download link in the update manifest");
        }

        return new UpdateManifest(packageInfo, releases, universalUrls, universalSize > 0 ? universalSize : -1, null,
                new ArrayList<String>(), -1);
    }

    public ReleaseNotes latest() {
        return releases.get(0);
    }

    /** The versions newer than {@code versionCode}, newest first. */
    public List<ReleaseNotes> newerThan(int versionCode) {
        List<ReleaseNotes> result = new ArrayList<>();

        for (ReleaseNotes release : releases) {
            if (release.versionCode > versionCode) {
                result.add(release);
            }
        }

        return result;
    }

    /** The entry for {@code versionCode}, or null when the manifest no longer lists it. */
    public ReleaseNotes find(int versionCode) {
        for (ReleaseNotes release : releases) {
            if (release.versionCode == versionCode) {
                return release;
            }
        }

        return null;
    }

    private static List<String> toStrings(JSONArray array) throws JSONException {
        List<String> result = new ArrayList<>();

        if (array == null) {
            return result;
        }

        for (int i = 0; i < array.length(); i++) {
            result.add(array.getString(i));
        }

        return result;
    }
}
