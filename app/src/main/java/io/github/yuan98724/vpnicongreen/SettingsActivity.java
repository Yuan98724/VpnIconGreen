package io.github.yuan98724.vpnicongreen;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public final class SettingsActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int[] PALETTE = {Rules.GREEN, 0xff00a88a, 0xff2583ea, 0xff9165ed, 0xffef5578, 0xfff2a120};
    private final Swatch[] swatches = new Swatch[PALETTE.length];
    private final Switch[] switches = new Switch[3];
    private boolean dark, night, connected, previewTouched, rendering;
    private int ink, muted, accent, paper, surface, soft;
    private Rules rules;
    private LinearLayout example;
    private Preview preview;
    private boolean wireless = true;
    private BarOptions options;
    private int selected;
    private final TextView[] tabs = new TextView[3];
    private final LinearLayout[] pages = new LinearLayout[3];
    private final java.util.Map<Integer, Switch> optionsUi = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, TextView[]> pins = new java.util.LinkedHashMap<>();
    private TextView pattern;
    private TextView title, dayTab, nightTab, hex;
    private Switch simulation;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        night = state == null ? dark : state.getBoolean("night", dark);
        connected = state != null && state.getBoolean("preview");
        previewTouched = state != null && state.getBoolean("previewTouched");
        rules = SettingsProvider.local(this);
        options = SettingsProvider.options(this);
        period = state == null ? 2 : state.getInt("period", 2);
        selected = state == null ? 0 : state.getInt("selected");
        wireless = state == null || state.getBoolean("wireless", true);
        ink = dark ? 0xfff4f5f7 : 0xff171b22;
        muted = dark ? 0xffa3aab5 : 0xff656d7b;
        accent = dark ? 0xff62dfbb : 0xff00785e;
        paper = dark ? 0xff101113 : 0xfff4f5f7;
        surface = dark ? 0xff1d1f23 : 0xffffffff;
        soft = dark ? 0xff183c34 : 0xffe3f4ef;
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(paper);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        setContentView(scroll);
        insets();
        LinearLayout column = group(false);
        scroll.addView(column, MATCH, WRAP);
        column.setPadding(0, dp(6), 0, dp(20));
        header(column);
        preview(column);
        sections(column);
        guide(column);
        logActions(column);
        render();
        if (state != null) scroll.post(() -> scroll.scrollTo(0, state.getInt("offset")));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("period", period);
        state.putInt("selected", selected);
        state.putBoolean("wireless", wireless);
        state.putBoolean("night", night);
        state.putBoolean("preview", connected);
        state.putBoolean("previewTouched", previewTouched);
        state.putInt("offset", scroll.getScrollY());
    }

    @SuppressWarnings("deprecation")
    private void insets() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : light, light);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | (dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            int pad = Math.max(dp(16), (getResources().getDisplayMetrics().widthPixels - dp(520)) / 2);
            int left = in.getSystemWindowInsetLeft(), top = in.getSystemWindowInsetTop();
            int right = in.getSystemWindowInsetRight(), bottom = in.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left = safe.left; top = safe.top; right = safe.right; bottom = safe.bottom;
            }
            v.setPadding(left + pad, top, right + pad, bottom);
            return in;
        });
    }

    private void header(LinearLayout parent) {
        LinearLayout row = group(true);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        row.addView(logo, dp(34), dp(34));
        TextView name = label(R.string.app_name, 21, ink, true);
        name.setPadding(dp(10), 0, 0, 0);
        fill(row, name);
        TextView reset = button(R.string.restore);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(R.string.reset_title)
                .setMessage(R.string.reset_body).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.restore, (d, w) -> { saveOptions(BarOptions.DEFAULT); save(Rules.DEFAULTS); }).show());
        row.addView(reset);
        row.setMinimumHeight(dp(58));
        add(parent, row, 0);
    }

    private void preview(LinearLayout parent) {
        example = group(false);
        example.setPadding(dp(16), dp(2), dp(16), dp(6));
        LinearLayout row = group(true);
        title = label(R.string.preview, 15, ink, true);
        fill(row, title);
        simulation = toggle();
        simulation.setTextSize(13);
        simulation.setSwitchPadding(dp(10));
        simulation.setMinHeight(dp(48));
        simulation.setOnCheckedChangeListener((v, checked) -> {
            if (!rendering) { previewTouched = true; connected = checked; render(); }
        });
        row.addView(simulation);
        add(example, row, 0);
        preview = new Preview(this);
        preview.setMinimumHeight(dp(48));
        preview.setOnClickListener(v -> { wireless = !wireless; render(); });
        preview.setContentDescription(getString(R.string.sample_tap));
        add(example, preview, 0);
        add(parent, example, 4);
    }

    private void sections(LinearLayout parent) {
        LinearLayout row = group(true);

        int[] labels = {R.string.layout, R.string.colors, R.string.places};
        for (int i = 0; i < 3; i++) {
            int page = i;
            TextView tab = button(labels[i]);
            tab.setPadding(0, 0, 0, 0);
            tab.setOnClickListener(v -> {
                selected = page;
                if (!previewTouched) connected = page == 1;
                if (page == 2) positions();
                render();
            });
            tabs[i] = tab;
            fill(row, tab);
        }
        add(parent, row, 8);
        for (int i = 0; i < 3; i++) {
            pages[i] = group(false);
            add(parent, pages[i], 0);
        }
        LinearLayout sims = card(pages[0]);
        option(sims, BarOptions.STACK, R.string.stack, R.string.stack_help);
        option(sims, BarOptions.INVERT_SIM, R.string.order_sim, 0);
        LinearLayout rates = card(pages[0]);
        option(rates, BarOptions.SPEED, R.string.speed, R.string.speed_help);
        option(rates, BarOptions.DOWN_FIRST, R.string.order_speed, 0);
        LinearLayout clock = card(pages[0]);
        option(clock, BarOptions.CLOCK, R.string.clock, 0);
        LinearLayout editor = group(true);
        divider(clock);
        editor.setMinimumHeight(dp(49));
        fill(editor, label(R.string.format, 15, muted, false));
        pattern = label(0, 15, accent, true);
        pattern.setMaxWidth(dp(178));
        pattern.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pattern.setSingleLine();
        pattern.setEllipsize(android.text.TextUtils.TruncateAt.END);
        editor.addView(pattern);
        editor.setBackground(ripple(surface, 12));
        editor.setOnClickListener(v -> changeTime());
        add(clock, editor, 0);
        LinearLayout themes = group(true);
        dayTab = button(R.string.day);
        nightTab = button(R.string.night);
        dayTab.setOnClickListener(v -> { night = false; render(); });
        nightTab.setOnClickListener(v -> { night = true; render(); });
        fill(themes, dayTab);
        fill(themes, nightTab);
        add(pages[1], themes, 6);
        palette(pages[1]);
        targets(pages[1]);
        option(card(pages[1]), BarOptions.BOTH, R.string.both, R.string.both_help);
        if (selected == 2) positions();
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout box = group(false);
        box.setBackground(round(surface, 16));
        box.setPadding(dp(16), dp(2), dp(16), dp(2));
        add(parent, box, 9);
        return box;
    }

    private void option(LinearLayout parent, int flag, int name, int hint) {
        LinearLayout row = group(true), content = group(false);
        if (parent.getChildCount() > 0) divider(parent);
        int pad = hint == 0 ? 1 : 7;
        row.setPadding(0, dp(pad), 0, dp(pad));
        content.setPadding(0, 0, dp(8), 0);
        content.addView(label(name, hint == 0 && flag != BarOptions.CLOCK ? 15 : 16, ink, hint != 0 || flag == BarOptions.CLOCK));
        if (hint != 0) content.addView(label(hint, 13, muted, false));
        fill(row, content);
        Switch control = toggle();
        control.setMinHeight(dp(48));
        control.setMinWidth(dp(48));
        control.setContentDescription(getString(name));
        control.setOnCheckedChangeListener((v, checked) -> {
            if (!rendering) saveOptions(options.toggle(flag, checked));
        });
        row.addView(control);
        row.setOnClickListener(v -> { if (control.isEnabled()) control.toggle(); });
        optionsUi.put(flag, control);
        add(parent, row, 0);
    }

    private void changeTime() {
        LinearLayout wrap = group(false);
        wrap.setPadding(dp(24), dp(12), dp(24), 0);
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        input.setText(options.format);
        input.selectAll();
        add(wrap, input, 0);
        TextView result = label(0, 17, accent, true);
        add(wrap, result, 8);
        add(wrap, label(R.string.format_help, 13, muted, false), 6);
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable text) {
                String value = text.toString();
                result.setText(BarOptions.validFormat(value)
                        ? options.clock(value).time(System.currentTimeMillis()) : getString(R.string.bad_time));
            }
        });
        result.setText(options.time(System.currentTimeMillis()));
        for (String value : new String[]{"HH:mm", "HH:mm:ss", "M/d E HH:mm", "a h:mm"}) {
            TextView suggestion = button(0);
            suggestion.setText(value);
            suggestion.setOnClickListener(v -> { input.setText(value); input.setSelection(value.length()); });
            add(wrap, suggestion, 0);
        }
        ScrollView area = new ScrollView(this);
        area.addView(wrap);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.format).setView(area)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.apply, null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!BarOptions.validFormat(value)) { input.setError(getString(R.string.bad_time)); return; }
            saveOptions(options.clock(value));
            dialog.dismiss();
        });
    }

    private void positions() {
        LinearLayout parent = pages[2];
        parent.removeAllViews();
        pins.clear();
        LinearLayout heading = group(true);
        TextView help = label(R.string.positions_help, 13, muted, false);
        help.setPadding(dp(6), 0, 0, 0);
        fill(heading, help);
        TextView clear = button(R.string.icon_clear);
        clear.setTextSize(14);
        clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(R.string.reset_positions)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.restore,
                        (d,w) -> saveOptions(new BarOptions(options.flags, options.format, ""))).show());
        heading.addView(clear);
        add(parent, heading, 0);
        java.util.Map<String,String> names = new IconNames(this, options).rows;
        LinearLayout box = card(parent);
        for (String key : names.keySet()) {
            LinearLayout row = group(true);
            if (box.getChildCount() > 0) divider(box);
            row.setMinimumHeight(dp(54));
            TextView text = label(0, 15, ink, false);
            text.setText(names.get(key));
            text.setPadding(0, 0, dp(8), 0);
            fill(row, text);
            TextView[] choices = new TextView[3];
            int[] labels = {R.string.auto, R.string.left, R.string.right};
            for (int side = 0; side < 3; side++) {
                int value = side;
                TextView tab = button(labels[side]);
                tab.setTextSize(14);
                tab.setPadding(dp(3), 0, dp(3), 0);
                tab.setContentDescription(names.get(key) + " · " + getString(labels[side]));
                tab.setOnClickListener(v -> saveOptions(options.pin(key, value)));
                row.addView(tab);
                choices[side] = tab;
            }
            pins.put(key, choices);
            add(box, row, 0);
        }
    }

    private void saveOptions(BarOptions options) {
        this.options = options;
        SettingsProvider.saveOptions(this, options);
        render();
    }

    private void renderSections() {
        for (int i = 0; i < 3; i++) {
            pages[i].setVisibility(i == selected ? View.VISIBLE : View.GONE);
            TextView tab = tabs[i];
            boolean active = i == selected;
            tab.setSelected(active);
            tab.setTextColor(active ? accent : muted);
            tab.setTextSize(16);
            tab.setTypeface(Typeface.create("sans-serif", active ? Typeface.BOLD : Typeface.NORMAL));
            tab.setBackground(ripple(Color.TRANSPARENT, 12));
            GradientDrawable dash = round(active ? accent : Color.TRANSPARENT, 2);
            dash.setSize(dp(24), dp(3));
            tab.setCompoundDrawablePadding(dp(5));
            tab.setCompoundDrawablesWithIntrinsicBounds(null, null, null, dash);
            tab.setPadding(0, dp(8), 0, 0);
        }
        for (int flag : optionsUi.keySet()) {
            Switch control = optionsUi.get(flag);
            control.setChecked(options.has(flag));
            boolean enabled = (flag != BarOptions.INVERT_SIM || options.has(BarOptions.STACK))
                    && (flag != BarOptions.DOWN_FIRST || options.has(BarOptions.SPEED));
            control.setEnabled(enabled);
            ((View) control.getParent()).setAlpha(enabled ? 1 : .45f);
        }
        pattern.setText(options.format + "  ›");
        for (String key : pins.keySet()) {
            TextView[] choices = pins.get(key);
            for (int i = 0; i < 3; i++) {
                boolean active = options.sides.getOrDefault(key, BarOptions.AUTO) == i;
                choices[i].setSelected(active);
                choices[i].setTextColor(active ? accent : muted);
                GradientDrawable chip = round(active ? soft : Color.TRANSPARENT, 10);
                choices[i].setBackground(new android.graphics.drawable.InsetDrawable(
                        chip, dp(1), dp(6), dp(1), dp(6)));
            }
        }
    }

    private void palette(LinearLayout parent) {
        LinearLayout box = group(false);
        box.setBackground(round(surface, 16));
        box.setPadding(dp(10), dp(8), dp(10), dp(12));
        LinearLayout row = group(true);
        row.setPadding(dp(8), 0, 0, 0);
        fill(row, label(R.string.tint, 17, ink, true));
        hex = button(0);
        hex.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        hex.setOnClickListener(v -> edit());
        row.addView(hex);
        add(box, row, 0);
        LinearLayout samples = group(true);
        int width = getResources().getConfiguration().screenWidthDp;
        for (int i = 0; i < PALETTE.length; i++) {
            if (i == 3 && width < 348) {
                add(box, samples, 0);
                samples = group(true);
            }
            Swatch dot = new Swatch(this, PALETTE[i], ink);
            dot.setOnClickListener(v -> save(rules.withColor(night, dot.color)));
            swatches[i] = dot;
            samples.addView(dot, new LinearLayout.LayoutParams(0, dp(50), 1));
        }
        add(box, samples, 0);
        add(parent, box, 9);
    }

    private void targets(LinearLayout parent) {
        TextView caption = label(R.string.targets, 14, accent, true);
        caption.setPadding(dp(12), 0, 0, 0);
        add(parent, caption, 14);
        LinearLayout box = group(false);
        box.setBackground(round(surface, 16));
        box.setPadding(dp(18), dp(4), dp(14), dp(4));
        int[] names = {R.string.wifi, R.string.mobile, R.string.type};
        for (int i = 0; i < names.length; i++) {
            LinearLayout row = group(true);
            LinearLayout text = group(false);
            text.addView(label(names[i], 16, ink, false));
            if (i == 1) text.addView(label(R.string.sim, 13, muted, false));
            fill(row, text);
            int flag = 1 << i;
            Switch toggle = toggle();
            toggle.setContentDescription(getString(names[i]));
            toggle.setMinHeight(dp(48));
            toggle.setMinWidth(dp(48));
            toggle.setOnCheckedChangeListener((v, value) -> {
                if (!rendering) save(rules.withFlag(flag, value));
            });
            switches[i] = toggle;
            row.addView(toggle);
            row.setMinimumHeight(dp(i == 1 ? 60 : 52));
            row.setOnClickListener(v -> toggle.toggle());
            if (i > 0) divider(box);
            add(box, row, 0);
        }
        add(parent, box, 8);
    }

    private static final int PICK_LOG = 106;
    private int period = 2;
    private TextView exportButton;

    private void logActions(LinearLayout parent) {
        LinearLayout row = group(true);
        TextView diagnostic = button(R.string.diagnostic);
        diagnostic.setOnClickListener(v -> diagnostics());
        fill(row, diagnostic);
        exportButton = button(R.string.export_log);
        exportButton.setBackground(ripple(soft, 14));
        exportButton.setOnClickListener(v -> logDialog());
        fill(row, exportButton);
        add(parent, row, 8);
    }

    private void logDialog() {
        LinearLayout box = group(false);
        box.setPadding(dp(22), dp(12), dp(20), 0);
        add(box, label(Build.VERSION.SDK_INT >= 29 ? R.string.range_note : R.string.legacy_note, 14, muted, false), 0);
        android.widget.RadioGroup ranges = new android.widget.RadioGroup(this);
        int[] names = {R.string.last_ten, R.string.last_hour, R.string.all_events};
        for (int i = 0; i < names.length; i++) {
            android.widget.RadioButton r = new android.widget.RadioButton(this);
            r.setId(View.generateViewId());
            r.setText(names[i]);
            r.setMinHeight(dp(48));
            ranges.addView(r, MATCH, WRAP);
            if (period == i) ranges.check(r.getId());
        }
        add(box, ranges, 8);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        new AlertDialog.Builder(this).setTitle(R.string.export_log).setView(scroll)
                .setNeutralButton(R.string.clear_history, (d,w) -> clearHistory())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save_file, (d,w) -> {
                    period = ranges.indexOfChild(ranges.findViewById(ranges.getCheckedRadioButtonId()));
                    if (period < 0) period = 2;
                    if (Build.VERSION.SDK_INT >= 29) saveLog(null);
                    else {
                        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                        intent.setType("text/plain");
                        intent.putExtra(android.content.Intent.EXTRA_TITLE, LogStore.filename());
                        try { startActivityForResult(intent, PICK_LOG); }
                        catch (android.content.ActivityNotFoundException e) { toast(R.string.export_failed); }
                    }
                }).show();
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_LOG && result == RESULT_OK && data != null && data.getData() != null)
            saveLog(data.getData());
    }

    private void clearHistory() {
        new AlertDialog.Builder(this).setMessage(R.string.clear_question)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.clear_history, (d,w) -> new Thread(() -> {
                    boolean ok = LogStore.clear(getApplicationContext());
                    runOnUiThread(() -> toast(ok ? R.string.cleared : R.string.clear_error));
                }, "ClearModuleLog").start()).show();
    }

    private void toast(int message) {
        android.widget.Toast.makeText(getApplicationContext(), message, android.widget.Toast.LENGTH_LONG).show();
    }

    private void saveLog(android.net.Uri dest) {
        int chosen = period;
        exportButton.setEnabled(false);
        exportButton.setText(R.string.saving);
        new Thread(() -> {
            // Allow the short SystemUI event batch from the last toggle to arrive.
            android.os.SystemClock.sleep(300);
            String saved;
            try { saved = LogStore.export(getApplicationContext(), chosen, dest); }
            catch (java.io.IOException | RuntimeException error) { saved = null; }
            final String path = saved;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    toast(path == null ? R.string.export_failed : R.string.export_done);
                    return;
                }
                exportButton.setText(R.string.export_log);
                exportButton.setEnabled(true);
                if (path == null) { toast(R.string.export_failed); return; }
                new AlertDialog.Builder(this).setTitle(R.string.export_done).setMessage(path.startsWith("Download/") ? "下载目录\n" + path.substring(9) : path)
                        .setPositiveButton(R.string.confirm, null).show();
            });
        }, "ExportModuleLog").start();
    }

    private void diagnostics() {
        String ids = new IconNames(this, options).observed;
        String controls = SettingsProvider.details(this);
        String details = getString(R.string.app_name) + " 2.1-os4.3 · Android " + Build.VERSION.RELEASE
                + "\n" + Build.MANUFACTURER + " " + Build.MODEL
                + "\n\n" + (ids.isEmpty() ? getString(R.string.waiting) :
                        getString(R.string.seen) + "\n" + ids)
                + "\n\n" + getString(R.string.detected_count, controls.isEmpty() ? 0 : controls.split(",").length);
        new AlertDialog.Builder(this).setTitle(R.string.diagnostic).setMessage(details)
                .setPositiveButton(R.string.confirm, null)
                .setNeutralButton(R.string.copy, (d,w) ->
                        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                                android.content.ClipData.newPlainText(getString(R.string.app_name), details + "\n"
                                        + SettingsProvider.discovered(this) + "\n" + controls))).show();
    }

    private void guide(LinearLayout parent) {
        LinearLayout row = group(true);
        row.setPadding(dp(16), dp(12), dp(18), dp(12));
        row.setBackground(ripple(surface, 16));
        LinearLayout text = group(false);
        text.addView(label(R.string.guide, 16, ink, true));
        row.setMinimumHeight(dp(54));
        fill(row, text);
        TextView arrow = label(0, 26, accent, false);
        arrow.setText("›");
        row.addView(arrow);
        row.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(R.string.guide)
                .setMessage(R.string.help).setPositiveButton(R.string.confirm, null).show());
        add(parent, row, 12);
    }

    private void edit() {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        field.setText(Rules.hex(night ? rules.dark : rules.light));
        field.selectAll();
        LinearLayout wrapper = group(false);
        wrapper.setPadding(dp(24), dp(10), dp(24), 0);
        add(wrapper, field, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.custom).setView(wrapper)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.apply, null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                save(rules.withColor(night, Rules.parse(field.getText().toString())));
                dialog.dismiss();
            } catch (IllegalArgumentException badColor) {
                field.setError(getString(R.string.hex_hint));
            }
        });
    }

    private void save(Rules value) {
        rules = value;
        SettingsProvider.save(this, value);
        render();
    }

    private void render() {
        rendering = true;
        int foreground = night ? 0xfff5f6f8 : 0xff36383b;
        int secondary = night ? 0xffb1b7c1 : 0xff555d6a;
        example.setBackground(round(night ? 0xff22252b : 0xffffffff, 16));
        title.setTextColor(foreground);
        simulation.setTextColor(secondary);
        simulation.setTrackTintList(trackColors(night));
        simulation.setChecked(connected);
        simulation.setText(connected ? R.string.connected : R.string.disconnected);
        renderSections();
        preview.show(rules, options, night, connected, foreground, wireless);
        styleTab(dayTab, !night);
        styleTab(nightTab, night);
        int color = night ? rules.dark : rules.light;
        GradientDrawable chip = round(color, 12);
        chip.setStroke(dp(1), muted);
        chip.setSize(dp(16), dp(16));
        hex.setCompoundDrawablesRelativeWithIntrinsicBounds(chip, null, null, null);
        hex.setCompoundDrawablePadding(dp(7));
        hex.setText(Rules.hex(color) + " ›");
        hex.setContentDescription(getString(R.string.custom) + " " + Rules.hex(color));
        for (Swatch dot : swatches) dot.setSelected(color == dot.color);
        for (int i = 0; i < switches.length; i++) switches[i].setChecked((rules.enabled & (1 << i)) != 0);
        rendering = false;
    }

    private void styleTab(TextView tab, boolean active) {
        tab.setSelected(active);
        tab.setTextColor(active ? accent : muted);
        tab.setBackground(ripple(active ? surface : Color.TRANSPARENT, 12));
    }

    private void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(dark ? 0xff303338 : 0xffeceef1);
        parent.addView(line, MATCH, Math.max(1, Math.round(getResources().getDisplayMetrics().density * .5f)));
    }

    private ColorStateList trackColors(boolean night) {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{night ? 0xff00ab82 : 0xff00896b, night ? 0xff515861 : 0xffc6cbd2});
    }

    private Switch toggle() {
        Switch s = new Switch(this);
        s.setShowText(false);
        s.setSplitTrack(false);
        s.setSwitchMinWidth(dp(48));
        s.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        GradientDrawable track = round(Color.WHITE, 14);
        track.setSize(dp(48), dp(26));
        s.setTrackDrawable(track);
        s.setTrackTintList(trackColors(dark));
        s.setThumbTintList(null);
        s.setThumbDrawable(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public int getIntrinsicWidth() { return dp(24); }
            @Override public int getIntrinsicHeight() { return dp(26); }
            @Override public void draw(android.graphics.Canvas canvas) {
                android.graphics.Rect r = getBounds();
                paint.setColor(Color.WHITE);
                canvas.drawCircle(r.exactCenterX(), r.exactCenterY(), dp(10), paint);
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter f) { paint.setColorFilter(f); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        return s;
    }

    private LinearLayout group(boolean horizontal) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (horizontal) box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView label(int id, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        if (id != 0) text.setText(id);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        text.setIncludeFontPadding(false);
        return text;
    }

    private TextView button(int id) {
        TextView text = label(id, 15, accent, true);
        text.setMinHeight(dp(48));
        text.setMinWidth(dp(48));
        text.setPadding(dp(10), 0, dp(10), 0);
        text.setGravity(Gravity.CENTER);
        text.setBackground(ripple(Color.TRANSPARENT, 24));
        text.setFocusable(true);
        return text;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(radius));
        shape.setColor(color);
        return shape;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x2200a67e), round(color, radius), round(ink, radius));
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(top);
        parent.addView(child, p);
    }

    private void fill(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(0, WRAP, 1));
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
