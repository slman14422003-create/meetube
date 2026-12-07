package com.newtube.mobile.update;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** MEETUBE(update): checks a downloaded APK against the manifest's size and the release's SHA256SUMS.txt. */
final class UpdateVerifier {
    private static final int TIMEOUT_MS = 10_000;

    private UpdateVerifier() {
    }

    /** False only when the file is provably not the published one; an unreachable checksum list passes. */
    static boolean verify(@NonNull File apk, long expectedSize, @Nullable String sumsUrl) {
        if (!sizeMatches(apk.length(), expectedSize)) {
            return false;
        }
        if (sumsUrl == null) {
            return true;
        }
        String sums = fetch(sumsUrl);
        if (sums == null) {
            return true;
        }
        Set<String> published = hashes(sums);
        if (published.isEmpty()) {
            return true;
        }
        try {
            return published.contains(sha256(apk));
        } catch (IOException e) {
            return false;
        }
    }

    static boolean sizeMatches(long actual, long expected) {
        return expected <= 0 || actual == expected;
    }

    /** Every hash in a {@code sha256sum} listing ("hash  name" or "hash *name"), lower case. */
    static Set<String> hashes(@NonNull String sums) {
        Set<String> out = new HashSet<>();
        for (String line : sums.split("\\r?\\n")) {
            String trimmed = line.trim();
            int space = trimmed.indexOf(' ');
            if (space == 64 && trimmed.substring(0, 64).matches("[0-9a-fA-F]{64}")) {
                out.add(trimmed.substring(0, 64).toLowerCase(Locale.US));
            }
        }
        return out;
    }

    /** The checksum list that sits next to the manifest: same folder, SHA256SUMS.txt. */
    @Nullable
    static String sumsUrlFor(@Nullable String manifestUrl) {
        if (manifestUrl == null) {
            return null;
        }
        int slash = manifestUrl.lastIndexOf('/');
        return slash < 0 ? null : manifestUrl.substring(0, slash + 1) + "SHA256SUMS.txt";
    }

    static String sha256(@NonNull File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) {
                digest.update(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    @Nullable
    private static String fetch(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            if (connection.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = connection.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) > 0 && out.size() < 256 * 1024) {
                    out.write(buffer, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
