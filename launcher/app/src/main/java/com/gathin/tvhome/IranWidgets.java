package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.icu.util.Calendar;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;

final class IranWidgets {
    private static final String WEATHER_URL = "https://api.open-meteo.com/v1/forecast"
            + "?latitude=31.3183&longitude=48.6706&current=temperature_2m,weather_code&timezone=Asia%2FTehran";
    private static final long WEATHER_INTERVAL = 30 * 60_000L;
    private final Activity activity;
    private final SharedPreferences data;
    private final TextView weather;
    private final TextView countdown;
    private final TextView miniCalendar;
    private final TextView bluetooth;
    private boolean fetching;
    private long lastAttempt;

    IranWidgets(Activity activity) {
        this.activity = activity;
        data = activity.getSharedPreferences("iran_widgets", Activity.MODE_PRIVATE);
        weather = activity.findViewById(R.id.ahvazWeather);
        countdown = activity.findViewById(R.id.eventCountdown);
        miniCalendar = activity.findViewById(R.id.miniCalendar);
        bluetooth = activity.findViewById(R.id.btnInputs);
        miniCalendar.setOnClickListener(v -> showMonth(IranCalendar.forDate(LocalDate.now(IranCalendar.ZONE))));
        bluetooth.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_tsco_bluetooth, 0, 0, 0);
        bluetooth.setOnClickListener(v -> openSettings(activity, Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    void update() {
        LocalDate today = LocalDate.now(IranCalendar.ZONE);
        int year = IranCalendar.forDate(today).get(Calendar.YEAR);
        List<IranCalendar.Event> events = events(year);
        events.addAll(IranCalendar.events(year + 1));
        events.stream().filter(event -> event.countdown && !event.date.isBefore(today))
                .min(Comparator.comparing(event -> event.date))
                .ifPresent(event -> countdown.setText(event.remaining(today)));
        LocalDate saturday = today.minusDays(IranCalendar.forDate(today).get(Calendar.DAY_OF_WEEK) % 7);
        StringBuilder week = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            LocalDate day = saturday.plusDays(i);
            String number = IranCalendar.digits(Integer.toString(IranCalendar.forDate(day).get(Calendar.DATE)));
            if (i > 0) week.append("  ");
            week.append(day.equals(today) ? "[" + number + "]" : number);
        }
        miniCalendar.setText("▦  " + IranCalendar.persian(today) + "\n" + week);
        miniCalendar.setContentDescription("تقویم شمسی، " + IranCalendar.persian(today));
        refreshBluetooth();
        renderWeather();
        long now = System.currentTimeMillis();
        if (fetching || now - data.getLong("weather_at", 0) < WEATHER_INTERVAL
                || now - lastAttempt < 120_000L) return;
        fetching = true;
        lastAttempt = now;
        new Thread(this::fetchWeather, "ahvaz-weather").start();
    }

    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("MissingPermission")
    private void refreshBluetooth() {
        BluetoothManager manager = activity.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        String label = "بلوتوث";
        try {
            if (adapter != null && !adapter.isEnabled()) label = "بلوتوث خاموش";
            if (adapter != null && adapter.isEnabled()) {
                boolean connected = adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
                        || adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothAdapter.STATE_CONNECTED
                        || !manager.getConnectedDevices(BluetoothProfile.GATT).isEmpty();
                label = connected ? "بلوتوث متصل" : "بلوتوث روشن";
            }
        } catch (SecurityException ignored) {
            // The settings shortcut remains available if the firmware withholds status.
        }
        bluetooth.setText(label);
        bluetooth.setContentDescription(label);
    }

    private void fetchWeather() {
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL(WEATHER_URL).openConnection();
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder body = new StringBuilder();
                char[] buffer = new char[1024];
                int count;
                while ((count = reader.read(buffer)) != -1 && body.length() < 16_384) body.append(buffer, 0, count);
                JSONObject current = new JSONObject(body.toString()).getJSONObject("current");
                data.edit().putInt("temperature", (int) Math.round(current.getDouble("temperature_2m")))
                        .putInt("weather_code", current.getInt("weather_code"))
                        .putLong("weather_at", System.currentTimeMillis()).apply();
            }
        } catch (java.io.IOException | JSONException ignored) {
            // Keep the last successful reading.
        } finally {
            if (connection != null) connection.disconnect();
            activity.runOnUiThread(() -> {
                fetching = false;
                if (!activity.isDestroyed()) renderWeather();
            });
        }
    }

    private void renderWeather() {
        long updated = data.getLong("weather_at", 0);
        if (updated == 0) {
            weather.setText("اهواز · آب‌وهوا در دسترس نیست");
            return;
        }
        int code = data.getInt("weather_code", -1);
        String condition;
        if (code == 0) condition = "☀ صاف";
        else if (code <= 2 && code >= 0) condition = "⛅ نیمه‌ابری";
        else if (code == 3) condition = "☁ ابری";
        else if (code == 45 || code == 48) condition = "≋ مه";
        else if (code >= 95) condition = "ϟ رعدوبرق";
        else if ((code >= 71 && code <= 77) || code == 85 || code == 86) condition = "❄ برف";
        else if (code >= 51 && code <= 82) condition = "☂ باران";
        else condition = "نامشخص";
        String text = "اهواز · " + IranCalendar.digits(Integer.toString(data.getInt("temperature", 0)))
                + "° · " + condition;
        if (System.currentTimeMillis() - updated >= WEATHER_INTERVAL) {
            LocalDate date = java.time.Instant.ofEpochMilli(updated).atZone(IranCalendar.ZONE).toLocalDate();
            text += "\nذخیره‌شده · " + IranCalendar.persian(date) + "، " + IranCalendar.time(updated);
        } else text += "\nOpen-Meteo";
        weather.setText(text);
        weather.setContentDescription(text + " · Open-Meteo");
    }

    private List<IranCalendar.Event> events(int year) {
        List<IranCalendar.Event> events = new ArrayList<>(IranCalendar.events(year));
        JSONArray entries = personalEvents();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) continue;
            try {
                LocalDate date = LocalDate.parse(item.getString("date"));
                events.add(new IranCalendar.Event(date, item.getString("name"), false, true));
            } catch (JSONException | java.time.DateTimeException ignored) {
                // Skip malformed saved entries.
            }
        }
        return events;
    }

    private JSONArray personalEvents() {
        try {
            return new JSONArray(data.getString("personal_events", "[]"));
        } catch (JSONException invalid) {
            return new JSONArray();
        }
    }

    private void showMonth(Calendar date) {
        int year = date.get(Calendar.YEAR);
        int month = date.get(Calendar.MONTH);
        Calendar first = IranCalendar.month(year, month);
        LocalDate start = IranCalendar.gregorian(first);
        LocalDate today = LocalDate.now(IranCalendar.ZONE);
        int skip = first.get(Calendar.DAY_OF_WEEK) % 7;
        int days = first.getActualMaximum(Calendar.DATE);
        List<IranCalendar.Event> events = events(year);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout labels = new LinearLayout(activity);
        labels.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.addView(labels);
        for (String weekday : new String[]{"ش", "ی", "د", "س", "چ", "پ", "ج"}) cell(labels, weekday);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(IranCalendar.MONTHS[month] + " " + IranCalendar.digits(Integer.toString(year)))
                .setView(panel)
                .setNeutralButton("ماه پیش", (d, w) -> { first.add(Calendar.MONTH, -1); showMonth(first); })
                .setPositiveButton("ماه بعد", (d, w) -> { first.add(Calendar.MONTH, 1); showMonth(first); })
                .setNegativeButton("بستن", null).create();
        for (int row = 0; row * 7 < skip + days; row++) {
            LinearLayout line = new LinearLayout(activity);
            line.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            panel.addView(line);
            for (int column = 0; column < 7; column++) {
                int day = row * 7 + column - skip + 1;
                TextView tile = cell(line, day < 1 || day > days ? "" : IranCalendar.digits(Integer.toString(day)));
                if (day < 1 || day > days) continue;
                LocalDate actual = start.plusDays(day - 1L);
                boolean marked = false;
                for (IranCalendar.Event event : events) {
                    if (!event.date.equals(actual)) continue;
                    marked = true;
                    tile.append(" •");
                    tile.setContentDescription(IranCalendar.persian(actual) + "، " + event.name);
                    if (event.holiday) tile.setTextColor(0xffff9da4);
                }
                if (column == 6) tile.setTextColor(0xffff9da4);
                if (actual.equals(today)) tile.setTypeface(activity.getResources().getFont(R.font.vazirmatn_bold));
                if (marked || actual.equals(today)) tile.setActivated(true);
                tile.setSelected(actual.equals(today));
                tile.setBackgroundResource(R.drawable.tsco_calendar_day);
                tile.setFocusable(true);
                tile.setOnClickListener(v -> { dialog.dismiss(); dayDetails(actual, events, first); });
            }
        }
        dialog.show();
    }

    private void dayDetails(LocalDate day, List<IranCalendar.Event> events, Calendar month) {
        List<String> names = new ArrayList<>();
        if (day.getDayOfWeek() == java.time.DayOfWeek.FRIDAY) names.add("تعطیل هفتگی");
        for (IranCalendar.Event event : events) if (day.equals(event.date)) names.add(event.name);
        new AlertDialog.Builder(activity).setTitle(IranCalendar.persian(day))
                .setMessage(names.isEmpty() ? "مناسبتی ثبت نشده" : android.text.TextUtils.join("\n", names))
                .setPositiveButton("افزودن مناسبت", (d, w) -> addEvent(day, month))
                .setNegativeButton("بازگشت به ماه", (d, w) -> showMonth(month)).show();
    }

    private void addEvent(LocalDate day, Calendar month) {
        EditText name = new EditText(activity);
        name.setSingleLine(true);
        name.setHint("نام مناسبت");
        name.setTypeface(activity.getResources().getFont(R.font.vazirmatn_regular));
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(IranCalendar.persian(day)).setView(name)
                .setPositiveButton("ذخیره", null).setNegativeButton("بازگشت", (d, w) -> showMonth(month)).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) {
                name.setError("نام مناسبت را وارد کنید");
                return;
            }
            JSONArray entries = personalEvents();
            try {
                entries.put(new JSONObject().put("date", day.toString()).put("name", value));
                data.edit().putString("personal_events", entries.toString()).apply();
            } catch (JSONException unexpected) {
                throw new IllegalStateException(unexpected);
            }
            dialog.dismiss();
            update();
            showMonth(month);
        }));
        dialog.show();
    }

    private TextView cell(LinearLayout row, String text) {
        TextView cell = new TextView(activity);
        cell.setText(text);
        cell.setTextColor(Color.WHITE);
        cell.setTextSize(16);
        cell.setGravity(Gravity.CENTER);
        cell.setTypeface(activity.getResources().getFont(R.font.vazirmatn_medium));
        row.addView(cell, new LinearLayout.LayoutParams(0, dp(36), 1));
        return cell;
    }

    static void openSettings(Activity activity, String action) {
        try {
            activity.startActivity(new Intent(action));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (ActivityNotFoundException | SecurityException ignored) {
                Toast.makeText(activity, "تنظیمات دستگاه در دسترس نیست", Toast.LENGTH_LONG).show();
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
