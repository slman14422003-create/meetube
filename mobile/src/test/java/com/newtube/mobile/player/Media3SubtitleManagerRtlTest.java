package com.newtube.mobile.player;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which caption lines get a right-to-left mark in front (see Media3SubtitleManager.addLine). */
public class Media3SubtitleManagerRtlTest {
    @Test
    public void arabicLineIsRtl() {
        assertTrue(Media3SubtitleManager.isMostlyRtl("\u0645\u0631\u062d\u0628\u0627 \u0628\u0643\u0645 \u0641\u064a \u0627\u0644\u0641\u064a\u062f\u064a\u0648"));
    }

    @Test
    public void arabicLineOpeningWithLatinWordOrNumberIsRtl() {
        assertTrue(Media3SubtitleManager.isMostlyRtl("2024 \u0623\u0635\u0628\u062d \u0627\u0644\u0639\u0627\u0645 \u0645\u062e\u062a\u0644\u0641\u0627"));
        assertTrue(Media3SubtitleManager.isMostlyRtl("Netflix \u0645\u0633\u0644\u0633\u0644 \u062c\u062f\u064a\u062f \u0627\u0644\u064a\u0648\u0645"));
    }

    @Test
    public void englishAndEmptyLinesAreNot() {
        assertFalse(Media3SubtitleManager.isMostlyRtl("Hello and welcome back"));
        assertFalse(Media3SubtitleManager.isMostlyRtl("12:30 - 45"));
        assertFalse(Media3SubtitleManager.isMostlyRtl(""));
    }

    @Test
    public void mostlyEnglishLineWithOneArabicWordIsNot() {
        assertFalse(Media3SubtitleManager.isMostlyRtl("This is the Arabic word \u0645\u0631\u062d\u0628\u0627 in a sentence"));
    }
}
