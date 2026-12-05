package com.cosyhome.tv;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KidsTest {

    private static int at(int h, int m) {
        return h * 60 + m;
    }

    @Test
    public void bedtimeAcrossMidnight() {
        int bed = at(21, 0);
        assertFalse(Kids.sleeping(bed, at(20, 59)));
        assertTrue(Kids.sleeping(bed, at(21, 0)));
        assertTrue(Kids.sleeping(bed, at(23, 59)));
        assertTrue(Kids.sleeping(bed, at(0, 30)));
        assertTrue(Kids.sleeping(bed, at(6, 59)));
        assertFalse(Kids.sleeping(bed, at(7, 0)));
        assertFalse(Kids.sleeping(bed, at(14, 0)));
    }

    @Test
    public void profileFiltersAndPin() {
        Context c = RuntimeEnvironment.getApplication();
        assertTrue(Kids.allows(c, "com.netflix.ninja"));          // off: everything
        Kids.turnOn(c, "1234");
        Kids.setApps(c, Collections.singleton("com.disney.disneyplus"));
        assertFalse(Kids.allows(c, "com.netflix.ninja"));
        assertTrue(Kids.allows(c, "com.disney.disneyplus"));
        assertTrue(Kids.pinMatches(c, "1234"));
        assertFalse(Kids.pinMatches(c, "4321"));
        assertFalse(Kids.sleeping(c, System.currentTimeMillis()));  // no bedtime set
        Kids.turnOff(c);
        assertTrue(Kids.allows(c, "com.netflix.ninja"));
    }
}
