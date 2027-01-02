package com.cosyhome.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.media.tv.TvView;
import android.util.Log;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ChangedPackages;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Cosy Home: a clock over a valley that follows the sun, a dock of six apps, and on Down a
 * frosted panel with every app and the TV's inputs.
 */
public class HomeActivity extends Activity implements SceneView.Listener {

    private static final long MINUTE_MS = 60_000L;
    private static final int GRID_COLUMNS = 6;
    /** Tiles on the clock screen rest a touch translucent, so the focused one stands out. */
    private static final float DOCK_REST_ALPHA = 0.88f;
    /** OLED care: the clock layer moves through these dp offsets, one step a minute. */
    private static final int[][] SHIFT_DP = {{0, 0}, {3, 2}, {5, -1}, {2, -4}, {-2, -3}, {-4, 1}, {-1, 4}};

    private SeasonFrame frame;
    private LinearLayout pagine;
    private SceneView scene;
    private View homeLayer, appsLayer;
    private TextView clock, date, weather, headerTime, focusedName, sunrise, sunset;
    private View sunCard;
    private LinearLayout dock, inputs;
    private GridLayout grid;
    private GlassPanel appsPanel, inputsPanel;

    private List<String> dockApps, pinnedApps;
    private Set<String> hiddenApps;
    private String liveTvPkg, usbPkg, ambilightAction, place;
    private double lat, lon;
    private boolean located;
    private boolean fahrenheit;
    private float density;

