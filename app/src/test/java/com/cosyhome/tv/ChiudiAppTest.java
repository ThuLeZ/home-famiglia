package com.cosyhome.tv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Chiudi le app" stops the family's apps, never the Home itself or the TV's own parts. */
public class ChiudiAppTest {
    private static final String SELF = "com.famiglia.home";

    @Test
    public void closesStreamingApps() {
        assertTrue(HomeActivity.isClosable("com.netflix.ninja", SELF));
        assertTrue(HomeActivity.isClosable("com.google.android.youtube.tv", SELF));
        assertTrue(HomeActivity.isClosable("casa.jarvis.tv", SELF));
    }

    @Test
    public void leavesTheHomeAndTheTvAlone() {
        assertFalse(HomeActivity.isClosable(SELF, SELF));
        assertFalse(HomeActivity.isClosable("org.droidtv.playtv", SELF));
        assertFalse(HomeActivity.isClosable("com.android.tv.settings", SELF));
        assertFalse(HomeActivity.isClosable("android", SELF));
    }
}
