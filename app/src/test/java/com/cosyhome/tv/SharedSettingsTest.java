package com.cosyhome.tv;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** How two TVs agree on the house's settings through impostazioni.json. One context plays both, in turn. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SharedSettingsTest {

    private Context ctx;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        forget();
    }

    /** Wipes this "TV": as if the next call came from a different one. */
    private void forget() {
        for (String p : new String[]{"shared", "home", "place", "terrain", "dream", "weather", "weather_choices"}) {
            ctx.getSharedPreferences(p, Context.MODE_PRIVATE).edit().clear().commit();
        }
        SharedSettings.appliedChanges = false;
    }

    @Test
    public void untouchedTvsPublishNothingAndTakeNothingWeak() {
        assertNull(SharedSettings.reconcile(ctx, null, "Salotto"));
        assertFalse(SharedSettings.pending(ctx));
    }

    @Test
    public void aChangeTravelsToTheOtherTv() throws Exception {
        // Salotto: new favourites, a place, the sea.
        ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("dock", "a,b,c").commit();
        Place.save(ctx, new Place("Salerno", 40.68, 14.77));
        Terrain.choose(ctx, "SEA");
        Weather.setFahrenheit(ctx, true);
        Weather.setSnowThreshold(ctx, 2);
        SharedSettings.touched(ctx);
        assertTrue(SharedSettings.pending(ctx));
        String file = SharedSettings.reconcile(ctx, null, "Salotto");
        assertNotNull(file);
        assertFalse(SharedSettings.pending(ctx));
        // Its own file back from the NAS: nothing to do.
        assertNull(SharedSettings.reconcile(ctx, file, "Salotto"));
        assertFalse(SharedSettings.appliedChanges);

        // Camera, never configured, finds it and takes it.
        forget();
        assertNull(SharedSettings.reconcile(ctx, file, "Camera"));
        assertTrue(SharedSettings.appliedChanges);
        assertEquals("a,b,c", ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getString("dock", ""));
        assertEquals("Salerno", Place.current(ctx).name);
        assertEquals("SEA", Terrain.choice(ctx));
        assertTrue(Weather.fahrenheit(ctx));
        assertEquals(2, Weather.snowThreshold(ctx), 0.01);
        // Taken once only.
        SharedSettings.appliedChanges = false;
        assertNull(SharedSettings.reconcile(ctx, file, "Camera"));
        assertFalse(SharedSettings.appliedChanges);
    }

    @Test
    public void theNewestChangeWins() throws Exception {
        SharedSettings.touched(ctx);
        String older = SharedSettings.reconcile(ctx, null, "Salotto");
        Thread.sleep(5);
        ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("rows", "favorites,recent").commit();
        SharedSettings.touched(ctx);
        // A newer change here beats the older file on the NAS: it is published, not overwritten.
        String newer = SharedSettings.reconcile(ctx, older, "Salotto");
        assertNotNull(newer);
        assertFalse(SharedSettings.appliedChanges);
        assertEquals("favorites,recent", ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getString("rows", ""));
    }

    @Test
    public void offMeansNeither() {
        SharedSettings.setOn(ctx, false);
        SharedSettings.touched(ctx);
        assertNull(SharedSettings.reconcile(ctx, null, "Salotto"));
        assertFalse(SharedSettings.pending(ctx));
    }
}