    private boolean appsOpen;
    /** The package sequence the tiles were built at, or -1 before the first build. */
    private int packageSequence = -1;
    private boolean resumed;
    /** The rows need rebuilding at the next resume: something arrived while an app was in front. */
    private boolean rowsStale;
    /** Survives the activity being recreated while an app is open; resets only with the process. */
    private static int lastGrid = 0;
    /** Preview a phase from adb: `am start -n com.famiglia.home/com.cosyhome.tv.HomeActivity --es phase day` ("auto" clears it). */
    private static SceneView.Phase forcedPhase;
    private int shiftStep;
    /** Preview from adb: --es season christmas --es fx snow ("auto" clears either). */
    private static Season forcedSeason;
    private static Season.Fx forcedFx;
    /** Preview a landscape from adb: --es land sea ("auto" goes back to the one found for the place). */
    private static Land.Kind forcedLand;
    private double snowAtOrBelow = 0;
    private int channelCount = 6;
    private final Map<String, String> inputNames = new HashMap<>();
    private final List<View> gridTiles = new ArrayList<>();
    private static List<Channels.Channel> channels = Collections.emptyList();
    private static final String TAG = "FamigliaHome";
    private static final String ROW_FAVORITES = "favorites", ROW_CHANNELS = "channels", ROW_DEVICES = "devices", ROW_RECENT = "recent", ROW_HOME = "home";
    private static List<WatchNext.Item> recent = Collections.emptyList();
    /** Apps watched lately that publish no titles, shown after the titles in the same row. */
    private static List<String> recentApps = Collections.emptyList();
    private static String recentKey = "";
    private SharedPreferences prefs;
    private List<String> rows;
    private List<Apps.App> allApps = Collections.emptyList();
    private final List<List<View>> rowTiles = new ArrayList<>();
    /** Each row's label, the top of the row when scrolling a row at a time. */
    private final List<View> rowLabels = new ArrayList<>();
    private RoomyScrollView dockScroll;
    private static int lastRow = 0, lastCol = 0;
    private FrameLayout previewBox;
    private TvView previewView;
    private TextView previewLabel;
    private final List<View> actionChips = new ArrayList<>();
    /** Each row's tile height, as in the design: posters, app tiles, channel pills, HDMI chips, Casa cards. */
    private static final int RECENT_TILE_DP = 98, APP_TILE_DP = RECENT_TILE_DP, CHANNEL_TILE_DP = 34, DEVICE_TILE_DP = 36,
            CASA_TILE_DP = 96;
    /** A row's label and the gaps around its tiles. */
    private static final int ROW_EXTRA_DP = 34;
    /**
     * At most this much of the 540 dp screen holds rows: from just under the date cards to just above
     * the frame. Two rows show in full, the others scroll into view.
     */
    private static final int MAX_ROWS_WINDOW_DP = 320;
    private static final int[] DEVICE_ICONS = {R.drawable.ic_dev_console, R.drawable.ic_dev_decoder,
            R.drawable.ic_dev_soundbar, R.drawable.ic_dev_disc, R.drawable.ic_dev_pc, R.drawable.ic_dev_stick,
            R.drawable.ic_dev_hdmi};
    private static final int[] DEVICE_ICON_NAMES = {R.string.icon_console, R.string.icon_decoder,
            R.string.icon_soundbar, R.string.icon_disc, R.string.icon_pc, R.string.icon_stick, R.string.icon_hdmi};
    private final Runnable[] pendingPreview = new Runnable[1];

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable minuteTick = new Runnable() {
        @Override
        public void run() {
            tick();
            shiftClockLayer();
            // Land just after the next minute boundary so the clock never shows the old minute.
            long now = System.currentTimeMillis();
            handler.postDelayed(this, MINUTE_MS - now % MINUTE_MS + 200);
        }
    };
    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            Weather.fetch(HomeActivity.this, lat, lon, fahrenheit, text -> showWeather(text));
            handler.postDelayed(this, Weather.REFRESH_MS);
        }
    };
    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Updates send REMOVED then ADDED; wait for the new APK instead of dropping the tile.
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            // Behind an app, leave it to onResume, which asks PackageManager what changed.
            if (!resumed) return;
            loadApps();
            restoreFocus();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        density = getResources().getDisplayMetrics().density;

        // Built from cosy.defaults.properties and cosy.properties, see app/build.gradle.
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        dockApps = list(R.string.dock);
        String savedDock = prefs.getString("dock", null);
        if (savedDock != null) dockApps = split(savedDock);
        rows = split(prefs.getString("rows", ROW_RECENT + "," + ROW_FAVORITES + "," + ROW_CHANNELS + "," + ROW_DEVICES));
        // Once, for a TV set up before this order became the standard one.
        if (!prefs.getBoolean("rows_v3", false)) {
            rows = split(ROW_RECENT + "," + ROW_FAVORITES + "," + ROW_CHANNELS + "," + ROW_DEVICES);
            prefs.edit().putBoolean("rows_v3", true).putString("rows", String.join(",", rows)).apply();
        }
        // Once, when the Casa row arrived: it goes in second, under what you were watching.
        if (!prefs.getBoolean("rows_v4", false)) {
            if (!rows.contains(ROW_HOME)) rows.add(Math.min(1, rows.size()), ROW_HOME);
            prefs.edit().putBoolean("rows_v4", true).putString("rows", String.join(",", rows)).apply();
        }
        pinnedApps = list(R.string.pinned);
        hiddenApps = new HashSet<>(list(R.string.hidden));
        liveTvPkg = getString(R.string.live_tv_package);
        usbPkg = getString(R.string.usb_package);
        ambilightAction = getString(R.string.ambilight_action);
        fahrenheit = Weather.fahrenheit(this);
        snowAtOrBelow = Weather.snowThreshold(this);
        loadPlace();

        try {
            channelCount = Integer.parseInt(getString(R.string.channels_count));
        } catch (NumberFormatException ignored) {
        }
        for (String pair : list(R.string.input_names)) {
            int eq = pair.indexOf('=');
            if (eq > 0) inputNames.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }

        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("input_")) inputNames.put(key.substring(6), prefs.getString(key, ""));
        }

        scene = findViewById(R.id.scene);
        // The feast-day frame, over the landscape and its scrim, under the clock and the rows.
        frame = new SeasonFrame(this, null);
        frame.setVisibility(View.GONE);
        ((android.view.ViewGroup) findViewById(R.id.root)).addView(frame, 2,
                new android.widget.FrameLayout.LayoutParams(-1, -1));
        previewBox = findViewById(R.id.previewBox);
        // Rounded like the tiles, with a faint edge.
        final float previewRadius = dp(14);
        previewBox.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), previewRadius);
            }
        });
        previewBox.setClipToOutline(true);
        previewLabel = findViewById(R.id.previewLabel);
        findViewById(R.id.customize).setOnClickListener(v -> openCustomize());
        findViewById(R.id.customize).setOnKeyListener((v, keyCode, e) ->
                e.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP);
        homeLayer = findViewById(R.id.homeLayer);
        // Il menu delle pagine in cima: Casa, TriCore e le telecamere vivono dentro la Home.
        pagine = Pagine.barra(this, Pagine.HOME, this::focusRows);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        plp.topMargin = dp(40);   // sotto la cornice delle feste
        ((FrameLayout) homeLayer).addView(pagine, plp);
        appsLayer = findViewById(R.id.appsLayer);
        clock = findViewById(R.id.clock);
        date = findViewById(R.id.date);
        weather = findViewById(R.id.weather);
        ((OutlinedTextView) clock).setOutline(0xFFFFFFFF, 0.04f);
        sunCard = findViewById(R.id.sunCard);
        sunrise = findViewById(R.id.sunrise);
        sunset = findViewById(R.id.sunset);
        // Date and weather sit on a small dark glass card under the clock: plain light letters.
        ((OutlinedTextView) date).setOutline(0, 0);
        ((OutlinedTextView) weather).setOutline(0, 0);
        headerTime = findViewById(R.id.headerTime);
        focusedName = findViewById(R.id.focusedName);
        dock = findViewById(R.id.dock);
        dockScroll = findViewById(R.id.dockScroll);
        dockScroll.setRowSnapping(true);
        inputs = findViewById(R.id.inputs);
        grid = findViewById(R.id.appsGrid);
        appsPanel = findViewById(R.id.appsPanel);
        inputsPanel = findViewById(R.id.inputsPanel);
        scene.setListener(this);
        // The Home has no landscape: the season's own background, its effects and the weather.
        // The screensaver keeps the landscape.
        scene.setPlain(true);

        findViewById(R.id.back).setOnClickListener(v -> closeApps());
        View ambilight = findViewById(R.id.ambilight);
        if (ambilightAction.isEmpty()
                || getPackageManager().resolveActivity(new Intent(ambilightAction), 0) == null) {
            ambilight.setVisibility(View.GONE);
        }
        ambilight.setOnClickListener(v -> open(new Intent(ambilightAction)));
        findViewById(R.id.settings).setOnClickListener(v -> withPin(() -> open(new Intent(Settings.ACTION_SETTINGS))));
        // The header row is the top of the screen: Up goes nowhere rather than wrapping around.
        View.OnKeyListener topRow = (v, keyCode, e) ->
                e.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP;
        findViewById(R.id.back).setOnKeyListener(topRow);
        findViewById(R.id.ambilight).setOnKeyListener(topRow);
        findViewById(R.id.settings).setOnKeyListener(topRow);

        showWeatherLine(weatherLine(Weather.cached(this, fahrenheit)));
        readPhaseOverride(getIntent());
        applyLand();

        Thread channelLoad = new Thread(() -> {
            List<Channels.Channel> found = Channels.first(getApplicationContext(), channelCount);
            handler.post(() -> {
                if (found.isEmpty()) return;
                channels = found;
                if (resumed) {
                    buildRows();
                    restoreFocus();
                } else {
                    rowsStale = true;   // behind an app: onResume adds the row
                }
            });
        }, "home-channels");
        channelLoad.start();

        // Registered once rather than in onResume: there the call waits about 50 ms for the
        // ActivityManager lock, which the system holds while it switches activities.
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(packageReceiver, filter);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(packageReceiver);
    }

    private static void readPhaseOverride(Intent intent) {
        if (intent == null) return;
        String se = intent.getStringExtra("season"), f = intent.getStringExtra("fx");
        if (se != null) {
            try {
                forcedSeason = Season.valueOf(se.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                forcedSeason = null;
            }
        }
        if (f != null) {
            try {
                forcedFx = Season.Fx.valueOf(f.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                forcedFx = null;
            }
        }
        String l = intent.getStringExtra("land");
        if (l != null) {
            try {
                forcedLand = Land.Kind.valueOf(l.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                forcedLand = null;
            }
        }
        String p = intent.getStringExtra("phase");
        if (p == null) return;
        try {
            forcedPhase = SceneView.Phase.valueOf(p.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            forcedPhase = null;   // "auto" or anything else: follow the sun again
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        // Between two resumes the package list almost never changes, so keep the tiles unless
        // PackageManager reports a change. It returns null when nothing changed.
        if (packageSequence < 0 || getPackageManager().getChangedPackages(packageSequence) != null) {
            loadApps();
        } else if (rowsStale) {
            buildRows();
        }
        buildInputs();
        refreshRecent();
        if (Updater.due(this)) checkForUpdate(false);
        minuteTick.run();
        if (located) handler.postDelayed(weatherTick, Weather.untilStale(this, fahrenheit));
        scene.setRunning(true);
        frame.setRunning(true);
        restoreFocus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(minuteTick);
        handler.removeCallbacks(weatherTick);
        stopPreview();
        scene.setRunning(false);
        frame.setRunning(false);
    }

    /** Out of sight behind an app: give the scene's 8 MB back while Netflix and friends need it. */
    @Override
    protected void onStop() {
        super.onStop();
        scene.release();
    }

    /** Home pressed while already home: back to the clock with the first dock app focused. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        readPhaseOverride(intent);
        applyLand();
        tick();
        if (intent == null || !intent.hasCategory(Intent.CATEGORY_HOME)) return;
        lastRow = 0;
        lastCol = 0;
        if (appsOpen) closeApps();
        else focusRows();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openCustomize();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (appsOpen) closeApps();
        // On the clock screen Back goes nowhere: this is home.
    }

    // ---- scene, clock and weather -----------------------------------------------------------------

    @Override
    public void onSceneChanged() {
        SceneView.Phase p = scene.phase();
        int glassTint = p == SceneView.Phase.DAWN ? 0x571E1A3C
                : p == SceneView.Phase.DAY ? 0x6B0E222E
                : p == SceneView.Phase.DUSK ? 0x5C1E1028 : 0x6B0A0E1E;
        GlassPanel.setSource(scene.blurred(), glassTint);
        appsPanel.invalidate();
        inputsPanel.invalidate();
        // Black letters edged in white: they read on any sky, drawn or photographed, day or night.
        clock.setTextColor(0xFF000000);
        date.setTextColor(0xFFFFFFFF);
        weather.setTextColor(0xFFECE0D7);
    }

    private void tick() {
        Date now = new Date();
        Locale locale = Locale.getDefault();
        String hm = new SimpleDateFormat(DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm", locale).format(now);
        clock.setText(hm);
        headerTime.setText(hm);
        date.setText(new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(now));
        showSun(now.getTime());
        // Bedtime begins or ends: the rows come or go.
        if (Kids.sleeping(this, now.getTime()) != sleepingShown && resumed) {
            buildRows();
            restoreFocus();
        }
        Season season = forcedSeason != null ? forcedSeason : Season.at(now.getTime());
        frame.setSeason(season);
        scene.update(forcedPhase != null ? forcedPhase : phaseAt(now.getTime()), season,
                forcedFx != null ? forcedFx : Weather.fx(this, snowAtOrBelow));
    }

    /** Sunrise and sunset at the place, today, on their own small card next to the date. */
    private void showSun(long now) {
        if (!located) {
            sunCard.setVisibility(View.GONE);
            return;
        }
        // The local day's noon, so the UTC day the sums use is today here.
        Calendar noon = Calendar.getInstance();
        noon.setTimeInMillis(now);
        noon.set(Calendar.HOUR_OF_DAY, 12);
        long[] riseSet = Sun.riseSet(noon.getTimeInMillis(), lat, lon);
        java.text.DateFormat hm = DateFormat.getTimeFormat(this);
        sunrise.setText(getString(R.string.sunrise, hm.format(new Date(riseSet[0]))));
        sunset.setText(getString(R.string.sunset, hm.format(new Date(riseSet[1]))));
        sunCard.setVisibility(View.VISIBLE);
    }

    private SceneView.Phase phaseAt(long now) {
        return Sun.phase(now, located ? new Place(place, lat, lon) : null);
    }

    /** The landscape: forced from adb, else chosen in Personalizza, else found for the place. */
    private void applyLand() {
        scene.setLand(forcedLand != null ? forcedLand : Terrain.current(this, lat, lon, located));
    }

    private void showWeather(String text) {
        showWeatherLine(weatherLine(text));
        tick();
        // The forecast in the Casa row came with it.
        if (resumed && !appsOpen && rows.contains(ROW_HOME)) {
            buildRows();
            restoreFocus();
        }
    }

    /**
     * The Casa row, as in the design: the family message, the next events and the forecast for three
     * days, and with Jarvis Casa installed a fourth card with the house as Jarvis sees it. A card with
     * nothing to show is left out. Pressing a card shows its whole text; Jarvis's opens Jarvis.
     */
    private List<View> casaTiles() {
        List<View> out = new ArrayList<>();
        String message = Casa.message(this);
        if (!message.isEmpty()) {
            out.add(casaCard(CasaCard.message(this, getString(R.string.casa_message), message, DOCK_REST_ALPHA,
                    () -> showCasa(R.string.casa_message, message))));
        }
        Calendar today = Calendar.getInstance();
        List<String> events = new ArrayList<>();
        StringBuilder allEvents = new StringBuilder();
        for (Agenda.Event e : Casa.events(this)) {
            String when = dayName(e.start, today) + (e.allDay ? "" : " " + DateFormat.getTimeFormat(this).format(new Date(e.start)));
            if (events.size() < 2) events.add(when + "  " + e.title);
            if (allEvents.length() > 0) allEvents.append("\n\n");
            allEvents.append(when).append('\n').append(e.title);
        }
        if (!events.isEmpty()) {
            String full = allEvents.toString();
            out.add(casaCard(CasaCard.events(this, getString(R.string.casa_events), events, DOCK_REST_ALPHA,
                    () -> showCasa(R.string.casa_events, full))));
        }
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        SimpleDateFormat shortDay = new SimpleDateFormat("EEE", Locale.getDefault());
        List<CasaCard.Day> days = new ArrayList<>();
        StringBuilder allDays = new StringBuilder();
        int firstIcon = R.drawable.ic_w_partly;
        for (Weather.Day d : Weather.days(this)) {
            if (days.size() == 3) break;
            Date at;
            try {
                at = iso.parse(d.date);
            } catch (java.text.ParseException ex) {
                continue;
            }
            int icon = Weather.icon(d.code);
            if (days.isEmpty()) firstIcon = icon;
            String name = shortDay.format(at).replace(".", "");
            name = name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
            days.add(new CasaCard.Day(name, icon, CasaCard.tintFor(icon), d.max + "°"));
            if (allDays.length() > 0) allDays.append("\n");
            allDays.append(dayName(at.getTime(), today)).append(": ").append(Weather.describe(d.code)).append(", ")
                    .append(getString(R.string.casa_temps, d.max, d.min));
        }
        if (!days.isEmpty()) {
            String heading = located && !place.isEmpty()
                    ? getString(R.string.casa_weather_at, place, days.size())
                    : getString(R.string.casa_weather, days.size());
            String full = allDays.toString();
            out.add(casaCard(CasaCard.forecast(this, heading, firstIcon, days, DOCK_REST_ALPHA,
                    () -> showCasa(R.string.row_home, full))));
        }
        View jarvis = jarvisCard();
        if (jarvis != null) out.add(jarvis);
        return out;
    }

    /** "19.5° in casa · 2 luci accese" over "1 finestra aperta" and "Consumo 1.6 kW · Solare 0 kW · Batteria 24 %". */
    private View jarvisCard() {
        if (!Jarvis.installed(this)) return null;
        Jarvis.Summary s = Jarvis.cached(this);
        String first, second;
        if (s == null || !s.ok()) {
            first = getString(R.string.casa_jarvis_open);
            second = s == null ? "" : getString(R.string.casa_jarvis_offline);
        } else {
            List<String> top = new ArrayList<>(), bottom = new ArrayList<>();
            if (!s.temperature.isEmpty()) top.add(getString(R.string.casa_jarvis_inside, s.temperature));
            top.add(s.lights == 0 ? getString(R.string.casa_jarvis_dark)
                    : getResources().getQuantityString(R.plurals.casa_jarvis_lights, s.lights, s.lights));
            String finestre = s.windows > 0 ? getResources().getQuantityString(R.plurals.casa_jarvis_windows, s.windows, s.windows) : "";
            if (!s.power.isEmpty()) bottom.add(getString(R.string.casa_jarvis_power, s.power));
            if (!s.solar.isEmpty()) bottom.add(getString(R.string.casa_jarvis_solar, s.solar));
            if (!s.battery.isEmpty()) bottom.add(getString(R.string.casa_jarvis_battery, s.battery));
            first = TextUtils.join(" · ", top);
            second = finestre.isEmpty() ? TextUtils.join(" · ", bottom) : finestre + "\n" + TextUtils.join(" · ", bottom);
        }
        return casaCard(CasaCard.jarvis(this, getString(R.string.casa_jarvis), first, second, DOCK_REST_ALPHA, () -> {
            Intent open = Jarvis.launch(this);
            if (open != null) startActivity(open);
        }));
    }

    private View casaCard(CasaCard c) {
        c.setOnFocusChangeListener(chainFocus(c.getOnFocusChangeListener(), this::stopPreview));
        return c;
    }

    private static View.OnFocusChangeListener chainFocus(View.OnFocusChangeListener inner, Runnable onFocus) {
        return (v, focused) -> {
            if (inner != null) inner.onFocusChange(v, focused);
            if (focused) onFocus.run();
        };
    }

    private void showCasa(int title, String text) {
        dialog(title).setMessage(text).setPositiveButton(android.R.string.ok, null).show();
    }

    /** "Oggi", "Domani", else the short weekday and date: "sab 12". */
    private String dayName(long at, Calendar today) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        int diff = (int) Math.round((startOfDay(c) - startOfDay(today)) / 86_400_000.0);
        if (diff == 0) return getString(R.string.casa_today);
        if (diff == 1) return getString(R.string.casa_tomorrow);
        return new SimpleDateFormat("EEE d", Locale.getDefault()).format(new Date(at));
    }

    private static long startOfDay(Calendar c) {
        Calendar d = (Calendar) c.clone();
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    /** The weather line, with the icon of the sky outside when there is a reading. */
    private void showWeatherLine(String line) {
        weather.setText(line);
        weather.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
        int code = Weather.code(this);
        android.graphics.drawable.Drawable icon = code < 0 || !located ? null : getDrawable(Weather.icon(code));
        if (icon != null) {
            int size = dp(18);
            icon.setBounds(0, 0, size, size);
            icon.setTint(0xFFECE0D7);
        }
        weather.setCompoundDrawablesRelative(icon, null, null, null);
        weather.setCompoundDrawablePadding(dp(7));
    }

    private String weatherLine(String reading) {
        if (!located || reading.isEmpty()) return place;
        return place.isEmpty() ? reading : place + " · " + reading;
    }

    private void shiftClockLayer() {
        shiftStep = (shiftStep + 1) % SHIFT_DP.length;
        homeLayer.animate()
                .translationX(SHIFT_DP[shiftStep][0] * density)
                .translationY(SHIFT_DP[shiftStep][1] * density)
                .setDuration(2000).start();
    }

    // ---- tiles ------------------------------------------------------------------------------------

    private void loadApps() {
        // Read before the query, so a package that changes during the build triggers another one.
        ChangedPackages changed = getPackageManager().getChangedPackages(Math.max(packageSequence, 0));
        if (changed != null) packageSequence = changed.getSequenceNumber();
        else if (packageSequence < 0) packageSequence = 0;
        // The dock and the first grid row are on screen at once: their banners are decoded now, the rest
        // on a background thread once the tiles are up.
        List<Apps.App> loaded = Apps.load(this, dockApps, pinnedApps, hiddenApps, dockApps.size() + GRID_COLUMNS);
        // The children's profile shows only the apps a parent allowed.
        List<Apps.App> apps = new ArrayList<>();
        for (Apps.App a : loaded) if (Kids.allows(this, a.pkg)) apps.add(a);
        allApps = apps;
        grid.removeAllViews();
        gridTiles.clear();
        List<View> appTiles = new ArrayList<>();
        for (Apps.App a : apps) appTiles.add(appTile(a));
        addRow(appTiles);
        buildRows();

        // The deferred banners are decoded once the tiles are up, off the main thread: the panel opens
        // without decoding on its first frame, and the tiles are ready before anyone scrolls to them.
        grid.post(() -> {
            List<Apps.LazyBanner> pending = new ArrayList<>();
            for (Apps.App a : apps) {
                if (a.banner instanceof Apps.LazyBanner) pending.add((Apps.LazyBanner) a.banner);
            }
            if (pending.isEmpty()) return;
            Thread t = new Thread(() -> {
                for (Apps.LazyBanner b : pending) b.resolve();
                grid.postInvalidate();
            }, "cosy-banners");
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        });
    }

    private View appTile(Apps.App a) {
        Tile t = new Tile(this, a, 1f);
        t.setOnTileFocused(tile -> focusedName.setText(tile.app.label));
        return t;
    }

    /** The rows on the clock screen, in the order chosen in Personalizza. Empty rows are left out. */
    private void buildRows() {
        rowsStale = false;
        dock.removeAllViews();
        rowTiles.clear();
        rowLabels.clear();
        sleepingShown = Kids.sleeping(this, System.currentTimeMillis());
        if (sleepingShown) {
            bedtime();
            return;
        }
        boolean kids = Kids.on(this);
        int contentDp = 0, firstTwoDp = 0, shown = 0;
        for (String id : rows) {
            if (kids && ROW_CHANNELS.equals(id) && !Kids.channels(this)) continue;
            if (kids && ROW_DEVICES.equals(id) && !Kids.inputs(this)) continue;
            List<View> tiles = new ArrayList<>();
            int label;
            if (ROW_FAVORITES.equals(id)) {
                label = R.string.row_favorites;
                for (String pkg : dockApps) {
                    for (Apps.App a : allApps) if (a.pkg.equals(pkg)) tiles.add(homeAppTile(a));
                }
            } else if (ROW_CHANNELS.equals(id)) {
                label = R.string.row_channels;
                for (Channels.Channel ch : channels) tiles.add(channelTile(ch));
            } else if (ROW_DEVICES.equals(id)) {
                label = R.string.row_devices;
                tiles.addAll(deviceTiles());
            } else if (ROW_HOME.equals(id)) {
                label = R.string.row_home;
                tiles.addAll(casaTiles());
            } else if (ROW_RECENT.equals(id)) {
                label = R.string.row_recent;
                for (WatchNext.Item item : recent) if (Kids.allows(this, item.pkg)) tiles.add(recentTile(item));
                for (String pkg : recentApps) {
                    for (Apps.App a : allApps) if (a.pkg.equals(pkg)) tiles.add(homeAppTile(a));
                }
            } else {
                continue;
            }
            if (tiles.isEmpty()) continue;
            // HDMI chips are as wide as their names; Casa is three or four equal cards; channels, the
            // posters and the apps share out the width of the screen.
            int tileDp = rowTileDp(id);
            // Channels and favourite apps the same width as the posters, six to the row, however few.
            int columns = ROW_HOME.equals(id) ? Math.max(3, tiles.size())
                    : ROW_CHANNELS.equals(id) || ROW_FAVORITES.equals(id) ? Math.max(GRID_COLUMNS, tiles.size())
                    : tiles.size();
            addHomeRow(label, tiles, tileDp, columns, ROW_DEVICES.equals(id));
            int rowDp = tileDp + ROW_EXTRA_DP;
            contentDp += rowDp;
            if (shown++ < 2) firstTwoDp += rowDp;
        }
        addActionChips();
        // As many rows as fit under the clock; the others are reached by scrolling. Keep the clock and
        // the landscape clear of them.
        int n = rowTiles.size();
        // Up to two rows and the chips under them; with more, exactly two rows, the rest a scroll away.
        // From just under the date to just above the frame: two rows in full, the next one fading in below.
        int windowDp = Math.min(shown <= 2 ? contentDp + 64 : MAX_ROWS_WINDOW_DP, MAX_ROWS_WINDOW_DP);
        ViewGroup.LayoutParams slp = dockScroll.getLayoutParams();
        slp.height = dp(windowDp);
        dockScroll.setLayoutParams(slp);
        clock.setTextSize(n <= 1 ? 80f : 64f);
        // Just enough to keep the farmhouse on its ridge above the rows; the rest of the hills go under them.
        scene.setLift(Math.max(0f, 2f * windowDp - 360f));
    }

    private static int rowTileDp(String id) {
        if (ROW_RECENT.equals(id)) return RECENT_TILE_DP;
        if (ROW_CHANNELS.equals(id)) return CHANNEL_TILE_DP;
        if (ROW_DEVICES.equals(id)) return DEVICE_TILE_DP;
        if (ROW_HOME.equals(id)) return CASA_TILE_DP;
        return APP_TILE_DP;
    }

    /** Whether the Home shows bedtime now; the minute tick rebuilds the rows when it changes. */
    private boolean sleepingShown;

    /** Bedtime: no rows, no apps, only the clock over the landscape and a goodnight. */
    private void bedtime() {
        if (appsOpen) closeApps();
        stopPreview();
        TextView night = sectionLabel(R.string.kids_bedtime);
        night.setTextSize(22f);
        night.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(30);
        dock.addView(night, lp);
        ViewGroup.LayoutParams slp = dockScroll.getLayoutParams();
        slp.height = dp(110);
        dockScroll.setLayoutParams(slp);
        clock.setTextSize(80f);
        scene.setLift(0f);
        dock.requestFocus();
    }

    /** The "Chiudi le app" chip's icon colour at rest: a soft red, so it reads as a stop. */
    private static final int CLOSE_RED = 0xFFE8806E;

    /**
     * Closes every app left open behind the Home, to free the TV's memory. The Home is in front when the
     * chip is pressed, so every other app is in the background, where Android lets a launcher stop it
     * (KILL_BACKGROUND_PROCESSES). Philips' own TV services and Android's are left alone: the tuner,
     * Ambilight and the remote depend on them. An app playing music in the background keeps playing.
     */
    private void closeAllApps() {
        final android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        final Context app = getApplicationContext();
        Toast.makeText(this, R.string.close_apps_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            android.app.ActivityManager.MemoryInfo before = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(before);
            int closed = 0;
            for (String pkg : closablePackages(app)) {
                try {
                    am.killBackgroundProcesses(pkg);
                    closed++;
                } catch (RuntimeException ignored) {
                    // One app refusing must not stop the others.
                }
            }
            // Memory comes back as the processes go: give them a moment before measuring.
            try {
                Thread.sleep(1200);
            } catch (InterruptedException ignored) {
            }
            android.app.ActivityManager.MemoryInfo after = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(after);
            long freedMb = Math.max(0, (after.availMem - before.availMem) / (1024 * 1024));
            final String msg = freedMb >= 10
                    ? getString(R.string.close_apps_done_freed, freedMb)
                    : getString(R.string.close_apps_done);
            final int count = closed;
            handler.post(() -> Toast.makeText(app, count > 0 ? msg : getString(R.string.close_apps_done),
                    Toast.LENGTH_LONG).show());
        }, "chiudi-app").start();
    }

    /** Every app the family can open from a TV's app list, minus the Home itself and the system's parts. */
    static java.util.Set<String> closablePackages(Context c) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        java.util.Set<String> pkgs = new java.util.TreeSet<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (isClosable(pkg, c.getPackageName())) pkgs.add(pkg);
            }
        }
        return pkgs;
    }

    static boolean isClosable(String pkg, String self) {
        return !pkg.equals(self)
                && !pkg.startsWith("org.droidtv.")      // Philips: TV channels, Ambilight, sources, settings
                && !pkg.startsWith("com.philips.")
                && !pkg.startsWith("com.tpvision.")
                && !pkg.startsWith("com.android.")
                && !pkg.equals("android");
    }

    /** Under the rows: everything else, and the way to change the rows themselves. */
    private void addActionChips() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setClipChildren(false);
        actionChips.clear();
        // As in the design: all apps, Personalizza, Ambilight where the TV has it, the TV's settings.
        View ambilightButton = findViewById(R.id.ambilight);
        boolean ambilight = ambilightButton.getVisibility() == View.VISIBLE;
        int[] labels = ambilight
                ? new int[]{R.string.chip_all_apps, R.string.chip_close_apps, R.string.customize, R.string.ambilight, R.string.settings}
                : new int[]{R.string.chip_all_apps, R.string.chip_close_apps, R.string.customize, R.string.settings};
        int[] icons = ambilight
                ? new int[]{R.drawable.ic_apps, R.drawable.ic_close_apps, R.drawable.ic_tune, R.drawable.ic_ambilight, R.drawable.ic_settings}
                : new int[]{R.drawable.ic_apps, R.drawable.ic_close_apps, R.drawable.ic_tune, R.drawable.ic_settings};
        // Each icon in its own colour at rest, as in the design; dark on the white chip when focused.
        int[] tints = ambilight
                ? new int[]{CasaCard.AMBER, CLOSE_RED, CasaCard.SAND, CasaCard.AMBER, Tile.CARD_SUBTEXT}
                : new int[]{CasaCard.AMBER, CLOSE_RED, CasaCard.SAND, Tile.CARD_SUBTEXT};
        View settingsButton = findViewById(R.id.settings);
        Runnable[] actions = ambilight
                ? new Runnable[]{this::openApps, this::closeAllApps, this::openCustomize, ambilightButton::performClick, settingsButton::performClick}
                : new Runnable[]{this::openApps, this::closeAllApps, this::openCustomize, settingsButton::performClick};
        for (int i = 0; i < labels.length; i++) {
            TextView chip = new TextView(this, null, 0, R.style.Chip);
            chip.setText(labels[i]);
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(icons[i], 0, 0, 0);
            chip.setCompoundDrawableTintList(new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_focused}, {}}, new int[]{0xFF12222C, tints[i]}));
            final Runnable action = actions[i];
            final int index = i;
            chip.setOnClickListener(v -> action.run());
            chip.setOnFocusChangeListener((v, focused) -> {
                if (focused) snapToRow(rowTiles.size());
            });
            chip.setOnKeyListener((v, keyCode, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                switch (keyCode) {
                    case KeyEvent.KEYCODE_DPAD_UP:
                        focusTile(rowTiles.size() - 1, lastCol);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        return index == 0;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        return index == labels.length - 1;
                    default:
                        return false;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
            if (i > 0) lp.setMarginStart(dp(10));
            bar.addView(chip, lp);
            actionChips.add(chip);
        }
        // At the far end, the Home's own name on a quieter pill: not a button.
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView brand = new TextView(this);
        brand.setText(R.string.app_name);
        brand.setBackgroundResource(R.drawable.brand_bg);
        brand.setTextColor(Tile.CARD_TEXT);
        brand.setTextSize(12f);
        brand.setTypeface(getResources().getFont(R.font.outfit));
        brand.setFontVariationSettings("'wght' 500");
        brand.setGravity(android.view.Gravity.CENTER);
        brand.setPadding(dp(14), 0, dp(16), 0);
        brand.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_home, 0, 0, 0);
        brand.setCompoundDrawablePadding(dp(7));
        brand.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(CasaCard.AMBER));
        brand.setFocusable(false);
        bar.addView(brand, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)));
        dock.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private View recentTile(WatchNext.Item item) {
        String appName = null;
        for (Apps.App a : allApps) {
            if (a.pkg.equals(item.pkg)) {
                appName = a.label;
                break;
            }
        }
        PosterTile t = new PosterTile(this, item, appName, DOCK_REST_ALPHA, () -> openRecent(item));
        View.OnFocusChangeListener inner = t.getOnFocusChangeListener();
        t.setOnFocusChangeListener((v, focused) -> {
            inner.onFocusChange(v, focused);
            if (focused) stopPreview();
        });
        return t;
    }

    /** Straight to the title when the app gave a link, otherwise just the app. */
    private void openRecent(WatchNext.Item item) {
        Intent link = WatchNext.intent(item);
        if (link != null) {
            try {
                startActivity(link);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w(TAG, "recent link: " + e);
            }
        }
        Intent app = getPackageManager().getLeanbackLaunchIntentForPackage(item.pkg);
        if (app != null) open(app);
    }

    /** Off the main thread; redraws the rows only when the list actually changed. */
    private void refreshRecent() {
        Set<String> launchable = new HashSet<>();
        for (Apps.App a : allApps) launchable.add(a.pkg);
        Context app = getApplicationContext();
        new Thread(() -> {
            List<WatchNext.Item> local = WatchNext.latest(app, launchable, GRID_COLUMNS);
            // Straight away with what the other TVs said last time, then again once the NAS answers.
            showRecent(Sync.merge(local, Sync.cached(), launchable, GRID_COLUMNS), launchable, app);
            if (Sync.enabled(app)) {
                String before = Casa.message(app);
                showRecent(Sync.merge(local, Sync.exchange(app, local), launchable, GRID_COLUMNS), launchable, app);
                if (!before.equals(Casa.message(app))) handler.post(this::refreshCasa);
                if (SharedSettings.appliedChanges) {
                    SharedSettings.appliedChanges = false;
                    handler.post(this::reloadShared);
                }
            }
            if (Casa.refreshCalendar(app)) handler.post(this::refreshCasa);
            if (Jarvis.refresh(app)) handler.post(this::refreshCasa);
        }, "home-recent").start();
    }

    /**
     * Off the main thread: the titles, then the apps used lately that have no title among them, to
     * fill the row. Redraws the rows only when what they show changed.
     */
    private void showRecent(List<WatchNext.Item> items, Set<String> launchable, Context app) {
        Set<String> withTitle = new HashSet<>();
        for (WatchNext.Item i : items) withTitle.add(i.pkg);
        List<String> apps = WatchNext.recentApps(app, launchable, withTitle, GRID_COLUMNS - items.size());
        StringBuilder key = new StringBuilder();
        for (WatchNext.Item i : items) {
            key.append(i.pkg).append(i.title).append(i.detail).append(i.from).append(Math.round(i.progress * 20)).append(';');
        }
        key.append('/').append(String.join(",", apps));
        handler.post(() -> {
            if (key.toString().equals(recentKey)) return;
            recentKey = key.toString();
            recent = items;
            recentApps = apps;
            if (resumed && !appsOpen) {
                buildRows();
                focusRows();
            }
        });
    }

    private TextView sectionLabel(int text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextColor(0xF2FFFFFF);
        h.setShadowLayer(6f, 0f, 1f, 0x80000000);
        h.setTextSize(12f);
        h.setLetterSpacing(0.01f);
        h.setTypeface(getResources().getFont(R.font.outfit));
        h.setFontVariationSettings("'wght' 600");
        return h;
    }

    /** {@code wrap}: tiles as wide as their content, side by side from the left, rather than sharing out the row. */
    private void addHomeRow(int label, List<View> tiles, int tileDp, int columns, boolean wrap) {
        TextView h = sectionLabel(label);
        rowLabels.add(h);
        dock.addView(h, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (!wrap) row.setWeightSum(columns);
        row.setClipChildren(false);
        final int r = rowTiles.size();
        for (int i = 0; i < tiles.size(); i++) {
            final int c = i;
            View t = tiles.get(i);
            LinearLayout.LayoutParams lp = wrap
                    ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(tileDp))
                    : new LinearLayout.LayoutParams(0, dp(tileDp), 1f);
            if (i > 0) lp.setMarginStart(dp(wrap ? 12 : 14));
            final boolean last = i == tiles.size() - 1;
            View.OnFocusChangeListener inner = t.getOnFocusChangeListener();
            t.setOnFocusChangeListener((v, focused) -> {
                if (inner != null) inner.onFocusChange(v, focused);
                if (focused) {
                    lastRow = r;
                    snapToRow(r);
                    lastCol = c;
                }
            });
            t.setOnKeyListener((v, keyCode, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                switch (keyCode) {
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        if (r < rowTiles.size() - 1) focusTile(r + 1, c);
                        else if (!actionChips.isEmpty()) actionChips.get(0).requestFocus();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_UP:
                        if (r > 0) focusTile(r - 1, c);
                        else Pagine.fuoco(pagine);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        return c == 0;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        return last;
                    default:
                        return false;
                }
            });
            row.addView(t, lp);
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(6);
        rlp.bottomMargin = dp(10);
        dock.addView(row, rlp);
        rowTiles.add(tiles);
    }

    /**
     * Scrolls whole rows: the focused row at the bottom of the window with the one above it, or the
     * top of the list for the first row. {@code r} past the last row brings in the chips.
     */
    private void snapToRow(int r) {
        if (rowLabels.isEmpty() || r <= 0) {
            dockScroll.smoothScrollTo(0, 0);
            return;
        }
        View top = rowLabels.get(Math.min(r - 1, rowLabels.size() - 1));
        dockScroll.smoothScrollTo(0, Math.max(0, top.getTop() - dock.getPaddingTop()));
    }

    private void focusTile(int r, int c) {
        if (rowTiles.isEmpty()) return;
        List<View> row = rowTiles.get(Math.max(0, Math.min(r, rowTiles.size() - 1)));
        row.get(Math.max(0, Math.min(c, row.size() - 1))).requestFocus();
    }

    private void focusRows() {
        focusTile(lastRow, lastCol);
    }

    private View homeAppTile(Apps.App a) {
        Tile t = new Tile(this, a, DOCK_REST_ALPHA, true);
        t.setOnTileFocused(tile -> stopPreview());
        return t;
    }

    private View channelTile(Channels.Channel ch) {
        Uri uri = TvContract.buildChannelUri(ch.id);
        TextTile t = new TextTile(this, ch.number, ch.name, DOCK_REST_ALPHA, () -> {
            stopPreview();
            open(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel"));
        });
        t.setOnTileFocused(tile -> schedulePreview(ch, uri));
        return t;
    }

    // ---- the channel preview ------------------------------------------------------------------------

    /** Waits for the focus to settle: a tuner takes a moment, and only one channel can play at a time. */
    private void schedulePreview(Channels.Channel ch, Uri uri) {
        if (pendingPreview[0] != null) handler.removeCallbacks(pendingPreview[0]);
        pendingPreview[0] = () -> startPreview(ch, uri);
        handler.postDelayed(pendingPreview[0], 900);
    }

    private void startPreview(Channels.Channel ch, Uri uri) {
        String input = tunerInput();
        if (input == null) {
            Log.w(TAG, "preview: no tuner input");
            return;
        }
        if (previewView == null) {
            previewView = new TvView(this);
            previewView.setCallback(new TvView.TvInputCallback() {
                @Override
                public void onConnectionFailed(String inputId) {
                    Log.w(TAG, "preview: connection failed " + inputId);
                    stopPreview();
                }

                @Override
                public void onDisconnected(String inputId) {
                    Log.w(TAG, "preview: disconnected " + inputId);
                    stopPreview();
                }

                @Override
                public void onVideoAvailable(String inputId) {
                    Log.i(TAG, "preview: video available");
                }

                @Override
                public void onVideoUnavailable(String inputId, int reason) {
                    Log.i(TAG, "preview: video unavailable, reason " + reason);
                }
            });
            previewBox.addView(previewView, 0, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
        // "● Rai 1", the dot in the accent colour, like a live broadcast.
        android.text.SpannableString live = new android.text.SpannableString("●  " + ch.name);
        live.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFB4AB), 0, 1, 0);
        previewLabel.setText(live);
        previewBox.setVisibility(View.VISIBLE);
        previewView.setStreamVolume(0f);
        Log.i(TAG, "preview: tune " + input + " " + uri);
        previewView.tune(input, uri);
    }

    private void stopPreview() {
        if (pendingPreview[0] != null) handler.removeCallbacks(pendingPreview[0]);
        if (previewView != null) previewView.reset();
        previewBox.setVisibility(View.GONE);
    }

    /** The digital tuner: HW0 on these boards, otherwise the first tuner the TV lists. */
    private String tunerInput() {
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim == null) return null;
        String first = null;
        for (TvInputInfo info : tim.getTvInputList()) {
            if (info.getType() != TvInputInfo.TYPE_TUNER || !info.getId().contains("com.mediatek.tvinput")) continue;
            if (info.getId().endsWith("/HW0")) return info.getId();
            if (first == null) first = info.getId();
        }
        return first;
    }

    // ---- Personalizza --------------------------------------------------------------------------------

    private AlertDialog.Builder dialog(int title) {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title);
    }

    /** Runs {@code then} at once, or after the right PIN when the children's profile is on. */
    private void withPin(Runnable then) {
        if (!Kids.on(this)) {
            then.run();
            return;
        }
        EditText pin = new EditText(this);
        pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setHint(R.string.kids_pin_hint);
        dialog(R.string.kids_pin_title).setView(pin).setPositiveButton(android.R.string.ok, (d, w) -> {
            if (Kids.pinMatches(this, pin.getText().toString().trim())) then.run();
            else Toast.makeText(this, R.string.kids_pin_wrong, Toast.LENGTH_SHORT).show();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void openCustomize() {
        withPin(this::openCustomizeUnlocked);
    }

    private void openCustomizeUnlocked() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.customize_favorites));
        actions.add(this::chooseFavorites);
        labels.add(getString(R.string.customize_favorites_order));
        actions.add(this::orderFavorites);
        labels.add(getString(R.string.customize_order));
        actions.add(this::orderRows);
        labels.add(getString(R.string.customize_rows));
        actions.add(this::chooseRows);
        labels.add(getString(R.string.customize_hdmi));
        actions.add(this::chooseInputToName);
        labels.add(located ? getString(R.string.customize_place_set, place) : getString(R.string.customize_place));
        actions.add(this::choosePlace);
        labels.add(getString(R.string.customize_weather, fahrenheit ? "°F" : "°C", degrees(snowAtOrBelow)));
        actions.add(this::chooseWeather);
        labels.add(getString(R.string.customize_dream));
        actions.add(this::chooseDream);
        labels.add(getString(R.string.customize_nas));
        actions.add(() -> startActivity(new Intent(this, NasSettingsActivity.class)));
        labels.add(getString(Kids.on(this) ? R.string.customize_kids_on : R.string.customize_kids));
        actions.add(this::kidsMenu);
        labels.add(getString(R.string.customize_update, Updater.installedName(this)));
        actions.add(() -> checkForUpdate(true));
        dialog(R.string.customize).setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run()).show();
    }

    /**
     * Looks for a newer version on GitHub and offers it. Asked from Personalizza it always answers;
     * on its own (twice a day) it speaks only when there is something new not already put off.
     */
    private void checkForUpdate(boolean asked) {
        Context app = getApplicationContext();
        new Thread(() -> {
            Updater.Release found;
            try {
                found = Updater.check(app);
            } catch (Exception e) {
                Log.w(TAG, "update check: " + e);
                if (asked) handler.post(() -> Toast.makeText(this, R.string.update_offline, Toast.LENGTH_LONG).show());
                return;
            }
            Updater.Release release = found;
            handler.post(() -> {
                if (isFinishing()) return;
                if (release == null) {
                    if (asked) Toast.makeText(this, getString(R.string.update_none, Updater.installedName(this)),
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (!asked && Updater.dismissed(this, release.version)) return;
                if (!asked && Updater.daSola(this)) {
                    installUpdate(release);
                    return;
                }
                offerUpdate(release);
            });
        }, "update-check").start();
    }

    private void offerUpdate(Updater.Release release) {
        dialog(R.string.update_title).setMessage(getString(R.string.update_message, "1." + release.version))
                .setPositiveButton(R.string.update_now, (d, w) -> installUpdate(release))
                .setNegativeButton(R.string.update_later, (d, w) -> Updater.dismiss(this, release.version))
                .show();
    }

    private void installUpdate(Updater.Release release) {
        Toast.makeText(this, R.string.update_downloading, Toast.LENGTH_LONG).show();
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                Updater.install(app, release);
            } catch (Exception e) {
                Log.w(TAG, "update: " + e);
                handler.post(() -> Toast.makeText(app, R.string.update_failed, Toast.LENGTH_LONG).show());
            }
        }, "update-install").start();
    }

    // ---- the children's profile ------------------------------------------------------------------

    private void kidsMenu() {
        if (!Kids.on(this)) {
            askNewPin(pin -> {
                Kids.turnOn(this, pin);
                chooseKidsApps();
            });
            return;
        }
        String[] items = {getString(R.string.kids_apps), getString(R.string.kids_bedtime_choose),
                getString(R.string.kids_change_pin), getString(R.string.kids_off)};
        dialog(R.string.customize_kids).setItems(items, (d, which) -> {
            if (which == 0) chooseKidsApps();
            else if (which == 1) chooseBedtime();
            else if (which == 2) askNewPin(pin -> Kids.setPin(this, pin));
            else {
                Kids.turnOff(this);
                kidsChanged();
                Toast.makeText(this, R.string.kids_off_done, Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    /** A four-digit PIN, typed twice. */
    private void askNewPin(java.util.function.Consumer<String> done) {
        EditText first = new EditText(this);
        first.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        first.setHint(R.string.kids_pin_new);
        dialog(R.string.kids_pin_title).setView(first).setPositiveButton(android.R.string.ok, (d, w) -> {
            String pin = first.getText().toString().trim();
            if (!pin.matches("[0-9]{4}")) {
                Toast.makeText(this, R.string.kids_pin_four, Toast.LENGTH_SHORT).show();
                return;
            }
            EditText again = new EditText(this);
            again.setInputType(first.getInputType());
            again.setHint(R.string.kids_pin_again);
            dialog(R.string.kids_pin_title).setView(again).setPositiveButton(android.R.string.ok, (d2, w2) -> {
                if (pin.equals(again.getText().toString().trim())) done.accept(pin);
                else Toast.makeText(this, R.string.kids_pin_mismatch, Toast.LENGTH_SHORT).show();
            }).setNegativeButton(android.R.string.cancel, null).show();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Which apps the children see, and whether the TV channels and HDMI inputs show too. */
    private void chooseKidsApps() {
        List<Apps.App> every = Apps.load(this, dockApps, pinnedApps, hiddenApps, 0);
        Set<String> allowed = Kids.apps(this);
        String[] labels = new String[every.size() + 2];
        boolean[] on = new boolean[labels.length];
        labels[0] = getString(R.string.kids_channels);
        on[0] = Kids.channels(this);
        labels[1] = getString(R.string.kids_inputs);
        on[1] = Kids.inputs(this);
        for (int i = 0; i < every.size(); i++) {
            labels[i + 2] = every.get(i).label;
            on[i + 2] = allowed.contains(every.get(i).pkg);
        }
        dialog(R.string.kids_apps).setMultiChoiceItems(labels, on, (d, i, checked) -> {
            if (i == 0) Kids.setChannels(this, checked);
            else if (i == 1) Kids.setInputs(this, checked);
            else {
                Set<String> now = Kids.apps(this);
                if (checked) now.add(every.get(i - 2).pkg);
                else now.remove(every.get(i - 2).pkg);
                Kids.setApps(this, now);
            }
        }).setPositiveButton(R.string.done, (d, w) -> kidsChanged())
                .setOnDismissListener(d -> kidsChanged()).show();
    }

    private void chooseBedtime() {
        int[] times = {-1, 19 * 60 + 30, 20 * 60, 20 * 60 + 30, 21 * 60, 21 * 60 + 30, 22 * 60, 22 * 60 + 30, 23 * 60};
        String[] labels = new String[times.length];
        int checked = 0;
        for (int i = 0; i < times.length; i++) {
            labels[i] = times[i] < 0 ? getString(R.string.kids_bedtime_none)
                    : String.format(Locale.ROOT, "%02d:%02d", times[i] / 60, times[i] % 60);
            if (times[i] == Kids.bedtime(this)) checked = i;
        }
        dialog(R.string.kids_bedtime_choose).setSingleChoiceItems(labels, checked, (d, which) -> {
            Kids.setBedtime(this, times[which]);
            d.dismiss();
            kidsChanged();
        }).show();
    }

    /** The profile changed: rebuild what it filters. */
    private void kidsChanged() {
        inputsKey = Collections.emptyList();
        loadApps();
        buildInputs();
        restoreFocus();
    }

    /** The screensaver: 4K photos from Wikimedia, the seasonal background, or the photos in the NAS folder. Saves on the press. */
    private void chooseDream() {
        String[] labels = {getString(R.string.dream_wiki), getString(R.string.dream_landscape),
                getString(R.string.dream_photos, Dream.photoDir(Sync.config(this)))};
        String[] modes = {Dream.WIKI, Dream.LANDSCAPE, Dream.PHOTOS};
        int checked = java.util.Arrays.asList(modes).indexOf(Dream.mode(this));
        dialog(R.string.customize_dream).setSingleChoiceItems(labels, checked, (d, which) -> {
            Dream.setMode(this, modes[which]);
            SharedSettings.touched(this);
            if (which == 2 && !Sync.config(this).usable()) {
                Toast.makeText(this, R.string.dream_needs_nas, Toast.LENGTH_LONG).show();
            }
            d.dismiss();
        }).show();
    }

    /** A threshold in °C as the family reads it: in °F when the weather line is. */
    private String degrees(double celsius) {
        return fahrenheit ? Math.round(celsius * 9 / 5 + 32) + "°F" : Math.round(celsius) + "°C";
    }

    /** The weather line's unit and the temperature at which rain turns to snow. */
    private void chooseWeather() {
        String[] labels = {getString(R.string.weather_unit, fahrenheit ? "°F" : "°C"),
                getString(R.string.weather_snow, degrees(snowAtOrBelow))};
        dialog(R.string.customize_weather_title).setItems(labels, (d, which) -> {
            if (which == 0) {
                String[] units = {getString(R.string.weather_celsius), getString(R.string.weather_fahrenheit)};
                dialog(R.string.weather_unit_title).setSingleChoiceItems(units, fahrenheit ? 1 : 0, (u, w) -> {
                    Weather.setFahrenheit(this, w == 1);
                    SharedSettings.touched(this);
                    weatherChanged();
                    u.dismiss();
                }).show();
            } else {
                int[] steps = {3, 2, 1, 0, -1, -2, -3};
                String[] names = new String[steps.length];
                int checked = 3;
                for (int i = 0; i < steps.length; i++) {
                    names[i] = getString(R.string.weather_snow_at, degrees(steps[i]));
                    if (Math.round(snowAtOrBelow) == steps[i]) checked = i;
                }
                dialog(R.string.weather_snow_title).setSingleChoiceItems(names, checked, (u, w) -> {
                    Weather.setSnowThreshold(this, steps[w]);
                    SharedSettings.touched(this);
                    weatherChanged();
                    u.dismiss();
                }).show();
            }
        }).show();
    }

    /** Unit or snow changed, here or on another TV: a fresh reading in the new unit, a new sky. */
    private void weatherChanged() {
        boolean was = fahrenheit;
        fahrenheit = Weather.fahrenheit(this);
        snowAtOrBelow = Weather.snowThreshold(this);
        if (was != fahrenheit && located) {
            showWeatherLine(weatherLine(Weather.cached(this, fahrenheit)));
            handler.removeCallbacks(weatherTick);
            handler.post(weatherTick);
        }
        tick();
    }

    private void refreshCasa() {
        if (resumed && !appsOpen && rows.contains(ROW_HOME)) {
            buildRows();
            restoreFocus();
        }
    }

    /** Another TV changed the house's settings: take its favourites, rows, place and landscape. */
    private void reloadShared() {
        String savedDock = prefs.getString("dock", null);
        if (savedDock != null) dockApps = split(savedDock);
        rows = split(prefs.getString("rows", String.join(",", rows)));
        boolean wasAt = located;
        double oldLat = lat, oldLon = lon;
        loadPlace();
        if (located && (!wasAt || oldLat != lat || oldLon != lon)) {
            showWeatherLine(weatherLine(""));
            handler.removeCallbacks(weatherTick);
            handler.post(weatherTick);
        }
        weatherChanged();
        applyLand();
        if (resumed) {
            loadApps();
            restoreFocus();
        } else {
            rowsStale = true;
        }
    }

    /** Where the TV is, from Personalizza or else cosy.properties: weather, sun times and landscape follow it. */
    private void loadPlace() {
        Place p = Place.current(this);
        located = p != null;
        place = p != null ? p.name : "";
        lat = p != null ? p.lat : 0;
        lon = p != null ? p.lon : 0;
    }

    /** Type a town, pick it from what Open-Meteo finds: weather, sun and landscape move there. */
    private void choosePlace() {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setHint(R.string.place_hint);
        edit.setText(place);
        dialog(R.string.customize_place).setView(edit)
                .setPositiveButton(R.string.place_search, (d, w) -> {
                    String q = edit.getText().toString().trim();
                    if (q.isEmpty()) return;
                    new Thread(() -> {
                        List<Place.Found> found;
                        try {
                            found = Place.search(q);
                        } catch (Exception e) {
                            found = null;
                        }
                        List<Place.Found> results = found;
                        handler.post(() -> showPlaces(q, results));
                    }, "place-search").start();
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void showPlaces(String query, List<Place.Found> found) {
        if (isFinishing()) return;
        if (found == null) {
            Toast.makeText(this, R.string.place_offline, Toast.LENGTH_LONG).show();
            return;
        }
        if (found.isEmpty()) {
            Toast.makeText(this, getString(R.string.place_none, query), Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[found.size()];
        for (int i = 0; i < labels.length; i++) {
            Place.Found f = found.get(i);
            labels[i] = f.where.isEmpty() ? f.place.name : f.place.name + " — " + f.where;
        }
        dialog(R.string.place_pick).setItems(labels, (d, which) -> {
            Place.save(this, found.get(which).place);
            SharedSettings.touched(this);
            loadPlace();
            // A new place: the old weather and landscape are someone else's.
            Weather.forget(this);
            showWeatherLine(weatherLine(""));
            handler.removeCallbacks(weatherTick);
            if (located) handler.post(weatherTick);
            applyLand();
                tick();
            Toast.makeText(this, getString(R.string.place_saved, place), Toast.LENGTH_SHORT).show();
        }).show();
    }

    private static final Land.Kind[] LANDS = Land.Kind.values();

    private String landName(Land.Kind k) {
        switch (k) {
            case MOUNTAINS:
                return getString(R.string.land_mountains);
            case SEA:
                return getString(R.string.land_sea);
            case PLAINS:
                return getString(R.string.land_plains);
            case LAKE:
                return getString(R.string.land_lake);
            default:
                return getString(R.string.land_hills);
        }
    }

    /** Automatic, which names what it found here, or one of the landscapes. Saves on the press. */
    private void chooseLand() {
        String[] labels = new String[LANDS.length + 1];
        Land.Kind found = located ? Terrain.found(this, lat, lon) : null;
        labels[0] = found != null ? getString(R.string.land_auto_found, landName(found))
                : getString(located ? R.string.land_auto_pending : R.string.land_auto_no_place);
        for (int i = 0; i < LANDS.length; i++) labels[i + 1] = landName(LANDS[i]);
        String choice = Terrain.choice(this);
        int checked = 0;
        for (int i = 0; i < LANDS.length; i++) if (LANDS[i].name().equals(choice)) checked = i + 1;
        dialog(R.string.customize_land).setSingleChoiceItems(labels, checked, (d, which) -> {
            Terrain.choose(this, which == 0 ? "auto" : LANDS[which - 1].name());
            SharedSettings.touched(this);
            forcedLand = null;
            applyLand();
                d.dismiss();
        }).show();
    }

    private String rowName(String id) {
        return getString(ROW_FAVORITES.equals(id) ? R.string.row_favorites
                : ROW_CHANNELS.equals(id) ? R.string.row_channels
                : ROW_RECENT.equals(id) ? R.string.row_recent
                : ROW_HOME.equals(id) ? R.string.row_home : R.string.row_devices);
    }

    private void saveRows() {
        prefs.edit().putString("rows", String.join(",", rows)).apply();
        SharedSettings.touched(this);
        lastRow = 0;
        lastCol = 0;
        buildRows();
        if (!appsOpen) focusRows();
    }

    /** Every tick saves at once: on a long list the remote may never reach a button at the bottom. */
    private void chooseRows() {
        String[] all = {ROW_FAVORITES, ROW_CHANNELS, ROW_DEVICES, ROW_RECENT, ROW_HOME};
        String[] labels = new String[all.length];
        boolean[] on = new boolean[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = rowName(all[i]);
            on[i] = rows.contains(all[i]);
        }
        dialog(R.string.customize_rows)
                .setMultiChoiceItems(labels, on, (d, i, checked) -> {
                    if (checked) {
                        if (!rows.contains(all[i])) rows.add(all[i]);
                    } else {
                        rows.remove(all[i]);
                    }
                    saveRows();
                })
                .setPositiveButton(R.string.done, null).show();
    }

    /** Pressing a row moves it one place up. */
    private void orderRows() {
        String[] labels = new String[rows.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = (i + 1) + ".  " + rowName(rows.get(i));
        dialog(R.string.order_hint).setItems(labels, (d, i) -> {
            if (i > 0) rows.add(i - 1, rows.remove(i));
            saveRows();
            orderRows();
        }).setPositiveButton(android.R.string.ok, null).show();
    }

    /** Pressing an app moves it one place up, the same as the rows. */
    private void orderFavorites() {
        List<String> names = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        for (String pkg : dockApps) {
            for (Apps.App a : allApps) {
                if (a.pkg.equals(pkg)) {
                    names.add((pkgs.size() + 1) + ".  " + a.label);
                    pkgs.add(pkg);
                }
            }
        }
        dialog(R.string.order_hint).setItems(names.toArray(new String[0]), (d, i) -> {
            if (i > 0) pkgs.add(i - 1, pkgs.remove(i));
            // Apps that are hidden or not installed keep their place at the end, for when they return.
            List<String> next = new ArrayList<>(pkgs);
            for (String pkg : dockApps) if (!next.contains(pkg)) next.add(pkg);
            dockApps = next;
            prefs.edit().putString("dock", String.join(",", next)).apply();
            SharedSettings.touched(this);
            buildRows();
            orderFavorites();
        }).setPositiveButton(android.R.string.ok, null).show();
    }

    /** Whether a package is a tile: installed, launchable and not hidden. */
    private boolean isShown(String pkg) {
        for (Apps.App a : allApps) if (a.pkg.equals(pkg)) return true;
        return false;
    }

    /** The same: a tick saves at once and the row behind the list changes straight away. */
    private void chooseFavorites() {
        String[] labels = new String[allApps.size()];
        boolean[] on = new boolean[labels.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = allApps.get(i).label;
            on[i] = dockApps.contains(allApps.get(i).pkg);
        }
        dialog(R.string.favorites_title)
                .setMultiChoiceItems(labels, on, (d, i, checked) -> {
                    String pkg = allApps.get(i).pkg;
                    List<String> next = new ArrayList<>(dockApps);
                    // Only the favourites on screen count: hidden or missing apps can't be unticked here.
                    int shown = 0;
                    for (String p : next) if (isShown(p)) shown++;
                    if (checked && shown >= GRID_COLUMNS) {
                        ((AlertDialog) d).getListView().setItemChecked(i, false);
                        Toast.makeText(this, R.string.favorites_limit, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (checked) next.add(pkg);
                    else next.remove(pkg);
                    dockApps = next;
                    prefs.edit().putString("dock", String.join(",", next)).apply();
            SharedSettings.touched(this);
                    buildRows();
                })
                .setPositiveButton(R.string.done, null).show();
    }

    private void chooseInputToName() {
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim == null) return;
        List<TvInputInfo> hdmi = hdmiInputs(tim);
        String[] labels = new String[hdmi.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = inputLabel(hdmi.get(i), i);
        dialog(R.string.customize_hdmi).setItems(labels, (d, i) -> nameInput(hdmi.get(i), labels[i])).show();
    }

    private void nameInput(TvInputInfo info, String current) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setText(inputNames.containsKey(portKey(info.getId())) ? current : "");
        edit.setHint(R.string.hdmi_name_hint);
        String key = portKey(info.getId());
        dialog(R.string.customize_hdmi).setView(edit)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = edit.getText().toString().trim();
                    if (name.isEmpty()) {
                        inputNames.remove(key);
                        prefs.edit().remove("input_" + key).apply();
                    } else {
                        inputNames.put(key, name);
                        prefs.edit().putString("input_" + key, name).apply();
                    }
                    buildInputs();
                    buildRows();
                    restoreFocus();
                    chooseIcon(key);
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void chooseIcon(String key) {
        String[] labels = new String[DEVICE_ICON_NAMES.length];
        for (int i = 0; i < labels.length; i++) labels[i] = getString(DEVICE_ICON_NAMES[i]);
        dialog(R.string.choose_icon).setItems(labels, (d, i) -> {
            prefs.edit().putInt("icon_" + key, i).apply();
            buildRows();
            restoreFocus();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private String inputLabel(TvInputInfo info, int index) {
        String given = inputNames.get(portKey(info.getId()));
        if (given != null) return given;
        CharSequence l = info.loadLabel(this);
        String label = l == null || l.length() == 0 ? "HDMI " + (index + 1) : l.toString();
        return label.toUpperCase(Locale.ROOT).contains("HDMI") ? label : "HDMI " + label;
    }

    /** Adds tiles from the first column; the ends of each row hold focus instead of wrapping. */
    private void addRow(List<View> tiles) {
        int cellW = dp(120), cellH = dp(68), colGap = dp(16), rowGap = dp(14);
        for (int i = 0; i < tiles.size(); i++) {
            View t = tiles.get(i);
            final int col = i % GRID_COLUMNS, index = gridTiles.size();
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(col));
            lp.width = cellW;
            lp.height = cellH;
            lp.setMargins(0, 0, col == GRID_COLUMNS - 1 ? 0 : colGap, rowGap);
            final boolean lastInRow = col == GRID_COLUMNS - 1 || i == tiles.size() - 1;
            t.setOnFocusChangeListener(chain(t.getOnFocusChangeListener(), index));
            t.setOnKeyListener((v, keyCode, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                return (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && col == 0)
                        || (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && lastInRow);
            });
            grid.addView(t, lp);
            gridTiles.add(t);
        }
    }

    private View.OnFocusChangeListener chain(View.OnFocusChangeListener inner, int index) {
        return (v, focused) -> {
            if (inner != null) inner.onFocusChange(v, focused);
            if (focused) lastGrid = index;
        };
    }

    /** Every HDMI port, under the name you gave it. */
    private List<View> deviceTiles() {
        List<View> out = new ArrayList<>();
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim == null) return out;
        List<TvInputInfo> hdmi = hdmiInputs(tim);
        for (int i = 0; i < hdmi.size(); i++) {
            TvInputInfo info = hdmi.get(i);
            final String id = info.getId();
            String name = inputLabel(info, i);
            // Icons in blue and amber by turns, as in the design.
            TextTile t = new TextTile(this, name, deviceIcon(portKey(id), name), i % 2 == 0 ? TextTile.SKY : TextTile.AMBER,
                    DOCK_REST_ALPHA, () -> openInput(id));
            t.setOnTileFocused(tile -> stopPreview());
            out.add(t);
        }
        return out;
    }

    /** The icon you picked, or one guessed from the name. */
    private int deviceIcon(String key, String name) {
        int chosen = prefs.getInt("icon_" + key, -1);
        if (chosen >= 0 && chosen < DEVICE_ICONS.length) return DEVICE_ICONS[chosen];
        String n = name.toLowerCase(Locale.ROOT);
        if (n.matches(".*(wii|playstation|ps[345]|xbox|switch|nintendo|console|gioc).*")) return R.drawable.ic_dev_console;
        if (n.matches(".*(decoder|sky|tim|box|dazn|satellit).*")) return R.drawable.ic_dev_decoder;
        if (n.matches(".*(sonos|soundbar|audio|casse|ampli|home cinema).*")) return R.drawable.ic_dev_soundbar;
        if (n.matches(".*(blu.?ray|dvd|lettore|disco).*")) return R.drawable.ic_dev_disc;
        if (n.matches(".*(pc|computer|mac|laptop|notebook).*")) return R.drawable.ic_dev_pc;
        if (n.matches(".*(chromecast|fire|stick|chiavetta|roku|apple tv|shield).*")) return R.drawable.ic_dev_stick;
        return R.drawable.ic_dev_hdmi;
    }

    private static List<TvInputInfo> hdmiInputs(TvInputManager tim) {
        List<TvInputInfo> hdmi = new ArrayList<>();
        for (TvInputInfo info : tim.getTvInputList()) {
            if (info.isPassthroughInput() && info.getType() == TvInputInfo.TYPE_HDMI) hdmi.add(info);
        }
        Collections.sort(hdmi, (a, b) -> a.getId().compareTo(b.getId()));
        return hdmi;
    }

    /** "HW5" from an input id ending in /HW5: the same on every TV of a board. */
    private static String portKey(String inputId) {
        return inputId.substring(inputId.lastIndexOf('/') + 1);
    }

    private void focusGrid(int index) {
        if (gridTiles.isEmpty()) {
            findViewById(R.id.back).requestFocus();
            return;
        }
        gridTiles.get(Math.max(0, Math.min(index, gridTiles.size() - 1))).requestFocus();
    }

    private void restoreFocus() {
        if (appsOpen) focusGrid(lastGrid);
        else focusRows();
    }

    // ---- the apps panel ---------------------------------------------------------------------------

    private void openApps() {
        if (appsOpen) return;
        appsOpen = true;
        appsLayer.setAlpha(0f);
        appsLayer.setTranslationY(dp(16));
        appsLayer.setVisibility(View.VISIBLE);
        appsLayer.animate().alpha(1f).translationY(0f).setDuration(220).start();
        homeLayer.animate().alpha(0f).setDuration(160)
                .withEndAction(() -> homeLayer.setVisibility(View.INVISIBLE)).start();
        stopPreview();
        lastGrid = 0;
        findViewById(R.id.appsScroll).scrollTo(0, 0);
        focusGrid(lastGrid);
    }

    private void closeApps() {
        if (!appsOpen) return;
        appsOpen = false;
        homeLayer.setVisibility(View.VISIBLE);
        homeLayer.animate().alpha(1f).setDuration(220).start();
        appsLayer.animate().alpha(0f).translationY(dp(16)).setDuration(160)
                .withEndAction(() -> appsLayer.setVisibility(View.GONE)).start();
        focusRows();
    }

    // ---- inputs -----------------------------------------------------------------------------------

    /** What the input chips were last built from, so a resume with the same inputs keeps them. */
    private List<String> inputsKey = Collections.emptyList();

    /**
     * Live TV, the HDMI ports in order, and USB media. Checked on every resume and rebuilt only
     * when they change: each chip costs about 4 ms to create.
     */
    private void buildInputs() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<String> key = new ArrayList<>();

        boolean kids = Kids.on(this);
        Intent liveTv = getPackageManager().getLeanbackLaunchIntentForPackage(liveTvPkg);
        if (liveTv != null && (!kids || Kids.channels(this))) {
            labels.add(getString(R.string.live_tv));
            actions.add(() -> open(liveTv));
            key.add(String.valueOf(liveTv.getComponent()));
        }

        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim != null && (!kids || Kids.inputs(this))) {
            List<TvInputInfo> hdmi = hdmiInputs(tim);
            for (int i = 0; i < hdmi.size(); i++) {
                TvInputInfo info = hdmi.get(i);
                final String id = info.getId();
                String label = inputLabel(info, i);
                labels.add(label);
                actions.add(() -> openInput(id));
                key.add(id);
            }
        }

        Intent usb = getPackageManager().getLeanbackLaunchIntentForPackage(usbPkg);
        if (usb != null && (!kids || Kids.inputs(this))) {
            labels.add(getString(R.string.usb));
            actions.add(() -> open(usb));
            key.add(String.valueOf(usb.getComponent()));
        }

        key.addAll(labels);
        if (key.equals(inputsKey)) return;
        inputsKey = key;

        while (inputs.getChildCount() > 1) inputs.removeViewAt(1);
        for (int i = 0; i < labels.size(); i++) addInputChip(labels.get(i), actions.get(i));

        // Bottom of the screen: Down stays put.
        for (int i = 1; i < inputs.getChildCount(); i++) {
            inputs.getChildAt(i).setOnKeyListener((v, keyCode, e) ->
                    e.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN);
        }
    }

    private void addInputChip(String label, Runnable action) {
        TextView chip = new TextView(this, null, 0, R.style.Chip);
        chip.setText(label);
        chip.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
        lp.setMarginStart(dp(8));
        inputs.addView(chip, lp);
    }

    /** The standard way to switch to an HDMI port: VIEW its passthrough channel, which Live TV handles. */
    private void openInput(String inputId) {
        Uri uri = TvContract.buildChannelUriForPassthroughInput(inputId);
        open(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel"));
    }

    private void open(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private List<String> list(int resId) {
        return split(getString(resId));
    }

    private static List<String> split(String csv) {
        List<String> out = new ArrayList<>();
        for (String s : csv.split(",")) if (!s.trim().isEmpty()) out.add(s.trim());
        return out;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}
