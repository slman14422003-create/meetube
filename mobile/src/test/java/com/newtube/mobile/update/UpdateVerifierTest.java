package com.newtube.mobile.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;

public class UpdateVerifierTest {
    private static final String ABC = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void sizeMustMatchWhenKnown() {
        assertTrue(UpdateVerifier.sizeMatches(10, 10));
        assertFalse(UpdateVerifier.sizeMatches(9, 10));
        assertTrue(UpdateVerifier.sizeMatches(9, -1));
        assertTrue(UpdateVerifier.sizeMatches(9, 0));
    }

    @Test
    public void sha256OfKnownBytes() throws Exception {
        File file = folder.newFile("a.apk");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        assertEquals(ABC, UpdateVerifier.sha256(file));
    }

    @Test
    public void hashesReadsBothSha256sumFormats() {
        String sums = ABC + "  MeeTube_1.0.0_arm64-v8a.apk\n"
                + ABC.toUpperCase() + " *MeeTube_1.0.0_universal.apk\n"
                + "not a hash line\n";
        Set<String> hashes = UpdateVerifier.hashes(sums);
        assertEquals(1, hashes.size());
        assertTrue(hashes.contains(ABC));
    }

    @Test
    public void sumsListSitsNextToTheManifest() {
        assertEquals("https://github.com/o/r/releases/latest/download/SHA256SUMS.txt",
                UpdateVerifier.sumsUrlFor("https://github.com/o/r/releases/latest/download/meetube.json"));
        assertNull(UpdateVerifier.sumsUrlFor(null));
    }

    @Test
    public void wrongSizeFailsBeforeAnyNetwork() throws Exception {
        File file = folder.newFile("b.apk");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        assertFalse(UpdateVerifier.verify(file, 99, null));
        assertTrue(UpdateVerifier.verify(file, 3, null));
    }
}
