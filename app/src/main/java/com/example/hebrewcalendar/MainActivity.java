package com.example.hebrewcalendar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TimePicker;

import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity implements Model.Host {
    private Model model;
    private CalView view;
    private EventStore store;

    private void hideNavigation() {
        // lay the app out under the bottom bar, so phones that keep an empty bar show the app through it
        int under = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (Build.VERSION.SDK_INT >= 26) under |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; // dark icons, if any
        getWindow().getDecorView().setSystemUiVisibility(under);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(under | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideNavigation();
    }

    private FrameLayout frame;

    /** Some phones draw the clock bar over the app. Measure the overlap and move the calendar down by it. */
    private void stayBelowClockBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id == 0) return;
        int[] at = new int[2];
        frame.getLocationOnScreen(at);
        int overlap = Math.max(0, getResources().getDimensionPixelSize(id) - at[1]);
        if ((getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0) overlap = 0;
        if (frame.getPaddingTop() != overlap) frame.setPadding(0, overlap, 0, 0);
    }

    /** Status and navigation bars follow the chosen theme. */
    private void paintBars() {
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(CalView.THEMES[model.theme][0]);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            getWindow().setNavigationBarColor(0x00000000);
            if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Reminders.ensureChannel(this);
        store = Reminders.load(this);
        store.onChange = new Runnable() {
            @Override public void run() {
                Reminders.save(MainActivity.this, store);
                Reminders.rescheduleAll(MainActivity.this, store);
            }
        };
        model = new Model(Reminders.todayRD(), store);
        model.host = this;
        model.israel = Reminders.prefs(this).getBoolean("israel", false);
        model.invY = Reminders.prefs(this).getBoolean("invY", false);
        model.chabad = Reminders.prefs(this).getBoolean("chabad", true);
        model.theme = Math.abs(Reminders.prefs(this).getInt("theme", 0)) % Model.THEME_NAMES.length;
        paintBars();
        model.onSettingsChanged = new Runnable() {
            @Override public void run() {
                Reminders.prefs(MainActivity.this).edit().putBoolean("israel", model.israel)
                        .putBoolean("invY", model.invY).putBoolean("chabad", model.chabad).putInt("theme", model.theme).apply();
                paintBars();
                if (frame != null) frame.setBackgroundColor(CalView.THEMES[model.theme][0]);
            }
        };
        view = new CalView(this, model);
        try {
            view.regular = Typeface.createFromAsset(getAssets(), "font-regular.ttf");
            view.heavy = Typeface.createFromAsset(getAssets(), "font-bold.ttf");
        } catch (RuntimeException e) { /* keep the system font */ }
        frame = new FrameLayout(this);
        frame.setBackgroundColor(CalView.THEMES[model.theme][0]); // shows behind the clock bar
        frame.addView(view);
        setContentView(frame);
        frame.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() { stayBelowClockBar(); }
        });
        hideNavigation();
        view.requestFocus();
        handle(getIntent());
        Reminders.rescheduleAll(this, store);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
        view.invalidate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        model.todayRD = Reminders.todayRD();
        view.invalidate();
    }

    // ------------------------------------------------- calendar intents from other apps
    private static int rdFromMillis(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return HebCal.gregToRD(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private void handle(Intent in) {
        if (in == null) return;
        String action = in.getAction();
        int rd = in.getIntExtra("rd", Integer.MIN_VALUE);
        if (rd != Integer.MIN_VALUE) { // tapped a reminder notification
            model.showDay(rd);
            return;
        }
        if (Intent.ACTION_VIEW.equals(action) && in.getData() != null) {
            Uri d = in.getData();
            if ("com.android.calendar".equals(d.getHost())) { // content://com.android.calendar/time/<millis>
                long ms = -1;
                try { ms = Long.parseLong(d.getLastPathSegment()); } catch (NumberFormatException ex) { ms = in.getLongExtra("beginTime", -1); }
                if (ms > 0) model.showDate(rdFromMillis(ms));
            }
        } else if (Intent.ACTION_INSERT.equals(action) || Intent.ACTION_EDIT.equals(action)) { // "add an event" from another app
            long begin = in.getLongExtra("beginTime", -1);
            int day = begin > 0 ? rdFromMillis(begin) : Reminders.todayRD();
            int minutes = -1;
            if (begin > 0 && !in.getBooleanExtra("allDay", false)) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(begin);
                minutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            }
            model.newEventFor(day, in.getStringExtra("title"), minutes);
        }
    }

    // ------------------------------------------------------------ Model.Host
    @Override
    public void promptText(String label, String current) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(current);
        input.setSelection(input.getText().length());
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(label)
                .setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        model.textEntered(input.getText().toString());
                        view.invalidate();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    @Override
    public void promptTime(int minutes) {
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override public void onTimeSet(TimePicker picker, int hour, int minute) {
                model.setTime(hour * 60 + minute);
                view.invalidate();
            }
        }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(this)).show();
    }

    @Override
    public void notifyPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }
}
