package com.newtube.mobile.update;

import android.content.Context;

import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Each APK build has its own update channel (a release tagged channel-ABI holding its meetube.json),
 * picked by what is inside the installed APK, not by what the phone could run: a 32-bit build on a
 * 64-bit phone stays on the 32-bit channel.
 */
final class UpdateChannel {
    private UpdateChannel() {
    }

    static String of(Context context) {
        Set<String> abis = new HashSet<>();
        try (ZipFile apk = new ZipFile(context.getApplicationInfo().sourceDir)) {
            Enumeration<? extends ZipEntry> entries = apk.entries();
            while (entries.hasMoreElements()) {
                String[] parts = entries.nextElement().getName().split("/");
                if (parts.length == 3 && "lib".equals(parts[0])) {
                    abis.add(parts[1]);
                }
            }
        } catch (Exception ignored) {
            // Unreadable APK: the universal channel works on every phone.
        }
        return abis.size() == 1 ? abis.iterator().next() : "universal";
    }

    /** ".../releases/latest/download/meetube.json" -> ".../releases/download/channel-ABI/meetube.json". */
    static String[] urls(Context context, String[] base) {
        String latest = "/releases/latest/download/";
        for (String url : base) {
            if (url.contains(latest)) {
                return new String[] {url.replace(latest, "/releases/download/channel-" + of(context) + "/")};
            }
        }
        return base;
    }
}
