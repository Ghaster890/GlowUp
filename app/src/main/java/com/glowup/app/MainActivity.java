package com.glowup.app;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int HOME = 0, TRAIN = 1, PROGRESS = 2, SETTINGS = 3;
    private static final int EXPORT_REQUEST = 41, IMPORT_REQUEST = 42, NOTIFICATION_REQUEST = 43;
    private static final int BG = 0xFF080B09, SURFACE = 0xFF111813, SURFACE_2 = 0xFF17211A;
    private static final int LINE = 0xFF28352B, LIME = 0xFFB8FF3B, GREEN = 0xFF84D890;
    private static final int WHITE = 0xFFF4F7F2, MUTED = 0xFF9AA69D, DIM = 0xFF7D8A80;
    private GlowDb db;
    private SharedPreferences prefs;
    private LinearLayout shell;
    private FrameLayout contentHost;
    private int tab = HOME, planDay;
    private int renderedTab = HOME;
    private boolean refreshDailyToolsOnResume;
    private String activeSessionId;
    private int stepWeekOffset;
    private boolean stepReceiverRegistered, stepPermissionPending;
    private TextView stepCountView, stepGoalView, stepStatusView, stepWeekRangeView, stepWeekStatsView;
    private Button stepPrimaryButton, stepManualButton, stepWeekNextButton;
    private StepMeterView stepMeterView;
    private StepWeekChartView stepWeekChartView;
    private float lastStepProgress = -1f, lastWaterProgress = -1f;
    private final BroadcastReceiver stepUpdates = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshStepSummary();
            refreshStepWeek();
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db = new GlowDb(this);
        prefs = getSharedPreferences("glowup", MODE_PRIVATE);
        planDay = todayPlanDay();
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);
        shell.setFocusableInTouchMode(true);
        setContentView(shell);
        window.getDecorView().setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                shell.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                shell.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        window.getDecorView().requestApplyInsets();
        ReminderScheduler.scheduleAll(this, prefs);
        rebuild();
        handler.postDelayed(this::requestNotificationPermissionIfNeeded, 700);
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(StepTrackingService.ACTION_STEPS_UPDATED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(stepUpdates, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(stepUpdates, filter);
        stepReceiverRegistered = true;
        if (prefs.getBoolean("steps_enabled", false)) {
            if (hasStepSensor() && hasStepPermission()) {
                try { startStepTrackingService(); }
                catch (RuntimeException e) { prefs.edit().putBoolean("steps_enabled", false).apply(); }
            } else prefs.edit().putBoolean("steps_enabled", false).apply();
        }
        refreshStepSummary();
        refreshStepWeek();
    }

    @Override protected void onResume() {
        super.onResume();
        ReminderScheduler.scheduleAll(this, prefs);
        if (stepPermissionPending && hasStepPermission()) enableStepTracking();
        refreshStepSummary();
        refreshStepWeek();
        if (refreshDailyToolsOnResume) { refreshDailyToolsOnResume = false; if (tab == HOME && activeSessionId == null) rebuild(); }
    }

    @Override protected void onStop() {
        if (stepReceiverRegistered) {
            unregisterReceiver(stepUpdates);
            stepReceiverRegistered = false;
        }
        super.onStop();
    }

    private void rebuild() {
        stepCountView = null; stepGoalView = null; stepStatusView = null; stepPrimaryButton = null;
        stepManualButton = null; stepMeterView = null; stepWeekRangeView = null; stepWeekStatsView = null;
        stepWeekChartView = null; stepWeekNextButton = null;
        shell.removeAllViews();
        shell.addView(buildTopBar(), new LinearLayout.LayoutParams(-1, dp(68)));
        contentHost = new FrameLayout(this);
        shell.addView(contentHost, new LinearLayout.LayoutParams(-1, 0, 1));
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = column();
        page.setPadding(dp(20), dp(12), dp(20), dp(30));
        if (activeSessionId != null) renderActiveWorkout(page);
        else if (tab == HOME) renderHome(page);
        else if (tab == TRAIN) renderTraining(page);
        else if (tab == PROGRESS) renderProgress(page);
        else renderSettings(page);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        contentHost.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        int previousTab=renderedTab;
        if(previousTab!=tab)animateTabContent(scroll,previousTab,tab);
        shell.addView(activeSessionId == null ? buildBottomNav(previousTab) : buildWorkoutBar(),
                new LinearLayout.LayoutParams(-1, dp(72)));
        renderedTab=tab;
    }

    private void animateTabContent(View content,int fromTab,int toTab) {
        if(!ValueAnimator.areAnimatorsEnabled())return;
        float offset=toTab>fromTab?dp(14):-dp(14);
        content.setTranslationX(offset);content.setAlpha(0.72f);
        content.animate().translationX(0).alpha(1f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(6), dp(16), dp(6));
        if (activeSessionId != null) {
            IconView back = new IconView(this, "back", WHITE);
            addIconButton(bar, back, "Leave workout screen", () -> {
                activeSessionId = null; tab = HOME; rebuild();
            });
            LinearLayout labels = column();
            labels.addView(tx("Workout", 19, WHITE, true));
            TextView subtitle = tx("SESSION IN PROGRESS", 9, LIME, true);
            subtitle.setLetterSpacing(0.12f);
            labels.addView(subtitle);
            bar.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            GlowDb.Workout w = db.getWorkout(activeSessionId);
            bar.addView(tx(w == null ? "" : durationLabel(w.startedAt), 13, MUTED, true));
            return bar;
        }
        TextView mark = tx("G", 22, BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(shape(LIME, LIME, 14, false));
        bar.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout brand = column();
        brand.setPadding(dp(11), 0, 0, 0);
        brand.addView(tx("GlowUp", 20, WHITE, true));
        TextView tagline = tx("BUILD YOUR BEST SELF.", 9, GREEN, true);
        tagline.setLetterSpacing(0.12f);
        brand.addView(tagline);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        addIconButton(bar, new IconView(this, "settings", MUTED), "Open settings", () -> {
            tab = SETTINGS; rebuild();
        });
        return bar;
    }

    private LinearLayout buildBottomNav(int previousTab) {
        LinearLayout nav = row();
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(dp(4), dp(4), dp(4), dp(4));
        nav.setBackgroundColor(BG);
        String[] labels = {"Home", "Train", "Progress", "Settings"};
        String[] icons = {"home", "train", "progress", "settings"};
        for (int i = 0; i < labels.length; i++) {
            final int destination = i;
            boolean selected = tab == i;
            LinearLayout item = column();
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(3), dp(4), dp(2));
            item.setBackground(rippleBackground(selected ? 0xFF1B2A1D : BG, 16));
            item.addView(new IconView(this, icons[i], selected ? LIME : MUTED),
                    new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView label = tx(labels[i], 10, selected ? LIME : MUTED, selected);
            LinearLayout.LayoutParams labelLp = lp(-2, -2);
            labelLp.topMargin = dp(2);
            item.addView(label, labelLp);
            item.setMinimumHeight(dp(54));
            item.setContentDescription(labels[i]);
            item.setOnClickListener(v -> { tab = destination; rebuild(); });
            if (selected && previousTab != tab && ValueAnimator.areAnimatorsEnabled()) {
                item.setScaleX(0.94f); item.setScaleY(0.94f); item.setAlpha(0.72f);
                item.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(210)
                        .setInterpolator(new DecelerateInterpolator(1.6f)).start();
            }
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return nav;
    }

    private LinearLayout buildWorkoutBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(10), dp(18), dp(10));
        bar.setBackground(shape(SURFACE, LINE, 16, true));
        bar.addView(tx("Autosaved on this phone", 12, MUTED, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        Button finish = button("Finish workout", LIME, BG, 14, true);
        finish.setOnClickListener(v -> finishWorkout());
        bar.addView(finish, new LinearLayout.LayoutParams(dp(152), dp(48)));
        return bar;
    }

    private void renderHome(LinearLayout page) {
        GlowDb.PlanDay plan = db.getPlanDay(todayPlanDay());
        GlowDb.Workout active = db.getActiveWorkout();
        page.addView(tx(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new Date()),
                13, MUTED, false));
        TextView headline = tx("Make today count.", 27, WHITE, true);
        LinearLayout.LayoutParams headLp = lp(-1, -2); headLp.topMargin = dp(5);
        page.addView(headline, headLp);

        addSectionHeading(page,"Training","Today's planned machine session");
        LinearLayout session = card();
        session.setPadding(dp(16), dp(16), dp(16), dp(14));
        LinearLayout titleLine = row(); titleLine.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = column();
        titleCol.addView(tx(plan == null ? "Rest day" : plan.title, 20, WHITE, true));
        titleCol.addView(tx(plan == null ? "Take a recovery day" : plan.focus, 13, MUTED, false));
        titleLine.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));
        if (plan != null) {
            TextView day = tx(String.format(Locale.getDefault(), "DAY %02d / 06", plan.dayIndex), 10, LIME, true);
            day.setLetterSpacing(0.08f);
            titleLine.addView(day);
        }
        session.addView(titleLine);
        if (plan != null) {
            TextView timing = tx("Today at " + gymTimeLabel() + "  ·  " + plan.moves.size() + " movements",
                    12, GREEN, true);
            LinearLayout.LayoutParams timeLp = lp(-1, -2); timeLp.topMargin = dp(11);
            session.addView(timing, timeLp);
            View rule = divider(); LinearLayout.LayoutParams ruleLp = lp(-1, dp(1));
            ruleLp.topMargin = dp(13); ruleLp.bottomMargin = dp(7); session.addView(rule, ruleLp);
            for (int i = 0; i < Math.min(3, plan.moves.size()); i++) {
                GlowDb.PlanMove move = plan.moves.get(i);
                LinearLayout moveLine = row(); moveLine.setGravity(Gravity.CENTER_VERTICAL);
                moveLine.setPadding(0, dp(5), 0, dp(5));
                moveLine.addView(tx(move.name, 13, WHITE, false),
                        new LinearLayout.LayoutParams(0, -2, 1));
                moveLine.addView(tx(move.targetSets + " × " + repRange(move.targetReps, move.targetRepsMax), 12, MUTED, true));
                session.addView(moveLine);
            }
            Button start = button(active == null ? "Start workout" : "Resume workout", LIME, BG, 15, true);
            LinearLayout.LayoutParams startLp = lp(-1, dp(48)); startLp.topMargin = dp(12);
            session.addView(start, startLp);
            start.setOnClickListener(v -> openWorkout(plan.dayIndex));
        } else {
            session.addView(tx("Your six training days are done for this week. Hydrate and recover.",
                    13, MUTED, false));
            Button viewPlan = button("View training plan", LIME, BG, 14, true);
            LinearLayout.LayoutParams viewLp = lp(-1, dp(50)); viewLp.topMargin = dp(14);
            session.addView(viewPlan, viewLp);
            viewPlan.setOnClickListener(v -> { tab = TRAIN; rebuild(); });
        }
        LinearLayout.LayoutParams sessionLp = lp(-1, -2); sessionLp.topMargin = dp(0);
        page.addView(session, sessionLp);

        addSectionHeading(page,"Steps","Daily total and goal progress");
        renderStepCard(page);
        int waterGoal = goalMl();
        int drank = db.getTodayWater();
        LinearLayout waterCard = card();
        waterCard.setPadding(dp(14), dp(13), dp(14), dp(12));
        LinearLayout waterHeader = row();
        waterHeader.setGravity(Gravity.CENTER_VERTICAL);
        waterHeader.addView(tx("Water", 17, WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button editWaterGoal = button("Goal " + formatNumber(waterGoal) + " ml", SURFACE_2, GREEN, 11, true);
        editWaterGoal.setContentDescription("Change daily water goal");
        editWaterGoal.setOnClickListener(v -> chooseGoal());
        waterHeader.addView(editWaterGoal);
        waterCard.addView(waterHeader);

        LinearLayout amountLine = row();
        amountLine.setGravity(Gravity.BOTTOM);
        amountLine.addView(tx(formatNumber(drank), 31, WHITE, true));
        TextView measure = tx(" ml  /  " + formatNumber(waterGoal) + " ml", 13, MUTED, false);
        measure.setPadding(0, 0, 0, dp(5));
        amountLine.addView(measure);
        amountLine.setContentDescription(formatNumber(drank) + " millilitres consumed of "
                + formatNumber(waterGoal) + " millilitres goal");
        LinearLayout.LayoutParams amountLp = lp(-1, -2);
        amountLp.topMargin = dp(6);
        waterCard.addView(amountLine, amountLp);

        float waterProgressTarget = Math.min(1f, (float) drank / Math.max(1, waterGoal));
        float waterProgressStart = lastWaterProgress < 0f ? 0f : lastWaterProgress;
        WaterProgressView waterProgress = new WaterProgressView(this, waterProgressStart, waterProgressTarget);
        lastWaterProgress = waterProgressTarget;
        waterProgress.setContentDescription("Daily water progress: " + formatNumber(drank)
                + " of " + formatNumber(waterGoal) + " millilitres");
        LinearLayout.LayoutParams progressLp = lp(-1, dp(9));
        progressLp.topMargin = dp(10);
        waterCard.addView(waterProgress, progressLp);

        String progressText = drank >= waterGoal
                ? "Daily goal reached" + (drank > waterGoal ? " · " + formatNumber(drank - waterGoal) + " ml over" : "")
                : formatNumber(waterGoal - drank) + " ml to your daily goal";
        TextView waterProgressLabel = tx(progressText, 12, GREEN, true);
        waterProgressLabel.setContentDescription(progressText);
        LinearLayout.LayoutParams progressTextLp = lp(-1, -2);
        progressTextLp.topMargin = dp(7);
        waterCard.addView(waterProgressLabel, progressTextLp);

        LinearLayout quick = row();
        quick.setGravity(Gravity.CENTER_VERTICAL);
        int[] amounts = {250, 500, 750};
        for (int amount : amounts) {
            Button add = button("+ " + amount + " ml", SURFACE_2, WHITE, 12, false);
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, dp(48), 1);
            addLp.rightMargin = dp(7);
            addLp.topMargin = dp(12);
            quick.addView(add, addLp);
            add.setOnClickListener(v -> addWater(amount));
        }
        Button custom = button("Custom", SURFACE_2, GREEN, 12, true);
        LinearLayout.LayoutParams customLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        customLp.topMargin = dp(12);
        quick.addView(custom, customLp);
        custom.setOnClickListener(v -> promptWater());
        waterCard.addView(quick);

        boolean waterRemindersOn = prefs.getBoolean("water_enabled", true);
        boolean waterNotificationsReady = notificationChannelEnabled(ReminderScheduler.CHANNEL_WATER);
        String reminderText = !waterRemindersOn
                ? "Reminders off · tap to configure"
                : !waterNotificationsReady
                ? "Allow notifications to receive water reminders"
                : "Reminders on · every " + prefs.getInt("water_interval", 60)
                + " min · active " + waterActiveHoursLabel();
        TextView reminder = tx(reminderText, 12, GREEN, false);
        reminder.setMinimumHeight(dp(48));
        reminder.setGravity(Gravity.CENTER_VERTICAL);
        reminder.setContentDescription(reminderText);
        reminder.setBackground(rippleForeground(10));
        reminder.setOnClickListener(v -> {
            if (waterRemindersOn && !waterNotificationsReady) manageNotificationAccess();
            else { tab = SETTINGS; rebuild(); }
        });
        LinearLayout.LayoutParams remLp = lp(-1, -2);
        remLp.topMargin = dp(7);
        waterCard.addView(reminder, remLp);
        page.addView(waterCard);
        renderDailyToolsPreview(page);
        addSectionHeading(page, "This week", "Six training days");
        page.addView(buildScheduleStrip(todayPlanDay()));
        addSectionHeading(page, "Recent training", "Saved on this phone");
        List<GlowDb.WorkoutSummary> recent = db.getRecentWorkouts(2);
        if (recent.isEmpty()) {
            TextView empty = tx("Your first workout will appear here. GlowUp includes no sample history.",
                    13, MUTED, false);
            page.addView(empty);
        } else for (GlowDb.WorkoutSummary workout : recent) page.addView(workoutSummaryRow(workout));
    }

    private void renderDailyToolsPreview(LinearLayout page) {
        List<GlowDb.DailyTask> tasks = db.getTasksForDay(GlowDb.stepDateKey(System.currentTimeMillis()));
        int done = 0; for (GlowDb.DailyTask task : tasks) if (task.done) done++;
        addSectionHeading(page, "To-do", "The work you want to finish today");
        LinearLayout notes = card(); notes.setPadding(dp(14), dp(12), dp(14), dp(12));
        String taskSummary = tasks.isEmpty() ? "Nothing on today's list yet" : tasks.size() + " tasks | " + done + " complete";
        notes.addView(tx(taskSummary, 14, WHITE, true));
        for (int i = 0; i < Math.min(2, tasks.size()); i++) {
            GlowDb.DailyTask task = tasks.get(i);
            TextView line = tx((task.done ? "DONE: " : "OPEN: ") + task.title, 12, task.done ? MUTED : WHITE, false);
            LinearLayout.LayoutParams lineLp = lp(-1, -2); lineLp.topMargin = dp(7); notes.addView(line, lineLp);
        }
        Button openTasks = button(tasks.isEmpty() ? "Add a task" : "Open today's list", SURFACE_2, GREEN, 12, true);
        LinearLayout.LayoutParams taskButtonLp = lp(-1, dp(46)); taskButtonLp.topMargin = dp(10); notes.addView(openTasks, taskButtonLp);
        openTasks.setOnClickListener(v -> openDailyTools(DailyToolsActivity.PAGE_TASKS));
        page.addView(notes);

        List<GlowDb.MealEntry> meals = db.getMealsForToday();
        JSONObject total = FoodSearchClient.totalMeals(meals);
        addSectionHeading(page, "Meals", "Calories, macros, and listed micronutrients");
        LinearLayout food = card(); food.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tx("Today's intake", 14, WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(tx(meals.isEmpty() ? "0 kcal" : FoodSearchClient.formatValue(total, "calories"), 18, GREEN, true));
        food.addView(row);
        LinearLayout.LayoutParams macroLp = lp(-1, -2); macroLp.topMargin = dp(7);
        food.addView(tx(FoodSearchClient.macroLine(total), 11, MUTED, false), macroLp);
        Button openMeals = button(meals.isEmpty() ? "Log what you ate" : "Open meal log | " + meals.size() + " foods", SURFACE_2, GREEN, 12, true);
        LinearLayout.LayoutParams mealButtonLp = lp(-1, dp(46)); mealButtonLp.topMargin = dp(10); food.addView(openMeals, mealButtonLp);
        openMeals.setOnClickListener(v -> openDailyTools(DailyToolsActivity.PAGE_MEALS));
        page.addView(food);
    }

    private void openDailyTools(int page) {
        refreshDailyToolsOnResume = true;
        startActivity(new Intent(this, DailyToolsActivity.class).putExtra(DailyToolsActivity.EXTRA_PAGE, page));
    }

    private void renderTraining(LinearLayout page) {
        page.addView(tx("Your training plan", 24, WHITE, true));
        TextView intro = tx("Six machine-based sessions. Choose a day to review or edit its movements.",
                13, MUTED, false);
        LinearLayout.LayoutParams introLp = lp(-1, -2); introLp.topMargin = dp(7); page.addView(intro, introLp);
        LinearLayout.LayoutParams scheduleLp = lp(-1, -2); scheduleLp.topMargin = dp(17);
        page.addView(buildScheduleStrip(planDay), scheduleLp);
        GlowDb.PlanDay plan = db.getPlanDay(planDay);
        if (plan == null) {
            TextView rest = tx("Sunday is a rest day. Your plan resumes on Monday.", 14, MUTED, false);
            LinearLayout.LayoutParams restLp = lp(-1, -2); restLp.topMargin = dp(20); page.addView(rest, restLp);
            return;
        }
        LinearLayout titleLine = row(); titleLine.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = column();
        names.addView(tx(plan.title, 22, WHITE, true));
        names.addView(tx(plan.focus, 13, MUTED, false));
        titleLine.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        Button edit = button("Edit plan", SURFACE_2, GREEN, 12, true);
        titleLine.addView(edit, new LinearLayout.LayoutParams(dp(96), dp(48)));
        edit.setOnClickListener(v -> editPlanDialog(plan));
        LinearLayout.LayoutParams titleLp = lp(-1, -2); titleLp.topMargin = dp(21); page.addView(titleLine, titleLp);
        View rule = divider(); LinearLayout.LayoutParams ruleLp = lp(-1, dp(1));
        ruleLp.topMargin = dp(13); ruleLp.bottomMargin = dp(7); page.addView(rule, ruleLp);
        for (int i = 0; i < plan.moves.size(); i++) {
            GlowDb.PlanMove move = plan.moves.get(i);
            LinearLayout line = row(); line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(12), 0, dp(12));
            line.addView(tx(String.format(Locale.getDefault(), "%02d", i + 1), 12, GREEN, true),
                    new LinearLayout.LayoutParams(dp(35), -2));
            LinearLayout detail = column();
            detail.addView(tx(move.name, 15, WHITE, true));
            detail.addView(tx(move.equipment + "  ·  " + move.targetSets + " sets  ·  "
                    + repRange(move.targetReps, move.targetRepsMax) + " reps", 12, MUTED, false));
            line.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
            line.setContentDescription(move.name + ", " + move.targetSets
                    + " sets, " + repRange(move.targetReps, move.targetRepsMax) + " reps on "
                    + move.equipment + ". Long press to edit.");
            line.setOnLongClickListener(v -> { moveOptions(move); return true; });
            page.addView(line);
            if (i < plan.moves.size() - 1) page.addView(divider());
        }
        Button add = button("Add a movement", SURFACE_2, GREEN, 14, true);
        LinearLayout.LayoutParams addLp = lp(-1, dp(50)); addLp.topMargin = dp(14); page.addView(add, addLp);
        add.setOnClickListener(v -> addPlanMoveDialog(plan.dayIndex));
        Button start = button("Start this workout", LIME, BG, 15, true);
        LinearLayout.LayoutParams startLp = lp(-1, dp(52)); startLp.topMargin = dp(11); page.addView(start, startLp);
        start.setOnClickListener(v -> openWorkout(plan.dayIndex));
        TextView hint = tx("Warm up 5-10 min. Rest 90-120 sec for compound moves and 60-90 sec for isolation; keep 1-3 reps in reserve. After lifting, walk 20-25 min at 3-6% incline or bike 10-15 min.", 11, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = lp(-1, -2); hintLp.topMargin = dp(12); page.addView(hint, hintLp);
    }

    private void renderActiveWorkout(LinearLayout page) {
        GlowDb.Workout workout = db.getWorkout(activeSessionId);
        if (workout == null) { activeSessionId = null; tab = HOME; rebuild(); return; }
        page.addView(tx(workout.title + "  ·  " + dayName(workout.dayIndex), 13, MUTED, false));
        TextView heading = tx("Log your sets.", 25, WHITE, true);
        LinearLayout.LayoutParams hLp = lp(-1, -2); hLp.topMargin = dp(4); page.addView(heading, hLp);
        TextView hint = tx("Weight and reps save as you type. Tap the check when a set is done.",
                12, MUTED, false);
        LinearLayout.LayoutParams hintLp = lp(-1, -2); hintLp.topMargin = dp(5); page.addView(hint, hintLp);
        for (GlowDb.SessionMove move : db.getSessionMoves(activeSessionId)) {
            page.addView(buildSessionMove(move));
        }
        Button add = button("Add exercise", SURFACE_2, GREEN, 14, true);
        LinearLayout.LayoutParams addLp = lp(-1, dp(50)); addLp.topMargin = dp(12); page.addView(add, addLp);
        add.setOnClickListener(v -> chooseExerciseDialog(workout.dayIndex));
        TextView finishHint = tx("Finish when your last working set is complete. Your history and PRs update then.",
                12, MUTED, false);
        finishHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams endLp = lp(-1, -2); endLp.topMargin = dp(14); page.addView(finishHint, endLp);
    }

    private View buildSessionMove(GlowDb.SessionMove move) {
        LinearLayout box = card(); box.setPadding(dp(14), dp(14), dp(14), dp(13));
        LinearLayout titleLine = row(); titleLine.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = column();
        titleCol.addView(tx(move.name, 17, WHITE, true));
        GlowDb.WorkoutSet previous = db.getPreviousSet(move.name, activeSessionId);
        titleCol.addView(tx(previous == null ? "No previous sets" : "Last: "
                + weightText(previous.weight) + unitSuffix() + " × " + previous.reps, 11, MUTED, false));
        titleLine.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));
        addIconButton(titleLine, new IconView(this, "more", MUTED),
                "Exercise options", () -> sessionMoveOptions(move));
        box.addView(titleLine);
        LinearLayout header = row(); header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(11), 0, dp(5));
        header.addView(tx("SET", 9, DIM, true), new LinearLayout.LayoutParams(dp(42), -2));
        header.addView(tx("LAST", 9, DIM, true), new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(tx(unitSuffix().trim().toUpperCase(Locale.ROOT), 9, DIM, true),
                new LinearLayout.LayoutParams(dp(72), -2));
        header.addView(tx("REPS", 9, DIM, true), new LinearLayout.LayoutParams(dp(60), -2));
        header.addView(tx("DONE", 9, DIM, true), new LinearLayout.LayoutParams(dp(46), -2));
        box.addView(header);
        for (GlowDb.WorkoutSet set : move.sets) box.addView(buildSetRow(move, set));
        Button add = button("+ Add set", SURFACE_2, GREEN, 12, true);
        LinearLayout.LayoutParams addLp = lp(dp(112), dp(48)); addLp.topMargin = dp(7);
        box.addView(add, addLp); add.setOnClickListener(v -> { db.addSet(move.id); rebuild(); });
        LinearLayout.LayoutParams outer = lp(-1, -2); outer.topMargin = dp(15); box.setLayoutParams(outer);
        return box;
    }

    private View buildSetRow(GlowDb.SessionMove move, GlowDb.WorkoutSet set) {
        LinearLayout line = row(); line.setGravity(Gravity.CENTER_VERTICAL); line.setPadding(0, dp(3), 0, dp(3));
        TextView number = tx(String.format(Locale.getDefault(), "%02d", set.number), 12, GREEN, true);
        number.setGravity(Gravity.CENTER_VERTICAL); line.addView(number, new LinearLayout.LayoutParams(dp(42), dp(48)));
        GlowDb.WorkoutSet previous = db.getPreviousSet(move.name, activeSessionId);
        line.addView(tx(previous == null ? "—" : weightText(previous.weight) + " × " + previous.reps,
                10, MUTED, false), new LinearLayout.LayoutParams(0, dp(48), 1));
        EditText weight = field(set.weight <= 0 ? "" : weightText(set.weight), "0",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText reps = field(set.reps <= 0 ? "" : Integer.toString(set.reps), "0", InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams weightLp = new LinearLayout.LayoutParams(dp(66), dp(48));
        weightLp.rightMargin = dp(5); line.addView(weight, weightLp);
        LinearLayout.LayoutParams repsLp = new LinearLayout.LayoutParams(dp(55), dp(48));
        repsLp.rightMargin = dp(5); line.addView(reps, repsLp);
        FrameLayout check = new FrameLayout(this);
        check.setBackground(rippleBackground(set.completed ? LIME : SURFACE_2, 11));
        check.addView(new IconView(this, "check", set.completed ? BG : MUTED),
                new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER));
        check.setMinimumWidth(dp(44)); check.setMinimumHeight(dp(44));
        check.setContentDescription(set.completed ? "Set complete" : "Mark set complete");
        check.setOnClickListener(v -> {
            double kg = inputWeightToKg(parseDouble(weight.getText().toString()));
            int repsCount = parseInt(reps.getText().toString());
            if (!set.completed && (kg <= 0 || repsCount <= 0)) {
                showMessage("Enter weight and reps before completing the set."); return;
            }
            db.updateSet(set.id, kg, repsCount, !set.completed);
            if (!set.completed) showMessage("Set saved.");
            rebuild();
        });
        line.addView(check, new LinearLayout.LayoutParams(dp(46), dp(48)));
        TextWatcher saver = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                db.updateSet(set.id, inputWeightToKg(parseDouble(weight.getText().toString())),
                        parseInt(reps.getText().toString()), set.completed);
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        weight.addTextChangedListener(saver); reps.addTextChangedListener(saver);
        line.setBackground(set.completed ? shape(0xFF101810, 0xFF101810, 9, false) : shape(SURFACE, SURFACE, 9, false));
        return line;
    }

    private void renderStepCard(LinearLayout page) {
        LinearLayout steps=card(); steps.setPadding(dp(16),dp(14),dp(16),dp(13));
        LinearLayout title=row(); title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(tx("Today's steps",17,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        stepGoalView=button("Goal "+formatNumber(stepGoal()),SURFACE_2,GREEN,11,true);
        stepGoalView.setContentDescription("Change daily step goal");
        stepGoalView.setOnClickListener(v->chooseStepGoal());
        title.addView(stepGoalView); steps.addView(title);
        LinearLayout total=row(); total.setGravity(Gravity.BOTTOM);
        stepCountView=tx(formatNumber(db.getTodayStepCount()),34,WHITE,true); total.addView(stepCountView);
        TextView unit=tx(" steps",12,MUTED,false); unit.setPadding(0,0,0,dp(6)); total.addView(unit);
        LinearLayout.LayoutParams totalLp=lp(-1,-2); totalLp.topMargin=dp(3); steps.addView(total,totalLp);
        stepMeterView=new StepMeterView(this);
        stepMeterView.setProgressImmediately(lastStepProgress < 0f ? 0f : lastStepProgress);
        LinearLayout.LayoutParams meterLp=lp(-1,dp(8)); meterLp.topMargin=dp(9); steps.addView(stepMeterView,meterLp);
        stepStatusView=tx("",11,MUTED,false);
        LinearLayout.LayoutParams statusLp=lp(-1,-2); statusLp.topMargin=dp(7); steps.addView(stepStatusView,statusLp);
        LinearLayout actions=row(); actions.setGravity(Gravity.CENTER_VERTICAL);
        stepPrimaryButton=button("",LIME,BG,12,true);
        LinearLayout.LayoutParams primaryLp=new LinearLayout.LayoutParams(0,dp(48),1);
        primaryLp.topMargin=dp(10); primaryLp.rightMargin=dp(7); actions.addView(stepPrimaryButton,primaryLp);
        stepPrimaryButton.setOnClickListener(v->onStepPrimaryAction());
        stepManualButton=button("Add steps",SURFACE_2,WHITE,12,false);
        LinearLayout.LayoutParams manualLp=new LinearLayout.LayoutParams(0,dp(48),1);
        manualLp.topMargin=dp(10); actions.addView(stepManualButton,manualLp);
        stepManualButton.setOnClickListener(v->promptManualSteps());
        steps.addView(actions);
        LinearLayout.LayoutParams cardLp=lp(-1,-2); cardLp.topMargin=dp(0); page.addView(steps,cardLp);
        refreshStepSummary();
    }

    private void renderStepAnalysis(LinearLayout page) {
        addSectionHeading(page,"Steps","Daily totals and goal progress");
        LinearLayout box=card(); box.setPadding(dp(14),dp(10),dp(14),dp(13));
        LinearLayout nav=row(); nav.setGravity(Gravity.CENTER_VERTICAL);
        Button previous=button("Previous",SURFACE_2,WHITE,10,true);
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(dp(80),dp(48));
        nav.addView(previous,navLp); previous.setOnClickListener(v->{stepWeekOffset--;rebuild();});
        stepWeekRangeView=tx("",12,WHITE,true); stepWeekRangeView.setGravity(Gravity.CENTER);
        nav.addView(stepWeekRangeView,new LinearLayout.LayoutParams(0,-2,1));
        stepWeekNextButton=button("Next",SURFACE_2,WHITE,10,true); nav.addView(stepWeekNextButton,navLp);
        stepWeekNextButton.setOnClickListener(v->{if(stepWeekOffset<0){stepWeekOffset++;rebuild();}});
        box.addView(nav);
        TextView legend=tx("Bars show each day. The line marks your goal.",11,MUTED,false);
        LinearLayout.LayoutParams legendLp=lp(-1,-2); legendLp.topMargin=dp(3); box.addView(legend,legendLp);
        stepWeekChartView=new StepWeekChartView(this);
        LinearLayout.LayoutParams chartLp=lp(-1,dp(190)); chartLp.topMargin=dp(5); box.addView(stepWeekChartView,chartLp);
        stepWeekStatsView=tx("",12,WHITE,false);
        LinearLayout.LayoutParams statsLp=lp(-1,-2); statsLp.topMargin=dp(4); box.addView(stepWeekStatsView,statsLp);
        LinearLayout.LayoutParams boxLp=lp(-1,-2); boxLp.topMargin=dp(4); page.addView(box,boxLp);
        refreshStepWeek();
    }

    private void refreshStepSummary() {
        if(stepCountView==null)return;
        int count=db.getTodayStepCount(),goal=stepGoal();
        boolean sensor=hasStepSensor(),enabled=prefs.getBoolean("steps_enabled",false);
        stepCountView.setText(formatNumber(count));stepCountView.setContentDescription(formatNumber(count)+" steps today");
        stepGoalView.setText("Goal "+formatNumber(goal));
        stepGoalView.setContentDescription("Change daily step goal. Current goal "+formatNumber(goal)+" steps.");
        float stepProgress = (float)count/Math.max(1,goal);
        stepMeterView.setProgress(stepProgress);
        lastStepProgress = Math.max(0f,Math.min(1f,stepProgress));
        stepMeterView.setContentDescription("Daily goal progress: "+formatNumber(count)+" of "+formatNumber(goal)+" steps");
        if(!sensor)stepStatusView.setText("No step counter sensor found. Manual entries are available.");
        else if(!hasStepPermission())stepStatusView.setText("Allow physical activity access to count steps.");
        else {
            String progress=count>=goal?"Daily goal reached.":formatNumber(goal-count)+" steps to your goal.";
            stepStatusView.setText(enabled?progress+" Automatic tracking is on.":progress+" Automatic tracking is paused.");
        }
        stepPrimaryButton.setText(!sensor?"Add steps manually":enabled?"Weekly analysis":"Enable step counting");
        stepPrimaryButton.setTextColor(!sensor||enabled?WHITE:BG);
        stepPrimaryButton.setBackground(rippleBackground(!sensor||enabled?SURFACE_2:LIME,13));
        stepManualButton.setVisibility(sensor?View.VISIBLE:View.GONE);
    }

    private void refreshStepWeek() {
        if(stepWeekChartView==null)return;
        Calendar start=stepWeekStart(); int[] values=db.getStepWeek(start.getTimeInMillis());
        stepWeekChartView.setData(values,stepGoal(),start,stepWeekOffset==0?currentWeekDayIndex():-1);
        Calendar end=(Calendar)start.clone(); end.add(Calendar.DAY_OF_YEAR,6);
        SimpleDateFormat date=new SimpleDateFormat("d MMM",Locale.getDefault());
        String range=date.format(start.getTime())+" to "+date.format(end.getTime());
        if(start.get(Calendar.YEAR)!=end.get(Calendar.YEAR))range=date.format(start.getTime())+" to "+new SimpleDateFormat("d MMM yyyy",Locale.getDefault()).format(end.getTime());
        stepWeekRangeView.setText(range); stepWeekNextButton.setEnabled(stepWeekOffset<0);
        stepWeekNextButton.setAlpha(stepWeekOffset<0?1f:0.45f);
        int days=stepWeekOffset==0?currentWeekDayIndex()+1:7,total=0,best=0,goals=0,bestIndex=0;
        for(int i=0;i<values.length;i++){if(i<days){total+=values[i];if(values[i]>=stepGoal())goals++;}
            if(values[i]>best){best=values[i];bestIndex=i;}}
        String summary="Total "+formatNumber(total)+" steps | Average "+formatNumber(days==0?0:total/days)+" per day\nGoal met "+goals+" of "+days+" days";
        if(best>0){Calendar bestDay=(Calendar)start.clone();bestDay.add(Calendar.DAY_OF_YEAR,bestIndex);
            summary+=" | Best "+new SimpleDateFormat("EEE",Locale.getDefault()).format(bestDay.getTime())+" ("+formatNumber(best)+")";}
        stepWeekStatsView.setText(summary);
    }

    private Calendar stepWeekStart() {
        Calendar start=Calendar.getInstance(); start.set(Calendar.HOUR_OF_DAY,0); start.set(Calendar.MINUTE,0);
        start.set(Calendar.SECOND,0); start.set(Calendar.MILLISECOND,0);
        int back=(start.get(Calendar.DAY_OF_WEEK)-start.getFirstDayOfWeek()+7)%7;
        start.add(Calendar.DAY_OF_YEAR,-back+stepWeekOffset*7); return start;
    }

    private int currentWeekDayIndex() {
        Calendar today=Calendar.getInstance();
        return (today.get(Calendar.DAY_OF_WEEK)-today.getFirstDayOfWeek()+7)%7;
    }

    private void onStepPrimaryAction() {
        if(!hasStepSensor()){promptManualSteps();return;}
        if(prefs.getBoolean("steps_enabled",false)){tab=PROGRESS;rebuild();}
        else requestStepTracking();
    }

    private void requestStepTracking() {
        if(!hasStepSensor()){showMessage("This phone does not have a step counter sensor. You can add steps manually.");rebuild();return;}
        if(hasStepPermission()){enableStepTracking();return;}
        String permission=Manifest.permission.ACTIVITY_RECOGNITION;
        if(prefs.getBoolean("step_permission_asked",false)&&!shouldShowRequestPermissionRationale(permission)){
            stepPermissionPending=true;
            try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
            catch(Exception e){showMessage("Allow physical activity access in Android Settings.");}
            return;
        }
        stepPermissionPending=true; prefs.edit().putBoolean("step_permission_asked",true).apply();
        requestPermissions(new String[]{permission},44);
    }

    private void enableStepTracking() {
        stepPermissionPending=false;
        if(!hasStepSensor()||!hasStepPermission()){rebuild();return;}
        prefs.edit().putBoolean("steps_enabled",true).apply();
        try{startStepTrackingService();showMessage("Step tracking enabled. The sensor can take a few seconds to update.");}
        catch(RuntimeException e){prefs.edit().putBoolean("steps_enabled",false).apply();showMessage("Step tracking could not start. Try again from Settings.");}
        rebuild();
    }

    private void startStepTrackingService() {
        Intent service=new Intent(this,StepTrackingService.class);
        if(Build.VERSION.SDK_INT>=26)startForegroundService(service);else startService(service);
    }

    private void pauseStepTracking() {
        prefs.edit().putBoolean("steps_enabled",false).apply();
        stopService(new Intent(this,StepTrackingService.class)); showMessage("Step tracking paused."); rebuild();
    }

    private boolean hasStepPermission() {
        return Build.VERSION.SDK_INT<29||checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasStepSensor() {
        SensorManager manager=getSystemService(SensorManager.class);
        return manager!=null&&(manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)!=null
                ||manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)!=null);
    }

    private void promptManualSteps() {
        EditText input=field("","Steps to add",InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this).setTitle("Add steps for today").setView(input)
                .setMessage("Manual entries are added to the step total saved on this phone.")
                .setNegativeButton("Cancel",null).setPositiveButton("Add",(d,w)->{
                    int amount=parseInt(input.getText().toString());
                    if(amount<1||amount>100000){showMessage("Enter a number from 1 to 100,000.");return;}
                    db.addManualSteps(GlowDb.stepDateKey(System.currentTimeMillis()),amount);
                    rebuild();showMessage(formatNumber(amount)+" steps added.");
                }).show();
    }

    private View stepTrackingSwitchRow() {
        LinearLayout row=row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0,dp(9),0,dp(9));
        LinearLayout labels=column(); labels.addView(tx("Automatic step tracking",14,WHITE,true));
        String subtitle=!hasStepSensor()?"No compatible step counter sensor detected":"Pinned notification keeps the count visible while tracking is on";
        labels.addView(tx(subtitle,11,MUTED,false)); row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        Switch toggle=new Switch(this); toggle.setChecked(prefs.getBoolean("steps_enabled",false)); toggle.setEnabled(hasStepSensor());
        if(Build.VERSION.SDK_INT>=21){toggle.setThumbTintList(ColorStateList.valueOf(toggle.isChecked()?LIME:MUTED));toggle.setTrackTintList(ColorStateList.valueOf(toggle.isChecked()?0x6679A83D:0x66505A52));}
        toggle.setOnCheckedChangeListener((button,checked)->{if(checked)requestStepTracking();else pauseStepTracking();});
        row.addView(toggle); return row;
    }

    private void chooseStepGoal() {
        EditText input=field(Integer.toString(stepGoal()),"Daily step goal",InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this).setTitle("Daily step goal").setView(input)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                    int value=parseInt(input.getText().toString());
                    if(value<1000||value>50000){showMessage("Choose a goal from 1,000 to 50,000 steps.");return;}
                    prefs.edit().putInt("step_goal",value).apply();
                    if(prefs.getBoolean("steps_enabled",false))startService(new Intent(this,StepTrackingService.class).setAction(StepTrackingService.ACTION_REFRESH));
                    rebuild();
                }).show();
    }

    private int stepGoal() { return prefs.getInt("step_goal",10000); }
    private void renderProgress(LinearLayout page) {
        page.addView(tx("Progress", 24, WHITE, true));
        TextView intro = tx("Review weekly steps and the training records you build.", 13, MUTED, false);
        LinearLayout.LayoutParams introLp = lp(-1, -2); introLp.topMargin = dp(5); page.addView(intro, introLp);
        renderStepAnalysis(page);
        List<GlowDb.WorkoutSummary> workouts = db.getRecentWorkouts(50);
        if (workouts.isEmpty()) {
            LinearLayout empty = column(); empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(22), dp(32), dp(22), dp(28));
            TextView title = tx("Your first workout is the baseline.", 17, WHITE, true); title.setGravity(Gravity.CENTER);
            TextView copy = tx("Log a session to build your personal records and volume chart. GlowUp will not fill your history with sample data.",
                    13, MUTED, false); copy.setGravity(Gravity.CENTER);
            empty.addView(title); LinearLayout.LayoutParams copyLp = lp(-1, -2); copyLp.topMargin = dp(8);
            empty.addView(copy, copyLp); LinearLayout.LayoutParams emptyLp = lp(-1, -2);
            emptyLp.topMargin = dp(22); page.addView(empty, emptyLp);
            Button start = button("Start a workout", LIME, BG, 14, true);
            LinearLayout.LayoutParams startLp = lp(-1, dp(50)); startLp.topMargin = dp(12);
            page.addView(start, startLp); start.setOnClickListener(v -> openWorkout(todayPlanDay()));
            return;
        }
        addSectionHeading(page, "Training volume", "Last 8 weeks · " + unitSuffix().trim() + " × reps");
        LinearLayout chartBox = column(); chartBox.setPadding(dp(14), dp(14), dp(14), dp(8));
        chartBox.setBackground(shape(SURFACE, LINE, 16, true));
        double[] volume = db.getWeeklyVolume();
        if (prefs.getBoolean("use_lb", false)) for (int i = 0; i < volume.length; i++) volume[i] *= 2.20462262;
        chartBox.addView(new VolumeChartView(this, volume));
        page.addView(chartBox);
        addSectionHeading(page, "Personal records", "Best completed set by movement");
        List<GlowDb.PersonalRecord> prs = db.getPersonalRecords();
        if (prs.isEmpty()) page.addView(tx("Complete a set with weight and reps to establish a record.", 13, MUTED, false));
        else for (GlowDb.PersonalRecord pr : prs) {
            LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout detail = column(); detail.addView(tx(pr.exercise, 14, WHITE, true));
            detail.addView(tx(new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(new Date(pr.when)),
                    11, MUTED, false));
            row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(tx(weightText(pr.weight) + unitSuffix() + " × " + pr.reps, 14, LIME, true));
            page.addView(row); page.addView(divider());
        }
        addSectionHeading(page, "Recent workouts", "Saved on this phone");
        for (GlowDb.WorkoutSummary workout : workouts) page.addView(workoutSummaryRow(workout));
    }

    private void renderSettings(LinearLayout page) {
        page.addView(tx("Settings", 24, WHITE, true));
        TextView intro = tx("Your plan and records stay on this phone.", 13, MUTED, false);
        LinearLayout.LayoutParams introLp = lp(-1, -2); introLp.topMargin = dp(5); page.addView(intro, introLp);
        addSectionHeading(page, "Reminders", "Set the alerts that fit your day");
        page.addView(switchRow("Gym reminder", "Daily, alert at " + gymReminderTimeLabel(), "gym_enabled"));
        page.addView(settingAction("Gym session time", gymTimeLabel(), "clock", () -> chooseTime(true)));
        page.addView(divider());
        page.addView(switchRow("Water reminders", "Every " + prefs.getInt("water_interval", 60)
                + " min; active " + waterActiveHoursLabel(), "water_enabled"));
        page.addView(settingAction("Reminder interval", prefs.getInt("water_interval", 60) + " minutes",
                "clock", this::chooseInterval));
        page.addView(settingAction("Quiet hours", quietHoursLabel(), "clock", this::chooseWaterWindow));
        page.addView(settingAction("Send water test", "Check notification delivery now", "water", this::sendWaterTest));
        page.addView(settingAction("Notification access", notificationStatus(), "check",
                this::manageNotificationAccess));
        page.addView(settingAction("Exact alarm access", exactAlarmStatus(), "settings", this::requestExactAlarmAccess));
        addSectionHeading(page, "Hydration", "Daily target in millilitres");
        page.addView(settingAction("Daily water goal", formatNumber(goalMl()) + " ml", "water", this::chooseGoal));
        page.addView(settingAction("Weight units", unitSuffix().trim().toUpperCase(Locale.ROOT),
                "progress", this::toggleUnits));
        addSectionHeading(page, "Steps", "Daily target and background tracking");
        page.addView(settingAction("Daily step goal", formatNumber(stepGoal()) + " steps", "progress", this::chooseStepGoal));
        page.addView(stepTrackingSwitchRow());
        page.addView(settingAction("Step counter notification", stepNotificationStatus(), "check",
                this::manageStepNotificationAccess));
        addSectionHeading(page, "Your data", "Export or restore a local backup");
        Button export = button("Export backup JSON", LIME, BG, 14, true);
        LinearLayout.LayoutParams exportLp = lp(-1, dp(50)); exportLp.topMargin = dp(4);
        page.addView(export, exportLp); export.setOnClickListener(v -> exportBackup());
        Button restore = button("Restore from backup", SURFACE_2, GREEN, 14, true);
        LinearLayout.LayoutParams restoreLp = lp(-1, dp(50)); restoreLp.topMargin = dp(9);
        page.addView(restore, restoreLp); restore.setOnClickListener(v -> importBackup());
        TextView privacy = tx("Backup files are created only when you export them. GlowUp has no sign-in and does not send workout history anywhere.",
                12, MUTED, false);
        LinearLayout.LayoutParams privacyLp = lp(-1, -2); privacyLp.topMargin = dp(12); page.addView(privacy, privacyLp);
        TextView version = tx("GlowUp  ·  Version 1.0", 11, DIM, false); version.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams versionLp = lp(-1, -2); versionLp.topMargin = dp(25); page.addView(version, versionLp);
    }

    private View switchRow(String title, String subtitle, String key) {
        LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(9), 0, dp(9));
        LinearLayout labels = column(); labels.addView(tx(title, 14, WHITE, true));
        labels.addView(tx(subtitle, 11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        Switch toggle = new Switch(this); toggle.setChecked(prefs.getBoolean(key, true));
        if (Build.VERSION.SDK_INT >= 21) {
            toggle.setThumbTintList(ColorStateList.valueOf(toggle.isChecked() ? LIME : MUTED));
            toggle.setTrackTintList(ColorStateList.valueOf(toggle.isChecked() ? 0x6679A83D : 0x66505A52));
        }
        toggle.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            ReminderScheduler.scheduleAll(this, prefs);
            showMessage(checked ? title + " enabled" : title + " paused");
            rebuild();
            if (checked && Build.VERSION.SDK_INT >= 31
                    && !getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()) {
                requestExactAlarmAccess();
            }
        });
        row.addView(toggle); return row;
    }

    private View settingAction(String title, String value, String icon, Runnable action) {
        LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(10), 0, dp(10));
        row.setMinimumHeight(dp(56));
        row.addView(new IconView(this, icon, GREEN), new LinearLayout.LayoutParams(dp(23), dp(23)));
        LinearLayout labels = column(); labels.setPadding(dp(12), 0, dp(6), 0);
        labels.addView(tx(title, 14, WHITE, true)); labels.addView(tx(value, 11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new IconView(this, "arrow", DIM), new LinearLayout.LayoutParams(dp(20), dp(20)));
        row.setBackground(rippleForeground(12));
        row.setContentDescription(title + ", " + value); row.setOnClickListener(v -> action.run());
        return row;
    }

    private View buildScheduleStrip(int activeDay) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout days = row(); days.setPadding(0, dp(2), dp(3), dp(4));
        for (int i = 1; i <= 6; i++) {
            final int day = i; boolean selected = activeDay == i;
            LinearLayout chip = column(); chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(10), dp(8), dp(10), dp(8)); chip.setMinimumWidth(dp(52));
            chip.setBackground(rippleBackground(selected ? LIME : SURFACE, 13));
            chip.addView(tx(String.format(Locale.getDefault(), "%02d", i), 14, selected ? BG : WHITE, true));
            chip.addView(tx(dayShort(i), 9, selected ? BG : MUTED, true));
            chip.setContentDescription("Day " + i + ", " + dayName(i));
            chip.setOnClickListener(v -> { planDay = day; if (tab == HOME) tab = TRAIN; rebuild(); });
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, dp(58));
            chipLp.rightMargin = dp(8); days.addView(chip, chipLp);
        }
        boolean restSelected = activeDay == 0;
        LinearLayout rest = column(); rest.setGravity(Gravity.CENTER);
        rest.setPadding(dp(10), dp(8), dp(10), dp(8)); rest.setMinimumWidth(dp(52));
        rest.setBackground(rippleBackground(restSelected ? LIME : SURFACE, 13));
        rest.addView(tx("R", 14, restSelected ? BG : WHITE, true));
        rest.addView(tx("REST", 9, restSelected ? BG : MUTED, true));
        rest.setOnClickListener(v -> { planDay = 0; tab = TRAIN; rebuild(); });
        days.addView(rest, new LinearLayout.LayoutParams(-2, dp(58)));
        scroll.addView(days); return scroll;
    }

    private View workoutSummaryRow(GlowDb.WorkoutSummary workout) {
        LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(11), 0, dp(11));
        LinearLayout labels = column(); labels.addView(tx(workout.title, 14, WHITE, true));
        String date = new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(new Date(workout.startedAt));
        labels.addView(tx(date + "  ·  " + duration(workout.durationSeconds), 11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(tx(workout.completedSets + " sets", 12, GREEN, true));
        return row;
    }

    private void addSectionHeading(LinearLayout parent, String title, String supporting) {
        LinearLayout heading = column();
        heading.addView(tx(title, 17, WHITE, true));
        TextView sub = tx(supporting, 11, MUTED, false);
        LinearLayout.LayoutParams subLp = lp(-1, -2); subLp.topMargin = dp(2); heading.addView(sub, subLp);
        LinearLayout.LayoutParams outer = lp(-1, -2); outer.topMargin = dp(18); outer.bottomMargin = dp(8);
        parent.addView(heading, outer);
    }

    private void openWorkout(int day) {
        GlowDb.Workout active = db.getActiveWorkout();
        activeSessionId = active == null ? db.startWorkout(day) : active.id;
        if (activeSessionId == null) { showMessage("Couldn't start the workout. Try again."); return; }
        rebuild();
    }

    private void finishWorkout() {
        if (db.getWorkout(activeSessionId) == null) { activeSessionId = null; rebuild(); return; }
        new AlertDialog.Builder(this).setTitle("Finish this workout?")
                .setMessage("Completed sets will be saved to workout history and personal records.")
                .setNegativeButton("Keep logging", (d, w) -> {})
                .setPositiveButton("Finish workout", (d, w) -> {
                    db.finishWorkout(activeSessionId); activeSessionId = null; tab = PROGRESS; rebuild();
                    showMessage("Workout saved on this phone.");
                }).show();
    }

    private void addWater(int ml) {
        db.addWater(ml);
        rebuild();
        showMessage(formatNumber(ml) + " ml added to today's total.");
    }

    private void promptWater() {
        EditText input = field("", "Amount in ml", InputType.TYPE_CLASS_NUMBER);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Add water")
                .setMessage("Enter the amount you drank. It will update today's total and goal progress.")
                .setView(input).setNegativeButton("Cancel", null)
                .setPositiveButton("Add water", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int amount = parseInt(input.getText().toString());
            if (amount < 1 || amount > 100000) {
                input.setError("Enter an amount from 1 to 100,000 ml.");
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            addWater(amount);
        }));
        dialog.show();
    }

    private void editPlanDialog(GlowDb.PlanDay plan) {
        String[] options = {"Add movement", "Rename workout"};
        new AlertDialog.Builder(this).setTitle("Edit " + plan.title).setItems(options, (d, which) -> {
            if (which == 0) addPlanMoveDialog(plan.dayIndex); else renamePlanDialog(plan);
        }).show();
    }

    private void renamePlanDialog(GlowDb.PlanDay plan) {
        EditText input = field(plan.title, "Workout name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this).setTitle("Workout name").setView(input).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) { db.renamePlanDay(plan.dayIndex, value); rebuild(); }
                }).show();
    }

    private void addPlanMoveDialog(int day) {
        LinearLayout form = column();
        EditText name = field("", "Movement name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText sets = field("3", "Sets", InputType.TYPE_CLASS_NUMBER);
        EditText reps = field("10", "Target reps", InputType.TYPE_CLASS_NUMBER);
        form.addView(name);
        LinearLayout values = row();
        LinearLayout.LayoutParams setsLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        setsLp.topMargin = dp(8); setsLp.rightMargin = dp(8); values.addView(sets, setsLp);
        LinearLayout.LayoutParams repsLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        repsLp.topMargin = dp(8); values.addView(reps, repsLp); form.addView(values);
        new AlertDialog.Builder(this).setTitle("Add machine movement").setView(form)
                .setNegativeButton("Cancel", null).setPositiveButton("Add", (d, w) -> {
                    String value = name.getText().toString().trim();
                    int count = parseInt(sets.getText().toString()), target = parseInt(reps.getText().toString());
                    if (!value.isEmpty() && count > 0 && target > 0) { db.addPlanMove(day, value, count, target); rebuild(); }
                }).show();
    }

    private void moveOptions(GlowDb.PlanMove move) {
        String[] options = {"Rename movement", "Remove movement"};
        new AlertDialog.Builder(this).setTitle(move.name).setItems(options, (d, which) -> {
            if (which == 0) {
                EditText input = field(move.name, "Movement name",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                new AlertDialog.Builder(this).setTitle("Rename movement").setView(input)
                        .setNegativeButton("Cancel", null).setPositiveButton("Save", (di, wi) -> {
                            String value = input.getText().toString().trim();
                            if (!value.isEmpty()) db.renamePlanMove(move.id, value); rebuild();
                        }).show();
            } else new AlertDialog.Builder(this).setTitle("Remove movement?")
                    .setMessage("This changes the starter plan for this day.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Remove", (di, wi) -> {
                        db.removePlanMove(move.id); rebuild();
                    }).show();
        }).show();
    }

    private void chooseExerciseDialog(int day) {
        GlowDb.PlanDay plan = db.getPlanDay(day);
        String[] options = new String[plan == null ? 1 : plan.moves.size() + 1];
        if (plan != null) {
            for (int i = 0; i < plan.moves.size(); i++) options[i] = plan.moves.get(i).name;
            options[options.length - 1] = "Create a movement";
        } else options[0] = "Create a movement";
        new AlertDialog.Builder(this).setTitle("Add to this workout").setItems(options, (d, which) -> {
            if (plan == null || which == options.length - 1) {
                EditText input = field("", "Movement name",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                new AlertDialog.Builder(this).setTitle("Add movement").setView(input)
                        .setNegativeButton("Cancel", null).setPositiveButton("Add", (di, wi) -> {
                            String value = input.getText().toString().trim();
                            if (!value.isEmpty()) { db.addSessionMove(activeSessionId, value); rebuild(); }
                        }).show();
            } else { db.addSessionMove(activeSessionId, plan.moves.get(which).name); rebuild(); }
        }).show();
    }

    private void sessionMoveOptions(GlowDb.SessionMove move) {
        String[] options = {"Rename exercise", "Remove exercise"};
        new AlertDialog.Builder(this).setTitle(move.name).setItems(options, (d, which) -> {
            if (which == 0) {
                EditText input = field(move.name, "Exercise name",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                new AlertDialog.Builder(this).setTitle("Rename exercise").setView(input)
                        .setNegativeButton("Cancel", null).setPositiveButton("Save", (di, wi) -> {
                            String value = input.getText().toString().trim();
                            if (!value.isEmpty()) db.renameSessionMove(move.id, value); rebuild();
                        }).show();
            } else new AlertDialog.Builder(this).setTitle("Remove exercise?")
                    .setNegativeButton("Cancel", null).setPositiveButton("Remove", (di, wi) -> {
                        db.removeSessionMove(move.id); rebuild();
                    }).show();
        }).show();
    }

    private void chooseGoal() {
        EditText input = field(Integer.toString(goalMl()), "Daily goal in ml", InputType.TYPE_CLASS_NUMBER);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Daily hydration goal")
                .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save goal", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int value = parseInt(input.getText().toString());
            if (value < 500 || value > 12000) {
                input.setError("Choose a goal from 500 to 12,000 ml.");
                input.requestFocus();
                return;
            }
            prefs.edit().putInt("goal_ml", value).apply();
            dialog.dismiss();
            rebuild();
            showMessage("Daily water goal updated.");
        }));
        dialog.show();
    }

    private void chooseInterval() {
        String[] labels = {"30 minutes", "45 minutes", "60 minutes", "90 minutes", "120 minutes"};
        int[] values = {30, 45, 60, 90, 120};
        int selected = indexOf(values, prefs.getInt("water_interval", 60));
        new AlertDialog.Builder(this).setTitle("Water reminder interval")
                .setSingleChoiceItems(labels, selected, (d, which) -> {
                    prefs.edit().putInt("water_interval", values[which]).apply();
                    ReminderScheduler.scheduleAll(this, prefs); d.dismiss(); rebuild();
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseTime(boolean gym) {
        int hour = prefs.getInt(gym ? "gym_hour" : "water_start_hour", gym ? 19 : 8);
        int minute = prefs.getInt(gym ? "gym_minute" : "water_start_minute", 0);
        new TimePickerDialog(this, (picker, h, m) -> {
            if (gym) prefs.edit().putInt("gym_hour", h).putInt("gym_minute", m).apply();
            else prefs.edit().putInt("water_start_hour", h).putInt("water_start_minute", m).apply();
            ReminderScheduler.scheduleAll(this, prefs); rebuild();
        }, hour, minute, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void chooseWaterWindow() {
        String[] options = {"Quiet hours start", "Quiet hours end"};
        new AlertDialog.Builder(this).setTitle("Quiet hours").setItems(options,
                (d, which) -> chooseWaterTime(which == 0)).show();
    }

    private void chooseWaterTime(boolean start) {
        int hour = prefs.getInt(start ? "water_start_hour" : "water_end_hour", start ? 22 : 8);
        int minute = prefs.getInt(start ? "water_start_minute" : "water_end_minute", 0);
        new TimePickerDialog(this, (picker, h, m) -> {
            if (start) prefs.edit().putInt("water_start_hour", h).putInt("water_start_minute", m).apply();
            else prefs.edit().putInt("water_end_hour", h).putInt("water_end_minute", m).apply();
            ReminderScheduler.scheduleAll(this, prefs); rebuild();
        }, hour, minute, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void toggleUnits() {
        prefs.edit().putBoolean("use_lb", !prefs.getBoolean("use_lb", false)).apply(); rebuild();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (prefs.getBoolean("notification_prompted", false)) return;
            prefs.edit().putBoolean("notification_prompted", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
        }
    }

    private void manageNotificationAccess() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!prefs.getBoolean("notification_prompted", false)
                    || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                prefs.edit().putBoolean("notification_prompted", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
            } else openAppNotificationSettings();
            return;
        }
        openNotificationChannelSettings(ReminderScheduler.CHANNEL_WATER);
    }

    private void manageStepNotificationAccess() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            manageNotificationAccess();
            return;
        }
        openNotificationChannelSettings("step_tracking");
    }

    private void openNotificationChannelSettings(String channelId) {
        Intent settings;
        if (Build.VERSION.SDK_INT >= 26) {
            settings = new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
            settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            settings.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channelId);
        } else {
            settings = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
        }
        try { startActivity(settings); }
        catch (Exception e) { showMessage("Open Android notification settings for GlowUp."); }
    }

    private void openAppNotificationSettings() {
        Intent settings = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
        try { startActivity(settings); }
        catch (Exception e) { showMessage("Open Android notification settings for GlowUp."); }
    }

    private void sendWaterTest() {
        if (!notificationChannelEnabled(ReminderScheduler.CHANNEL_WATER)) {
            showMessage("Enable GlowUp and water notifications, then send the test again.");
            manageNotificationAccess();
            return;
        }
        ReminderReceiver.sendTestWater(this);
        showMessage("Water reminder test sent.");
    }

    private boolean notificationChannelEnabled(String channelId) {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        android.app.NotificationManager manager = getSystemService(android.app.NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 26) {
            android.app.NotificationChannel channel = manager.getNotificationChannel(channelId);
            return channel != null && channel.getImportance() != android.app.NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 44) {
            stepPermissionPending=false;
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)enableStepTracking();
            else{showMessage("Allow physical activity access to count steps automatically.");rebuild();}
            return;
        }
        if (request == NOTIFICATION_REQUEST) { ReminderScheduler.scheduleAll(this, prefs); rebuild(); }
    }

    private void requestExactAlarmAccess() {
        if (Build.VERSION.SDK_INT >= 31
                && !getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) { showMessage("Open Android Settings to allow exact alarms for GlowUp."); }
        } else showMessage("Exact alarm access is available.");
    }

    private String exactAlarmStatus() {
        if (Build.VERSION.SDK_INT < 31) return "Available on this Android version";
        return getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()
                ? "Enabled" : "Allow for on-time reminders";
    }

    private String notificationStatus() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return prefs.getBoolean("notification_prompted", false)
                    ? "Tap to enable in Android Settings" : "Allow notifications";
        }
        return notificationChannelEnabled(ReminderScheduler.CHANNEL_WATER) ? "Enabled" : "Enable water notifications";
    }

    private String stepNotificationStatus() {
        return notificationChannelEnabled("step_tracking") ? "Pinned while tracking is on" : "Enable step notifications";
    }

    private void exportBackup() {
        String filename = "GlowUp-backup-"
                + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date()) + ".json";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, filename); startActivityForResult(intent, EXPORT_REQUEST);
    }

    private void importBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/json");
        startActivityForResult(intent, IMPORT_REQUEST);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (request == EXPORT_REQUEST) {
                JSONObject backup = db.exportBackup(prefs);
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("Backup destination unavailable");
                    out.write(backup.toString(2).getBytes(StandardCharsets.UTF_8));
                }
                showMessage("Backup exported.");
            } else if (request == IMPORT_REQUEST) {
                StringBuilder json = new StringBuilder();
                try (InputStream in = getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line; while ((line = reader.readLine()) != null) json.append(line);
                }
                db.restoreBackup(new JSONObject(json.toString()), prefs);
                ReminderScheduler.scheduleAll(this, prefs); rebuild();
                showMessage("Backup restored. Existing records were kept.");
            }
        } catch (Exception e) { showMessage("Couldn't use that backup. Check the file and try again."); }
    }

    private void showMessage(String text) {
        if (contentHost == null) return;
        TextView snackbar = tx(text, 13, WHITE, true);
        snackbar.setPadding(dp(16), dp(13), dp(16), dp(13));
        snackbar.setBackground(shape(SURFACE_2, LINE, 12, true));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.leftMargin = dp(20); lp.rightMargin = dp(20); lp.bottomMargin = dp(12);
        contentHost.addView(snackbar, lp);
        handler.postDelayed(() -> { if (snackbar.getParent() == contentHost) contentHost.removeView(snackbar); }, 2400);
    }

    private void addIconButton(LinearLayout parent, View icon, String description, Runnable action) {
        FrameLayout target = new FrameLayout(this);
        target.setMinimumWidth(dp(48)); target.setMinimumHeight(dp(48));
        target.setBackground(rippleForeground(24));
        target.setContentDescription(description); target.setOnClickListener(v -> action.run());
        target.addView(icon, new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER));
        parent.addView(target, new LinearLayout.LayoutParams(dp(48), dp(48)));
    }

    private LinearLayout card() {
        LinearLayout l = column(); l.setBackground(shape(SURFACE, LINE, 16, true)); return l;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    private TextView tx(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(true); return t;
    }
    private EditText field(String value, String hint, int inputType) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(value); e.setHint(hint);
        e.setInputType(inputType); e.setTextSize(14); e.setTextColor(WHITE); e.setHintTextColor(DIM);
        e.setGravity(Gravity.CENTER); e.setPadding(dp(6), 0, dp(6), 0);
        e.setBackground(shape(SURFACE_2, LINE, 10, true)); return e;
    }
    private Button button(String label, int background, int foreground, float size, boolean bold) {
        Button b = new Button(this); b.setText(label); b.setTextColor(foreground); b.setTextSize(size);
        b.setAllCaps(false); b.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        b.setPadding(dp(13), 0, dp(13), 0); b.setMinHeight(dp(48));
        b.setBackground(rippleBackground(background, 13)); b.setStateListAnimator(null); return b;
    }
    private android.graphics.drawable.Drawable rippleBackground(int fill, int radius) {
        int rippleColor = fill == LIME ? 0x33080B09 : 0x28B8FF3B;
        return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(rippleColor),
                shape(fill, fill, radius, false), shape(WHITE, WHITE, radius, false));
    }

    private android.graphics.drawable.Drawable rippleForeground(int radius) {
        return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x28B8FF3B),
                null, shape(WHITE, WHITE, radius, false));
    }

    private View divider() { View v = new View(this); v.setBackgroundColor(LINE); return v; }
    private LinearLayout.LayoutParams lp(int width, int height) { return new LinearLayout.LayoutParams(width, height); }
    private GradientDrawable shape(int fill, int stroke, int radius, boolean outlined) {
        GradientDrawable d = new GradientDrawable(); d.setColor(fill); d.setCornerRadius(dp(radius));
        if (outlined) d.setStroke(dp(1), stroke); return d;
    }
    private int dp(float x) { return (int)(x * getResources().getDisplayMetrics().density + 0.5f); }
    private String unitSuffix() { return prefs.getBoolean("use_lb", false) ? "lb" : "kg"; }
    private double inputWeightToKg(double value) { return prefs.getBoolean("use_lb", false) ? value / 2.20462262 : value; }
    private double displayWeight(double kg) { return prefs.getBoolean("use_lb", false) ? kg * 2.20462262 : kg; }
    private String weightText(double kg) {
        double value = displayWeight(kg);
        return value == Math.rint(value) ? String.format(Locale.getDefault(), "%.0f", value)
                : String.format(Locale.getDefault(), "%.1f", value);
    }
    private int goalMl() { return prefs.getInt("goal_ml", 5000); }
    private String gymTimeLabel() {
        return String.format(Locale.getDefault(), "%02d:%02d", prefs.getInt("gym_hour", 19), prefs.getInt("gym_minute", 0));
    }
    private String gymReminderTimeLabel() {
        Calendar reminder = Calendar.getInstance();
        reminder.set(Calendar.HOUR_OF_DAY, prefs.getInt("gym_hour", 19));
        reminder.set(Calendar.MINUTE, prefs.getInt("gym_minute", 0));
        reminder.add(Calendar.MINUTE, -30);
        return String.format(Locale.getDefault(), "%02d:%02d", reminder.get(Calendar.HOUR_OF_DAY), reminder.get(Calendar.MINUTE));
    }
    private String quietHoursLabel() {
        return String.format(Locale.getDefault(), "%02d:%02d–%02d:%02d",
                prefs.getInt("water_start_hour", 22), prefs.getInt("water_start_minute", 0),
                prefs.getInt("water_end_hour", 8), prefs.getInt("water_end_minute", 0));
    }
    private String waterActiveHoursLabel() {
        return String.format(Locale.getDefault(), "%02d:%02d–%02d:%02d",
                prefs.getInt("water_end_hour", 8), prefs.getInt("water_end_minute", 0),
                prefs.getInt("water_start_hour", 22), prefs.getInt("water_start_minute", 0));
    }
    private String formatNumber(int value) { return String.format(Locale.getDefault(), "%,d", value); }
    private int todayPlanDay() {
        int day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        return day == Calendar.SUNDAY ? 0 : day - 1;
    }
    private String dayName(int day) {
        String[] names = {"Rest", "Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B"};
        return day >= 0 && day < names.length ? names[day] : "Workout";
    }
    private String dayShort(int day) {
        String[] names = {"", "PUSH A", "PULL A", "LEGS A", "PUSH B", "PULL B", "LEGS B"};
        return names[day];
    }
    private String repRange(int min, int max) { return min == max ? Integer.toString(min) : min + "-" + max; }
    private String durationLabel(long start) { return duration((int)((System.currentTimeMillis() - start) / 1000)); }
    private String duration(int seconds) {
        seconds = Math.max(0, seconds);
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }
    private int parseInt(String value) { try { return Integer.parseInt(value.trim()); } catch (Exception e) { return 0; } }
    private double parseDouble(String value) { try { return Double.parseDouble(value.trim()); } catch (Exception e) { return 0; } }
    private int indexOf(int[] values, int target) {
        for (int i = 0; i < values.length; i++) if (values[i] == target) return i; return 0;
    }

    @Override public void onBackPressed() {
        if (activeSessionId != null) { activeSessionId = null; tab = HOME; rebuild(); }
        else if (tab != HOME) { tab = HOME; rebuild(); }
        else super.onBackPressed();
    }

    private static final class WaterProgressView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float value;
        private ValueAnimator animator;
        WaterProgressView(Context context, float start, float target) {
            super(context); value = clamp(start);
            if (!ValueAnimator.areAnimatorsEnabled() || Math.abs(target - value) < 0.001f) {
                value = clamp(target); return;
            }
            animator = ValueAnimator.ofFloat(value, clamp(target));
            animator.setDuration(380);
            animator.setInterpolator(new DecelerateInterpolator(1.5f));
            animator.addUpdateListener(a -> { value = (float)a.getAnimatedValue(); invalidate(); });
            animator.start();
        }
        private float clamp(float progress) { return Math.max(0f, Math.min(1f, progress)); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); float h = getHeight(), w = getWidth();
            paint.setColor(SURFACE_2); c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
            float progress = Math.max(0, Math.min(1, value));
            if (progress > 0f) {
                paint.setColor(LIME);
                float end = Math.max(h, w * progress);
                c.drawRoundRect(0, 0, end, h, h / 2, h / 2, paint);
            }
        }
    }

    private static final class StepMeterView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;
        private ValueAnimator animator;
        StepMeterView(Context context){super(context);}
        void setProgressImmediately(float value) {
            if (animator != null) animator.cancel();
            progress=Math.max(0f,Math.min(1f,value));invalidate();
        }
        void setProgress(float value) {
            float target=Math.max(0f,Math.min(1f,value));
            if(!ValueAnimator.areAnimatorsEnabled()||Math.abs(target-progress)<0.001f){
                setProgressImmediately(target);return;
            }
            if(animator!=null)animator.cancel();
            animator=ValueAnimator.ofFloat(progress,target);animator.setDuration(300);
            animator.setInterpolator(new DecelerateInterpolator(1.5f));
            animator.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
            animator.start();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float h=getHeight(),w=getWidth();
            paint.setColor(SURFACE_2);c.drawRoundRect(0,0,w,h,h/2,h/2,paint);
            if(progress>0f){paint.setColor(LIME);float end=Math.max(h,w*progress);c.drawRoundRect(0,0,end,h,h/2,h/2,paint);}
        }
    }

    private static final class StepWeekChartView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int[] values=new int[7]; private int goal=10000,todayIndex=-1;
        private final String[] dayLabels=new String[7],dateLabels=new String[7];
        StepWeekChartView(Context context){super(context);setContentDescription("Weekly step count chart");}
        void setData(int[] data,int target,Calendar weekStart,int today){
            values=data.clone();goal=Math.max(1,target);todayIndex=today;Calendar day=(Calendar)weekStart.clone();
            java.text.SimpleDateFormat weekday=new java.text.SimpleDateFormat("EE",Locale.getDefault());
            StringBuilder description=new StringBuilder("Weekly step chart. ");
            for(int i=0;i<7;i++){dayLabels[i]=weekday.format(day.getTime());dateLabels[i]=Integer.toString(day.get(Calendar.DAY_OF_MONTH));
                if(i>0)description.append("; ");description.append(dayLabels[i]).append(": ").append(values[i]).append(" steps");day.add(Calendar.DAY_OF_YEAR,1);}
            setContentDescription(description.toString());invalidate();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float d=getResources().getDisplayMetrics().density,width=getWidth(),height=getHeight();
            float left=5*d,right=width-5*d,top=19*d,bottom=height-38*d,chartHeight=Math.max(1,bottom-top);
            int max=goal;for(int value:values)max=Math.max(max,value);float scale=Math.max(goal*1.08f,max*1.12f);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d);paint.setColor(LINE);
            for(int i=0;i<=3;i++)c.drawLine(left,top+chartHeight*i/3f,right,top+chartHeight*i/3f,paint);
            paint.setColor(GREEN);paint.setStrokeWidth(1.5f*d);paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{4*d,4*d},0));
            c.drawLine(left,bottom-chartHeight*goal/scale,right,bottom-chartHeight*goal/scale,paint);paint.setPathEffect(null);paint.setStyle(Paint.Style.FILL);
            float gap=8*d,barWidth=(right-left-gap*6)/7f;
            for(int i=0;i<7;i++){
                float x=left+i*(barWidth+gap),barHeight=chartHeight*values[i]/scale,y=bottom-barHeight;
                paint.setColor(values[i]<=0?SURFACE_2:(values[i]>=goal?GREEN:LIME));
                c.drawRoundRect(new RectF(x,Math.min(y,bottom-3*d),x+barWidth,bottom),4*d,4*d,paint);
                if(i==todayIndex){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.2f*d);paint.setColor(WHITE);
                    c.drawRoundRect(new RectF(x-d,top-2*d,x+barWidth+d,bottom+d),5*d,5*d,paint);paint.setStyle(Paint.Style.FILL);}
                if(values[i]>0){paint.setColor(WHITE);paint.setTextSize(8*d);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));paint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(compact(values[i]),x+barWidth/2,Math.max(top+9*d,y-4*d),paint);}
                paint.setColor(MUTED);paint.setTextSize(9*d);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextAlign(Paint.Align.CENTER);
                c.drawText(dayLabels[i],x+barWidth/2,height-18*d,paint);c.drawText(dateLabels[i],x+barWidth/2,height-4*d,paint);
            }
        }
        private String compact(int value){if(value>=1000000)return(value/1000000)+"m";if(value>=10000)return(value/1000)+"k";
            if(value>=1000)return(value/1000)+"."+((value%1000)/100)+"k";return Integer.toString(value);}
    }

    private static final class VolumeChartView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final double[] values;
        VolumeChartView(Context context, double[] values) {
            super(context);
            this.values = values;
            setMinimumHeight((int)(180 * getResources().getDisplayMetrics().density));
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); float density = getResources().getDisplayMetrics().density;
            float width = getWidth(), height = getHeight(), left = 8*density, right = width-8*density;
            float top = 10*density, bottom = height-30*density, chartHeight = bottom-top;
            double max = 1;
            for (double value : values) max = Math.max(max, value);
            paint.setColor(LINE); paint.setStrokeWidth(density);
            for (int i=0;i<4;i++) { float y = top + chartHeight*i/3f; c.drawLine(left, y, right, y, paint); }
            float gap=7*density, barWidth=(right-left-gap*(values.length-1))/values.length;
            for (int i=0;i<values.length;i++) {
                float barHeight=(float)(values[i]/max*chartHeight), x=left+i*(barWidth+gap), y=bottom-barHeight;
                paint.setColor(values[i] <= 0 ? SURFACE_2 : (i == values.length-1 ? LIME : GREEN));
                c.drawRoundRect(new RectF(x,y,x+barWidth,Math.max(y+5*density,bottom)),5*density,5*density,paint);
                paint.setColor(MUTED); paint.setTextSize(9*density); paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
                String label="W"+(i+1); c.drawText(label,x+Math.max(0,(barWidth-paint.measureText(label))/2),height-7*density,paint);
            }
        }
    }

    private static final class IconView extends View {
        private final String kind; private final int tint; private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(Context context, String kind, int tint) { super(context); this.kind=kind; this.tint=tint; setContentDescription(kind); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); float d=getResources().getDisplayMetrics().density;
            canvas.save(); canvas.translate((getWidth()-24*d)/2,(getHeight()-24*d)/2); canvas.scale(d,d);
            paint.setColor(tint); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); Path path=new Path();
            switch(kind) {
                case "home": path.moveTo(3,11); path.lineTo(12,4); path.lineTo(21,11); path.moveTo(5,10); path.lineTo(5,20); path.lineTo(19,20); path.lineTo(19,10); path.moveTo(10,20); path.lineTo(10,14); path.lineTo(14,14); path.lineTo(14,20); canvas.drawPath(path,paint); break;
                case "train": canvas.drawLine(3,12,21,12,paint); canvas.drawLine(6,7,6,17,paint); canvas.drawLine(8,9,8,15,paint); canvas.drawLine(18,7,18,17,paint); canvas.drawLine(16,9,16,15,paint); break;
                case "progress": canvas.drawLine(4,20,4,13,paint); canvas.drawLine(10,20,10,8,paint); canvas.drawLine(16,20,16,4,paint); canvas.drawLine(21,20,3,20,paint); break;
                case "settings": canvas.drawCircle(12,12,4,paint); for(int i=0;i<8;i++){double a=Math.PI*i/4; canvas.drawLine((float)(12+6*Math.cos(a)),(float)(12+6*Math.sin(a)),(float)(12+9*Math.cos(a)),(float)(12+9*Math.sin(a)),paint);} break;
                case "water": path.moveTo(12,3); path.cubicTo(10,7,5,11,5,15); path.cubicTo(5,19,8,21,12,21); path.cubicTo(16,21,19,19,19,15); path.cubicTo(19,11,14,7,12,3); canvas.drawPath(path,paint); break;
                case "check": path.moveTo(4,13); path.lineTo(9,18); path.lineTo(20,6); canvas.drawPath(path,paint); break;
                case "arrow": path.moveTo(4,12); path.lineTo(20,12); path.moveTo(13,5); path.lineTo(20,12); path.lineTo(13,19); canvas.drawPath(path,paint); break;
                case "back": path.moveTo(19,12); path.lineTo(5,12); path.moveTo(11,5); path.lineTo(4,12); path.lineTo(11,19); canvas.drawPath(path,paint); break;
                case "clock": canvas.drawCircle(12,12,8.5f,paint); canvas.drawLine(12,7,12,12,paint); canvas.drawLine(12,12,16,14,paint); break;
                case "more": canvas.drawCircle(5,12,1,paint); canvas.drawCircle(12,12,1,paint); canvas.drawCircle(19,12,1,paint); break;
                default: canvas.drawCircle(12,12,8,paint); break;
            }
            canvas.restore();
        }
    }
}
