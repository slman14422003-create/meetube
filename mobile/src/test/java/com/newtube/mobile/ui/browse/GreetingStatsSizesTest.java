package com.newtube.mobile.ui.browse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GreetingStatsSizesTest {
    @Test
    public void sizesGrowWithTheCardAndStayClamped() {
        float[] narrow = GreetingOverlay.statsSizes(300, 2f);
        float[] wide = GreetingOverlay.statsSizes(2000, 2f);
        assertTrue(wide[1] >= narrow[1]);
        assertTrue(wide[2] >= narrow[2]);
        assertEquals(64 * 2f, wide[1], 0.01f);
        assertEquals(120 * 2f, wide[2], 0.01f);
        assertTrue(narrow[0] <= narrow[1]);
        assertTrue(narrow[2] >= 48 * 2f);
    }
}
