package io.github.addxemmm.gnsscope;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class MainActivity extends Activity {
    private static final int REQ_LOCATION = 42;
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
    private double nmeaSpeedMps = 0;
    private double nmeaBearingDeg = 0;
    private boolean hasNmeaMotion = false;
    private LinearLayout[] tabPanels;
    private TextView[] tabButtons;
    private int activeTab = 0;

    private TextView statusView;
    private TextView positionView;
    private TextView timeView;
    private TextView constellationView;
    private TextView satHeaderView;
    private LinearLayout satList;
    private TextView nmeaView;
    private TextView fileView;
    private Button startButton;

    private final List<Sat> sats = new ArrayList<>();
    private int fixSatellites = 0;
    private int fixType = 0;
    private int visibleCount = 0;
    private long lastStatusMs = 0;
    private Location lastLocation;

    private String lastGgaTime = "";
    private String lastRmcDate = "";
    private String lastNmeaUtc = "";
    private String lastNmeaType = "";
    private final List<String> nmeaLines = new ArrayList<>();

    private static final class Sat {
        String system;
        int svid;
        float cn0;
        float el;
        float az;
        float freqMhz;
        boolean used;
        boolean eph;
        boolean alm;
    }

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            lastLocation = location;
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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        prefs = getSharedPreferences("gnss_probe", MODE_PRIVATE);
        tzOffsetMin = prefs.getInt("tz_offset_min", -480);
        for (String s : SYSTEMS) filters.put(s, prefs.getBoolean("filter_" + s, true));
        buildUi();
        if (!hasPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
        } else {
            startGnss();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wantRunning && hasPermission() && !running) startGnss();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (running) stopGnss(false);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (hasPermission()) startGnss();
            else Toast.makeText(this, "需要定位权限才能读取 GNSS", Toast.LENGTH_LONG).show();
        }
    }

    private boolean hasPermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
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
            running = true;
            wantRunning = true;
            startButton.setText("停止采集");
            styleAction(startButton, BAD, TEXT);
            statusView.setText("采集中 · 等待 GNSS fix");
            openSessionLog();
        } catch (SecurityException e) {
            statusView.setText("权限错误: " + e.getMessage());
        }
    }

    private void stopGnss(boolean userAction) {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(locationListener);
                locationManager.unregisterGnssStatusCallback(gnssCallback);
                locationManager.removeNmeaListener(nmeaListener);
            } catch (Exception ignored) {
            }
        }
        running = false;
        if (userAction) wantRunning = false;
        closeSessionLog();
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
        header.setPadding(dp(18), dp(16), dp(18), dp(8));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("GNSScope", 23, TEXT, true);
        title.setLetterSpacing(0.06f);
        titles.addView(title);
        TextView subtitle = text("星镜 · 实时卫星 / 定位 / NMEA 分析", 11, MUTED, false);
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
        tabButtons = new TextView[4];
        String[] labels = {"概览", "卫星", "日志", "设置"};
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
        tabPanels = new LinearLayout[4];
        tabPanels[0] = buildOverviewPanel();
        tabPanels[1] = buildSatPanel();
        tabPanels[2] = buildLogPanel();
        tabPanels[3] = buildSettingsPanel();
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
        body.addView(buildSummaryGrid());
        positionView = text("—", 12, TEXT, false);
        positionView.setTypeface(Typeface.MONOSPACE);
        positionView.setTextIsSelectable(true);
        body.addView(card("定位结果", positionView));
        timeView = text("—", 12, TEXT, false);
        timeView.setTypeface(Typeface.MONOSPACE);
        timeView.setTextIsSelectable(true);
        body.addView(card("时间 / 信号质量", timeView));
        constellationView = text("—", 12, TEXT, false);
        constellationView.setTypeface(Typeface.MONOSPACE);
        body.addView(card("星座识别", constellationView));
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
        TextView info = text("", 12, TEXT, false);
        info.setText("采集日志会自动写入：\n" +
                getExternalFilesDir(null) + "/logs/\n\n" +
                "logcat 过滤：\nGNSSCOPE\nGNSSCOPE_NMEA\n\n" +
                "时区只影响显示，不改变导航电文时间。");
        info.setTypeface(Typeface.MONOSPACE);
        info.setTextIsSelectable(true);
        body.addView(card("日志与说明", info));
        return scrollPanel(body);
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
                tzOffsetMin = -720 + position * 30;
                prefs.edit().putInt("tz_offset_min", tzOffsetMin).apply();
                render();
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
                tzOffsetMin = -720 + position * 30;
                prefs.edit().putInt("tz_offset_min", tzOffsetMin).apply();
                render();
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
        tileFix = addTile(row1, "定位状态", "—", GOOD);
        tileUsed = addTile(row1, "使用卫星", "0 / 0", ACCENT);
        tileSpeed = addTile(row2, "速度", "—", TEXT);
        tileHeading = addTile(row2, "运动方向", "—", TEXT);
        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        tileCn0 = addTile(row3, "C/N0 最大", "—", TEXT);
        tileAcc = addTile(row3, "水平精度", "—", TEXT);
        wrap.addView(row1);
        wrap.addView(row2);
        wrap.addView(row3);
        return wrap;
    }

    private TextView addTile(LinearLayout row, String label, String value, int valueColor) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF12233A);
        bg.setCornerRadius(dp(14));
        bg.setStroke(1, 0xFF1E3652);
        tile.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(66), 1f);
        lp.setMargins(dp(2), dp(4), dp(2), dp(4));
        tile.setLayoutParams(lp);
        TextView labelView = text(label, 10, MUTED, false);
        labelView.setLetterSpacing(0.08f);
        tile.addView(labelView);
        TextView valueView = text(value, 18, valueColor, true);
        valueView.setPadding(0, dp(1), 0, 0);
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
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(16));
        bg.setStroke(1, 0xFF1B2B42);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        card.setLayoutParams(lp);
        TextView heading = text(title, 11, MUTED, true);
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
        int visible = status.getSatelliteCount();
        int used = 0;
        for (int i = 0; i < visible; i++) {
            Sat sat = new Sat();
            int type = status.getConstellationType(i);
            sat.system = systemName(type);
            sat.svid = status.getSvid(i);
            sat.cn0 = status.getCn0DbHz(i);
            sat.el = status.getElevationDegrees(i);
            sat.az = status.getAzimuthDegrees(i);
            sat.used = status.usedInFix(i);
            sat.eph = status.hasEphemerisData(i);
            sat.alm = status.hasAlmanacData(i);
            if (Build.VERSION.SDK_INT >= 26 && status.hasCarrierFrequencyHz(i)) {
                sat.freqMhz = status.getCarrierFrequencyHz(i) / 1_000_000f;
            }
            if (sat.used && isVisibleSystem(sat.system)) used++;
            if (!isVisibleSystem(sat.system)) continue;
            parsed.add(sat);
        }
        parsed.sort(Comparator
                .comparing((Sat s) -> !s.used)
                .thenComparing(s -> s.system)
                .thenComparingInt(s -> s.svid));
        sats.clear();
        sats.addAll(parsed);
        visibleCount = parsed.size();
        fixSatellites = used;
        fixType = used >= 4 ? 3 : (used >= 3 ? 2 : 0);
        lastStatusMs = System.currentTimeMillis();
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
        if (type.endsWith("GGA") && f.length >= 10) {
            if (!f[1].isEmpty()) lastGgaTime = f[1];
            if (!f[9].isEmpty()) {
                lastNmeaType = type;
            }
            if (!lastGgaTime.isEmpty()) {
                lastNmeaUtc = nmeaUtc(lastRmcDate, lastGgaTime);
                lastNmeaEpochMs = nmeaEpoch(lastRmcDate, lastGgaTime);
            }
        } else if (type.endsWith("RMC") && f.length >= 10) {
            if (!f[1].isEmpty()) lastGgaTime = f[1];
            if (!f[9].isEmpty()) lastRmcDate = f[9];
            if (!f[2].isEmpty()) lastNmeaType = type;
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
        int visible = Math.max(visibleCount, sats.size());
        String state;
        int color;
        if (used >= 4) {
            state = "3D FIX";
            color = GOOD;
        } else if (used >= 3) {
            state = "2D FIX";
            color = WARN;
        } else if (visible > 0) {
            state = "可见卫星，未参与定位";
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
            if (lastLocation.hasAccuracy()) {
                pos += String.format(Locale.US, "水平精度 %.1f m\n", lastLocation.getAccuracy());
            }
            if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasVerticalAccuracy()) {
                pos += String.format(Locale.US, "垂直精度 %.1f m\n", lastLocation.getVerticalAccuracyMeters());
            }
            if (lastLocation.hasSpeed()) {
                pos += String.format(Locale.US, "速度    %.2f m/s (%.1f km/h)\n",
                        lastLocation.getSpeed(), lastLocation.getSpeed() * 3.6);
            }
            if (lastLocation.hasBearing()) {
                pos += String.format(Locale.US, "航向    %.0f°  %s\n",
                        lastLocation.getBearing(), cardinal(lastLocation.getBearing()));
            }
            if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasSpeedAccuracy()) {
                pos += String.format(Locale.US, "速度精度 %.2f m/s\n",
                        lastLocation.getSpeedAccuracyMetersPerSecond());
            }
            if (Build.VERSION.SDK_INT >= 26 && lastLocation.hasBearingAccuracy()) {
                pos += String.format(Locale.US, "航向精度 %.1f°\n",
                        lastLocation.getBearingAccuracyDegrees());
            }
            pos += "Provider " + lastLocation.getProvider();
        } else {
            pos = "还没有 Location 输出。\n请确认：位置开关、GPS provider、权限。";
        }
        positionView.setText(pos);

        String time = "";
        String tz = offsetLabel(tzOffsetMin);
        time += "接收机本地 (" + tz + ")  " +
                (lastNmeaEpochMs > 0 ? formatOffset(lastNmeaEpochMs, tzOffsetMin) : "—") + "\n";
        time += "接收机 UTC (NMEA)  " + (lastNmeaUtc.isEmpty() ? "—" : lastNmeaUtc) + "\n";
        if (lastLocation != null) {
            time += "接收机本地 (Location) " + formatOffset(lastLocation.getTime(), tzOffsetMin) + "\n";
            time += "接收机 UTC (Location) " + formatUtc(lastLocation.getTime()) + "\n";
        }
        time += "本机本地 (" + tz + ") " + formatOffset(System.currentTimeMillis(), tzOffsetMin) + "\n";
        time += "本机 UTC " + formatUtc(System.currentTimeMillis()) + "\n";
        time += "可见/参与 " + visible + " / " + used + "\n";
        if (!sats.isEmpty()) {
            float maxCn0 = 0, sum = 0;
            for (Sat s : sats) {
                maxCn0 = Math.max(maxCn0, s.cn0);
                sum += s.cn0;
            }
            time += String.format(Locale.US, "C/N0 最大 %.1f  平均 %.1f dB-Hz\n",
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
        if (tileUsed != null) tileUsed.setText(used + " / " + visible);
        if (tileCn0 != null) tileCn0.setText(tileMaxCn0 > 0 ? String.format(Locale.US, "%.1f", tileMaxCn0) : "—");
        if (tileAcc != null) {
            tileAcc.setText(lastLocation != null && lastLocation.hasAccuracy()
                    ? String.format(Locale.US, "%.1f m", lastLocation.getAccuracy()) : "—");
        }
        float speedMps = Float.NaN;
        float bearingDeg = Float.NaN;
        if (lastLocation != null && lastLocation.hasSpeed()) speedMps = lastLocation.getSpeed();
        if (lastLocation != null && lastLocation.hasBearing()) bearingDeg = lastLocation.getBearing();
        if (Float.isNaN(speedMps) && hasNmeaMotion) speedMps = (float) nmeaSpeedMps;
        if (Float.isNaN(bearingDeg) && hasNmeaMotion) bearingDeg = (float) nmeaBearingDeg;
        if (tileSpeed != null) {
            tileSpeed.setText(Float.isNaN(speedMps) ? "—" :
                    String.format(Locale.US, "%.1f km/h", speedMps * 3.6f));
        }
        if (tileHeading != null) {
            tileHeading.setText(Float.isNaN(bearingDeg) ? "—" :
                    String.format(Locale.US, "%.0f° %s", bearingDeg, cardinal(bearingDeg)));
        }

        Map<String, int[]> counts = new LinkedHashMap<>();
        for (Sat s : sats) {
            int[] c = counts.get(s.system);
            if (c == null) {
                c = new int[]{0, 0};
                counts.put(s.system, c);
            }
            c[0]++;
            if (s.used) c[1]++;
        }
        StringBuilder cb = new StringBuilder();
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            cb.append(String.format(Locale.US, "%-4s  可见 %2d  参与 %2d\n",
                    e.getKey(), e.getValue()[0], e.getValue()[1]));
        }
        constellationView.setText(cb.length() == 0 ? "还没有卫星状态" : cb.toString().trim());

        satHeaderView.setText("系统  PRN   C/N0   仰角  方位  频点       状态");
        satList.removeAllViews();
        for (Sat s : sats) {
            String flags = (s.used ? "FIX " : "    ") + (s.eph ? "E" : "-") + (s.alm ? "A" : "-");
            String freq = s.freqMhz > 0 ? String.format(Locale.US, "%7.2f", s.freqMhz) : "      -";
            String line = String.format(Locale.US, "%-4s %3d  %5.1f  %4.0f  %4.0f  %s MHz  %s",
                    s.system, s.svid, s.cn0, s.el, s.az, freq, flags);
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
        logState();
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
        o.put("timezone_offset_min", tzOffsetMin);
        o.put("nmea_utc", lastNmeaUtc);
        if (lastNmeaEpochMs > 0) o.put("nmea_local", formatOffset(lastNmeaEpochMs, tzOffsetMin));
        o.put("nmea_type", lastNmeaType);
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
        for (Sat s : sats) {
            maxCn0 = Math.max(maxCn0, s.cn0);
            sum += s.cn0;
            JSONObject sys = systems.optJSONObject(s.system);
            if (sys == null) {
                sys = new JSONObject();
                sys.put("visible", 0);
                sys.put("used", 0);
                systems.put(s.system, sys);
            }
            sys.put("visible", sys.optInt("visible") + 1);
            if (s.used) sys.put("used", sys.optInt("used") + 1);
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
                sat.put("cn0", s.cn0);
                sat.put("el", s.el);
                sat.put("az", s.az);
                sat.put("freq_mhz", s.freqMhz);
                sat.put("used", s.used);
                sat.put("eph", s.eph);
                sat.put("alm", s.alm);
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
            JSONArray enabled = new JSONArray();
            for (Map.Entry<String, Boolean> e : filters.entrySet()) {
                if (e.getValue()) enabled.put(e.getKey());
            }
            header.put("systems", enabled);
            writeSession(header);
            Log.i(TAG, "SESSION_START file=" + sessionFile.getAbsolutePath() +
                    " tz=" + tzOffsetMin + " systems=" + enabled);
            if (fileView != null) {
                fileView.setText("实时日志：\n" + sessionFile.getAbsolutePath() +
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
            root.put("nmea_utc", lastNmeaUtc);
            if (lastNmeaEpochMs > 0) {
                root.put("nmea_local", formatOffset(lastNmeaEpochMs, tzOffsetMin));
            }
            root.put("visible", visibleCount);
            root.put("used", fixSatellites);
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
                o.put("cn0_dbhz", s.cn0);
                o.put("elevation_deg", s.el);
                o.put("azimuth_deg", s.az);
                o.put("carrier_mhz", s.freqMhz);
                o.put("used_in_fix", s.used);
                o.put("ephemeris", s.eph);
                o.put("almanac", s.alm);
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
