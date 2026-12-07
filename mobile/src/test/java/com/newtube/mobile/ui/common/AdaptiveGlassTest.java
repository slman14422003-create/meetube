package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AdaptiveGlassTest {
    @Test
    public void stepsDownOnlyAfterRepeatedJankyWindows() {
        assertFalse(AdaptiveGlass.shouldStepDown(60, 240, 0));
        assertTrue(AdaptiveGlass.shouldStepDown(60, 240, 1));
        assertFalse(AdaptiveGlass.shouldStepDown(10, 240, 1));
        assertFalse(AdaptiveGlass.shouldStepDown(0, 0, 1));
    }
}
