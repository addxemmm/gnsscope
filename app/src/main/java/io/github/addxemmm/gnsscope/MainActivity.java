package io.github.addxemmm.gnsscope;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.GnssAutomaticGainControl;
import android.location.GnssMeasurement;
import android.location.GnssMeasurementsEvent;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.OnNmeaMessageListener;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public class MainActivity extends Activity {
    private static final int REQ_LOCATION = 42;
    private static final int REQ_NOTIFICATIONS = 43;
    public static final String ACTION_START = "io.github.addxemmm.gnsscope.action.START";
    public static final String ACTION_STOP = "io.github.addxemmm.gnsscope.action.STOP";
    public static final String ACTION_SNAPSHOT = "io.github.addxemmm.gnsscope.action.SNAPSHOT";
    public static final String ACTION_EXPORT_NMEA = "io.github.addxemmm.gnsscope.action.EXPORT_NMEA";
    public static final String ACTION_CLEAR_AIDING =
            "io.github.addxemmm.gnsscope.action.CLEAR_AIDING";
    public static final String EXTRA_TAG = "tag";
    public static final String EXTRA_RAW_MEAS = "raw_meas";
    public static final String EXTRA_AUTO_START = "auto_start";
    public static final String EXTRA_KEEP_SCREEN_ON = "keep_screen_on";
    private static final String TAG = "GNSSCOPE";
    private static final String TAG_NMEA = "GNSSCOPE_NMEA";
    private static final int BG = 0xFF07111F;
    private static final int CARD = 0xFF0E1A2B;
    private static final int TEXT = 0xFFE8F1FF;
    private static final int MUTED = 0xFF8FA3BF;
    private static final int ACCENT = 0xFF22D3EE;
    private static final int GOOD = 0xFF4ADE80;
    private static final int WARN = 0xFFFBBF24;
    private static final int BAD = 0xFFF87171;

    private LocationManager locationManager;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean running;
    private boolean wantRunning = true;
    private SharedPreferences prefs;
    private Spinner timezoneSpinner;
    private int tzOffsetMin = -480;
    private boolean tzUserSet;
    private String sessionTag = "";
    private long lastLocationMs = 0L;
    private final Map<String, Boolean> filters = new LinkedHashMap<>();
    private static final String[] SYSTEMS = {"GPS", "GAL", "BDS", "GLO", "QZS", "SBA", "NAV", "UNK"};
    private long lastNmeaEpochMs = 0L;
    private BufferedWriter sessionLog;
    private File sessionFile;
    private long lastStateLogMs = 0L;
    private long lastSatLogMs = 0L;
    private int lastLoggedFix = -1;
    private TextView tileFix;
    private TextView tileUsed;
    private TextView tileCn0;
    private TextView tileAcc;
    private TextView tileSpeed;
    private TextView tileHeading;
    private TextView tileFixMode;
    private TextView tileGgaSats;
    private double nmeaSpeedMps = 0;
    private double nmeaBearingDeg = 0;
    private boolean hasNmeaMotion = false;
    private LinearLayout[] tabPanels;
    private TextView[] tabButtons;
    private int activeTab = 0;
    private float touchDownX;
    private float touchDownY;
    private long touchDownTime;

    private TextView statusView;
    private TextView positionView;
    private TextView timeView;
    private TextView constellationView;
    private TextView satHeaderView;
    private LinearLayout satList;
    private TextView signalSummaryView;
    private TextView signalHeaderView;
    private LinearLayout signalList;
    private TextView nmeaView;
    private TextView fileView;
    private Button startButton;

    private final List<Sat> sats = new ArrayList<>();
    private final Map<String, Sig> signals = new LinkedHashMap<>();
    private static final long SIGNAL_STALE_MS = 10_000L;
    private int measurementCapability = -1;
    private long lastMeasureLogMs = 0L;
    private long lastRawMeasLogMs = 0L;
    private boolean rawMeas = false;
    private int fixSatellites = 0;
    private int fixType = 0;
    private int visibleCount = 0;
    private long lastStatusMs = 0;
    private Location lastLocation;

    private String lastGgaTime = "";
    private String lastRmcDate = "";
    private String lastNmeaUtc = "";
    private String lastNmeaType = "";
    private int lastGgaQuality = -1;
    private int lastGgaUsedSats = 0;
    private double lastGgaHdop = 0;
    private String lastRmcMode = "";
    private final List<String> nmeaLines = new ArrayList<>();

    private static final class Sat {
        String system;
        int svid;
        float cn0;
        float el;
        float az;
        float freqMhz;
        String band;
        boolean used;
        boolean eph;
        boolean alm;
    }

    private static final class Sig {
        String system;
        int svid;
        String band;
        float freqMhz;
        float cn0;
        long seenMs;
        boolean measured;
    }

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            lastLocation = location;
            lastLocationMs = System.currentTimeMillis();
            render();
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {}

        @Override
        public void onProviderEnabled(String provider) {
            render();
        }

        @Override
        public void onProviderDisabled(String provider) {
            render();
        }
    };

    private final GnssStatus.Callback gnssCallback = new GnssStatus.Callback() {
        @Override
        public void onStarted() {
            if (statusView != null) statusView.setText("GNSS 已启动，等待卫星…");
        }

        @Override
        public void onStopped() {
            if (statusView != null) statusView.setText("GNSS 已停止");
        }

        @Override
        public void onFirstFix(int ttffMillis) {
            if (statusView != null) statusView.setText("首次定位 TTFF " + ttffMillis + " ms");
        }

        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            updateSatellites(status);
            render();
        }
    };

    private final GnssMeasurementsEvent.Callback measurementsCallback =
            new GnssMeasurementsEvent.Callback() {
        @Override
        public void onGnssMeasurementsReceived(GnssMeasurementsEvent event) {
            long now = System.currentTimeMillis();
            if (now - lastMeasureLogMs >= 5000L) {
                lastMeasureLogMs = now;
                Log.i(TAG, "MEASURE event n=" + event.getMeasurements().size() +
                        " signals=" + signals.size());
            }
            for (GnssMeasurement measurement : event.getMeasurements()) {
                if (Build.VERSION.SDK_INT < 26 || !measurement.hasCarrierFrequencyHz()) continue;
                String system = systemName(measurement.getConstellationType());
                if ("UNK".equals(system)) continue;
                float mhz = measurement.getCarrierFrequencyHz() / 1_000_000f;
                String band = bandOf(system, mhz);
                if ("?".equals(band)) continue;
                Sig sig = new Sig();
                sig.system = system;
                sig.svid = measurement.getSvid();
                sig.band = band;
                sig.freqMhz = mhz;
                sig.cn0 = (float) measurement.getCn0DbHz();
                sig.seenMs = now;
                sig.measured = true;
                signals.put(sigKey(system, sig.svid, band), sig);
            }
            pruneSignals(now);
            if (rawMeas) logMeasurements(event, now);
        }

        @Override
        public void onStatusChanged(int status) {
            Log.i(TAG, "MEASURE status=" + status);
        }
    };

    private final OnNmeaMessageListener nmeaListener = new OnNmeaMessageListener() {
        @Override
        public void onNmeaMessage(String message, long timestamp) {
            if (message == null) return;
            synchronized (nmeaLines) {
                nmeaLines.add(message.trim());
                while (nmeaLines.size() > 120) nmeaLines.remove(0);
                parseNmea(message.trim());
            }
            logNmea(message.trim());
            render();
        }
    };

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchDownX = ev.getX();
            touchDownY = ev.getY();
            touchDownTime = ev.getEventTime();
        }
        boolean handled = super.dispatchTouchEvent(ev);
        if (ev.getActionMasked() == MotionEvent.ACTION_UP && tabButtons != null) {
            float dx = ev.getX() - touchDownX;
            float dy = ev.getY() - touchDownY;
            long dt = ev.getEventTime() - touchDownTime;
            float absX = Math.abs(dx);
            float absY = Math.abs(dy);
            if (absX > dp(70) && absX > absY * 1.5f && dt < 700L) {
                int target = activeTab + (dx < 0 ? 1 : -1);
                target = Math.max(0, Math.min(tabButtons.length - 1, target));
                if (target != activeTab) {
                    switchTab(target);
                    return true;
                }
            }
        }
        return handled;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        prefs = getSharedPreferences("gnss_probe", MODE_PRIVATE);
        tzUserSet = prefs.getBoolean("tz_user_set", false);
        tzOffsetMin = tzUserSet
                ? prefs.getInt("tz_offset_min", defaultTimezoneOffsetMin())
                : defaultTimezoneOffsetMin();
        for (String s : SYSTEMS) filters.put(s, prefs.getBoolean("filter_" + s, true));
        rawMeas = prefs.getBoolean("raw_meas", false);
        buildUi();
        boolean handled = handleIntent(getIntent());
        if (!handled) {
            if (hasPermission()) startGnss();
            else requestLocationPermission();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wantRunning && hasPermission() && !running) startGnss();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Capture is owned by the activity + foreground service.  Keeping the
        // session alive here lets a validation run continue with the screen off
        // or while the user switches to another app.  onDestroy() still closes
        // the NDJSON file cleanly.
    }

    @Override
    protected void onDestroy() {
        if (running) stopGnss(false);
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (hasPermission()) startGnss();
            else Toast.makeText(this, "需要定位权限才能读取 GNSS", Toast.LENGTH_LONG).show();
        }
    }

    /** Handle an adb/automation intent.  Returns true when the intent was an explicit command. */
    private boolean handleIntent(Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        String tag = intent.getStringExtra(EXTRA_TAG);
        boolean tagChanged = tag != null && !tag.isEmpty() && !tag.equals(sessionTag);
        if (tag != null && !tag.isEmpty()) {
            sessionTag = tag;
        }
        if (intent.getBooleanExtra(EXTRA_KEEP_SCREEN_ON, false)) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (intent.hasExtra(EXTRA_RAW_MEAS)) {
            rawMeas = intent.getBooleanExtra(EXTRA_RAW_MEAS, rawMeas);
            prefs.edit().putBoolean("raw_meas", rawMeas).apply();
            Log.i(TAG, "INTENT raw_meas=" + rawMeas);
        }
        if (ACTION_CLEAR_AIDING.equals(action)) {
            // An automation command must not itself begin a capture: onResume()
            // would otherwise auto-start a session with an empty tag.
            if (!running) wantRunning = false;
            clearAiding();
            return true;
        }
        if (ACTION_STOP.equals(action)) {
            wantRunning = false;
            if (running) {
                stopGnss(true);
            } else {
                closeSessionLog();
                stopCaptureService();
                statusView.setText("已停止采集");
            }
            Log.i(TAG, "INTENT STOP tag=" + sessionTag);
            return true;
        }
        if (ACTION_SNAPSHOT.equals(action)) {
            saveSnapshot();
            Log.i(TAG, "INTENT SNAPSHOT tag=" + sessionTag);
            return !intent.getBooleanExtra(EXTRA_AUTO_START, false);
        }
        if (ACTION_EXPORT_NMEA.equals(action)) {
            exportNmea();
            Log.i(TAG, "INTENT EXPORT_NMEA tag=" + sessionTag);
            return !intent.getBooleanExtra(EXTRA_AUTO_START, false);
        }
        if (ACTION_START.equals(action) || intent.getBooleanExtra(EXTRA_AUTO_START, false)) {
            wantRunning = true;
            boolean wasRunning = running;
            Log.i(TAG, "INTENT START tag=" + sessionTag);
            if (!hasPermission()) requestLocationPermission();
            else startGnss();
            if (wasRunning && running && tagChanged) {
                closeSessionLog();
                openSessionLog();
                startCaptureService();
            }
            return true;
        }
        return false;
    }

    private void clearAiding() {
        boolean ok = false;
        try {
            if (locationManager == null) {
                locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
            }
            if (locationManager != null) {
                ok = locationManager.sendExtraCommand(
                        LocationManager.GPS_PROVIDER, "delete_aiding_data", null);
            }
        } catch (SecurityException e) {
            Log.w(TAG, "CLEAR_AIDING permission denied", e);
        } catch (Exception e) {
            Log.w(TAG, "CLEAR_AIDING failed", e);
        }
        Log.i(TAG, "CLEAR_AIDING ok=" + ok);
        try {
            JSONObject o = new JSONObject();
            o.put("type", "clear_aiding");
            o.put("utc", formatUtc(System.currentTimeMillis()));
            o.put("ok", ok);
            o.put("tag", sessionTag);
            writeSession(o);
        } catch (Exception e) {
            Log.w(TAG, "clear aiding log failed", e);
        }
        if (statusView != null) {
            statusView.setText(ok ? "已清除 GNSS 辅助数据" : "清除 GNSS 辅助数据失败");
        }
    }

    /** Compact per-epoch GnssMeasurement summary, capped at 1 Hz and only when rawMeas is on. */
    private void logMeasurements(GnssMeasurementsEvent event, long nowMs) {
        if (nowMs - lastRawMeasLogMs < 1000L) return;
        lastRawMeasLogMs = nowMs;
        try {
            JSONObject o = new JSONObject();
            o.put("type", "measurement");
            o.put("utc", formatUtc(nowMs));
            if (event.getClock() != null) o.put("clock_ns", event.getClock().getTimeNanos());
            Double eventAgc = null;
            if (Build.VERSION.SDK_INT >= 33) {
                for (GnssAutomaticGainControl agc : event.getGnssAutomaticGainControls()) {
                    double level = agc.getLevelDb();
                    if (!Double.isNaN(level)) {
                        eventAgc = eventAgc == null ? level : Math.max(eventAgc, level);
                    }
                }
            }
            JSONArray arr = new JSONArray();
            for (GnssMeasurement m : event.getMeasurements()) {
                JSONObject sat = new JSONObject();
                sat.put("sys", systemName(m.getConstellationType()));
                sat.put("svid", m.getSvid());
                if (m.hasCarrierFrequencyHz()) sat.put("freq_hz", m.getCarrierFrequencyHz());
                sat.put("cn0", m.getCn0DbHz());
                double prRate = m.getPseudorangeRateMetersPerSecond();
                if (!Double.isNaN(prRate)) sat.put("pr_rate", prRate);
                sat.put("adr_state", m.getAccumulatedDeltaRangeState());
                Double satAgc = null;
                if (Build.VERSION.SDK_INT >= 26 && m.hasAutomaticGainControlLevelDb()) {
                    double level = m.getAutomaticGainControlLevelDb();
                    if (!Double.isNaN(level)) satAgc = level;
                }
                if (satAgc != null) {
                    sat.put("agc_db", satAgc);
                    if (eventAgc == null) eventAgc = satAgc;
                }
                arr.put(sat);
            }
            if (eventAgc != null) o.put("agc_db", eventAgc);
            o.put("sats", arr);
            Log.i(TAG, "MEASURE_RAW n=" + arr.length() + " agc_db=" + eventAgc);
            writeSession(o);
        } catch (Exception e) {
            Log.w(TAG, "raw measurement log failed", e);
        }
    }

    private void requestLocationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQ_LOCATION);
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
        }
    }

    private boolean hasPermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private static int defaultTimezoneOffsetMin() {
        int minutes = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000;
        int snapped = Math.round(minutes / 30.0f) * 30;
        return Math.max(-720, Math.min(840, snapped));
    }

    private void startGnss() {
        if (running) return;
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null) {
            statusView.setText("设备没有 LocationManager");
            return;
        }
        try {
            locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper());
            locationManager.registerGnssStatusCallback(gnssCallback, ui);
            locationManager.addNmeaListener(nmeaListener, ui);
            signals.clear();
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    measurementCapability = locationManager.getGnssCapabilities().hasMeasurements() ? 1 : 0;
                } catch (Exception e) {
                    measurementCapability = -1;
                }
            }
            Log.i(TAG, "GNSS measurements capability=" + measurementCapability);
            try {
                locationManager.registerGnssMeasurementsCallback(measurementsCallback, ui);
            } catch (Exception e) {
                Log.w(TAG, "GNSS measurements unavailable", e);
            }
            running = true;
            wantRunning = true;
            startButton.setText("停止采集");
            styleAction(startButton, BAD, TEXT);
            statusView.setText("采集中 · 等待 GNSS fix");
            openSessionLog();
            startCaptureService();
            requestNotificationPermissionIfNeeded();
        } catch (SecurityException e) {
            statusView.setText("权限错误: " + e.getMessage());
        }
    }

    private void startCaptureService() {
        try {
            Intent intent = new Intent(this, GnssCaptureService.class);
            intent.putExtra(EXTRA_TAG, sessionTag);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
            else startService(intent);
        } catch (Exception e) {
            Log.w(TAG, "start capture service failed", e);
        }
    }

    private void stopCaptureService() {
        try {
            stopService(new Intent(this, GnssCaptureService.class));
        } catch (Exception e) {
            Log.w(TAG, "stop capture service failed", e);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
    }

    private void stopGnss(boolean userAction) {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(locationListener);
                locationManager.unregisterGnssStatusCallback(gnssCallback);
                locationManager.removeNmeaListener(nmeaListener);
                locationManager.unregisterGnssMeasurementsCallback(measurementsCallback);
            } catch (Exception ignored) {
            }
        }
        running = false;
        if (userAction) wantRunning = false;
        closeSessionLog();
        stopCaptureService();
        startButton.setText("开始采集");
        styleAction(startButton, ACCENT, BG);
        statusView.setText("已停止采集");
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF07111F, 0xFF0A1728, 0xFF07111F});
        root.setBackground(bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(10), dp(18), dp(6));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("GNSScope", 21, TEXT, true);
        title.setLetterSpacing(0.06f);
        titles.addView(title);
        TextView subtitle = text("星镜 · 实时卫星 / 定位 / NMEA 分析", 10, MUTED, false);
        subtitle.setPadding(0, dp(1), 0, 0);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusView = text("● 启动中", 11, ACCENT, true);
        statusView.setGravity(Gravity.CENTER_VERTICAL);
        statusView.setPadding(dp(10), dp(7), dp(10), dp(7));
        header.addView(statusView);
        root.addView(header);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(12), dp(2), dp(12), dp(6));
        tabButtons = new TextView[5];
        String[] labels = {"概览", "卫星", "信号", "日志", "设置"};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView tab = text(labels[i], 12, MUTED, true);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, dp(9), 0, dp(9));
            tab.setOnClickListener(v -> switchTab(index));
            tabs.addView(tab, new LinearLayout.LayoutParams(0, dp(38), 1f));
            tabButtons[i] = tab;
        }
        root.addView(tabs);

        FrameLayout host = new FrameLayout(this);
        root.addView(host, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        tabPanels = new LinearLayout[5];
        tabPanels[0] = buildOverviewPanel();
        tabPanels[1] = buildSatPanel();
        tabPanels[2] = buildSignalPanel();
        tabPanels[3] = buildLogPanel();
        tabPanels[4] = buildSettingsPanel();
        for (int i = 0; i < tabPanels.length; i++) {
            host.addView(tabPanels[i], new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(12), dp(8), dp(12), dp(12));
        GradientDrawable bottomBg = new GradientDrawable();
        bottomBg.setColor(0xF20A1626);
        bottom.setBackground(bottomBg);
        startButton = new Button(this);
        startButton.setAllCaps(false);
        startButton.setText("停止采集");
        startButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        styleAction(startButton, ACCENT, BG);
        startButton.setOnClickListener(v -> {
            if (running) stopGnss(true);
            else startGnss();
        });
        Button snapshot = new Button(this);
        snapshot.setAllCaps(false);
        snapshot.setText("保存快照");
        snapshot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        styleAction(snapshot, 0xFF172A42, TEXT);
        snapshot.setOnClickListener(v -> saveSnapshot());
        bottom.addView(startButton, new LinearLayout.LayoutParams(0, dp(46), 2f));
        LinearLayout.LayoutParams snapLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        snapLp.leftMargin = dp(8);
        bottom.addView(snapshot, snapLp);
        root.addView(bottom);

        setContentView(root);
        switchTab(0);
    }

    private LinearLayout panelBody() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(8), dp(14), dp(22));
        return body;
    }

    private LinearLayout scrollPanel(LinearLayout body) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrapper;
    }

    private LinearLayout buildOverviewPanel() {
        LinearLayout body = panelBody();
        body.setPadding(dp(12), dp(4), dp(12), dp(8));
        body.addView(buildSummaryGrid());
        positionView = text("—", 11, TEXT, false);
        positionView.setTypeface(Typeface.MONOSPACE);
        positionView.setTextIsSelectable(true);
        body.addView(card("定位 / 运动", positionView, true));
        timeView = text("—", 11, TEXT, false);
        timeView.setTypeface(Typeface.MONOSPACE);
        timeView.setTextIsSelectable(true);
        body.addView(card("时间 / 信号质量", timeView, true));
        constellationView = text("—", 11, TEXT, false);
        constellationView.setTypeface(Typeface.MONOSPACE);
        constellationView.setTextIsSelectable(true);
        body.addView(card("星座 / 信号（参与/可见）", constellationView, true));
        TextView hint = text("← 左右滑动切换页签 →", 10, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(16), 0, dp(4));
        body.addView(hint);
        return scrollPanel(body);
    }

    private LinearLayout buildSatPanel() {
        LinearLayout body = panelBody();
        body.addView(card("星座筛选（只显示勾选的系统）", buildFilterBox()));
        satHeaderView = text("", 11, MUTED, false);
        satHeaderView.setTypeface(Typeface.MONOSPACE);
        satList = new LinearLayout(this);
        satList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout satCardBody = new LinearLayout(this);
        satCardBody.setOrientation(LinearLayout.VERTICAL);
        satCardBody.addView(satHeaderView);
        satCardBody.addView(satList);
        body.addView(card("卫星列表", satCardBody));
        return scrollPanel(body);
    }

    private LinearLayout buildSignalPanel() {
        LinearLayout body = panelBody();
        signalSummaryView = text("—", 11, TEXT, false);
        signalSummaryView.setTypeface(Typeface.MONOSPACE);
        signalSummaryView.setTextIsSelectable(true);
        body.addView(card("最终定位信号", signalSummaryView));

        signalHeaderView = text("", 10, MUTED, false);
        signalHeaderView.setTypeface(Typeface.MONOSPACE);
        signalList = new LinearLayout(this);
        signalList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout listBody = new LinearLayout(this);
        listBody.setOrientation(LinearLayout.VERTICAL);
        listBody.addView(signalHeaderView);
        listBody.addView(signalList);
        body.addView(card("每颗卫星的协议 / 频点", listBody));

        TextView note = text(
                "协议 = 卫星信号频段，例如 GPS L1 / L5、Galileo E1 / E5a、BeiDou B1I / B2a。\n\n" +
                "频段来自 Android GnssStatus 载波频率，并用 GnssMeasurement 与 NMEA GSV 的 Signal ID " +
                "补充同一颗卫星的多频信号；部分机型或系统版本只上报单频，此时只能看到该卫星的主频点。\n\n" +
                "FIX = Android 明确标记该卫星参与定位；SAT = 该卫星参与定位，" +
                "但 Android 没有单独标记这个频点（同星多频无法区分）；- = 未参与定位。",
                10, MUTED, false);
        note.setLineSpacing(0f, 1.25f);
        body.addView(card("说明", note));
        return scrollPanel(body);
    }

    private LinearLayout buildLogPanel() {
        LinearLayout body = panelBody();
        nmeaView = text("—", 10, MUTED, false);
        nmeaView.setTypeface(Typeface.MONOSPACE);
        nmeaView.setTextIsSelectable(true);
        nmeaView.setMaxLines(60);
        body.addView(card("NMEA 输出（最近 60 行）", nmeaView));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button export = new Button(this);
        export.setAllCaps(false);
        export.setText("导出 NMEA");
        export.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        styleAction(export, 0xFF172A42, TEXT);
        export.setOnClickListener(v -> exportNmea());
        Button logcat = new Button(this);
        logcat.setAllCaps(false);
        logcat.setText("复制 logcat 命令");
        logcat.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        styleAction(logcat, 0xFF172A42, TEXT);
        logcat.setOnClickListener(v -> copyLogcat());
        actions.addView(export, new LinearLayout.LayoutParams(0, dp(40), 1f));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        llp.leftMargin = dp(8);
        actions.addView(logcat, llp);
        body.addView(actions);

        fileView = text("", 10, MUTED, false);
        fileView.setPadding(dp(2), dp(8), dp(2), 0);
        fileView.setTextIsSelectable(true);
        body.addView(card("日志文件", buildLogInfoBox()));
        return scrollPanel(body);
    }

    private LinearLayout buildLogInfoBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(fileView);
        TextView cmd = text("adb logcat -s GNSSCOPE GNSSCOPE_NMEA", 10, ACCENT, false);
        cmd.setTypeface(Typeface.MONOSPACE);
        cmd.setPadding(0, dp(6), 0, 0);
        box.addView(cmd);
        return box;
    }

    private LinearLayout buildSettingsPanel() {
        LinearLayout body = panelBody();
        body.addView(card("显示时区", buildTimezoneBox()));
        body.addView(card("原始观测 (raw_meas)", buildRawMeasBox()));
        TextView info = text("", 12, TEXT, false);
        info.setText("采集日志会自动写入：\n" +
                getExternalFilesDir(null) + "/logs/\n\n" +
                "logcat 过滤：\nGNSSCOPE\nGNSSCOPE_NMEA\n\n" +
                "手势：左右滑动切换页签。\n" +
                "时区只影响显示，不改变导航电文时间。");
        info.setTypeface(Typeface.MONOSPACE);
        info.setTextIsSelectable(true);
        body.addView(card("日志与说明", info));
        return scrollPanel(body);
    }

    private LinearLayout buildRawMeasBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        CheckBox cb = new CheckBox(this);
        cb.setText("记录 GnssMeasurement NDJSON（C/N0 / 多普勒 / ADR / AGC）");
        cb.setTextColor(TEXT);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        cb.setChecked(rawMeas);
        cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
            rawMeas = isChecked;
            prefs.edit().putBoolean("raw_meas", isChecked).apply();
            Log.i(TAG, "RAW_MEAS toggle=" + isChecked);
        });
        box.addView(cb);
        TextView hint = text("adb: -a ...ACTION.START --ez raw_meas true", 10, MUTED, false);
        hint.setTypeface(Typeface.MONOSPACE);
        box.addView(hint);
        return box;
    }

    private LinearLayout buildTimezoneBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text("时区", 12, MUTED, false);
        label.setPadding(0, 0, dp(10), 0);
        box.addView(label);
        timezoneSpinner = new Spinner(this);
        List<String> labels = new ArrayList<>();
        for (int off = -720; off <= 840; off += 30) labels.add(offsetLabel(off));
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        timezoneSpinner.setAdapter(adapter);
        int selected = (tzOffsetMin + 720) / 30;
        selected = Math.max(0, Math.min(labels.size() - 1, selected));
        timezoneSpinner.setSelection(selected);
        timezoneSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                int value = -720 + position * 30;
                if (value != tzOffsetMin) {
                    tzOffsetMin = value;
                    tzUserSet = true;
                    prefs.edit().putInt("tz_offset_min", tzOffsetMin)
                            .putBoolean("tz_user_set", true).apply();
                    render();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        box.addView(timezoneSpinner, new LinearLayout.LayoutParams(0, dp(42), 1f));
        return box;
    }

    private void switchTab(int index) {
        activeTab = index;
        for (int i = 0; i < tabPanels.length; i++) {
            tabPanels[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            styleTab(tabButtons[i], i == index);
        }
    }

    private void styleTab(TextView tab, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        bg.setColor(active ? 0xFF12233A : Color.TRANSPARENT);
        tab.setBackground(bg);
        tab.setTextColor(active ? ACCENT : MUTED);
    }

    private void styleAction(Button button, int bgColor, int textColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(11));
        bg.setColor(bgColor);
        button.setBackground(bg);
        button.setTextColor(textColor);
        button.setAllCaps(false);
    }

    private void copyLogcat() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText(
                "logcat", "adb logcat -s GNSSCOPE GNSSCOPE_NMEA"));
        Toast.makeText(this, "logcat 命令已复制", Toast.LENGTH_SHORT).show();
    }

    private LinearLayout buildTimeBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(timeView);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);
        TextView label = text("显示时区", 12, MUTED, false);
        label.setPadding(0, 0, dp(10), 0);
        row.addView(label);
        timezoneSpinner = new Spinner(this);
        List<String> labels = new ArrayList<>();
        for (int off = -720; off <= 840; off += 30) labels.add(offsetLabel(off));
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        timezoneSpinner.setAdapter(adapter);
        int selected = (tzOffsetMin + 720) / 30;
        selected = Math.max(0, Math.min(labels.size() - 1, selected));
        timezoneSpinner.setSelection(selected);
        timezoneSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                int value = -720 + position * 30;
                if (value != tzOffsetMin) {
                    tzOffsetMin = value;
                    tzUserSet = true;
                    prefs.edit().putInt("tz_offset_min", tzOffsetMin)
                            .putBoolean("tz_user_set", true).apply();
                    render();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        row.addView(timezoneSpinner, new LinearLayout.LayoutParams(0, dp(42), 1f));
        box.addView(row);
        return box;
    }

    private String offsetLabel(int offsetMin) {
        int sign = offsetMin >= 0 ? 1 : -1;
        int abs = Math.abs(offsetMin);
        int h = abs / 60;
        int m = abs % 60;
        return m == 0 ? String.format(Locale.US, "UTC%+d", sign * h)
                : String.format(Locale.US, "UTC%+d:%02d", sign * h, m);
    }

    private LinearLayout buildSummaryGrid() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        tileFix = addTile(row1, "定位", "—", GOOD);
        tileUsed = addTile(row1, "卫星 用/见", "0/0", ACCENT);
        tileFixMode = addTile(row1, "解算", "—", TEXT);
        tileFixMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tileGgaSats = addTile(row1, "GGA", "—", TEXT);
        tileSpeed = addTile(row2, "速度 km/h", "—", TEXT);
        tileHeading = addTile(row2, "方向", "—", TEXT);
        tileCn0 = addTile(row2, "C/N0", "—", TEXT);
        tileAcc = addTile(row2, "精度 m", "—", TEXT);
        wrap.addView(row1);
        wrap.addView(row2);
        return wrap;
    }

    private TextView addTile(LinearLayout row, String label, String value, int valueColor) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(8), dp(5), dp(8), dp(5));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF12233A);
        bg.setCornerRadius(dp(12));
        bg.setStroke(1, 0xFF1E3652);
        tile.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(60), 1f);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        tile.setLayoutParams(lp);
        TextView labelView = text(label, 9, MUTED, false);
        labelView.setLetterSpacing(0.06f);
        labelView.setSingleLine(true);
        tile.addView(labelView);
        TextView valueView = text(value, 16, valueColor, true);
        valueView.setPadding(0, dp(1), 0, 0);
        valueView.setSingleLine(true);
        tile.addView(valueView);
        row.addView(tile);
        return valueView;
    }

    private LinearLayout buildFilterBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"GPS", "Galileo", "BeiDou", "GLONASS", "QZSS", "SBAS", "NavIC", "未知"};
        String[] codes = {"GPS", "GAL", "BDS", "GLO", "QZS", "SBA", "NAV", "UNK"};
        for (int i = 0; i < codes.length; i++) {
            final String code = codes[i];
            CheckBox cb = new CheckBox(this);
            cb.setText(labels[i]);
            cb.setTextColor(TEXT);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            cb.setChecked(Boolean.TRUE.equals(filters.get(code)));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                filters.put(code, isChecked);
                prefs.edit().putBoolean("filter_" + code, isChecked).apply();
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            cb.setLayoutParams(lp);
            (i < 4 ? row1 : row2).addView(cb);
        }
        box.addView(row1);
        box.addView(row2);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button all = new Button(this);
        all.setText("全选");
        all.setAllCaps(false);
        all.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        all.setOnClickListener(v -> setAllFilters(true));
        Button none = new Button(this);
        none.setText("全不选");
        none.setAllCaps(false);
        none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        none.setOnClickListener(v -> setAllFilters(false));
        actions.addView(all, new LinearLayout.LayoutParams(0, dp(38), 1f));
        actions.addView(none, new LinearLayout.LayoutParams(0, dp(38), 1f));
        box.addView(actions);
        return box;
    }

    private void setAllFilters(boolean enabled) {
        for (String s : SYSTEMS) {
            filters.put(s, enabled);
            prefs.edit().putBoolean("filter_" + s, enabled).apply();
        }
        // Rebuild the checkboxes by recreating the activity view state.
        recreate();
    }

    private boolean isVisibleSystem(String system) {
        return Boolean.TRUE.equals(filters.get(system));
    }

    private LinearLayout card(String title, View content) {
        return card(title, content, false);
    }

    private LinearLayout card(String title, View content, boolean compact) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int padH = compact ? 11 : 14;
        int padV = compact ? 9 : 12;
        card.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(compact ? 13 : 16));
        bg.setStroke(1, 0xFF1B2B42);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(compact ? 6 : 10);
        card.setLayoutParams(lp);
        TextView heading = text(title, compact ? 10 : 11, MUTED, true);
        heading.setLetterSpacing(0.1f);
        card.addView(heading);
        card.addView(content);
        return card;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setLineSpacing(0f, 1.15f);
        return view;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void updateSatellites(GnssStatus status) {
        List<Sat> parsed = new ArrayList<>();
        int count = status.getSatelliteCount();
        Set<String> visibleKeys = new HashSet<>();
        Set<String> usedKeys = new HashSet<>();
        for (int i = 0; i < count; i++) {
            Sat sat = new Sat();
            int type = status.getConstellationType(i);
            sat.system = systemName(type);
            sat.svid = status.getSvid(i);
            sat.cn0 = status.getCn0DbHz(i);
            sat.el = status.getElevationDegrees(i);
            sat.az = status.getAzimuthDegrees(i);
            sat.used = status.usedInFix(i);
            if (Build.VERSION.SDK_INT >= 26) {
                sat.eph = status.hasEphemerisData(i);
                sat.alm = status.hasAlmanacData(i);
                if (status.hasCarrierFrequencyHz(i)) {
                    sat.freqMhz = status.getCarrierFrequencyHz(i) / 1_000_000f;
                }
            }
            sat.band = bandOf(sat.system, sat.freqMhz);
            if (!isVisibleSystem(sat.system)) continue;
            String key = satKey(sat.system, sat.svid);
            visibleKeys.add(key);
            if (sat.used) usedKeys.add(key);
            parsed.add(sat);
        }
        parsed.sort(Comparator
                .comparing((Sat s) -> !s.used)
                .thenComparing(s -> s.system)
                .thenComparingInt(s -> s.svid));
        sats.clear();
        sats.addAll(parsed);
        visibleCount = visibleKeys.size();
        fixSatellites = usedKeys.size();
        fixType = fixSatellites >= 4 ? 3 : (fixSatellites >= 3 ? 2 : 0);
        lastStatusMs = System.currentTimeMillis();
    }

    private static String satKey(String system, int svid) {
        return system + "|" + svid;
    }

    private static String sigKey(String system, int svid, String band) {
        return system + "|" + svid + "|" + band;
    }

    private void pruneSignals(long now) {
        Iterator<Map.Entry<String, Sig>> it = signals.entrySet().iterator();
        while (it.hasNext()) {
            Sig sig = it.next().getValue();
            if (now - sig.seenMs > SIGNAL_STALE_MS) it.remove();
        }
    }

    private static boolean near(float mhz, float target) {
        return Math.abs(mhz - target) <= 2.0f;
    }

    private static String bandOf(String system, float mhz) {
        if (mhz <= 0) return "?";
        switch (system) {
            case "GPS":
            case "QZS":
                if (near(mhz, 1575.42f)) return "L1";
                if (near(mhz, 1227.60f)) return "L2";
                if (near(mhz, 1176.45f)) return "L5";
                if ("QZS".equals(system) && near(mhz, 1278.75f)) return "L6";
                return "?";
            case "GAL":
                if (near(mhz, 1575.42f)) return "E1";
                if (near(mhz, 1176.45f)) return "E5a";
                if (near(mhz, 1207.14f)) return "E5b";
                if (near(mhz, 1278.75f)) return "E6";
                return "?";
            case "BDS":
                if (near(mhz, 1561.098f)) return "B1I";
                if (near(mhz, 1575.42f)) return "B1C";
                if (near(mhz, 1176.45f)) return "B2a";
                if (near(mhz, 1207.14f)) return "B2b";
                if (near(mhz, 1268.52f)) return "B3I";
                return "?";
            case "GLO":
                if (mhz >= 1597.5f && mhz <= 1606.0f) return "G1";
                if (mhz >= 1242.0f && mhz <= 1249.5f) return "G2";
                if (near(mhz, 1202.025f)) return "G3";
                return "?";
            case "NAV":
                if (near(mhz, 1176.45f)) return "L5";
                if (near(mhz, 2492.028f)) return "S";
                return "?";
            case "SBA":
                if (near(mhz, 1575.42f)) return "L1";
                if (near(mhz, 1176.45f)) return "L5";
                return "?";
            default:
                return "?";
        }
    }

    private static String signalLabel(String system, String band) {
        if (band == null || "?".equals(band)) return "—";
        return system + " " + band;
    }

    private static String systemFromTalker(String type) {
        if (type == null || type.length() < 3) return null;
        String talker = type.substring(1, 3).toUpperCase(Locale.US);
        switch (talker) {
            case "GP": return "GPS";
            case "GL": return "GLO";
            case "GA": return "GAL";
            case "GB":
            case "BD": return "BDS";
            case "GQ":
            case "QZ": return "QZS";
            case "GI": return "NAV";
            default: return null;
        }
    }

    private Sat statusSat(String system, int svid) {
        for (Sat s : sats) {
            if (s.system.equals(system) && s.svid == svid) return s;
        }
        return null;
    }

    private static int parseIntField(String value, int fallback) {
        if (value == null) return fallback;
        String text = value.trim();
        if (text.isEmpty()) return fallback;
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void parseGsv(String type, String[] f) {
        String system = systemFromTalker(type);
        if (system == null) return;
        int extra = f.length - 4;
        if (extra < 4) return;

        boolean perSatellite;
        int singleSigId = -1;
        int step;
        int groups;
        if (extra % 4 == 1) {
            perSatellite = false;
            singleSigId = parseIntField(f[f.length - 1], -1);
            step = 4;
            groups = (extra - 1) / 4;
        } else if (extra % 5 == 0) {
            perSatellite = true;
            step = 5;
            groups = extra / 5;
        } else {
            return;
        }
        if (!perSatellite && singleSigId < 0) return;

        long now = System.currentTimeMillis();
        for (int group = 0; group < groups; group++) {
            int base = 4 + group * step;
            if (base + 3 >= f.length) break;
            int svid = parseIntField(f[base], -1);
            if (svid < 0) continue;
            Sat status = statusSat(system, svid);
            if (status == null) continue;
            int cn0 = parseIntField(f[base + 3], -1);
            if (cn0 <= 0) continue;
            int sigId = perSatellite ? parseIntField(f[base + 4], -1) : singleSigId;
            if (sigId < 0) continue;
            String band = bandFromSignalId(system, sigId);
            if (band == null) continue;
            if (band.equals(status.band)) continue;

            String key = sigKey(system, svid, band);
            Sig prev = signals.get(key);
            if (prev != null && prev.measured && now - prev.seenMs <= SIGNAL_STALE_MS) {
                continue;
            }
            Sig sig = new Sig();
            sig.system = system;
            sig.svid = svid;
            sig.band = band;
            sig.freqMhz = bandFrequency(system, band);
            sig.cn0 = cn0;
            sig.seenMs = now;
            signals.put(key, sig);
        }
    }

    private static String bandFromSignalId(String system, int id) {
        if (id <= 0) return null;
        switch (system) {
            case "GPS":
                if (id <= 3) return "L1";
                if (id <= 6) return "L2";
                if (id <= 8) return "L5";
                return null;
            case "GLO":
                if (id <= 2) return "G1";
                if (id <= 4) return "G2";
                return null;
            case "GAL":
                if (id == 1) return "E5a";
                if (id == 2) return "E5b";
                if (id == 4 || id == 5) return "E6";
                if (id == 6 || id == 7) return "E1";
                return null;
            case "BDS":
                if (id == 1 || id == 2) return "B1I";
                if (id == 3 || id == 4) return "B1C";
                if (id == 5) return "B2a";
                if (id == 6) return "B2b";
                if (id == 8 || id == 9 || id == 10) return "B3I";
                if (id == 11 || id == 12) return "B2b";
                return null;
            case "QZS":
                if (id <= 4) return "L1";
                if (id <= 6) return "L2";
                if (id <= 8) return "L5";
                if (id <= 10) return "L6";
                return null;
            case "NAV":
                if (id == 1 || id == 3) return "L5";
                if (id == 2 || id == 4) return "S";
                if (id == 5) return "L1";
                return null;
            default:
                return null;
        }
    }

    private static float bandFrequency(String system, String band) {
        if (band == null) return 0f;
        switch (band) {
            case "L1":
            case "E1":
            case "B1C":
                return 1575.42f;
            case "B1I":
                return 1561.098f;
            case "L2":
                return 1227.60f;
            case "L5":
            case "E5a":
            case "B2a":
                return 1176.45f;
            case "E5b":
            case "B2b":
                return 1207.14f;
            case "E6":
            case "L6":
                return 1278.75f;
            case "B3I":
                return 1268.52f;
            case "S":
                return 2492.028f;
            default:
                return 0f;
        }
    }

    private static String fixQualityName(int quality) {
        switch (quality) {
            case 0: return "未定位";
            case 1: return "单点定位";
            case 2: return "差分定位";
            case 3: return "PPS";
            case 4: return "RTK 固定";
            case 5: return "RTK 浮动";
            case 6: return "航位推算";
            case 7: return "手动输入";
            case 8: return "模拟定位";
            default: return "—";
        }
    }

    private static String rmcModeName(String mode) {
        if (mode == null || mode.isEmpty()) return "";
        switch (mode) {
            case "A": return "自主";
            case "D": return "差分";
            case "E": return "估算";
            case "F": return "RTK 浮动";
            case "M": return "手动";
            case "N": return "无效";
            case "R": return "RTK 固定";
            case "S": return "模拟";
            default: return mode;
        }
    }

    private List<Sig> signalsFor(String system, int svid) {
        List<Sig> out = new ArrayList<>();
        for (Sig sig : signals.values()) {
            if (sig.system.equals(system) && sig.svid == svid) out.add(sig);
        }
        out.sort(Comparator
                .comparing((Sig s) -> s.band)
                .thenComparing((Sig s) -> -s.freqMhz));
        return out;
    }

    private String trackedBands(Sat sat) {
        Set<String> bands = new HashSet<>();
        for (Sig sig : signalsFor(sat.system, sat.svid)) bands.add(sig.band);
        if (bands.isEmpty()) {
            if (sat.band != null && !"?".equals(sat.band)) bands.add(sat.band);
        } else if (sat.band != null && !"?".equals(sat.band)) {
            bands.add(sat.band);
        }
        if (bands.isEmpty()) return "—";
        List<String> ordered = new ArrayList<>(bands);
        ordered.sort(Comparator.comparingDouble(b -> bandOrder(b)));
        StringBuilder sb = new StringBuilder();
        for (String b : ordered) {
            if (sb.length() > 0) sb.append('+');
            sb.append(b);
        }
        return sb.toString();
    }

    private float bandOrder(String band) {
        if (band == null) return 999;
        switch (band) {
            case "L1": case "E1": case "B1I": case "B1C": case "G1": return 1;
            case "L2": case "G2": return 2;
            case "L5": case "E5a": case "B2a": return 3;
            case "E5b": case "B2b": return 4;
            case "E6": case "L6": case "B3I": return 5;
            case "G3": return 6;
            case "S": return 7;
            default: return 50;
        }
    }

    private String systemName(int type) {
        switch (type) {
            case GnssStatus.CONSTELLATION_GPS: return "GPS";
            case GnssStatus.CONSTELLATION_GALILEO: return "GAL";
            case GnssStatus.CONSTELLATION_BEIDOU: return "BDS";
            case GnssStatus.CONSTELLATION_GLONASS: return "GLO";
            case GnssStatus.CONSTELLATION_QZSS: return "QZS";
            case GnssStatus.CONSTELLATION_SBAS: return "SBA";
            case GnssStatus.CONSTELLATION_IRNSS: return "NAV";
            default: return "UNK";
        }
    }

    private void parseNmea(String line) {
        String body = line;
        int star = body.indexOf('*');
        if (star >= 0) body = body.substring(0, star);
        String[] f = body.split(",", -1);
        if (f.length < 3) return;
        String type = f[0];
        if (type.endsWith("GSV")) {
            parseGsv(type, f);
        }
        if (type.endsWith("GGA") && f.length >= 10) {
            if (!f[1].isEmpty()) lastGgaTime = f[1];
            if (!f[9].isEmpty()) {
                lastNmeaType = type;
            }
            if (f.length > 6 && !f[6].isEmpty()) {
                try {
                    lastGgaQuality = Integer.parseInt(f[6].trim());
                } catch (NumberFormatException ignored) {}
            }
            if (f.length > 7 && !f[7].isEmpty()) {
                try {
                    lastGgaUsedSats = Integer.parseInt(f[7].trim());
                } catch (NumberFormatException ignored) {}
            }
            if (f.length > 8 && !f[8].isEmpty()) {
                try {
                    lastGgaHdop = Double.parseDouble(f[8].trim());
                } catch (NumberFormatException ignored) {}
            }
            if (!lastGgaTime.isEmpty()) {
                lastNmeaUtc = nmeaUtc(lastRmcDate, lastGgaTime);
                lastNmeaEpochMs = nmeaEpoch(lastRmcDate, lastGgaTime);
            }
        } else if (type.endsWith("RMC") && f.length >= 10) {
            if (!f[1].isEmpty()) lastGgaTime = f[1];
            if (!f[9].isEmpty()) lastRmcDate = f[9];
            if (!f[2].isEmpty()) lastNmeaType = type;
            if (f.length > 12 && !f[12].isEmpty()) lastRmcMode = f[12].trim();
            if (f.length > 7 && !f[7].isEmpty()) {
                try {
                    nmeaSpeedMps = Double.parseDouble(f[7]) * 0.514444;
                    hasNmeaMotion = true;
                } catch (NumberFormatException ignored) {}
            }
            if (f.length > 8 && !f[8].isEmpty()) {
                try {
                    nmeaBearingDeg = Double.parseDouble(f[8]);
                    hasNmeaMotion = true;
                } catch (NumberFormatException ignored) {}
            }
            if (!lastGgaTime.isEmpty()) {
                lastNmeaUtc = nmeaUtc(lastRmcDate, lastGgaTime);
                lastNmeaEpochMs = nmeaEpoch(lastRmcDate, lastGgaTime);
            }
        }
    }

    private long nmeaEpoch(String date, String time) {
        if (time == null || time.isEmpty() || date == null || date.length() < 6) return 0;
        String clean = time;
        int dot = clean.indexOf('.');
        String hhmmss = dot >= 0 ? clean.substring(0, dot) : clean;
        if (hhmmss.length() < 6) return 0;
        String stamp = "20" + date.substring(4, 6) + "-" + date.substring(2, 4) + "-" +
                date.substring(0, 2) + " " + hhmmss.substring(0, 2) + ":" +
                hhmmss.substring(2, 4) + ":" + hhmmss.substring(4, 6);
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(stamp).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private String nmeaUtc(String date, String time) {
        if (time == null || time.isEmpty()) return "";
        String clean = time;
        int dot = clean.indexOf('.');
        String hhmmss = dot >= 0 ? clean.substring(0, dot) : clean;
        if (hhmmss.length() < 6) return "";
        String day = "01", month = "01", year = "2026";
        if (date != null && date.length() >= 6) {
            day = date.substring(0, 2);
            month = date.substring(2, 4);
            year = "20" + date.substring(4, 6);
        }
        return year + "-" + month + "-" + day + " " +
                hhmmss.substring(0, 2) + ":" + hhmmss.substring(2, 4) + ":" + hhmmss.substring(4, 6) + " UTC";
    }

    private void render() {
        if (positionView == null) return;
        int used = fixSatellites;
        int visible = visibleCount;
        String state;
        int color;
        if (used >= 4) {
            state = "3D FIX";
            color = GOOD;
        } else if (used >= 3) {
            state = "2D FIX";
            color = WARN;
        } else if (visible > 0) {
            state = "未定位";
            color = WARN;
        } else {
            state = "无卫星";
            color = BAD;
        }
        if (statusView != null) {
            statusView.setText((running ? "● " : "○ ") + state +
                    "  ·  可见 " + visible + " / 参与 " + used);
            statusView.setTextColor(color);
        }

        String pos = "";
        if (lastLocation != null) {
            pos += String.format(Locale.US, "纬度    %.7f\n经度    %.7f\n高度    %.1f m\n",
                    lastLocation.getLatitude(), lastLocation.getLongitude(), lastLocation.getAltitude());
            if (lastLocation.hasAccuracy()
                    || (Build.VERSION.SDK_INT >= 26 && lastLocation.hasVerticalAccuracy())) {
                pos += "精度    ";
                if (lastLocation.hasAccuracy()) {
                    pos += String.format(Locale.US, "H %.1f m", lastLocation.getAccuracy());
                }
                if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasVerticalAccuracy()) {
                    pos += String.format(Locale.US, "  V %.1f m", lastLocation.getVerticalAccuracyMeters());
                }
                pos += "\n";
            }
            if (lastLocation.hasSpeed()) {
                pos += String.format(Locale.US, "速度    %.2f m/s (%.1f km/h)",
                        lastLocation.getSpeed(), lastLocation.getSpeed() * 3.6);
                if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasSpeedAccuracy()) {
                    pos += String.format(Locale.US, " ±%.2f",
                            lastLocation.getSpeedAccuracyMetersPerSecond());
                }
                pos += "\n";
            }
            if (lastLocation.hasBearing()) {
                pos += String.format(Locale.US, "航向    %.0f° %s",
                        lastLocation.getBearing(), cardinal(lastLocation.getBearing()));
                if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasBearingAccuracy()) {
                    pos += String.format(Locale.US, " ±%.1f°",
                            lastLocation.getBearingAccuracyDegrees());
                }
                pos += "\n";
            }
            pos += "Provider " + lastLocation.getProvider();
        } else {
            pos = "还没有 Location 输出。\n请确认：位置开关、GPS provider、权限。";
        }
        positionView.setText(pos);

        String time = "";
        String tz = offsetLabel(tzOffsetMin);
        time += "接收机本地(" + tz + ") " +
                (lastNmeaEpochMs > 0 ? formatOffset(lastNmeaEpochMs, tzOffsetMin) : "—") + "\n";
        time += "接收机UTC(NMEA) " + (lastNmeaUtc.isEmpty() ? "—" : lastNmeaUtc) + "\n";
        if (lastLocation != null) {
            time += "接收机本地(Loc) " + formatOffset(lastLocation.getTime(), tzOffsetMin) + "\n";
            time += "接收机UTC(Loc) " + formatUtc(lastLocation.getTime()) + "\n";
        }
        time += "本机本地(" + tz + ") " + formatOffset(System.currentTimeMillis(), tzOffsetMin) + "\n";
        time += "本机UTC " + formatUtc(System.currentTimeMillis()) + "\n";
        if (!sats.isEmpty()) {
            float maxCn0 = 0, sum = 0;
            for (Sat s : sats) {
                maxCn0 = Math.max(maxCn0, s.cn0);
                sum += s.cn0;
            }
            time += String.format(Locale.US, "C/N0 最大 %.1f 平均 %.1f dB-Hz\n",
                    maxCn0, sum / sats.size());
        }
        time += "NMEA " + (lastNmeaType.isEmpty() ? "—" : lastNmeaType);
        timeView.setText(time);

        float tileMaxCn0 = 0f;
        for (Sat s : sats) tileMaxCn0 = Math.max(tileMaxCn0, s.cn0);
        if (tileFix != null) {
            tileFix.setText(used >= 4 ? "3D" : used >= 3 ? "2D" : "NO");
            tileFix.setTextColor(used >= 4 ? GOOD : used >= 3 ? WARN : BAD);
        }
        if (tileUsed != null) tileUsed.setText(used + "/" + visible);
        if (tileCn0 != null) tileCn0.setText(tileMaxCn0 > 0 ? String.format(Locale.US, "%.1f", tileMaxCn0) : "—");
        if (tileAcc != null) {
            tileAcc.setText(lastLocation != null && lastLocation.hasAccuracy()
                    ? String.format(Locale.US, "%.1f", lastLocation.getAccuracy()) : "—");
        }
        float speedMps = Float.NaN;
        float bearingDeg = Float.NaN;
        if (lastLocation != null && lastLocation.hasSpeed()) speedMps = lastLocation.getSpeed();
        if (lastLocation != null && lastLocation.hasBearing()) bearingDeg = lastLocation.getBearing();
        if (Float.isNaN(speedMps) && hasNmeaMotion) speedMps = (float) nmeaSpeedMps;
        if (Float.isNaN(bearingDeg) && hasNmeaMotion) bearingDeg = (float) nmeaBearingDeg;
        if (tileSpeed != null) {
            tileSpeed.setText(Float.isNaN(speedMps) ? "—" :
                    String.format(Locale.US, "%.1f", speedMps * 3.6f));
        }
        if (tileHeading != null) {
            tileHeading.setText(Float.isNaN(bearingDeg) ? "—" :
                    String.format(Locale.US, "%.0f° %s", bearingDeg, cardinal(bearingDeg)));
        }
        if (tileFixMode != null) {
            if (lastGgaQuality >= 0) {
                String mode;
                switch (lastGgaQuality) {
                    case 0: mode = "NO"; break;
                    case 1: mode = "SPS"; break;
                    case 2: mode = "DGPS"; break;
                    case 3: mode = "PPS"; break;
                    case 4: mode = "RTK-FIX"; break;
                    case 5: mode = "RTK-FLT"; break;
                    case 6: mode = "DR"; break;
                    case 7: mode = "MAN"; break;
                    case 8: mode = "SIM"; break;
                    default: mode = "Q" + lastGgaQuality; break;
                }
                tileFixMode.setText(mode);
                tileFixMode.setTextColor(lastGgaQuality == 4 ? GOOD : lastGgaQuality == 5 ? WARN : TEXT);
            } else if (!lastRmcMode.isEmpty()) {
                tileFixMode.setText(rmcModeName(lastRmcMode));
                tileFixMode.setTextColor(TEXT);
            } else {
                tileFixMode.setText("—");
                tileFixMode.setTextColor(MUTED);
            }
        }
        if (tileGgaSats != null) {
            tileGgaSats.setText(lastGgaUsedSats > 0 ? Integer.toString(lastGgaUsedSats) : "—");
        }

        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> bandCounts = new LinkedHashMap<>();
        Set<String> seenVisible = new HashSet<>();
        Set<String> seenUsed = new HashSet<>();
        for (Sat s : sats) {
            String key = satKey(s.system, s.svid);
            if (seenVisible.add(key)) {
                int[] c = counts.get(s.system);
                if (c == null) {
                    c = new int[]{0, 0};
                    counts.put(s.system, c);
                }
                c[0]++;
            }
            if (s.used && seenUsed.add(key)) {
                int[] c = counts.get(s.system);
                if (c == null) {
                    c = new int[]{0, 0};
                    counts.put(s.system, c);
                }
                c[1]++;
                String band = primaryBand(s);
                if (!"?".equals(band)) {
                    Map<String, Integer> bc = bandCounts.get(s.system);
                    if (bc == null) {
                        bc = new LinkedHashMap<>();
                        bandCounts.put(s.system, bc);
                    }
                    bc.merge(band, 1, Integer::sum);
                }
            }
        }
        StringBuilder cb = new StringBuilder();
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            cb.append(String.format(Locale.US, "%-4s %2d/%2d",
                    e.getKey(), e.getValue()[1], e.getValue()[0]));
            Map<String, Integer> bc = bandCounts.get(e.getKey());
            if (bc != null && !bc.isEmpty()) {
                cb.append("  ");
                boolean first = true;
                for (Map.Entry<String, Integer> be : bc.entrySet()) {
                    if (!first) cb.append(' ');
                    cb.append(be.getKey()).append('×').append(be.getValue());
                    first = false;
                }
            }
            cb.append('\n');
        }
        String usedBands = usedBandSummary();
        if (!usedBands.isEmpty()) {
            cb.append("上报频点 ").append(usedBands).append('\n');
        }
        if (lastGgaQuality >= 0 || lastGgaUsedSats > 0 || !lastRmcMode.isEmpty()) {
            cb.append("解算 ");
            if (lastGgaQuality >= 0) cb.append(fixQualityName(lastGgaQuality));
            else cb.append("—");
            if (lastGgaUsedSats > 0) cb.append(" · GGA ").append(lastGgaUsedSats);
            if (lastGgaHdop > 0) cb.append(String.format(Locale.US, " · HDOP %.1f", lastGgaHdop));
            if (!lastRmcMode.isEmpty() && lastGgaQuality < 0) {
                cb.append(" · ").append(rmcModeName(lastRmcMode));
            }
        }
        constellationView.setText(cb.length() == 0 ? "还没有卫星状态" : cb.toString().trim());

        satHeaderView.setText("系统  PRN   C/N0  仰角 方位  协议        状态");
        satList.removeAllViews();
        Set<String> drawn = new HashSet<>();
        for (Sat s : sats) {
            if (!drawn.add(satKey(s.system, s.svid))) continue;
            String flags = (s.used ? "FIX " : "    ") + (s.eph ? "E" : "-") + (s.alm ? "A" : "-");
            String bands = trackedBands(s);
            if (bands.length() > 10) bands = bands.substring(0, 10);
            String line = String.format(Locale.US, "%-4s %3d  %5.1f  %4.0f %4.0f  %-10s  %s",
                    s.system, s.svid, s.cn0, s.el, s.az, bands, flags);
            TextView row = text(line, 11, s.used ? GOOD : MUTED, false);
            row.setTypeface(Typeface.MONOSPACE);
            row.setPadding(0, dp(2), 0, dp(2));
            satList.addView(row);
        }

        synchronized (nmeaLines) {
            if (nmeaLines.isEmpty()) {
                nmeaView.setText("还没有 NMEA");
            } else {
                int from = Math.max(0, nmeaLines.size() - 40);
                StringBuilder nb = new StringBuilder();
                for (int i = from; i < nmeaLines.size(); i++) {
                    nb.append(nmeaLines.get(i)).append('\n');
                }
                nmeaView.setText(nb.toString());
            }
        }
        renderSignals();
        logState();
    }

    private String primaryBand(Sat sat) {
        if (sat.band != null && !"?".equals(sat.band)) return sat.band;
        Sig best = null;
        for (Sig sig : signalsFor(sat.system, sat.svid)) {
            if (best == null || sig.cn0 > best.cn0) best = sig;
        }
        return best == null ? "?" : best.band;
    }

    private Map<String, Integer> usedBandCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (Sat s : sats) {
            if (!s.used) continue;
            String band = primaryBand(s);
            if ("?".equals(band)) continue;
            if (!seen.add(satKey(s.system, s.svid) + "|" + band)) continue;
            counts.merge(signalLabel(s.system, band), 1, Integer::sum);
        }
        return counts;
    }

    private String usedBandSummary() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : usedBandCounts().entrySet()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(e.getKey()).append(" ×").append(e.getValue());
        }
        return sb.toString();
    }

    private static final class SignalRow {
        String system;
        int svid;
        String band;
        float freqMhz;
        float cn0;
        float el;
        float az;
        boolean used;
        boolean statusExact;
        boolean hasGeometry;
    }

    private List<SignalRow> buildSignalRows() {
        List<SignalRow> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Map<String, Sat> statusByKey = new LinkedHashMap<>();
        Map<String, Sat> statusByBand = new LinkedHashMap<>();
        for (Sat s : sats) {
            String key = satKey(s.system, s.svid);
            Sat prev = statusByKey.get(key);
            if (prev == null || (!prev.used && s.used)) statusByKey.put(key, s);
            if (s.band != null && !"?".equals(s.band)) {
                String bandKey = key + "|" + s.band;
                Sat prevBand = statusByBand.get(bandKey);
                if (prevBand == null || (!prevBand.used && s.used)) {
                    statusByBand.put(bandKey, s);
                }
            }
        }
        for (Sat s : sats) {
            List<Sig> sigs = signalsFor(s.system, s.svid);
            if (sigs.isEmpty()) {
                String key = satKey(s.system, s.svid) + "|" + primaryBand(s);
                if (!seen.add(key)) continue;
                SignalRow row = new SignalRow();
                row.system = s.system;
                row.svid = s.svid;
                row.band = primaryBand(s);
                row.freqMhz = s.freqMhz;
                row.cn0 = s.cn0;
                row.el = s.el;
                row.az = s.az;
                row.used = s.used;
                row.statusExact = true;
                row.hasGeometry = true;
                rows.add(row);
            } else {
                String statusBand = s.band;
                if (statusBand != null && !"?".equals(statusBand)) {
                    String key = satKey(s.system, s.svid) + "|" + statusBand;
                    if (seen.add(key)) {
                        SignalRow row = new SignalRow();
                        row.system = s.system;
                        row.svid = s.svid;
                        row.band = statusBand;
                        row.freqMhz = s.freqMhz;
                        row.cn0 = s.cn0;
                        row.el = s.el;
                        row.az = s.az;
                        row.used = s.used;
                        row.statusExact = true;
                        row.hasGeometry = true;
                        rows.add(row);
                    }
                }
                for (Sig sig : sigs) {
                    String satKey = satKey(sig.system, sig.svid);
                    String key = satKey + "|" + sig.band;
                    if (!seen.add(key)) continue;
                    Sat exact = statusByBand.get(key);
                    Sat status = exact != null ? exact : statusByKey.get(satKey);
                    SignalRow row = new SignalRow();
                    row.system = sig.system;
                    row.svid = sig.svid;
                    row.band = sig.band;
                    row.freqMhz = sig.freqMhz;
                    row.cn0 = sig.cn0;
                    if (status != null) {
                        row.el = status.el;
                        row.az = status.az;
                        row.used = status.used;
                        row.statusExact = exact != null;
                        row.hasGeometry = true;
                    }
                    rows.add(row);
                }
            }
        }
        for (Sig sig : signals.values()) {
            if (!isVisibleSystem(sig.system)) continue;
            String key = satKey(sig.system, sig.svid) + "|" + sig.band;
            if (!seen.add(key)) continue;
            SignalRow row = new SignalRow();
            row.system = sig.system;
            row.svid = sig.svid;
            row.band = sig.band;
            row.freqMhz = sig.freqMhz;
            row.cn0 = sig.cn0;
            rows.add(row);
        }
        rows.sort(Comparator
                .comparing((SignalRow r) -> !r.used)
                .thenComparing(r -> r.system)
                .thenComparingInt(r -> r.svid)
                .thenComparingDouble(r -> bandOrder(r.band)));
        return rows;
    }

    private void renderSignals() {
        if (signalSummaryView == null) return;
        pruneSignals(System.currentTimeMillis());
        List<SignalRow> rows = buildSignalRows();
        Map<String, Integer> usedBands = usedBandCounts();
        StringBuilder summary = new StringBuilder();
        summary.append(String.format(Locale.US, "可见卫星  %d  ·  参与定位  %d  ·  信号 %d\n",
                visibleCount, fixSatellites, rows.size()));
        if (lastGgaQuality >= 0) {
            summary.append("NMEA 解算  ").append(fixQualityName(lastGgaQuality));
            if (!lastRmcMode.isEmpty()) summary.append(" / ").append(rmcModeName(lastRmcMode));
            if (lastGgaUsedSats > 0) summary.append("  ·  GGA 卫星 ").append(lastGgaUsedSats);
            if (lastGgaHdop > 0) {
                summary.append(String.format(Locale.US, "  ·  HDOP %.1f", lastGgaHdop));
            }
            summary.append('\n');
        } else {
            summary.append("NMEA 解算  —  （等待 GGA / RMC）\n");
        }
        summary.append("上报频点  ");
        if (usedBands.isEmpty()) {
            summary.append(fixSatellites > 0 ? "频点未知" : "—");
        } else {
            boolean first = true;
            for (Map.Entry<String, Integer> e : usedBands.entrySet()) {
                if (!first) summary.append(" · ");
                summary.append(e.getKey()).append(" ×").append(e.getValue());
                first = false;
            }
        }
        summary.append('\n');

        List<String> multi = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Sat s : sats) {
            if (!seen.add(satKey(s.system, s.svid))) continue;
            String bands = trackedBands(s);
            if (bands.indexOf('+') >= 0) {
                multi.add(String.format(Locale.US, "%s %d %s", s.system, s.svid, bands));
            }
        }
        summary.append("多频卫星  ");
        if (multi.isEmpty()) {
            summary.append("—");
        } else {
            for (int i = 0; i < multi.size(); i++) {
                if (i > 0) summary.append(i % 3 == 0 ? "\n          " : " · ");
                summary.append(multi.get(i));
            }
        }
        summary.append('\n');
        summary.append("多频来源  ");
        int measuredCount = 0;
        int gsvCount = 0;
        for (Sig sig : signals.values()) {
            if (!isVisibleSystem(sig.system)) continue;
            if (sig.measured) measuredCount++;
            else gsvCount++;
        }
        if (measuredCount > 0 || gsvCount > 0) {
            if (measuredCount > 0) {
                summary.append("GnssMeasurement ×").append(measuredCount);
            }
            if (gsvCount > 0) {
                if (measuredCount > 0) summary.append("  ·  ");
                summary.append("NMEA GSV ×").append(gsvCount);
            }
        } else if (measurementCapability == 0) {
            summary.append("GnssMeasurement 不可用（该机型/系统未开放原始测量）");
        } else if (measurementCapability == 1) {
            summary.append("GnssMeasurement 暂无数据 · GSV 未提供额外频点");
        } else {
            summary.append("GnssMeasurement 不可用");
        }
        signalSummaryView.setText(summary.toString());

        signalHeaderView.setText("系统 PRN 协议   频率MHz  C/N0 仰 方  状态");
        signalList.removeAllViews();
        if (rows.isEmpty()) {
            TextView empty = text("还没有卫星信号。请在「卫星」页确认已勾选系统，并等待 GNSS 引擎出星。",
                    11, MUTED, false);
            signalList.addView(empty);
            return;
        }
        for (SignalRow r : rows) {
            String band = "?".equals(r.band) ? "—" : r.band;
            String freq = r.freqMhz > 0 ? String.format(Locale.US, "%8.2f", r.freqMhz) : "       -";
            String el = r.hasGeometry ? String.format(Locale.US, "%3.0f", r.el) : "  -";
            String az = r.hasGeometry ? String.format(Locale.US, "%3.0f", r.az) : "  -";
            String fix = !r.used ? "-" : (r.statusExact ? "FIX" : "SAT");
            String line = String.format(Locale.US, "%-4s %3d %-4s %s  %4.1f %s %s  %s",
                    r.system, r.svid, band, freq, r.cn0, el, az, fix);
            TextView row = text(line, 10, r.used ? GOOD : MUTED, false);
            row.setTypeface(Typeface.MONOSPACE);
            row.setPadding(0, dp(2), 0, dp(2));
            signalList.addView(row);
        }
    }

    private void logState() {
        long now = System.currentTimeMillis();
        if (now - lastStateLogMs < 1000L) return;
        lastStateLogMs = now;
        try {
            JSONObject summary = stateJson(false);
            summary.put("type", "state");
            Log.i(TAG, "STATE " + summary);
            if (sessionLog != null) {
                JSONObject full = stateJson(true);
                full.put("type", "state");
                writeSession(full);
            }
            if (fixSatellites >= 4 && lastLoggedFix < 4) {
                Log.i(TAG, "FIX lat=" + (lastLocation == null ? "null" : lastLocation.getLatitude()) +
                        " lon=" + (lastLocation == null ? "null" : lastLocation.getLongitude()) +
                        " used=" + fixSatellites + " nmea_utc=" + lastNmeaUtc);
            }
            lastLoggedFix = fixSatellites;
            if (now - lastSatLogMs >= 2000L) {
                lastSatLogMs = now;
                for (Sat s : sats) {
                    Log.i(TAG, "SAT " + s.system + " prn=" + s.svid +
                            " band=" + s.band + " bands=" + trackedBands(s) +
                            " cn0=" + s.cn0 + " el=" + s.el + " az=" + s.az +
                            " freq=" + s.freqMhz + " used=" + s.used +
                            " eph=" + s.eph + " alm=" + s.alm);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "log state failed", e);
        }
    }

    private JSONObject stateJson(boolean withSats) throws Exception {
        JSONObject o = new JSONObject();
        o.put("utc", formatUtc(System.currentTimeMillis()));
        o.put("fix", fixSatellites >= 4 ? 3 : (fixSatellites >= 3 ? 2 : 0));
        o.put("visible", visibleCount);
        o.put("used", fixSatellites);
        o.put("solution", fixSatellites >= 4 ? "3d" : (fixSatellites >= 3 ? "2d" : "none"));
        long nowMs = System.currentTimeMillis();
        boolean locationFix = lastLocation != null
                && (lastLocationMs == 0L || nowMs - lastLocationMs <= 15_000L);
        o.put("location_fix", locationFix);
        o.put("gga_fix", lastGgaQuality > 0);
        o.put("tag", sessionTag);
        if (lastLocationMs > 0L) o.put("last_location_age_ms", nowMs - lastLocationMs);
        o.put("timezone_offset_min", tzOffsetMin);
        o.put("nmea_utc", lastNmeaUtc);
        if (lastNmeaEpochMs > 0) o.put("nmea_local", formatOffset(lastNmeaEpochMs, tzOffsetMin));
        o.put("nmea_type", lastNmeaType);
        if (lastGgaQuality >= 0) {
            o.put("fix_quality", lastGgaQuality);
            o.put("fix_mode", fixQualityName(lastGgaQuality));
            o.put("gga_sats", lastGgaUsedSats);
            o.put("hdop", lastGgaHdop);
        }
        if (!lastRmcMode.isEmpty()) {
            o.put("rmc_mode", lastRmcMode);
            o.put("rmc_mode_name", rmcModeName(lastRmcMode));
        }
        JSONObject usedBandsJson = new JSONObject();
        for (Map.Entry<String, Integer> e : usedBandCounts().entrySet()) {
            usedBandsJson.put(e.getKey(), e.getValue());
        }
        o.put("used_bands", usedBandsJson);
        if (lastLocation != null) {
            JSONObject loc = new JSONObject();
            loc.put("lat", lastLocation.getLatitude());
            loc.put("lon", lastLocation.getLongitude());
            loc.put("alt_m", lastLocation.getAltitude());
            if (lastLocation.hasAccuracy()) loc.put("hacc_m", lastLocation.getAccuracy());
            if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasVerticalAccuracy()) {
                loc.put("vacc_m", lastLocation.getVerticalAccuracyMeters());
            }
            if (lastLocation.hasSpeed()) loc.put("speed_mps", lastLocation.getSpeed());
            if (lastLocation.hasBearing()) loc.put("bearing_deg", lastLocation.getBearing());
            loc.put("time_utc", formatUtc(lastLocation.getTime()));
            o.put("location", loc);
        }
        float speedForLog = Float.NaN, bearingForLog = Float.NaN;
        if (lastLocation != null && lastLocation.hasSpeed()) speedForLog = lastLocation.getSpeed();
        if (lastLocation != null && lastLocation.hasBearing()) bearingForLog = lastLocation.getBearing();
        if (Float.isNaN(speedForLog) && hasNmeaMotion) speedForLog = (float) nmeaSpeedMps;
        if (Float.isNaN(bearingForLog) && hasNmeaMotion) bearingForLog = (float) nmeaBearingDeg;
        if (!Float.isNaN(speedForLog)) {
            o.put("speed_mps", speedForLog);
            o.put("speed_kmh", speedForLog * 3.6f);
        }
        if (!Float.isNaN(bearingForLog)) {
            o.put("bearing_deg", bearingForLog);
            o.put("bearing_cardinal", cardinal(bearingForLog));
        }
        float maxCn0 = 0f, sum = 0f;
        JSONObject systems = new JSONObject();
        Set<String> seenVisible = new HashSet<>();
        Set<String> seenUsed = new HashSet<>();
        for (Sat s : sats) {
            maxCn0 = Math.max(maxCn0, s.cn0);
            sum += s.cn0;
            String key = satKey(s.system, s.svid);
            if (!seenVisible.add(key)) {
                if (s.used && seenUsed.add(key)) {
                    JSONObject sys = systems.optJSONObject(s.system);
                    if (sys != null) sys.put("used", sys.optInt("used") + 1);
                }
                continue;
            }
            JSONObject sys = systems.optJSONObject(s.system);
            if (sys == null) {
                sys = new JSONObject();
                sys.put("visible", 0);
                sys.put("used", 0);
                systems.put(s.system, sys);
            }
            sys.put("visible", sys.optInt("visible") + 1);
            if (s.used) {
                seenUsed.add(key);
                sys.put("used", sys.optInt("used") + 1);
            }
        }
        if (!sats.isEmpty()) {
            o.put("cn0_max", maxCn0);
            o.put("cn0_avg", sum / sats.size());
        }
        o.put("systems", systems);
        if (withSats) {
            JSONArray arr = new JSONArray();
            for (Sat s : sats) {
                JSONObject sat = new JSONObject();
                sat.put("sys", s.system);
                sat.put("prn", s.svid);
                sat.put("band", s.band);
                sat.put("bands", trackedBands(s));
                sat.put("cn0", s.cn0);
                sat.put("el", s.el);
                sat.put("az", s.az);
                sat.put("freq_mhz", s.freqMhz);
                sat.put("used", s.used);
                sat.put("eph", s.eph);
                sat.put("alm", s.alm);
                JSONArray sigs = new JSONArray();
                for (Sig sig : signalsFor(s.system, s.svid)) {
                    JSONObject sigJson = new JSONObject();
                    sigJson.put("band", sig.band);
                    sigJson.put("freq_mhz", sig.freqMhz);
                    sigJson.put("cn0", sig.cn0);
                    sigs.put(sigJson);
                }
                if (sigs.length() > 0) sat.put("signals", sigs);
                arr.put(sat);
            }
            o.put("satellites", arr);
        }
        return o;
    }

    private void writeSession(JSONObject o) {
        if (sessionLog == null) return;
        try {
            sessionLog.write(o.toString());
            sessionLog.newLine();
            sessionLog.flush();
        } catch (Exception e) {
            Log.w(TAG, "session write failed", e);
        }
    }

    private void openSessionLog() {
        closeSessionLog();
        try {
            File dir = new File(getExternalFilesDir(null), "logs");
            if (!dir.exists()) dir.mkdirs();
            sessionFile = new File(dir, "session_" + fileStamp() + ".ndjson");
            sessionLog = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(sessionFile, true), "UTF-8"));
            JSONObject header = new JSONObject();
            header.put("type", "session_start");
            header.put("utc", formatUtc(System.currentTimeMillis()));
            header.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            header.put("android", Build.VERSION.RELEASE);
            header.put("timezone_offset_min", tzOffsetMin);
            header.put("tag", sessionTag);
            header.put("package", getPackageName());
            JSONArray enabled = new JSONArray();
            for (Map.Entry<String, Boolean> e : filters.entrySet()) {
                if (e.getValue()) enabled.put(e.getKey());
            }
            header.put("systems", enabled);
            writeSession(header);
            Log.i(TAG, "SESSION_START file=" + sessionFile.getAbsolutePath() +
                    " tag=" + sessionTag + " tz=" + tzOffsetMin + " systems=" + enabled);
            if (fileView != null) {
                fileView.setText("实时日志：\n" + sessionFile.getAbsolutePath() +
                        (sessionTag.isEmpty() ? "" : "\nsession tag: " + sessionTag) +
                        "\nlogcat: adb logcat -s GNSSCOPE GNSSCOPE_NMEA");
            }
        } catch (Exception e) {
            Log.w(TAG, "open session log failed", e);
            sessionLog = null;
        }
    }

    private void closeSessionLog() {
        if (sessionLog != null) {
            try {
                JSONObject end = new JSONObject();
                end.put("type", "session_end");
                end.put("utc", formatUtc(System.currentTimeMillis()));
                writeSession(end);
                sessionLog.close();
                Log.i(TAG, "SESSION_STOP file=" + (sessionFile == null ? "" : sessionFile.getAbsolutePath()));
            } catch (Exception e) {
                Log.w(TAG, "close session log failed", e);
            }
        }
        sessionLog = null;
    }

    private void logNmea(String line) {
        Log.i(TAG_NMEA, line);
        if (sessionLog != null) {
            try {
                JSONObject o = new JSONObject();
                o.put("type", "nmea");
                o.put("utc", formatUtc(System.currentTimeMillis()));
                o.put("line", line);
                writeSession(o);
            } catch (Exception ignored) {
            }
        }
    }

    private String cardinal(float bearing) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int idx = (int) Math.round(((bearing % 360.0) + 360.0) % 360.0 / 45.0) % 8;
        return dirs[idx];
    }

    private String formatOffset(long millis, int offsetMin) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(millis + offsetMin * 60_000L));
    }

    private String formatUtc(long millis) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(millis));
    }

    private String formatLocal(long millis) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US);
        return f.format(new Date(millis));
    }

    private void saveSnapshot() {
        try {
            JSONObject root = new JSONObject();
            root.put("captured_at_utc", formatUtc(System.currentTimeMillis()));
            root.put("timezone_offset_min", tzOffsetMin);
            root.put("tag", sessionTag);
            root.put("nmea_utc", lastNmeaUtc);
            if (lastNmeaEpochMs > 0) {
                root.put("nmea_local", formatOffset(lastNmeaEpochMs, tzOffsetMin));
            }
            root.put("visible", visibleCount);
            root.put("used", fixSatellites);
            if (lastGgaQuality >= 0) {
                root.put("fix_quality", lastGgaQuality);
                root.put("fix_mode", fixQualityName(lastGgaQuality));
                root.put("gga_sats", lastGgaUsedSats);
                root.put("hdop", lastGgaHdop);
            }
            if (!lastRmcMode.isEmpty()) {
                root.put("rmc_mode", lastRmcMode);
                root.put("rmc_mode_name", rmcModeName(lastRmcMode));
            }
            JSONObject usedBandsJson = new JSONObject();
            for (Map.Entry<String, Integer> e : usedBandCounts().entrySet()) {
                usedBandsJson.put(e.getKey(), e.getValue());
            }
            root.put("used_bands", usedBandsJson);
            JSONArray filtersJson = new JSONArray();
            for (Map.Entry<String, Boolean> e : filters.entrySet()) {
                if (e.getValue()) filtersJson.put(e.getKey());
            }
            root.put("visible_systems", filtersJson);
            if (lastLocation != null) {
                JSONObject loc = new JSONObject();
                loc.put("lat", lastLocation.getLatitude());
                loc.put("lon", lastLocation.getLongitude());
                loc.put("alt_m", lastLocation.getAltitude());
                loc.put("accuracy_m", lastLocation.hasAccuracy() ? lastLocation.getAccuracy() : JSONObject.NULL);
                loc.put("speed_mps", lastLocation.hasSpeed() ? lastLocation.getSpeed() : JSONObject.NULL);
                if (lastLocation.hasSpeed()) loc.put("speed_kmh", lastLocation.getSpeed() * 3.6);
                loc.put("bearing_deg", lastLocation.hasBearing() ? lastLocation.getBearing() : JSONObject.NULL);
                if (lastLocation.hasBearing()) loc.put("bearing_cardinal", cardinal(lastLocation.getBearing()));
                loc.put("time_utc", formatUtc(lastLocation.getTime()));
                root.put("location", loc);
            }
            JSONArray arr = new JSONArray();
            for (Sat s : sats) {
                JSONObject o = new JSONObject();
                o.put("system", s.system);
                o.put("svid", s.svid);
                o.put("band", s.band);
                o.put("bands", trackedBands(s));
                o.put("cn0_dbhz", s.cn0);
                o.put("elevation_deg", s.el);
                o.put("azimuth_deg", s.az);
                o.put("carrier_mhz", s.freqMhz);
                o.put("used_in_fix", s.used);
                o.put("ephemeris", s.eph);
                o.put("almanac", s.alm);
                JSONArray sigs = new JSONArray();
                for (Sig sig : signalsFor(s.system, s.svid)) {
                    JSONObject sigJson = new JSONObject();
                    sigJson.put("band", sig.band);
                    sigJson.put("carrier_mhz", sig.freqMhz);
                    sigJson.put("cn0_dbhz", sig.cn0);
                    sigs.put(sigJson);
                }
                if (sigs.length() > 0) o.put("signals", sigs);
                arr.put(o);
            }
            root.put("satellites", arr);
            synchronized (nmeaLines) {
                JSONArray nl = new JSONArray();
                for (String line : nmeaLines) nl.put(line);
                root.put("nmea", nl);
            }
            File dir = new File(getExternalFilesDir(null), "snapshots");
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, "gnss_" + fileStamp() + ".json");
            FileWriter writer = new FileWriter(file);
            writer.write(root.toString(2));
            writer.close();
            fileView.setText("已保存：\n" + file.getAbsolutePath());
            Toast.makeText(this, "快照已保存", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "保存失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void exportNmea() {
        try {
            File dir = new File(getExternalFilesDir(null), "snapshots");
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, "nmea_" + fileStamp() + ".txt");
            FileWriter writer = new FileWriter(file);
            synchronized (nmeaLines) {
                for (String line : nmeaLines) writer.write(line + "\n");
            }
            writer.close();
            fileView.setText("已导出：\n" + file.getAbsolutePath());
            Toast.makeText(this, "NMEA 已导出", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "导出失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String fileStamp() {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        return f.format(new Date());
    }
}
