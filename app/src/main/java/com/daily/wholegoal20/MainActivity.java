package com.daily.wholegoal20;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.daily.wholegoal20.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS = "daily_strike_prefs";
    private static final String KEY_TASKS = "tasks";
    private static final String KEY_STRIKE = "strike";
    private static final String KEY_BEST = "best_strike";
    private static final String KEY_DAYS = "days_completed";
    private static final String KEY_DATE = "task_date";
    private static final String KEY_FINISHED = "day_finished";
    private static final int THRESHOLD = 70; // must be MORE than this percent

    // views
    private TextView strikeText, bestText, daysText, progressText, messageText, emptyState, dateText;
    private ProgressBar progressBar;
    private EditText taskInput;
    private Button addTaskButton, finishDayButton;
    private ScrollView taskScroll;
    private LinearLayout taskContainer;

    // data
    private final List<Task> tasks = new ArrayList<>();
    private SharedPreferences prefs;
    private int strike = 0, bestStrike = 0, daysCompleted = 0;
    private boolean dayFinished = false;
    private String taskDate = "";

    static class Task {
        String title;
        boolean done;

        Task(String title, boolean done) {
            this.title = title;
            this.done = done;
        }
    }

    // =====================================================================
    // Lifecycle
    // =====================================================================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        strikeText = findViewById(R.id.strikeText);
        bestText = findViewById(R.id.bestText);
        daysText = findViewById(R.id.daysText);
        progressText = findViewById(R.id.progressText);
        messageText = findViewById(R.id.messageText);
        emptyState = findViewById(R.id.emptyState);
        dateText = findViewById(R.id.dateText);
        progressBar = findViewById(R.id.progressBar);
        taskInput = findViewById(R.id.taskInput);
        addTaskButton = findViewById(R.id.addTaskButton);
        finishDayButton = findViewById(R.id.finishDayButton);
        taskScroll = findViewById(R.id.taskScroll);
        taskContainer = findViewById(R.id.taskContainer);

        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        addTaskButton.setOnClickListener(v -> addTask());
        finishDayButton.setOnClickListener(v -> confirmFinishDay());
        taskInput.setOnEditorActionListener((v, actionId, event) -> {
            addTask();
            return true;
        });

        loadData();
        renderAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // App was left open past midnight: start a fresh day
        if (prefs != null && !taskDate.equals(today())) {
            loadData();
            renderAll();
        }
    }

    // =====================================================================
    // Actions
    // =====================================================================
    private void addTask() {
        if (dayFinished) {
            toast("Day already finished. Come back tomorrow!");
            return;
        }
        String title = taskInput.getText().toString().trim();
        if (title.isEmpty()) {
            taskInput.setError("Enter a task");
            return;
        }
        tasks.add(new Task(title, false));
        taskInput.setText("");
        saveData();
        renderAll();
        taskScroll.post(() -> taskScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void confirmFinishDay() {
        if (dayFinished) {
            toast("Today is already finished.");
            return;
        }
        if (tasks.isEmpty()) {
            toast("Add at least one task first.");
            return;
        }
        final int done = countDone();
        final boolean success = isSuccess();
        String msg = "You completed " + done + " of " + tasks.size() + " tasks ("
                + getPercent() + "%).\n\n"
                + (success ? "Your strike will increase! 🔥"
                : "That's not over " + THRESHOLD + "%, so your strike will reset to 0.")
                + "\n\nYou can't change today's tasks after this.";

        new AlertDialog.Builder(this)
                .setTitle("Finish the day?")
                .setMessage(msg)
                .setPositiveButton("Finish", (d, w) -> {
                    boolean ok = evaluateDay();
                    dayFinished = true;
                    saveData();
                    renderAll();
                    toast(ok ? "Strike increased to " + strike + "! 🔥"
                            : "Strike reset. Tomorrow is a new start.");
                })
                .setNegativeButton("Keep working", null)
                .show();
    }

    /** More than 70% done raises the strike, otherwise it resets. */
    private boolean evaluateDay() {
        boolean ok = isSuccess();
        if (ok) {
            strike++;
            daysCompleted++;
            if (strike > bestStrike) bestStrike = strike;
        } else {
            strike = 0;
        }
        return ok;
    }

    private void showEditDialog(final Task task) {
        final EditText input = new EditText(this);
        input.setText(task.title);
        input.setSelection(task.title.length());
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("Edit task")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String t = input.getText().toString().trim();
                    if (!t.isEmpty()) {
                        task.title = t;
                        saveData();
                        renderAll();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // =====================================================================
    // Calculations
    // =====================================================================
    private int countDone() {
        int c = 0;
        for (Task t : tasks) if (t.done) c++;
        return c;
    }

    private int getPercent() {
        if (tasks.isEmpty()) return 0;
        return (int) Math.round(countDone() * 100.0 / tasks.size());
    }

    private boolean isSuccess() {
        return !tasks.isEmpty() && countDone() * 100 > THRESHOLD * tasks.size();
    }

    /** Smallest number of completed tasks that is MORE than 70%. */
    private int tasksNeeded() {
        return (THRESHOLD * tasks.size()) / 100 + 1;
    }

    // =====================================================================
    // UI
    // =====================================================================
    private void renderAll() {
        dateText.setText(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault())
                .format(new Date()));

        strikeText.setText(String.valueOf(strike));
        bestText.setText(String.valueOf(bestStrike));
        daysText.setText(String.valueOf(daysCompleted));

        taskContainer.removeAllViews();
        for (Task t : tasks) taskContainer.addView(createRow(t));

        emptyState.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
        taskScroll.setVisibility(tasks.isEmpty() ? View.GONE : View.VISIBLE);

        addTaskButton.setEnabled(!dayFinished);
        taskInput.setEnabled(!dayFinished);
        finishDayButton.setEnabled(!dayFinished);
        finishDayButton.setText(dayFinished ? "Day finished ✔" : "Finish day and check strike");

        updateProgress();
    }

    private void updateProgress() {
        int percent = getPercent();
        progressText.setText(countDone() + "/" + tasks.size() + " done (" + percent + "%)");
        progressBar.setProgress(percent);

        String msg;
        if (dayFinished) {
            msg = isSuccess() ? "Great job today! See you tomorrow. 🔥"
                    : "Day closed. Tomorrow is a fresh start.";
        } else if (tasks.isEmpty()) {
            msg = "Add your tasks for today to get started.";
        } else if (isSuccess()) {
            msg = "Strike goal reached! Finish the day to grow it. 🔥";
        } else {
            int more = tasksNeeded() - countDone();
            msg = "Complete " + more + " more task" + (more == 1 ? "" : "s")
                    + " to grow your strike.";
        }
        messageText.setText(msg);
    }

    private View createRow(final Task task) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        row.setPadding(dp(12), dp(6), dp(6), dp(6));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(12));
        row.setBackground(bg);

        final CheckBox cb = new CheckBox(this);
        cb.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cb.setText(task.title);
        cb.setTextSize(16);
        cb.setTextColor(Color.BLACK);
        cb.setChecked(task.done);
        cb.setEnabled(!dayFinished);
        applyStrike(cb, task.done);

        cb.setOnCheckedChangeListener((button, checked) -> {
            task.done = checked;
            applyStrike(cb, checked);
            saveData();
            updateProgress();
        });
        cb.setOnLongClickListener(v -> {
            if (!dayFinished) showEditDialog(task);
            return true;
        });

        TextView delete = new TextView(this);
        delete.setText("✕");
        delete.setTextSize(18);
        delete.setTypeface(null, Typeface.BOLD);
        delete.setTextColor(Color.parseColor("#A41C1C"));
        delete.setPadding(dp(12), dp(10), dp(12), dp(10));
        delete.setVisibility(dayFinished ? View.GONE : View.VISIBLE);
        delete.setOnClickListener(v -> {
            tasks.remove(task);
            saveData();
            renderAll();
        });

        row.addView(cb);
        row.addView(delete);
        return row;
    }

    private void applyStrike(CheckBox cb, boolean done) {
        if (done) {
            cb.setPaintFlags(cb.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            cb.setAlpha(0.6f);
        } else {
            cb.setPaintFlags(cb.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            cb.setAlpha(1f);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    // =====================================================================
    // Storage
    // =====================================================================
    private String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private void saveData() {
        try {
            JSONArray arr = new JSONArray();
            for (Task t : tasks) {
                JSONObject o = new JSONObject();
                o.put("title", t.title);
                o.put("done", t.done);
                arr.put(o);
            }
            prefs.edit()
                    .putString(KEY_TASKS, arr.toString())
                    .putInt(KEY_STRIKE, strike)
                    .putInt(KEY_BEST, bestStrike)
                    .putInt(KEY_DAYS, daysCompleted)
                    .putString(KEY_DATE, taskDate)
                    .putBoolean(KEY_FINISHED, dayFinished)
                    .apply();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadData() {
        strike = prefs.getInt(KEY_STRIKE, 0);
        bestStrike = prefs.getInt(KEY_BEST, 0);
        daysCompleted = prefs.getInt(KEY_DAYS, 0);
        dayFinished = prefs.getBoolean(KEY_FINISHED, false);
        String savedDate = prefs.getString(KEY_DATE, "");

        tasks.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_TASKS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                tasks.add(new Task(o.getString("title"), o.getBoolean("done")));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        String today = today();
        if (savedDate.isEmpty()) {
            taskDate = today; // first launch
            return;
        }
        if (!savedDate.equals(today)) {
            // 1) a previous day was never finished: judge it now
            if (!dayFinished && !tasks.isEmpty()) {
                evaluateDay();
            }
            // 2) skipped one or more whole days: strike is broken
            if (daysBetween(savedDate, today) > 1) {
                strike = 0;
            }
            tasks.clear();
            dayFinished = false;
            taskDate = today;
            saveData();
        } else {
            taskDate = savedDate;
        }
    }

    private long daysBetween(String from, String to) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            long diff = f.parse(to).getTime() - f.parse(from).getTime();
            return Math.round(diff / 86400000.0);
        } catch (Exception e) {
            return 0;
        }
    }
}