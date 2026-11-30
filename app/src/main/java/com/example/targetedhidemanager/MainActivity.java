package com.example.targetedhidemanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TargetedHide Manager 2.4.0
 *
 * Manager owns the rule database and renders one final per-app configuration file.
 * TargetedHide remains the execution layer; this app does not patch its native hooks.
 */
public class MainActivity extends Activity {
    private static final int BLUE = Color.rgb(49, 94, 178);
    private static final int BG = Color.rgb(245, 247, 251);
    private static final int TEXT = Color.rgb(29, 37, 51);
    private static final int MUTED = Color.rgb(104, 116, 135);
    private static final int GREEN = Color.rgb(30, 133, 83);
    private static final int RED = Color.rgb(183, 63, 63);
    private static final String STORAGE_ROOT = "/storage/emulated/0";
    private static final String FILTER_ALL = "全部应用";
    private static final String FILTER_SYSTEM = "系统应用";
    private static final String FILTER_THIRD_PARTY = "第三方应用";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private RootShell rootShell;
    private ConfigStore configStore;
    private LinearLayout appRows;
    private EditText searchInput;
    private TextView moduleStatus;
    private TextView selectionStatus;
    private TextView filterLabel;
    private List<AppEntry> allApps = new ArrayList<>();
    private final Set<String> selectedTargets = new LinkedHashSet<>();
    private String appFilter = FILTER_ALL;
    private String statusMessage = "正在检查 Root 和 TargetedHide…";
    private boolean rootReady = false;
    private boolean moduleReady = false;
    private boolean targetsLoaded = false;
    private boolean busy = false;
    private boolean aboutScreenShowing = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        rootShell = new RootShell();
        configStore = new ConfigStore(this, rootShell);
        appFilter = getPreferences(MODE_PRIVATE).getString("app_filter", FILTER_ALL);
        buildHome();
        refreshState();
        loadInstalledApps();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (aboutScreenShowing) buildSettings();
        else buildHome();
    }

    // ---------------------------------------------------------------------
    // Home and app list
    // ---------------------------------------------------------------------

    private void buildHome() {
        aboutScreenShowing = false;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(12), dp(14), dp(10));

        Button categories = button("☰", false);
        categories.setMinWidth(dp(46));
        categories.setOnClickListener(v -> showCategoryMenu(v));
        header.addView(categories, new LinearLayout.LayoutParams(dp(48), dp(44)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(10), 0, 0, 0);
        titleBox.addView(text("TargetedHide Manager", 20, TEXT, true));
        titleBox.addView(text("按应用管理文件与文件夹可见范围", 11, MUTED, false));
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));

        Button settings = button("设置", false);
        settings.setOnClickListener(v -> buildSettings());
        header.addView(settings, new LinearLayout.LayoutParams(dp(66), dp(42)));
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(6), dp(16), dp(28));
        scroll.addView(body);

        LinearLayout statusCard = card();
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(15), dp(13), dp(15), dp(13));
        moduleStatus = text(statusMessage, 14, TEXT, true);
        TextView info = text("Manager 独立保存规则，并为每个目标应用生成最终配置；TargetedHide 负责执行。", 12, MUTED, false);
        info.setPadding(0, dp(6), 0, 0);
        statusCard.addView(moduleStatus);
        statusCard.addView(info);
        body.addView(statusCard, matchWrap());

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        Button saveTargets = button("保存目标应用", true);
        saveTargets.setOnClickListener(v -> previewTargetSelection());
        Button refresh = button("刷新状态", false);
        refresh.setOnClickListener(v -> refreshState());
        actions.addView(saveTargets, new LinearLayout.LayoutParams(0, dp(46), 1));
        addSpace(actions, 8);
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(46), 1));
        LinearLayout.LayoutParams actionParams = matchWrap();
        actionParams.topMargin = dp(10);
        body.addView(actions, actionParams);

        LinearLayout listHeader = new LinearLayout(this);
        listHeader.setGravity(Gravity.CENTER_VERTICAL);
        selectionStatus = text("已选择 0 个目标应用", 14, TEXT, true);
        listHeader.addView(selectionStatus, new LinearLayout.LayoutParams(0, -2, 1));
        filterLabel = text(appFilter, 12, BLUE, true);
        listHeader.addView(filterLabel);
        LinearLayout.LayoutParams listHeaderParams = matchWrap();
        listHeaderParams.topMargin = dp(18);
        body.addView(listHeader, listHeaderParams);

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextSize(14);
        searchInput.setHint("搜索应用名称或包名");
        searchInput.setPadding(dp(13), 0, dp(13), 0);
        searchInput.setBackground(roundRect(Color.WHITE, 12, Color.rgb(225, 230, 238)));
        LinearLayout.LayoutParams searchParams = matchWrap();
        searchParams.topMargin = dp(10);
        body.addView(searchInput, searchParams);

        appRows = new LinearLayout(this);
        appRows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rowsParams = matchWrap();
        rowsParams.topMargin = dp(10);
        body.addView(appRows, rowsParams);

        TextView foot = text("提示：勾选应用后点击「保存目标应用」。点击应用右侧「规则」可同时管理黑名单、白名单和反向白名单。保存前会显示全局变更预览。", 12, MUTED, false);
        foot.setPadding(dp(3), dp(15), dp(3), 0);
        body.addView(foot);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderApps(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        renderApps();
    }

    private void showCategoryMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(FILTER_ALL);
        menu.getMenu().add(FILTER_SYSTEM);
        menu.getMenu().add(FILTER_THIRD_PARTY);
        menu.setOnMenuItemClickListener(item -> {
            appFilter = item.getTitle().toString();
            getPreferences(MODE_PRIVATE).edit().putString("app_filter", appFilter).apply();
            if (filterLabel != null) filterLabel.setText(appFilter);
            renderApps();
            return true;
        });
        menu.show();
    }

    private void refreshState() {
        targetsLoaded = false;
        if (moduleStatus != null) moduleStatus.setText("正在检查 Root 和 TargetedHide…");
        executor.execute(() -> {
            RootShell.Result root = rootShell.run("id");
            boolean hasRoot = root.exitCode == 0 && root.output.contains("uid=0");
            boolean hasModule = false;
            String detail = "";
            if (hasRoot) {
                RootShell.Result module = rootShell.run("[ -f " + RootShell.quote(ConfigStore.MODULE_DIR + "/module.prop") +
                        " ] && [ -d " + RootShell.quote(ConfigStore.CONFIG_DIR) + " ]");
                hasModule = module.exitCode == 0;
                if (hasModule) {
                    RootShell.Result disabled = rootShell.run("[ -e " + RootShell.quote(ConfigStore.MODULE_DIR + "/disable") + " ]");
                    if (disabled.exitCode == 0) detail = "（模块存在但标记为停用）";
                }
            }
            final boolean r = hasRoot;
            final boolean m = hasModule;
            final String d = detail;
            runOnUiThread(() -> {
                rootReady = r;
                moduleReady = m;
                if (!r) statusMessage = "未取得 Root 权限。打开应用后请在 SukiSU 弹窗中允许本应用。";
                else if (!m) statusMessage = "已取得 Root，但未找到 TargetedHide 模块或 config 目录。请确认模块目录名为 targetedhide。";
                else statusMessage = "Root 正常 · 已找到 TargetedHide" + d;
                moduleStatus.setText(statusMessage);
                moduleStatus.setTextColor((r && m) ? GREEN : Color.rgb(174, 89, 25));
                if (r && m) loadTargetsFromDevice();
            });
        });
    }

    private void loadTargetsFromDevice() {
        if (!rootReady || !moduleReady) return;
        executor.execute(() -> {
            try {
                Set<String> targets = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                configStore.loadState(); // Includes one-time import of legacy path.txt and existing app files.
                runOnUiThread(() -> {
                    selectedTargets.clear();
                    selectedTargets.addAll(targets);
                    targetsLoaded = true;
                    sortAppsWithTargetsFirst();
                    updateSelectionStatus();
                    renderApps();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("读取配置失败：" + e.getMessage()));
            }
        });
    }

    private void loadInstalledApps() {
        executor.execute(() -> {
            List<AppEntry> items = new ArrayList<>();
            PackageManager pm = getPackageManager();
            try {
                List<ApplicationInfo> installed = pm.getInstalledApplications(PackageManager.GET_META_DATA);
                for (ApplicationInfo ai : installed) {
                    if (ai.packageName == null || ai.packageName.equals(getPackageName())) continue;
                    String label;
                    Drawable icon;
                    try { label = pm.getApplicationLabel(ai).toString(); } catch (Exception e) { label = ai.packageName; }
                    try { icon = pm.getApplicationIcon(ai); } catch (Exception e) { icon = getDrawable(android.R.drawable.sym_def_app_icon); }
                    boolean system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
                    items.add(new AppEntry(label, ai.packageName, icon, system));
                }
            } catch (Exception ignored) { }
            Collator collator = Collator.getInstance(Locale.getDefault());
            items.sort((a, b) -> {
                int c = collator.compare(a.label, b.label);
                return c != 0 ? c : a.packageName.compareTo(b.packageName);
            });
            final List<AppEntry> result = items;
            runOnUiThread(() -> {
                allApps = result;
                if (targetsLoaded) sortAppsWithTargetsFirst();
                renderApps();
            });
        });
    }

    private void sortAppsWithTargetsFirst() {
        Collator collator = Collator.getInstance(Locale.getDefault());
        allApps.sort((a, b) -> {
            boolean as = selectedTargets.contains(a.packageName);
            boolean bs = selectedTargets.contains(b.packageName);
            if (as != bs) return as ? -1 : 1;
            int c = collator.compare(a.label, b.label);
            return c != 0 ? c : a.packageName.compareTo(b.packageName);
        });
    }

    private void renderApps() {
        if (appRows == null) return;
        appRows.removeAllViews();
        String q = searchInput == null ? "" : searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (AppEntry app : allApps) {
            if (FILTER_SYSTEM.equals(appFilter) && !app.system) continue;
            if (FILTER_THIRD_PARTY.equals(appFilter) && app.system) continue;
            if (!q.isEmpty() && !app.label.toLowerCase(Locale.ROOT).contains(q) &&
                    !app.packageName.toLowerCase(Locale.ROOT).contains(q)) continue;
            shown++;
            LinearLayout row = card();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(8), dp(9));
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(app.icon);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(42), dp(42));
            ip.rightMargin = dp(9);
            row.addView(icon, ip);

            CheckBox check = new CheckBox(this);
            check.setButtonTintList(android.content.res.ColorStateList.valueOf(BLUE));
            check.setChecked(selectedTargets.contains(app.packageName));
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(app.label + (app.system ? "  · 系统" : ""), 14, TEXT, true);
            TextView pkg = text(app.packageName, 10, MUTED, false);
            info.addView(name);
            info.addView(pkg);
            check.setText("");
            check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) selectedTargets.add(app.packageName);
                else selectedTargets.remove(app.packageName);
                updateSelectionStatus();
            });
            row.addView(check, new LinearLayout.LayoutParams(dp(28), dp(48)));
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            row.setOnClickListener(v -> check.setChecked(!check.isChecked()));
            Button config = button("规则", false);
            config.setMinWidth(dp(52));
            config.setPadding(dp(7), 0, dp(7), 0);
            config.setOnClickListener(v -> showRuleEditor(app));
            row.addView(config, new LinearLayout.LayoutParams(dp(58), dp(40)));
            LinearLayout.LayoutParams rp = matchWrap();
            rp.bottomMargin = dp(7);
            appRows.addView(row, rp);
        }
        if (shown == 0) {
            TextView empty = text("没有找到匹配的应用。", 13, MUTED, false);
            empty.setPadding(dp(8), dp(20), dp(8), dp(20));
            appRows.addView(empty);
        }
        updateSelectionStatus();
    }

    private void updateSelectionStatus() {
        if (selectionStatus != null) {
            selectionStatus.setText("已选择 " + selectedTargets.size() + " 个目标应用（刷新状态后自动置顶）");
        }
    }

    private void previewTargetSelection() {
        if (!requireModule()) return;
        if (!targetsLoaded) { toast("当前目标列表尚未读取完成，请先点击「刷新状态」。"); return; }
        Set<String> requested = new LinkedHashSet<>(selectedTargets);
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                Set<String> previous = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                Set<String> added = new LinkedHashSet<>(requested);
                added.removeAll(previous);
                Set<String> removed = new LinkedHashSet<>(previous);
                removed.removeAll(requested);
                for (String pkg : requested) configStore.ensureAppConfig(state, pkg);
                StringBuilder detail = new StringBuilder();
                List<String> warnings = new ArrayList<>();
                boolean blocking = false;
                detail.append("新增纳入管理：").append(added.size()).append(" 个应用\n");
                detail.append("取消管理：").append(removed.size()).append(" 个应用\n\n");
                detail.append("新应用会复制 Manager 内部的默认规则，生成独立的 package.txt。默认模板不会写入模块 path.txt。\n");
                if (!added.isEmpty()) detail.append("\n新增应用：\n").append(joinLines(added));
                if (!removed.isEmpty()) detail.append("\n取消管理：\n").append(joinLines(removed));
                for (String pkg : requested) {
                    AppConfig appConfig = state.apps.get(pkg);
                    if (appConfig == null) continue;
                    List<RuleEntry> rules = appConfig.effective();
                    String invalid = appConfig.validate();
                    if (invalid != null) throw new Exception(pkg + "：" + invalid);
                    PreviewAnalysis analysis = analyzeRules(rules);
                    if (analysis.blocking) blocking = true;
                    for (String warning : analysis.warnings) warnings.add(pkg + "：" + warning);
                    if (added.contains(pkg)) {
                        detail.append("\n最终配置 · ").append(pkg).append("\n").append(configStore.toConfig(rules));
                    }
                }
                final String previewDetail = detail.toString();
                final List<String> previewWarnings = new ArrayList<>(warnings);
                final boolean hasBlocking = blocking;
                runOnUiThread(() -> {
                    setBusy(false);
                    showBulkChangePreview("目标应用变更预览", previewDetail, previewWarnings, hasBlocking,
                            "确认保存目标列表", () -> commitTargetSelection(requested));
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("无法生成目标应用预览", e); });
            }
        });
    }

    private void commitTargetSelection(Set<String> requested) {
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                for (String pkg : requested) {
                    AppConfig appConfig = configStore.ensureAppConfig(state, pkg);
                    String invalid = appConfig.validate();
                    if (invalid != null) throw new Exception(pkg + "：" + invalid);
                    if (analyzeRules(appConfig.effective()).blocking) {
                        throw new Exception(pkg + "：存在无法执行的黑白名单冲突，请先在规则页面修正。");
                    }
                }
                Map<String, String> rootWrites = new LinkedHashMap<>();
                for (String pkg : requested) {
                    AppConfig appConfig = state.apps.get(pkg);
                    rootWrites.put(ConfigStore.CONFIG_DIR + "/" + pkg + ".txt", configStore.toConfig(appConfig.effective()));
                }
                configStore.commit(state, rootWrites, ConfigStore.renderTargetList(requested));
                runOnUiThread(() -> {
                    setBusy(false);
                    selectedTargets.clear();
                    selectedTargets.addAll(requested);
                    targetsLoaded = true;
                    sortAppsWithTargetsFirst();
                    renderApps();
                    toast("目标列表已保存；新应用已按默认规则生成独立配置。");
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("保存目标应用失败", e); });
            }
        });
    }

    // ---------------------------------------------------------------------
    // Per-app combined rules
    // ---------------------------------------------------------------------

    private void showRuleEditor(AppEntry app) {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                AppConfig loaded = configStore.ensureAppConfig(state, app.packageName).copy();
                runOnUiThread(() -> { setBusy(false); buildRuleEditor(app, state, loaded); });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("无法读取应用规则", e); });
            }
        });
    }

    private void buildRuleEditor(AppEntry app, ManagerState originalState, AppConfig working) {
        List<RuleEntry> originalRules = working.effective();
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(10), dp(16), dp(10));

        form.addView(text(app.label + "\n" + app.packageName, 13, TEXT, true));
        TextView note = text("黑名单和白名单可以同时存在。每条规则独立标注「黑」或「白」；白名单使用 TargetedHide 的 ! 例外规则。", 11, MUTED, false);
        note.setPadding(0, dp(6), 0, dp(9));
        form.addView(note);

        LinearLayout stats = new LinearLayout(this);
        TextView blackCount = text("黑名单 0", 12, RED, true);
        TextView whiteCount = text("白名单 0", 12, GREEN, true);
        stats.addView(blackCount, new LinearLayout.LayoutParams(0, -2, 1));
        stats.addView(whiteCount, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(stats);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView rulesScroll = new ScrollView(this);
        rulesScroll.setFillViewport(false);
        rulesScroll.setVerticalScrollBarEnabled(true);
        rulesScroll.setScrollbarFadingEnabled(false);
        rulesScroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, ruleListViewportHeight());
        scrollParams.topMargin = dp(8);
        form.addView(rulesScroll, scrollParams);
        rulesScroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        Button addRule = button("＋ 添加黑名单 / 白名单规则", true);
        LinearLayout.LayoutParams addParams = matchWrap(); addParams.topMargin = dp(8);
        form.addView(addRule, addParams);
        Button reverseWhitelist = button("＋ 反向白名单：选择范围并保留多个目录", false);
        LinearLayout.LayoutParams reverseParams = matchWrap(); reverseParams.topMargin = dp(7);
        form.addView(reverseWhitelist, reverseParams);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("统一规则管理")
                .setView(form)
                .setNegativeButton("取消", null)
                .setPositiveButton("预览变更", null)
                .create();

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            List<RuleEntry> effective = working.effective();
            int blacks = 0, whites = 0;
            rows.removeAllViews();
            if (effective.isEmpty()) {
                TextView empty = text("尚无规则。你可以同时添加黑名单和白名单。", 12, MUTED, false);
                empty.setPadding(dp(8), dp(16), dp(8), dp(16));
                rows.addView(empty);
            }
            for (RuleEntry entry : effective) {
                if (entry.isBlack()) blacks++; else whites++;
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(9), dp(8), dp(7), dp(8));
                row.setBackground(roundRect(Color.WHITE, 9, Color.rgb(229, 233, 240)));
                LinearLayout content = new LinearLayout(this);
                content.setOrientation(LinearLayout.VERTICAL);
                TextView path = text(entry.value, 11, TEXT, false);
                TextView origin = text(entry.origin, 9, MUTED, false);
                content.addView(path);
                content.addView(origin);
                row.addView(content, new LinearLayout.LayoutParams(0, -2, 1));
                TextView kind = text(entry.isBlack() ? "黑" : "白", 12,
                        entry.isBlack() ? RED : GREEN, true);
                kind.setPadding(dp(8), dp(3), dp(8), dp(3));
                kind.setBackground(roundRect(entry.isBlack() ? Color.rgb(255, 242, 242) : Color.rgb(237, 250, 242), 8,
                        entry.isBlack() ? Color.rgb(245, 212, 212) : Color.rgb(202, 235, 215)));
                row.addView(kind);
                Button remove = button("移除", false);
                remove.setMinWidth(dp(48));
                remove.setOnClickListener(v -> {
                    working.remove(entry);
                    render[0].run();
                });
                LinearLayout.LayoutParams rm = new LinearLayout.LayoutParams(dp(58), dp(36));
                rm.leftMargin = dp(6);
                row.addView(remove, rm);
                LinearLayout.LayoutParams rp = matchWrap(); rp.bottomMargin = dp(6);
                rows.addView(row, rp);
            }
            blackCount.setText("黑名单 " + blacks);
            whiteCount.setText("白名单 " + whites);
        };

        addRule.setOnClickListener(v -> showAddRuleDialog(path -> {
            RuleEntry chosen = path;
            working.addCustom(chosen);
            render[0].run();
        }));
        reverseWhitelist.setOnClickListener(v -> showReverseWhitelistWizard(working, () -> render[0].run()));
        render[0].run();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            AppConfig updated = working.copy();
            String validation = updated.validate();
            if (validation != null) { toast(validation); return; }
            List<RuleEntry> nextRules = updated.effective();
            PreviewAnalysis analysis = analyzeRules(nextRules);
            showRulePreview("应用规则变更预览 · " + app.label, originalRules, nextRules, analysis,
                    () -> { dialog.dismiss(); commitAppRule(app, originalState, updated); });
        }));
        dialog.show();
    }

    private void showAddRuleDialog(PathRuleCallback callback) {
        RadioGroup kindGroup = new RadioGroup(this);
        kindGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton black = new RadioButton(this); black.setText("黑名单"); black.setId(View.generateViewId());
        RadioButton white = new RadioButton(this); white.setText("白名单"); white.setId(View.generateViewId());
        kindGroup.addView(black); kindGroup.addView(white); kindGroup.check(black.getId());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(18), dp(8), dp(18), dp(8));
        box.addView(text("选择规则类型，再从文件浏览器选择文件或文件夹。", 12, MUTED, false));
        box.addView(kindGroup);
        new AlertDialog.Builder(this).setTitle("添加规则").setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("选择路径", (d, w) -> {
                    boolean isBlack = kindGroup.getCheckedRadioButtonId() == black.getId();
                    showPathPicker(STORAGE_ROOT, true, chosen -> {
                        if (!isSafeStoragePath(chosen)) { toast("目前只能选择内部共享存储中的具体路径。"); return; }
                        callback.onSelected(new RuleEntry(isBlack ? RuleEntry.BLACK : RuleEntry.WHITE,
                                chosen, "应用专属"));
                    });
                }).show();
    }

    private void showReverseWhitelistWizard(AppConfig working, Runnable refresh) {
        showFolderPicker(STORAGE_ROOT, base -> {
            if (!isSafeStoragePath(base) || base.equals(STORAGE_ROOT)) {
                toast("请选择内部存储根目录下的具体文件夹。"); return;
            }
            List<String> keeps = new ArrayList<>();
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(16), dp(8), dp(16), dp(8));
            box.addView(text("管理范围：" + base, 12, TEXT, true));
            box.addView(text("选择需要保留的文件或目录。范围内未选择的内容将自动生成黑名单；新增的同级内容也会被隐藏。", 11, MUTED, false));
            LinearLayout keepRows = new LinearLayout(this); keepRows.setOrientation(LinearLayout.VERTICAL);
            box.addView(keepRows);
            final Runnable[] drawKeeps = new Runnable[1];
            drawKeeps[0] = () -> {
                keepRows.removeAllViews();
                if (keeps.isEmpty()) keepRows.addView(text("尚未添加保留目录", 11, MUTED, false));
                for (String p : new ArrayList<>(keeps)) keepRows.addView(pathRow(p, () -> { keeps.remove(p); drawKeeps[0].run(); }));
            };
            Button add = button("＋ 添加保留目录", true);
            box.addView(add);
            drawKeeps[0].run();
            AlertDialog wizard = new AlertDialog.Builder(this).setTitle("反向白名单")
                    .setView(box).setNegativeButton("取消", null)
                    .setPositiveButton("生成规则", null).create();
            add.setOnClickListener(v -> showPathPicker(base, true, path -> {
                if (!isStrictChild(base, path)) { toast("保留目录必须位于管理范围内部，不能选择范围本身。"); return; }
                if (!keeps.contains(path)) keeps.add(path);
                drawKeeps[0].run();
            }));
            wizard.setOnShowListener(d -> wizard.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (keeps.isEmpty()) {
                    new AlertDialog.Builder(this).setTitle("未选择保留目录")
                            .setMessage("如果继续，整个管理范围都会被隐藏。确认继续？")
                            .setNegativeButton("返回", null)
                            .setPositiveButton("生成", (dd, ww) -> {
                                working.addCustom(new RuleEntry(RuleEntry.BLACK, base, "反向白名单"));
                                refresh.run(); wizard.dismiss();
                            }).show();
                } else {
                    working.addCustom(new RuleEntry(RuleEntry.BLACK, base, "反向白名单"));
                    for (String p : keeps) working.addCustom(new RuleEntry(RuleEntry.WHITE, p, "反向白名单"));
                    refresh.run(); wizard.dismiss();
                }
            }));
            wizard.show();
        });
    }

    private void commitAppRule(AppEntry app, ManagerState originalState, AppConfig updated) {
        if (app.system) {
            new AlertDialog.Builder(this).setTitle("配置系统应用？")
                    .setMessage("你选择的是系统应用。TargetedHide 会向目标进程注入 Hook；隐藏系统应用需要的文件可能导致应用异常。仍要继续配置「" + app.label + "」吗？")
                    .setNegativeButton("先不配置", null)
                    .setPositiveButton("继续", (d, w) -> doCommitAppRule(app, originalState, updated)).show();
        } else doCommitAppRule(app, originalState, updated);
    }

    private void doCommitAppRule(AppEntry app, ManagerState originalState, AppConfig updated) {
        if (hasBlockingRuleConflict(updated.effective())) {
            toast("规则存在无法实现的黑白名单冲突，请返回修改后再保存。");
            return;
        }
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = originalState.copy();
                state.apps.put(app.packageName, updated.copy());
                Set<String> targets = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                targets.add(app.packageName);
                Map<String, String> rootWrites = new LinkedHashMap<>();
                rootWrites.put(ConfigStore.CONFIG_DIR + "/" + app.packageName + ".txt",
                        configStore.toConfig(updated.effective()));
                configStore.commit(state, rootWrites, ConfigStore.renderTargetList(targets));
                runOnUiThread(() -> {
                    setBusy(false);
                    selectedTargets.clear(); selectedTargets.addAll(targets);
                    targetsLoaded = true;
                    sortAppsWithTargetsFirst(); renderApps();
                    toast("规则已应用。请强行停止并重新打开「" + app.label + "」使模块重新读取配置。");
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("保存规则失败", e); });
            }
        });
    }

    // ---------------------------------------------------------------------
    // Default rules, settings, backups
    // ---------------------------------------------------------------------

    private void buildSettings() {
        aboutScreenShowing = false;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL); page.setBackgroundColor(BG);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL); header.setPadding(dp(16), dp(13), dp(16), dp(13));
        Button back = button("‹ 返回", false); back.setOnClickListener(v -> buildHome());
        header.addView(back, new LinearLayout.LayoutParams(dp(82), dp(42)));
        TextView title = text("设置", 21, TEXT, true);
        title.setPadding(dp(12), 0, 0, 0); header.addView(title);
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(24)); scroll.addView(body);

        body.addView(sectionTitle("默认规则模板"));
        TextView defaultDesc = text("由 Manager 独立保存，不依赖模块 path.txt。新纳入管理的应用会复制当前模板；修改模板不会自动改变已有应用。", 12, MUTED, false);
        defaultDesc.setPadding(0, dp(5), 0, dp(10)); body.addView(defaultDesc);
        Button editDefaults = button("编辑默认规则", true);
        editDefaults.setOnClickListener(v -> showDefaultRuleEditor()); body.addView(editDefaults);

        Button syncDefaults = button("同步默认规则到已有应用", false);
        LinearLayout.LayoutParams syncP = matchWrap(); syncP.topMargin = dp(7); body.addView(syncDefaults, syncP);
        syncDefaults.setOnClickListener(v -> previewDefaultSync());
        body.addView(collapsibleHint("普通同步说明",
                "逐个检查已管理应用，只补充当前默认模板中缺少的规则。应用原有规则和专属规则都会保留；此前在单个应用中删除、但仍存在于当前默认模板的规则会重新补回。去重依据为规则类型和完整路径。若新增规则造成黑白名单冲突，会在预览中提示，不会静默覆盖。"), matchWrap());

        Button forceSyncDefaults = button("强制同步默认规则（覆盖应用自定义修改）", false);
        LinearLayout.LayoutParams forceSyncP = matchWrap(); forceSyncP.topMargin = dp(7); body.addView(forceSyncDefaults, forceSyncP);
        forceSyncDefaults.setOnClickListener(v -> confirmForceDefaultSync());
        body.addView(collapsibleHint("强制同步说明",
                "将目标应用的完整规则替换为当前默认规则模板，清除应用专属规则和单应用删除记录。操作前会逐个展示覆盖内容与最终配置；如果默认模板为空，目标应用的规则也可能被清空。建议先备份。"), matchWrap());

        // Keep About easy to discover: it now appears before the larger backup section.
        body.addView(sectionTitle("关于"));
        TextView aboutDesc = text("查看软件版本、作者信息、测试环境和适配的 TargetedHide 模块版本。", 12, MUTED, false);
        aboutDesc.setPadding(0, dp(5), 0, dp(8)); body.addView(aboutDesc);
        Button about = button("关于本软件", false);
        about.setOnClickListener(v -> buildAbout());
        body.addView(about, matchWrap());

        body.addView(sectionTitleWithInfo("备份与恢复",
                "安全说明：开启自动备份时，正式写入和恢复前会创建历史快照。关闭后不再自动生成历史备份文件，但 Manager 仍会在内存中保留本次操作的旧配置；若写入或验证失败，会尝试自动回滚。注意：若操作中途软件或设备被强制终止，关闭自动备份时没有持久化的事前快照。手动备份始终可用。"));
        LinearLayout autoBackupRow = new LinearLayout(this);
        autoBackupRow.setGravity(Gravity.CENTER_VERTICAL);
        autoBackupRow.setPadding(dp(12), dp(10), dp(8), dp(10));
        autoBackupRow.setBackground(roundRect(Color.WHITE, 10, Color.rgb(225, 230, 238)));
        LinearLayout autoBackupLabels = new LinearLayout(this);
        autoBackupLabels.setOrientation(LinearLayout.VERTICAL);
        autoBackupLabels.addView(text("自动备份", 14, TEXT, true));
        TextView autoBackupHint = text("关闭后不再自动生成历史快照；手动备份仍可用", 11, MUTED, false);
        autoBackupHint.setPadding(0, dp(3), 0, 0);
        autoBackupLabels.addView(autoBackupHint);
        TextView autoBackupState = text(configStore.isAutoBackupEnabled() ? "当前：已开启" : "当前：已关闭", 10,
                configStore.isAutoBackupEnabled() ? GREEN : MUTED, true);
        autoBackupState.setPadding(0, dp(3), 0, 0);
        autoBackupLabels.addView(autoBackupState);
        autoBackupRow.addView(autoBackupLabels, new LinearLayout.LayoutParams(0, -2, 1));
        Switch autoBackupSwitch = new Switch(this);
        autoBackupSwitch.setShowText(false);
        autoBackupSwitch.setChecked(configStore.isAutoBackupEnabled());
        autoBackupSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            configStore.setAutoBackupEnabled(isChecked);
            autoBackupState.setText(isChecked ? "当前：已开启" : "当前：已关闭");
            autoBackupState.setTextColor(isChecked ? GREEN : MUTED);
            toast(isChecked ? "自动备份已开启。" : "自动备份已关闭；手动备份和失败回滚仍可使用。疑难情况下建议先手动备份。");
        });
        autoBackupRow.addView(autoBackupSwitch, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams autoBackupParams = matchWrap();
        autoBackupParams.topMargin = dp(8);
        body.addView(autoBackupRow, autoBackupParams);

        TextView backupPath = text("备份目录：" + configStore.getBackupDirectory(), 11, MUTED, false);
        backupPath.setPadding(0, dp(4), 0, dp(8)); body.addView(backupPath);
        Button chooseBackup = button("设置备份文件路径", false);
        LinearLayout.LayoutParams chooseP = matchWrap(); chooseP.topMargin = dp(2); body.addView(chooseBackup, chooseP);
        chooseBackup.setOnClickListener(v -> showFolderPicker(STORAGE_ROOT, path -> {
            if (!isSafeStoragePath(path)) { toast("备份目录必须位于内部共享存储中。"); return; }
            try {
                configStore.setBackupDirectory(path);
                buildSettings();
                toast("备份目录已更新。");
            } catch (Exception e) { showError("设置备份目录失败", e); }
        }));
        Button makeBackup = button("立即备份", true);
        LinearLayout.LayoutParams makeP = matchWrap(); makeP.topMargin = dp(7); body.addView(makeBackup, makeP);
        makeBackup.setOnClickListener(v -> createManualBackup());
        Button restore = button("查看备份并恢复", false);
        LinearLayout.LayoutParams restoreP = matchWrap(); restoreP.topMargin = dp(7); body.addView(restore, restoreP);
        restore.setOnClickListener(v -> showBackupHistory());

        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    private void buildAbout() {
        aboutScreenShowing = true;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(13), dp(16), dp(13));
        Button back = button("‹ 设置", false);
        back.setOnClickListener(v -> buildSettings());
        header.addView(back, new LinearLayout.LayoutParams(dp(82), dp(42)));
        TextView title = text("关于", 21, TEXT, true);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title);
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(28));
        scroll.addView(body);

        LinearLayout identity = card();
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setPadding(dp(16), dp(16), dp(16), dp(16));
        identity.addView(text("TargetedHide Manager", 21, TEXT, true));
        TextView version = text("当前版本  " + getAppVersionName(), 13, MUTED, true);
        version.setPadding(0, dp(7), 0, 0);
        identity.addView(version);
        body.addView(identity, matchWrap());

        body.addView(sectionTitle("寄语"));
        LinearLayout dedication = card();
        dedication.setOrientation(LinearLayout.VERTICAL);
        dedication.setPadding(dp(16), dp(15), dp(16), dp(15));
        TextView motto = text("我写下这些代码，不只是为了做出一款顺手的工具，也想在时间流过之后，留下一点真实而温柔的回响。愿这些认真敲下的字符，成为我曾来过、曾热爱、曾努力创造过的证明。", 15, TEXT, false);
        motto.setLineSpacing(dp(5), 1.0f);
        motto.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        dedication.addView(motto);
        body.addView(dedication, matchWrap());

        body.addView(sectionTitle("作者"));
        LinearLayout authorCard = card();
        authorCard.setGravity(Gravity.CENTER_VERTICAL);
        authorCard.setPadding(dp(15), dp(12), dp(12), dp(12));
        LinearLayout authorLabels = new LinearLayout(this);
        authorLabels.setOrientation(LinearLayout.VERTICAL);
        authorLabels.addView(text("项目作者", 11, MUTED, false));
        TextView authorLink = text("bitlocker-fuck-you  ↗", 15, BLUE, true);
        authorLink.setPadding(0, dp(3), 0, 0);
        authorLink.setOnClickListener(v -> openExternalUrl("https://github.com/bitlocker-fuck-you"));
        authorLabels.addView(authorLink);
        TextView projectLink = text("项目地址：TargetedHideManager ↗", 12, BLUE, false);
        projectLink.setPadding(0, dp(5), 0, 0);
        projectLink.setOnClickListener(v -> openExternalUrl("https://github.com/bitlocker-fuck-you/TargetedHideManager"));
        authorLabels.addView(projectLink);
        authorCard.addView(authorLabels, new LinearLayout.LayoutParams(0, -2, 1));
        Button authorOpen = button("打开 GitHub", false);
        authorOpen.setOnClickListener(v -> openExternalUrl("https://github.com/bitlocker-fuck-you"));
        authorCard.addView(authorOpen);
        body.addView(authorCard, matchWrap());

        body.addView(sectionTitle("测试环境"));
        LinearLayout testCard = card();
        testCard.setOrientation(LinearLayout.VERTICAL);
        testCard.setPadding(dp(15), dp(12), dp(15), dp(12));
        testCard.addView(infoRow("Root 管理环境", "SukiSU LKM/GKI"));
        View testDivider = new View(this);
        testDivider.setBackgroundColor(Color.rgb(232, 236, 243));
        testCard.addView(testDivider, new LinearLayout.LayoutParams(-1, dp(1)));
        testCard.addView(infoRow("Root 管理环境", "Magisk 30.6"));
        body.addView(testCard, matchWrap());
        TextView testNote = text("以上为作者实际测试并确认可用的环境；其他设备、内核和 Root 方案的兼容性可能有所不同。", 11, MUTED, false);
        testNote.setPadding(dp(2), dp(6), dp(2), 0);
        body.addView(testNote);

        body.addView(sectionTitle("适配模块"));
        LinearLayout moduleCard = card();
        moduleCard.setOrientation(LinearLayout.VERTICAL);
        moduleCard.setPadding(dp(15), dp(13), dp(15), dp(13));
        moduleCard.addView(text("TargetedHide v3", 16, TEXT, true));
        TextView moduleDesc = text("本软件当前适配的执行模块版本。Manager 负责规则管理、预览与配置生成，实际隐藏功能由 TargetedHide 模块执行。", 12, MUTED, false);
        moduleDesc.setPadding(0, dp(5), 0, dp(10));
        moduleCard.addView(moduleDesc);
        Button moduleLink = button("查看 TargetedHide v3 发布页面", true);
        moduleLink.setOnClickListener(v -> openExternalUrl("https://github.com/VisionR1/TargetedHide/releases/tag/v3"));
        moduleCard.addView(moduleLink, matchWrap());
        body.addView(moduleCard, matchWrap());

        TextView footer = text("感谢每一次使用、测试与反馈。愿这个小小的工具，能为有相同需求的人带来一点便利。", 12, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(3), 1.0f);
        footer.setPadding(dp(12), dp(22), dp(12), dp(8));
        body.addView(footer, matchWrap());

        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    private LinearLayout infoRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        TextView left = text(label, 12, MUTED, false);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value, 14, TEXT, true));
        return row;
    }

    private String getAppVersionName() {
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return version == null || version.trim().isEmpty() ? "2.4.0" : version;
        } catch (Exception ignored) {
            return "2.4.0";
        }
    }

    private void openExternalUrl(String url) {
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(url)));
        } catch (Exception e) {
            toast("无法打开链接，请检查浏览器或网络设置。");
        }
    }

    private TextView sectionTitle(String value) {
        TextView title = text(value, 16, TEXT, true);
        LinearLayout.LayoutParams p = matchWrap(); p.topMargin = dp(20); title.setLayoutParams(p);
        return title;
    }

    /** Compact, initially collapsed explanation row used for sync help. */
    private View collapsibleHint(String label, String message) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);

        LinearLayout trigger = new LinearLayout(this);
        trigger.setGravity(Gravity.CENTER_VERTICAL);
        trigger.setPadding(dp(2), dp(5), dp(2), dp(5));
        TextView labelView = text(label, 11, MUTED, false);
        trigger.addView(labelView, new LinearLayout.LayoutParams(0, -2, 1));
        TextView info = makeInfoIcon();
        trigger.addView(info, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView detail = text(message, 11, MUTED, false);
        detail.setLineSpacing(dp(2), 1.0f);
        detail.setPadding(dp(10), dp(8), dp(10), dp(8));
        detail.setBackground(roundRect(Color.WHITE, 8, Color.rgb(229, 233, 240)));
        detail.setVisibility(View.GONE);
        trigger.setOnClickListener(v -> {
            boolean expand = detail.getVisibility() != View.VISIBLE;
            detail.setVisibility(expand ? View.VISIBLE : View.GONE);
            info.setText(expand ? "−" : "!");
        });
        container.addView(trigger, matchWrap());
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.bottomMargin = dp(4);
        container.addView(detail, detailParams);
        return container;
    }

    /** Section header with a compact circular exclamation icon and collapsed safety note. */
    private View sectionTitleWithInfo(String titleText, String message) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, dp(20), 0, 0);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(titleText, 16, TEXT, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView info = makeInfoIcon();
        header.addView(info, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView detail = text(message, 11, MUTED, false);
        detail.setLineSpacing(dp(2), 1.0f);
        detail.setPadding(dp(10), dp(8), dp(10), dp(8));
        detail.setBackground(roundRect(Color.WHITE, 8, Color.rgb(229, 233, 240)));
        detail.setVisibility(View.GONE);
        header.setOnClickListener(v -> {
            boolean expand = detail.getVisibility() != View.VISIBLE;
            detail.setVisibility(expand ? View.VISIBLE : View.GONE);
            info.setText(expand ? "−" : "!");
        });
        container.addView(header, matchWrap());
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(6);
        container.addView(detail, detailParams);
        return container;
    }

    private TextView makeInfoIcon() {
        TextView info = text("!", 13, BLUE, true);
        info.setGravity(Gravity.CENTER);
        info.setBackground(roundRect(Color.WHITE, 50, Color.rgb(190, 204, 226)));
        return info;
    }

    private void showDefaultRuleEditor() {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                List<RuleEntry> oldRules = copyRules(state.defaultRules);
                runOnUiThread(() -> { setBusy(false); buildDefaultRuleEditor(state, oldRules); });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("读取默认规则失败", e); });
            }
        });
    }

    private void buildDefaultRuleEditor(ManagerState originalState, List<RuleEntry> originalRules) {
        List<RuleEntry> working = copyRules(originalRules);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView note = text("默认规则由 Manager 保存为模板。它不会被写入 TargetedHide 的 path.txt。保存模板后，新应用会自动套用；已有应用需要单独执行同步。", 11, MUTED, false);
        box.addView(note);
        TextView count = text("", 12, TEXT, true); count.setPadding(0, dp(8), 0, dp(5)); box.addView(count);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView defaultRulesScroll = new ScrollView(this);
        defaultRulesScroll.setFillViewport(false);
        defaultRulesScroll.setVerticalScrollBarEnabled(true);
        defaultRulesScroll.setScrollbarFadingEnabled(false);
        defaultRulesScroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        LinearLayout.LayoutParams defaultScrollParams = new LinearLayout.LayoutParams(-1, ruleListViewportHeight());
        defaultScrollParams.topMargin = dp(6);
        box.addView(defaultRulesScroll, defaultScrollParams);
        defaultRulesScroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        Button add = button("＋ 添加默认黑名单 / 白名单", true); LinearLayout.LayoutParams ap = matchWrap(); ap.topMargin = dp(7); box.addView(add, ap);
        Button reverse = button("＋ 反向白名单：批量保留目录", false); LinearLayout.LayoutParams rp = matchWrap(); rp.topMargin = dp(7); box.addView(reverse, rp);
        Runnable render = () -> {
            rows.removeAllViews(); int b = 0, w = 0;
            if (working.isEmpty()) rows.addView(text("默认规则模板为空。", 12, MUTED, false));
            for (RuleEntry entry : new ArrayList<>(working)) {
                if (entry.isBlack()) b++; else w++;
                rows.addView(ruleDisplayRow(entry, () -> { working.remove(entry); renderDefault[0].run(); }));
            }
            count.setText("黑名单 " + b + " · 白名单 " + w);
        };
        renderDefault[0] = render;
        add.setOnClickListener(v -> showAddRuleDialog(entry -> { addUnique(working, entry); render.run(); }));
        reverse.setOnClickListener(v -> showReverseWhitelistForList(working, render));
        render.run();

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("默认规则模板").setView(box)
                .setNegativeButton("取消", null).setPositiveButton("预览并保存", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<RuleEntry> next = copyRules(working);
            AppConfig validation = new AppConfig(); validation.customRules.addAll(copyRules(next));
            String invalid = validation.validate();
            if (invalid != null) { toast(invalid); return; }
            PreviewAnalysis analysis = analyzeRules(next);
            showRulePreview("默认规则模板变更预览", originalRules, next, analysis, () -> {
                ManagerState state = originalState.copy();
                state.defaultRules.clear(); state.defaultRules.addAll(copyRules(next));
                setBusy(true);
                executor.execute(() -> {
                    try {
                        configStore.commit(state, new LinkedHashMap<>(), null);
                        runOnUiThread(() -> { setBusy(false); dialog.dismiss(); toast("默认规则模板已保存。现有应用尚未改变。"); });
                    } catch (Exception e) {
                        runOnUiThread(() -> { setBusy(false); showError("保存默认规则失败", e); });
                    }
                });
            });
        }));
        dialog.show();
    }

    @SuppressWarnings("unchecked")
    private final Runnable[] renderDefault = new Runnable[1];

    private void showReverseWhitelistForList(List<RuleEntry> target, Runnable refresh) {
        showFolderPicker(STORAGE_ROOT, base -> {
            if (!isSafeStoragePath(base) || base.equals(STORAGE_ROOT)) { toast("请选择内部存储根目录下的具体文件夹。"); return; }
            List<String> keeps = new ArrayList<>();
            LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16), dp(8), dp(16), dp(8));
            box.addView(text("管理范围：" + base, 12, TEXT, true));
            box.addView(text("只需逐个选择要保留的文件或子目录，其余内容由一条黑名单规则自动隐藏。", 11, MUTED, false));
            LinearLayout rows = new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL); box.addView(rows);
            Runnable draw = () -> {
                rows.removeAllViews();
                if (keeps.isEmpty()) rows.addView(text("尚未添加保留目录", 11, MUTED, false));
                for (String p : new ArrayList<>(keeps)) rows.addView(pathRow(p, () -> { keeps.remove(p); drawHolder[0].run(); }));
            };
            drawHolder[0] = draw;
            Button add = button("＋ 添加保留目录", true); box.addView(add);
            add.setOnClickListener(v -> showPathPicker(base, true, path -> {
                if (!isStrictChild(base, path)) { toast("保留目录必须位于管理范围内部。"); return; }
                if (!keeps.contains(path)) keeps.add(path); draw.run();
            }));
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle("反向白名单")
                    .setView(box).setNegativeButton("取消", null).setPositiveButton("生成规则", null).create();
            dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                target.add(new RuleEntry(RuleEntry.BLACK, base, "反向白名单"));
                for (String p : keeps) target.add(new RuleEntry(RuleEntry.WHITE, p, "反向白名单"));
                dedupeRules(target); refresh.run(); dialog.dismiss();
            }));
            dialog.show(); draw.run();
        });
    }

    @SuppressWarnings("unchecked")
    private final Runnable[] drawHolder = new Runnable[1];

    private void confirmForceDefaultSync() {
        new AlertDialog.Builder(this).setTitle("强制同步将覆盖应用修改")
                .setMessage("强制同步会把 target.txt 中所有已管理应用的最终规则，完整替换为当前默认规则模板。每个应用后来添加的专属规则会被清除；此前在单个应用中删除的默认规则会重新恢复。若默认模板为空，目标应用的规则也会被清空。原有普通同步仍然保留，不受影响。\n\n继续后会先逐个展示覆盖内容和最终配置，只有再次确认才会写入。建议确认自动备份已开启，或先手动备份。")
                .setNegativeButton("取消", null)
                .setPositiveButton("继续查看预览", (d, w) -> previewForceDefaultSync()).show();
    }

    private void previewForceDefaultSync() {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                Set<String> targets = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                if (targets.isEmpty()) throw new Exception("target.txt 中没有已管理应用，无法执行强制同步。");

                ManagerState updated = state.copy();
                Map<String, String> rootWrites = new LinkedHashMap<>();
                StringBuilder details = new StringBuilder();
                List<String> warnings = new ArrayList<>();
                int effectiveChangedApps = 0;
                int appsWithLocalChanges = 0;
                int overwrittenCustomRules = 0;
                int restoredSuppressedDefaults = 0;
                boolean blocking = false;

                for (String pkg : targets) {
                    AppConfig app = configStore.ensureAppConfig(updated, pkg);
                    List<RuleEntry> before = app.effective();
                    List<RuleEntry> customBefore = copyRules(app.customRules);
                    int customCount = customBefore.size();
                    List<RuleEntry> restoredDefaultRules = new ArrayList<>();
                    for (RuleEntry defaultRule : updated.defaultRules) {
                        if (app.suppressedDefaults.contains(defaultRule.key())) restoredDefaultRules.add(defaultRule.copy());
                    }
                    int restoredForApp = restoredDefaultRules.size();
                    if (customCount > 0 || !app.suppressedDefaults.isEmpty()) appsWithLocalChanges++;
                    overwrittenCustomRules += customCount;
                    restoredSuppressedDefaults += restoredForApp;

                    // Forced sync intentionally discards per-app customizations and suppressions.
                    // The resulting app config is an exact snapshot of the current Manager template.
                    app.appliedDefaults.clear();
                    app.appliedDefaults.addAll(copyRules(updated.defaultRules));
                    app.customRules.clear();
                    app.suppressedDefaults.clear();

                    List<RuleEntry> after = app.effective();
                    String invalid = app.validate();
                    if (invalid != null) throw new Exception(pkg + "：" + invalid);
                    if (!rulesEqual(before, after)) effectiveChangedApps++;

                    rootWrites.put(ConfigStore.CONFIG_DIR + "/" + pkg + ".txt", configStore.toConfig(after));
                    details.append("\n\n==============================\n")
                            .append(pkg).append("：原有 ").append(before.size())
                            .append(" 条 → 最终 ").append(after.size()).append(" 条；")
                            .append(countDelta(before, after)).append("；应用专属规则将清除 ")
                            .append(customCount).append(" 条；此前删除的默认规则将恢复 ")
                            .append(restoredForApp).append(" 条。\n");
                    if (!customBefore.isEmpty()) {
                        details.append("\n将清除的应用专属规则：\n")
                                .append(configStore.toConfig(customBefore));
                    }
                    if (!restoredDefaultRules.isEmpty()) {
                        details.append("\n将恢复的默认规则：\n")
                                .append(configStore.toConfig(restoredDefaultRules));
                    }
                    details.append("\n原有最终配置：\n")
                            .append(configStore.toConfig(before))
                            .append("\n强制同步后的最终配置：\n")
                            .append(configStore.toConfig(after));

                    PreviewAnalysis analysis = analyzeRules(after);
                    if (analysis.blocking) blocking = true;
                    for (String warning : analysis.warnings) warnings.add(pkg + "：" + warning);
                }

                final ManagerState finalState = updated;
                final Map<String, String> finalWrites = rootWrites;
                final List<String> previewWarnings = new ArrayList<>(warnings);
                final boolean hasBlocking = blocking;
                StringBuilder summary = new StringBuilder();
                summary.append("【强制模式】所有目标应用的最终规则都将被重置为当前默认规则模板。\n")
                        .append("目标应用：").append(targets.size()).append(" 个。\n")
                        .append("最终规则发生变化的应用：").append(effectiveChangedApps).append(" 个。\n")
                        .append("存在应用专属修改或删除记录的应用：").append(appsWithLocalChanges).append(" 个。\n")
                        .append("将清除应用专属规则：").append(overwrittenCustomRules).append(" 条。\n")
                        .append("将恢复此前在单应用中删除的当前默认规则：").append(restoredSuppressedDefaults).append(" 条。\n");
                if (updated.defaultRules.isEmpty()) {
                    summary.append("\n⚠ 当前默认模板为空：确认后将清空所有目标应用的规则配置。\n");
                }
                summary.append("\n请检查下面每个应用的最终配置：\n").append(details);
                final String message = summary.toString();

                runOnUiThread(() -> {
                    setBusy(false);
                    showBulkChangePreview("强制同步默认规则预览", message, previewWarnings, hasBlocking,
                            "确认强制覆盖并同步", () -> {
                                setBusy(true);
                                executor.execute(() -> {
                                    try {
                                        configStore.commit(finalState, finalWrites, null);
                                        runOnUiThread(() -> {
                                            setBusy(false);
                                            toast("已强制同步默认规则。所有目标应用现在使用当前默认模板。");
                                        });
                                    } catch (Exception e) {
                                        runOnUiThread(() -> { setBusy(false); showError("强制同步失败", e); });
                                    }
                                });
                            });
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("生成强制同步预览失败", e); });
            }
        });
    }

    private void previewDefaultSync() {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                ManagerState state = configStore.loadState();
                Set<String> targets = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                ManagerState updated = state.copy();
                Map<String, String> rootWrites = new LinkedHashMap<>();
                StringBuilder details = new StringBuilder();
                List<String> warnings = new ArrayList<>();
                if (targets.isEmpty()) throw new Exception("target.txt 中没有已管理应用，无法执行默认规则同步。");
                int changed = 0;
                int addedDefaultTotal = 0;
                int restoredSuppressedTotal = 0;
                boolean blocking = false;
                for (String pkg : targets) {
                    AppConfig app = configStore.ensureAppConfig(updated, pkg);
                    List<RuleEntry> before = app.effective();
                    SyncMergeResult merge = mergeMissingDefaults(app, updated.defaultRules);
                    List<RuleEntry> after = app.effective();
                    String invalid = app.validate();
                    if (invalid != null) throw new Exception(pkg + "：" + invalid);
                    if (!rulesEqual(before, after)) changed++;
                    addedDefaultTotal += merge.added;
                    restoredSuppressedTotal += merge.restored;
                    rootWrites.put(ConfigStore.CONFIG_DIR + "/" + pkg + ".txt", configStore.toConfig(after));
                    details.append("\n==============================\n")
                            .append(pkg).append("：原有 ").append(before.size()).append(" 条 → 最终 ")
                            .append(after.size()).append(" 条；").append(countDelta(before, after)).append("。\n")
                            .append("本次补充默认规则：").append(merge.added).append(" 条；恢复此前单独删除的默认规则：")
                            .append(merge.restored).append(" 条；保留应用专属规则：").append(app.customRules.size()).append(" 条。\n")
                            .append("最终配置：\n").append(configStore.toConfig(after));
                    PreviewAnalysis analysis = analyzeRules(after);
                    if (analysis.blocking) blocking = true;
                    for (String warning : analysis.warnings) warnings.add(pkg + "：" + warning);
                }
                final int changedCount = changed;
                final int addedDefaultCount = addedDefaultTotal;
                final int restoredDefaultCount = restoredSuppressedTotal;
                final ManagerState finalState = updated;
                final Map<String, String> finalWrites = rootWrites;
                final String message = "增量同步将检查当前 target.txt 中的 " + targets.size() + " 个应用，只补充当前默认模板中缺少的规则，不删除或覆盖现有应用规则。\n"
                        + "最终规则发生变化的应用：" + changedCount + " 个。\n"
                        + "新增默认规则：" + addedDefaultCount + " 条；恢复此前在单应用中删除的默认规则：" + restoredDefaultCount + " 条。\n"
                        + "按规则类型和完整路径去重。下面逐个展示每个应用的变更与最终配置：\n" + details;
                final List<String> previewWarnings = new ArrayList<>(warnings);
                final boolean hasBlocking = blocking;
                runOnUiThread(() -> {
                    setBusy(false);
                    showBulkChangePreview("默认规则增量同步预览", message, previewWarnings, hasBlocking,
                            "确认增量同步", () -> {
                                setBusy(true);
                                executor.execute(() -> {
                                    try {
                                        configStore.commit(finalState, finalWrites, null);
                                        runOnUiThread(() -> { setBusy(false); toast("默认规则增量同步完成。"); });
                                    } catch (Exception e) {
                                        runOnUiThread(() -> { setBusy(false); showError("同步失败", e); });
                                    }
                                });
                            });
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("生成同步预览失败", e); });
            }
        });
    }

    /**
     * Incrementally merges the current default template into one app.
     * Existing applied defaults and app-specific rules are retained. Defaults
     * previously suppressed by a per-app deletion are re-enabled when they are
     * still present in the current template. Rule identity is type + full path.
     */
    private SyncMergeResult mergeMissingDefaults(AppConfig app, List<RuleEntry> defaults) {
        Set<String> effectiveBefore = ruleKeys(app.effective());
        int added = 0;
        int restored = 0;
        for (RuleEntry defaultRule : normalizeRules(defaults)) {
            boolean wasSuppressed = app.suppressedDefaults.contains(defaultRule.key());
            boolean wasEffective = effectiveBefore.contains(defaultRule.key());

            // Keep the app's historical default snapshot and append any new template entries.
            addUnique(app.appliedDefaults, new RuleEntry(defaultRule.type, defaultRule.value, "默认规则"));
            app.suppressedDefaults.remove(defaultRule.key());

            if (!wasEffective) {
                if (wasSuppressed) restored++;
                else added++;
                effectiveBefore.add(defaultRule.key());
            }
        }
        dedupeRules(app.appliedDefaults);
        return new SyncMergeResult(added, restored);
    }

    private static class SyncMergeResult {
        final int added;
        final int restored;
        SyncMergeResult(int added, int restored) {
            this.added = added;
            this.restored = restored;
        }
    }

    private void createManualBackup() {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                String name = configStore.createFullBackup();
                runOnUiThread(() -> { setBusy(false); toast("备份完成：" + name); });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("备份失败", e); });
            }
        });
    }

    private void showBackupHistory() {
        if (!requireModule()) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                List<String> backups = configStore.listBackups();
                runOnUiThread(() -> {
                    setBusy(false);
                    if (backups.isEmpty()) {
                        new AlertDialog.Builder(this).setTitle("备份历史")
                                .setMessage("当前备份目录中没有找到 TargetedHide Manager 备份。")
                                .setPositiveButton("知道了", null).show();
                        return;
                    }
                    String[] items = backups.toArray(new String[0]);
                    new AlertDialog.Builder(this).setTitle("选择要恢复的备份")
                            .setItems(items, (d, which) -> confirmRestoreBackup(items[which])).setNegativeButton("取消", null).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("读取备份列表失败", e); });
            }
        });
    }

    private void confirmRestoreBackup(String name) {
        String safetyMessage = configStore.isAutoBackupEnabled()
                ? "恢复前会自动备份当前状态。"
                : "已关闭自动备份；恢复过程中仍会在内存中保留当前状态，发生失败时尝试回滚，但不会新增历史备份文件。若恢复途中软件或设备被强制终止，则没有持久化的事前快照。";
        new AlertDialog.Builder(this).setTitle("恢复备份？")
                .setMessage("将使用「" + name + "」恢复 target.txt、应用规则文件和 Manager 内部默认规则。" + safetyMessage)
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复", (d, w) -> {
                    setBusy(true);
                    executor.execute(() -> {
                        try {
                            configStore.restoreBackup(name);
                            Set<String> targets = ConfigStore.parseTargetList(configStore.readText("target.txt"));
                            runOnUiThread(() -> {
                                setBusy(false); selectedTargets.clear(); selectedTargets.addAll(targets);
                                targetsLoaded = true;
                                sortAppsWithTargetsFirst(); buildHome(); refreshState();
                                toast("备份已恢复。");
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> { setBusy(false); showError("恢复备份失败", e); });
                        }
                    });
                }).show();
    }

    // ---------------------------------------------------------------------
    // Preview and conflict analysis
    // ---------------------------------------------------------------------

    private void showRulePreview(String title, List<RuleEntry> before, List<RuleEntry> after,
                                 PreviewAnalysis analysis, Runnable confirm) {
        List<RuleEntry> oldList = normalizeRules(before);
        List<RuleEntry> newList = normalizeRules(after);
        Set<String> oldKeys = ruleKeys(oldList);
        Set<String> newKeys = ruleKeys(newList);
        List<RuleEntry> added = new ArrayList<>();
        List<RuleEntry> removed = new ArrayList<>();
        for (RuleEntry r : newList) if (!oldKeys.contains(r.key())) added.add(r);
        for (RuleEntry r : oldList) if (!newKeys.contains(r.key())) removed.add(r);

        LinearLayout view = new LinearLayout(this); view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(17), dp(8), dp(17), dp(10));
        view.addView(text("新增 " + added.size() + " 条 · 删除 " + removed.size() + " 条 · 最终 " + newList.size() + " 条", 13, TEXT, true));
        if (!added.isEmpty()) {
            view.addView(text("\n新增规则", 12, GREEN, true));
            view.addView(text(renderRuleLines(added), 10, TEXT, false));
        }
        if (!removed.isEmpty()) {
            view.addView(text("\n删除规则", 12, RED, true));
            view.addView(text(renderRuleLines(removed), 10, TEXT, false));
        }
        if (!analysis.warnings.isEmpty()) {
            view.addView(text("\n冲突检查", 12, RED, true));
            view.addView(text(joinLines(analysis.warnings), 11, RED, false));
        } else {
            view.addView(text("\n冲突检查：未发现黑白名单优先级冲突。", 11, GREEN, true));
        }
        view.addView(text("\n最终生成的 TargetedHide 配置", 12, TEXT, true));
        TextView finalConfig = text(configPreview(newList), 10, TEXT, false);
        finalConfig.setPadding(dp(10), dp(9), dp(10), dp(9));
        finalConfig.setBackground(roundRect(Color.rgb(245, 247, 251), 8, Color.rgb(230, 234, 241)));
        view.addView(finalConfig);
        view.addView(text("\n权限解释", 12, TEXT, true));
        view.addView(text(permissionExplanation(newList), 10, MUTED, false));
        ScrollView scroll = new ScrollView(this); scroll.addView(view);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(scroll)
                .setNegativeButton("返回修改", null)
                .setPositiveButton(analysis.blocking ? "存在冲突，不能应用" : "确认应用", null).create();
        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setEnabled(!analysis.blocking);
            positive.setOnClickListener(v -> { dialog.dismiss(); confirm.run(); });
        });
        dialog.show();
    }

    private void showBulkChangePreview(String title, String detail, List<String> warnings,
                                       boolean blocking, String confirmLabel, Runnable confirm) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(10));
        content.addView(text(detail, 11, TEXT, false));
        if (warnings != null && !warnings.isEmpty()) {
            TextView label = text("\n冲突检查", 12, RED, true);
            content.addView(label);
            content.addView(text(joinLines(warnings), 10, RED, false));
        } else {
            content.addView(text("\n冲突检查：未发现黑白名单优先级冲突。", 11, GREEN, true));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(scroll)
                .setNegativeButton("取消", null).setPositiveButton(blocking ? "存在冲突，不能应用" : confirmLabel, null).create();
        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setEnabled(!blocking);
            positive.setOnClickListener(v -> { dialog.dismiss(); confirm.run(); });
        });
        dialog.show();
    }


    private PreviewAnalysis analyzeRules(List<RuleEntry> input) {
        PreviewAnalysis result = new PreviewAnalysis();
        List<RuleEntry> rules = normalizeRules(input);
        for (RuleEntry r : rules) {
            if (!r.isPathRule()) continue;
            if (r.isWhite()) {
                boolean hasParentBlack = false;
                for (RuleEntry other : rules) {
                    if (other.isBlack() && other.isPathRule() && isStrictChild(other.value, r.value)) {
                        // A black ancestor is required to make an exception meaningful.
                        hasParentBlack = true;
                    }
                }
                if (!hasParentBlack) result.warnings.add("白名单没有位于任何黑名单目录内部，作为 ! 例外规则可能不会产生实际放行作用：" + r.value);
            }
        }
        for (RuleEntry black : rules) {
            if (!black.isBlack() || !black.isPathRule()) continue;
            for (RuleEntry white : rules) {
                if (!white.isWhite() || !white.isPathRule()) continue;
                if (black.value.equals(white.value) || isStrictChild(white.value, black.value)) {
                    // A white exception covers the black rule, so that black entry cannot take effect.
                    result.blocking = true;
                    result.warnings.add("无效黑名单：" + black.value + " 位于白名单放行范围 " + white.value + " 内；TargetedHide 的 ! 规则优先级更高，这条黑名单无法生效。请移除或调整黑名单路径。");
                }
            }
        }
        return result;
    }

    private boolean hasBlockingRuleConflict(List<RuleEntry> rules) { return analyzeRules(rules).blocking; }

    private String permissionExplanation(List<RuleEntry> rules) {
        StringBuilder out = new StringBuilder();
        for (RuleEntry r : normalizeRules(rules)) {
            if (r.isBlack()) out.append("隐藏：").append(r.value).append("（包括其内部内容，除非被 ! 例外放行）\n");
            else out.append("放行：").append(r.value).append("（该路径及其子内容不受黑名单隐藏）\n");
        }
        if (out.length() == 0) out.append("没有配置规则；TargetedHide 不会隐藏额外文件或目录。\n");
        return out.toString();
    }

    private String configPreview(List<RuleEntry> rules) {
        StringBuilder out = new StringBuilder("# Generated by TargetedHide Manager 2.4.0\n");
        for (RuleEntry r : normalizeRules(rules)) out.append(r.isWhite() ? "!" : "").append(r.value).append('\n');
        return out.toString();
    }

    private String renderRuleLines(List<RuleEntry> rules) {
        StringBuilder out = new StringBuilder();
        for (RuleEntry r : rules) out.append(r.isBlack() ? "[黑] " : "[白] ").append(r.value).append('\n');
        return out.toString();
    }

    private String countDelta(List<RuleEntry> before, List<RuleEntry> after) {
        Set<String> a = ruleKeys(before), b = ruleKeys(after); int add = 0, remove = 0;
        for (String s : b) if (!a.contains(s)) add++;
        for (String s : a) if (!b.contains(s)) remove++;
        return "新增 " + add + " / 删除 " + remove;
    }

    private boolean rulesEqual(List<RuleEntry> a, List<RuleEntry> b) { return ruleKeys(a).equals(ruleKeys(b)); }

    // ---------------------------------------------------------------------
    // Root file picker and common widgets
    // ---------------------------------------------------------------------

    private View pathRow(String path, Runnable remove) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(4), dp(5));
        row.setBackground(roundRect(Color.rgb(245, 247, 251), 8, Color.rgb(230, 234, 241)));
        TextView label = text(path, 11, TEXT, false);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        Button delete = button("移除", false); delete.setMinWidth(dp(48)); delete.setOnClickListener(v -> remove.run());
        row.addView(delete);
        LinearLayout.LayoutParams p = matchWrap(); p.topMargin = dp(5);
        LinearLayout wrapper = new LinearLayout(this); wrapper.addView(row, p); return wrapper;
    }

    private View ruleDisplayRow(RuleEntry entry, Runnable remove) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(6), dp(5), dp(6));
        TextView path = text(entry.value, 11, TEXT, false);
        row.addView(path, new LinearLayout.LayoutParams(0, -2, 1));
        TextView kind = text(entry.isBlack() ? "黑" : "白", 12, entry.isBlack() ? RED : GREEN, true);
        row.addView(kind);
        Button del = button("移除", false); del.setMinWidth(dp(48)); del.setOnClickListener(v -> remove.run());
        row.addView(del);
        LinearLayout.LayoutParams p = matchWrap(); p.bottomMargin = dp(5); row.setBackground(roundRect(Color.WHITE, 8, Color.rgb(229, 233, 240)));
        LinearLayout wrapper = new LinearLayout(this); wrapper.addView(row, p); return wrapper;
    }

    private interface PathCallback { void onSelected(String path); }
    private interface PathRuleCallback { void onSelected(RuleEntry rule); }

    private void showPathPicker(String startPath, boolean allowDirectory, PathCallback callback) {
        showPathPicker(startPath, allowDirectory, true, callback);
    }

    private void showFolderPicker(String startPath, PathCallback callback) {
        showPathPicker(startPath, true, false, callback);
    }

    private void showPathPicker(String startPath, boolean allowDirectory, boolean allowFileSelection, PathCallback callback) {
        final String[] current = {startPath};
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        String pickerHint = allowFileSelection ? "点文件夹进入；长按文件夹可选中；点文件可直接选择。\n" : "点文件夹进入；长按文件夹或选择当前文件夹。\n";
        TextView location = text(pickerHint + current[0], 11, MUTED, false);
        location.setPadding(0, 0, 0, dp(8)); box.addView(location);
        LinearLayout controls = new LinearLayout(this); controls.setOrientation(LinearLayout.HORIZONTAL);
        Button parent = button("上一级", false); Button chooseCurrent = button("选择当前文件夹", true);
        controls.addView(parent, new LinearLayout.LayoutParams(0, dp(42), 1)); addSpace(controls, 8);
        controls.addView(chooseCurrent, new LinearLayout.LayoutParams(0, dp(42), 1)); box.addView(controls);
        ListView list = new ListView(this); LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(-1, dp(360));
        listParams.topMargin = dp(8); box.addView(list, listParams);
        AlertDialog picker = new AlertDialog.Builder(this).setTitle("选择文件或文件夹").setView(box).setNegativeButton("取消", null).create();
        Runnable reload = new Runnable() {
            @Override public void run() {
                location.setText(pickerHint + current[0]);
                parent.setEnabled(!current[0].equals(STORAGE_ROOT));
                parent.setOnClickListener(v -> {
                    if (current[0].equals(STORAGE_ROOT)) return;
                    int slash = current[0].lastIndexOf('/');
                    String p = slash <= STORAGE_ROOT.length() ? STORAGE_ROOT : current[0].substring(0, slash);
                    current[0] = p.startsWith(STORAGE_ROOT) ? p : STORAGE_ROOT; run();
                });
                chooseCurrent.setVisibility(allowDirectory ? View.VISIBLE : View.GONE);
                chooseCurrent.setOnClickListener(v -> { String chosen = current[0]; picker.dismiss(); callback.onSelected(chosen); });
                executor.execute(() -> {
                    List<RootShell.Entry> entries = rootShell.list(current[0]);
                    runOnUiThread(() -> {
                        if (!picker.isShowing()) return;
                        if (entries == null) { toast("无法读取该目录，请检查 Root 授权。"); return; }
                        list.setAdapter(new PathAdapter(entries));
                        list.setOnItemClickListener((parentView, view, position, id) -> {
                            RootShell.Entry entry = entries.get(position);
                            if (entry.directory) { current[0] = current[0] + "/" + entry.name; run(); }
                            else if (allowFileSelection) {
                                String chosen = current[0] + "/" + entry.name;
                                picker.dismiss(); callback.onSelected(chosen);
                            } else {
                                toast("此操作需要选择文件夹，不能选择普通文件。");
                            }
                        });
                        list.setOnItemLongClickListener((parentView, view, position, id) -> {
                            RootShell.Entry entry = entries.get(position);
                            if (entry.directory && allowDirectory) {
                                String chosen = current[0] + "/" + entry.name; picker.dismiss(); callback.onSelected(chosen); return true;
                            }
                            return false;
                        });
                    });
                });
            }
        };
        picker.setOnShowListener(d -> reload.run()); picker.show();
    }

    private class PathAdapter extends BaseAdapter {
        private final List<RootShell.Entry> entries;
        PathAdapter(List<RootShell.Entry> items) { entries = items; }
        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int position) { return entries.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position, View convertView, ViewGroup parent) {
            RootShell.Entry entry = entries.get(position);
            LinearLayout row = new LinearLayout(MainActivity.this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(8), dp(10), dp(8), dp(10));
            TextView mark = text(entry.directory ? "▰" : "▱", 19, entry.directory ? BLUE : MUTED, true);
            mark.setPadding(0, 0, dp(12), 0);
            TextView name = text(entry.name, 14, TEXT, false); row.addView(mark); row.addView(name); return row;
        }
    }

    // ---------------------------------------------------------------------
    // Utility helpers
    // ---------------------------------------------------------------------

    private boolean requireModule() {
        if (!rootReady || !moduleReady) { toast("请先确认 Root 和 TargetedHide 模块状态正常。"); return false; }
        return true;
    }

    private void setBusy(boolean value) {
        busy = value;
        runOnUiThread(() -> {
            if (moduleStatus != null) moduleStatus.setText(value ? "正在处理配置，请不要强行关闭应用…" : statusMessage);
        });
    }

    private void showError(String title, Exception e) {
        new AlertDialog.Builder(this).setTitle(title)
                .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                .setPositiveButton("知道了", null).show();
    }

    private boolean isSafeStoragePath(String path) {
        return path != null && path.startsWith(STORAGE_ROOT + "/") &&
                !path.contains("/../") && !path.endsWith("/..") && !path.contains("//");
    }

    private boolean isStrictChild(String base, String path) {
        return base != null && path != null && path.startsWith(base.endsWith("/") ? base : base + "/") && !path.equals(base);
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private int ruleListViewportHeight() {
        float density = getResources().getDisplayMetrics().density;
        int screenHeightDp = (int) (getResources().getDisplayMetrics().heightPixels / density);
        int availableDp = screenHeightDp - 380;
        int listHeightDp = Math.max(130, Math.min(360, availableDp));
        return dp(listHeightDp);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this); button.setText(label); button.setTextSize(12); button.setAllCaps(false);
        button.setTextColor(primary ? Color.WHITE : TEXT);
        button.setBackground(roundRect(primary ? BLUE : Color.WHITE, 10,
                primary ? BLUE : Color.rgb(222, 228, 237)));
        return button;
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this); layout.setBackground(roundRect(Color.WHITE, 13, Color.rgb(231, 235, 242))); return layout;
    }

    private GradientDrawable roundRect(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); d.setStroke(dp(1), stroke); return d;
    }

    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private void addSpace(LinearLayout parent, int widthDp) {
        View gap = new View(this); parent.addView(gap, new LinearLayout.LayoutParams(dp(widthDp), 1));
    }

    private static String joinLines(Iterable<String> values) {
        StringBuilder out = new StringBuilder();
        for (String s : values) out.append("• ").append(s).append('\n');
        return out.toString();
    }

    private static List<RuleEntry> copyRules(List<RuleEntry> source) {
        List<RuleEntry> out = new ArrayList<>(); for (RuleEntry r : source) out.add(r.copy()); return out;
    }

    private static List<RuleEntry> normalizeRules(List<RuleEntry> source) {
        LinkedHashMap<String, RuleEntry> unique = new LinkedHashMap<>();
        for (RuleEntry r : source) if (r != null && r.value != null && !r.value.trim().isEmpty()) unique.put(r.key(), r);
        return new ArrayList<>(unique.values());
    }

    private static void dedupeRules(List<RuleEntry> rules) {
        List<RuleEntry> normalized = normalizeRules(rules); rules.clear(); rules.addAll(normalized);
    }

    private static void addUnique(List<RuleEntry> rules, RuleEntry entry) {
        for (RuleEntry r : rules) if (r.key().equals(entry.key())) return;
        rules.add(entry);
    }

    private static Set<String> ruleKeys(List<RuleEntry> rules) {
        Set<String> keys = new LinkedHashSet<>(); for (RuleEntry r : normalizeRules(rules)) keys.add(r.key()); return keys;
    }

    private static class PreviewAnalysis {
        final List<String> warnings = new ArrayList<>();
        boolean blocking;
    }

    private static class AppEntry {
        final String label; final String packageName; final Drawable icon; final boolean system;
        AppEntry(String label, String packageName, Drawable icon, boolean system) {
            this.label = label; this.packageName = packageName; this.icon = icon; this.system = system;
        }
    }

    private static class RuleEntry {
        static final String BLACK = "BLACK";
        static final String WHITE = "WHITE";
        final String type; final String value; final String origin;
        RuleEntry(String type, String value, String origin) {
            this.type = type;
            String normalized = value == null ? "" : value.trim();
            while (normalized.length() > 1 && normalized.startsWith("/") && normalized.endsWith("/")) {
                normalized = normalized.substring(0, normalized.length() - 1);
            }
            this.value = normalized;
            this.origin = origin == null ? "应用专属" : origin;
        }
        boolean isBlack() { return BLACK.equals(type); }
        boolean isWhite() { return WHITE.equals(type); }
        boolean isPathRule() { return value.startsWith("/"); }
        String key() { return type + "\n" + value; }
        RuleEntry copy() { return new RuleEntry(type, value, origin); }
    }

    private static class AppConfig {
        final List<RuleEntry> appliedDefaults = new ArrayList<>();
        final List<RuleEntry> customRules = new ArrayList<>();
        final Set<String> suppressedDefaults = new LinkedHashSet<>();

        AppConfig copy() {
            AppConfig c = new AppConfig(); c.appliedDefaults.addAll(copyRules(appliedDefaults));
            c.customRules.addAll(copyRules(customRules)); c.suppressedDefaults.addAll(suppressedDefaults); return c;
        }

        List<RuleEntry> effective() {
            LinkedHashMap<String, RuleEntry> merged = new LinkedHashMap<>();
            for (RuleEntry r : appliedDefaults) {
                if (!suppressedDefaults.contains(r.key())) merged.put(r.key(), new RuleEntry(r.type, r.value, "默认规则"));
            }
            for (RuleEntry r : customRules) merged.put(r.key(), new RuleEntry(r.type, r.value, "应用专属"));
            return new ArrayList<>(merged.values());
        }

        void addCustom(RuleEntry entry) {
            suppressedDefaults.remove(entry.key());
            for (RuleEntry r : customRules) if (r.key().equals(entry.key())) return;
            for (RuleEntry r : appliedDefaults) if (r.key().equals(entry.key())) return;
            customRules.add(entry.copy());
        }

        void remove(RuleEntry entry) {
            boolean fromDefault = false;
            for (RuleEntry r : appliedDefaults) if (r.key().equals(entry.key())) fromDefault = true;
            if (fromDefault) suppressedDefaults.add(entry.key());
            customRules.removeIf(r -> r.key().equals(entry.key()));
        }

        String validate() {
            for (RuleEntry r : effective()) {
                if (r.isPathRule()) {
                    // Preserve imported absolute paths outside shared storage. The current
                    // visual picker adds only /storage/emulated/0 paths, but legacy rules
                    // may legitimately refer to Android/system paths and must not be dropped.
                    if (r.value.contains("/../") || r.value.endsWith("/..") || r.value.contains("\n")) {
                        return "规则包含不安全的路径格式：" + r.value;
                    }
                } else if (r.value.contains("/") || r.value.contains("\n") || r.value.contains(" ")) {
                    return "规则包含不支持的包名格式：" + r.value;
                }
            }
            return null;
        }
    }

    private static class ManagerState {
        final List<RuleEntry> defaultRules = new ArrayList<>();
        final Map<String, AppConfig> apps = new LinkedHashMap<>();
        ManagerState copy() {
            ManagerState s = new ManagerState(); s.defaultRules.addAll(copyRules(defaultRules));
            for (Map.Entry<String, AppConfig> e : apps.entrySet()) s.apps.put(e.getKey(), e.getValue().copy());
            return s;
        }
    }

    // ---------------------------------------------------------------------
    // Root shell and configuration store
    // ---------------------------------------------------------------------

    private static class RootShell {
        static class Result { final int exitCode; final String output; Result(int c, String o) { exitCode = c; output = o; } }
        static class Entry { final String name; final boolean directory; Entry(String n, boolean d) { name = n; directory = d; } }

        Result run(String command) {
            try {
                Process process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                try (InputStream input = process.getInputStream()) {
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = input.read(buffer)) >= 0) output.write(buffer, 0, n);
                }
                int exit = process.waitFor();
                return new Result(exit, output.toString(StandardCharsets.UTF_8.name()));
            } catch (Exception e) { return new Result(127, e.toString()); }
        }

        List<Entry> list(String path) {
            Result result = run("cd " + quote(path) + " 2>/dev/null && ls -1Ap 2>/dev/null");
            if (result.exitCode != 0) return null;
            List<Entry> entries = new ArrayList<>();
            String[] lines = result.output.split("\\r?\\n");
            for (String line : lines) {
                if (line == null || line.isEmpty() || line.equals("./") || line.equals("../")) continue;
                boolean directory = line.endsWith("/");
                String name = directory ? line.substring(0, line.length() - 1) : line;
                if (name.equals(".") || name.equals("..") || name.isEmpty()) continue;
                entries.add(new Entry(name, directory));
            }
            entries.sort((a, b) -> {
                if (a.directory != b.directory) return a.directory ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            });
            return entries;
        }

        String readText(String path) throws Exception {
            Result r = run("[ -f " + quote(path) + " ] && cat " + quote(path));
            if (r.exitCode != 0) return "";
            return r.output;
        }

        boolean fileExists(String path) { return run("[ -f " + quote(path) + " ]").exitCode == 0; }

        byte[] readBytesIfExists(String path) throws Exception {
            Result r = run("if [ -f " + quote(path) + " ]; then cat " + quote(path) + "; else exit 3; fi");
            if (r.exitCode == 3) return null;
            if (r.exitCode != 0) throw new Exception(r.output.isEmpty() ? "读取 Root 文件失败：" + path : r.output);
            return r.output.getBytes(StandardCharsets.UTF_8);
        }

        void writeBytes(String path, byte[] data) throws Exception {
            if (data == null) {
                Result del = run("rm -f " + quote(path));
                if (del.exitCode != 0) throw new Exception(del.output);
                return;
            }
            String encoded = android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP);
            String temp = path + ".thm-tmp";
            String command = "mkdir -p " + quote(new File(path).getParent()) +
                    " && printf '%s' " + quote(encoded) + " | base64 -d > " + quote(temp) +
                    " && chmod 0644 " + quote(temp) + " && mv " + quote(temp) + " " + quote(path);
            Result r = run(command);
            if (r.exitCode != 0) throw new Exception(r.output.isEmpty() ? "写入失败：" + path : r.output);
        }

        static String quote(String value) { return "'" + value.replace("'", "'\\''") + "'"; }
    }

    private static class ConfigStore {
        static final String MODULE_DIR = "/data/adb/modules/targetedhide";
        static final String CONFIG_DIR = MODULE_DIR + "/config";
        private static final String MANAGER_STATE_PATH = "@manager-state";
        private final File stateFile;
        private final RootShell shell;
        private final SharedPreferences preferences;
        private ManagerState cachedState;

        ConfigStore(MainActivity activity, RootShell rootShell) {
            stateFile = new File(activity.getFilesDir(), "manager-state.properties");
            preferences = activity.getPreferences(android.content.Context.MODE_PRIVATE);
            shell = rootShell;
        }

        String getBackupDirectory() {
            return preferences.getString("backup_directory", STORAGE_ROOT + "/TargetedHideManager/backups");
        }

        boolean isAutoBackupEnabled() {
            // Preserve the 2.0 behavior for existing installations; users can opt out in Settings.
            return preferences.getBoolean("auto_backup_enabled", true);
        }

        void setAutoBackupEnabled(boolean enabled) {
            preferences.edit().putBoolean("auto_backup_enabled", enabled).apply();
        }

        void setBackupDirectory(String path) throws Exception {
            if (path == null || !path.startsWith(STORAGE_ROOT + "/") || path.contains("..")) {
                throw new Exception("备份目录必须是内部共享存储下的具体目录。");
            }
            RootShell.Result result = shell.run("mkdir -p " + RootShell.quote(path) + " && test -d " + RootShell.quote(path));
            if (result.exitCode != 0) throw new Exception("无法创建或访问备份目录：" + result.output);
            preferences.edit().putString("backup_directory", path).apply();
        }

        String readText(String name) throws Exception { return shell.readText(CONFIG_DIR + "/" + name); }

        ManagerState loadState() throws Exception {
            if (cachedState != null) return cachedState;
            if (stateFile.isFile()) {
                cachedState = parseState(readLocalState());
                return cachedState;
            }
            // One-time migration: copy legacy path.txt into Manager-owned defaults.
            // The source file is never edited or used as the new template store.
            ManagerState state = new ManagerState();
            String legacyGlobal = shell.readText(CONFIG_DIR + "/path.txt");
            state.defaultRules.addAll(parseConfigRules(legacyGlobal, "默认规则（从旧 path.txt 导入）"));
            List<RootShell.Entry> files = shell.list(CONFIG_DIR);
            Set<String> packagesWithFiles = new LinkedHashSet<>();
            if (files != null) {
                for (RootShell.Entry file : files) {
                    if (file.directory || !file.name.endsWith(".txt") || file.name.equals("target.txt") || file.name.equals("path.txt")) continue;
                    String pkg = file.name.substring(0, file.name.length() - 4);
                    if (pkg.isEmpty()) continue;
                    String raw = shell.readText(CONFIG_DIR + "/" + file.name);
                    AppConfig app = new AppConfig();
                    app.customRules.addAll(parseConfigRules(raw, "应用专属（旧配置）"));
                    state.apps.put(pkg, app);
                    packagesWithFiles.add(pkg);
                }
            }
            Set<String> existingTargets = parseTargetList(shell.readText(CONFIG_DIR + "/target.txt"));
            Map<String, String> materializedApps = new LinkedHashMap<>();
            for (String pkg : existingTargets) {
                if (!packagesWithFiles.contains(pkg)) {
                    if (!isSafeTargetName(pkg)) continue;
                    AppConfig app = new AppConfig();
                    app.appliedDefaults.addAll(copyRules(state.defaultRules));
                    state.apps.put(pkg, app);
                    // A per-app file completely replaces path.txt in TargetedHide.
                    // Materialize the legacy effective rules so existing targets stop
                    // depending on the shared file after this one-time migration.
                    materializedApps.put(CONFIG_DIR + "/" + pkg + ".txt", toConfig(app.effective()));
                }
            }
            if (materializedApps.isEmpty()) {
                persistLocalState(state);
                cachedState = state;
            } else {
                commit(state, materializedApps, null);
            }
            return cachedState;
        }

        AppConfig ensureAppConfig(ManagerState state, String packageName) throws Exception {
            if (!isSafeTargetName(packageName)) throw new Exception("应用标识格式不安全，拒绝生成 per-app 文件：" + packageName);
            AppConfig app = state.apps.get(packageName);
            if (app != null) return app;
            app = new AppConfig();
            String ownPath = CONFIG_DIR + "/" + packageName + ".txt";
            if (shell.fileExists(ownPath)) {
                app.customRules.addAll(parseConfigRules(shell.readText(ownPath), "应用专属（导入）"));
            } else {
                app.appliedDefaults.addAll(copyRules(state.defaultRules));
            }
            state.apps.put(packageName, app);
            return app;
        }

        static Set<String> parseTargetList(String text) {
            Set<String> out = new LinkedHashSet<>();
            for (String line : text.split("\\r?\\n")) {
                String value = line.trim(); if (value.isEmpty() || value.startsWith("#")) continue; out.add(value);
            }
            return out;
        }

        static String renderTargetList(Set<String> targets) throws Exception {
            StringBuilder out = new StringBuilder("# Managed by TargetedHide Manager 2.4.0\n");
            List<String> sorted = new ArrayList<>(targets); Collections.sort(sorted);
            for (String pkg : sorted) {
                if (!isSafeTargetName(pkg)) throw new Exception("target.txt 中包含不安全的应用标识，已中止写入：" + pkg);
                out.append(pkg).append('\n');
            }
            return out.toString();
        }

        private static boolean isSafeTargetName(String value) {
            return value != null && value.matches("[A-Za-z0-9_][A-Za-z0-9_.:$-]*");
        }

        String toConfig(List<RuleEntry> rules) {
            StringBuilder out = new StringBuilder("# Generated by TargetedHide Manager 2.4.0. Do not edit while Manager is managing this app.\n");
            for (RuleEntry r : normalizeRules(rules)) out.append(r.isWhite() ? "!" : "").append(r.value).append('\n');
            return out.toString();
        }

        private List<RuleEntry> parseConfigRules(String raw, String origin) {
            List<RuleEntry> rules = new ArrayList<>();
            for (String line : raw.split("\\r?\\n")) {
                String value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) continue;
                boolean white = value.startsWith("!");
                String content = white ? value.substring(1).trim() : value;
                if (!content.isEmpty()) addUnique(rules, new RuleEntry(white ? RuleEntry.WHITE : RuleEntry.BLACK, content, origin));
            }
            return rules;
        }

        void commit(ManagerState state, Map<String, String> rootFiles, String targetList) throws Exception {
            Map<String, byte[]> writes = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : rootFiles.entrySet()) {
                String path = entry.getKey();
                File target = new File(path);
                if (!CONFIG_DIR.equals(target.getParent()) || !target.getName().endsWith(".txt")) {
                    throw new Exception("拒绝写入 TargetedHide 配置目录以外的路径：" + path);
                }
                writes.put(path, entry.getValue().getBytes(StandardCharsets.UTF_8));
            }
            if (targetList != null) writes.put(CONFIG_DIR + "/target.txt", targetList.getBytes(StandardCharsets.UTF_8));

            Map<String, byte[]> previous = new LinkedHashMap<>();
            for (String path : writes.keySet()) previous.put(path, shell.readBytesIfExists(path));
            byte[] previousState = stateFile.isFile() ? readLocalStateBytes() : null;
            // Persistent history snapshots are optional. The in-memory copies above are
            // always retained and are still used for rollback if any write/verification fails.
            if (isAutoBackupEnabled()) createBackup(previous, previousState);
            try {
                for (Map.Entry<String, byte[]> entry : writes.entrySet()) {
                    shell.writeBytes(entry.getKey(), entry.getValue());
                    byte[] verify = shell.readBytesIfExists(entry.getKey());
                    if (!Arrays.equals(entry.getValue(), verify)) throw new Exception("写入后校验不一致：" + entry.getKey());
                }
                persistLocalState(state);
                cachedState = state;
                if (!Arrays.equals(serializeState(state), readLocalStateBytes())) throw new Exception("Manager 内部规则数据库写入后校验不一致。");
            } catch (Exception e) {
                StringBuilder rollbackErrors = new StringBuilder();
                for (Map.Entry<String, byte[]> entry : previous.entrySet()) {
                    try { shell.writeBytes(entry.getKey(), entry.getValue()); }
                    catch (Exception rollback) { rollbackErrors.append("\n").append(entry.getKey()).append("：").append(rollback.getMessage()); }
                }
                try { writeLocalStateBytes(previousState); cachedState = previousState == null ? null : parseState(previousState); }
                catch (Exception rollback) { rollbackErrors.append("\nManager 内部数据库：").append(rollback.getMessage()); }
                throw new Exception(e.getMessage() + (rollbackErrors.length() == 0 ? "；已自动回滚写入前配置。" : "；自动回滚存在错误：" + rollbackErrors), e);
            }
        }

        private void createBackup(Map<String, byte[]> rootFiles, byte[] localState) throws Exception {
            createBackup(rootFiles, localState, false);
        }

        private void createBackup(Map<String, byte[]> rootFiles, byte[] localState, boolean fullSnapshot) throws Exception {
            Properties props = new Properties();
            props.setProperty("format", "THM-BACKUP-2");
            props.setProperty("full", String.valueOf(fullSnapshot));
            props.setProperty("created", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
            int count = rootFiles.size() + 1;
            props.setProperty("count", String.valueOf(count));
            int index = 0;
            for (Map.Entry<String, byte[]> entry : rootFiles.entrySet()) {
                props.setProperty("path." + index, entry.getKey());
                props.setProperty("exists." + index, entry.getValue() == null ? "false" : "true");
                if (entry.getValue() != null) props.setProperty("data." + index,
                        android.util.Base64.encodeToString(entry.getValue(), android.util.Base64.NO_WRAP));
                index++;
            }
            props.setProperty("path." + index, MANAGER_STATE_PATH);
            props.setProperty("exists." + index, localState == null ? "false" : "true");
            if (localState != null) props.setProperty("data." + index,
                    android.util.Base64.encodeToString(localState, android.util.Base64.NO_WRAP));
            byte[] serialized = propertiesBytes(props);
            String filename = "TargetedHideManager-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(new Date()) + ".properties";
            String path = getBackupDirectory() + "/" + filename;
            shell.writeBytes(path, serialized);
            byte[] verify = shell.readBytesIfExists(path);
            if (!Arrays.equals(serialized, verify)) throw new Exception("备份文件写入后校验失败：" + path);
        }

        String createFullBackup() throws Exception {
            Map<String, byte[]> files = new LinkedHashMap<>();
            List<RootShell.Entry> entries = shell.list(CONFIG_DIR);
            if (entries != null) {
                for (RootShell.Entry e : entries) {
                    if (!e.directory && e.name.endsWith(".txt")) {
                        String path = CONFIG_DIR + "/" + e.name;
                        files.put(path, shell.readBytesIfExists(path));
                    }
                }
            }
            if (!files.containsKey(CONFIG_DIR + "/target.txt")) {
                files.put(CONFIG_DIR + "/target.txt", shell.readBytesIfExists(CONFIG_DIR + "/target.txt"));
            }
            byte[] localState = stateFile.isFile() ? readLocalStateBytes() : serializeState(loadState());
            createBackup(files, localState, true);
            List<String> list = listBackups();
            return list.isEmpty() ? "已创建" : list.get(0);
        }

        List<String> listBackups() {
            List<RootShell.Entry> entries = shell.list(getBackupDirectory());
            List<String> names = new ArrayList<>();
            if (entries != null) for (RootShell.Entry e : entries) {
                if (!e.directory && e.name.startsWith("TargetedHideManager-") && e.name.endsWith(".properties")) names.add(e.name);
            }
            names.sort(Collections.reverseOrder());
            return names;
        }

        void restoreBackup(String filename) throws Exception {
            if (filename == null || filename.contains("/") || !filename.startsWith("TargetedHideManager-") || !filename.endsWith(".properties")) {
                throw new Exception("备份文件名无效。");
            }
            String backupPath = getBackupDirectory() + "/" + filename;
            byte[] raw = shell.readBytesIfExists(backupPath);
            if (raw == null) throw new Exception("备份文件不存在：" + backupPath);
            Properties props = loadProperties(raw);
            if (!"THM-BACKUP-2".equals(props.getProperty("format"))) throw new Exception("不支持的备份格式。");
            int count = Integer.parseInt(props.getProperty("count", "0"));
            Map<String, byte[]> restore = new LinkedHashMap<>();
            byte[] managerState = null;
            boolean hasManagerState = false;
            for (int i = 0; i < count; i++) {
                String path = props.getProperty("path." + i, "");
                byte[] data = Boolean.parseBoolean(props.getProperty("exists." + i, "false"))
                        ? android.util.Base64.decode(props.getProperty("data." + i, ""), android.util.Base64.DEFAULT) : null;
                if (MANAGER_STATE_PATH.equals(path)) { managerState = data; hasManagerState = true; }
                else {
                    File restoreTarget = new File(path);
                    if (!CONFIG_DIR.equals(restoreTarget.getParent()) || !restoreTarget.getName().endsWith(".txt") || path.contains("..")) {
                        throw new Exception("备份路径校验失败，拒绝恢复：" + path);
                    }
                    restore.put(path, data);
                }
            }
            if (!hasManagerState) throw new Exception("备份中缺少 Manager 规则数据库，已中止恢复。");
            if (Boolean.parseBoolean(props.getProperty("full", "false"))) {
                Set<String> archivedPaths = new LinkedHashSet<>(restore.keySet());
                List<RootShell.Entry> currentFiles = shell.list(CONFIG_DIR);
                if (currentFiles != null) {
                    for (RootShell.Entry entry : currentFiles) {
                        if (entry.directory || !entry.name.endsWith(".txt")) continue;
                        String currentPath = CONFIG_DIR + "/" + entry.name;
                        if (!archivedPaths.contains(currentPath)) restore.put(currentPath, null);
                    }
                }
            }
            Map<String, byte[]> previous = new LinkedHashMap<>();
            for (String path : restore.keySet()) previous.put(path, shell.readBytesIfExists(path));
            byte[] previousState = stateFile.isFile() ? readLocalStateBytes() : null;
            // When automatic backups are disabled, keep rollback data in memory without
            // adding another file to the user's backup history.
            if (isAutoBackupEnabled()) createBackup(previous, previousState);
            try {
                for (Map.Entry<String, byte[]> entry : restore.entrySet()) {
                    shell.writeBytes(entry.getKey(), entry.getValue());
                    if (!Arrays.equals(entry.getValue(), shell.readBytesIfExists(entry.getKey()))) throw new Exception("恢复后校验失败：" + entry.getKey());
                }
                writeLocalStateBytes(managerState);
                cachedState = managerState == null ? null : parseState(managerState);
            } catch (Exception e) {
                for (Map.Entry<String, byte[]> entry : previous.entrySet()) {
                    try { shell.writeBytes(entry.getKey(), entry.getValue()); } catch (Exception ignored) { }
                }
                try { writeLocalStateBytes(previousState); cachedState = previousState == null ? null : parseState(previousState); }
                catch (Exception ignored) { }
                throw new Exception(e.getMessage() + "；已尝试回滚恢复操作。", e);
            }
        }

        private void persistLocalState(ManagerState state) throws Exception { writeLocalStateBytes(serializeState(state)); }

        private void writeLocalStateBytes(byte[] data) throws Exception {
            if (data == null) { if (stateFile.exists() && !stateFile.delete()) throw new Exception("无法删除旧的 Manager 数据库。"); return; }
            File temp = new File(stateFile.getParentFile(), stateFile.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) { out.write(data); out.flush(); out.getFD().sync(); }
            if (!temp.renameTo(stateFile)) {
                try (FileOutputStream out = new FileOutputStream(stateFile)) { out.write(data); out.flush(); out.getFD().sync(); }
                if (!temp.delete()) temp.deleteOnExit();
            }
        }

        private byte[] readLocalStateBytes() throws Exception {
            try (FileInputStream in = new FileInputStream(stateFile); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) >= 0) out.write(buf, 0, n); return out.toByteArray();
            }
        }

        private String readLocalState() throws Exception { return new String(readLocalStateBytes(), StandardCharsets.ISO_8859_1); }

        private byte[] serializeState(ManagerState state) throws Exception {
            Properties props = new Properties(); props.setProperty("format", "THM-STATE-2");
            props.setProperty("default.count", String.valueOf(state.defaultRules.size()));
            for (int i = 0; i < state.defaultRules.size(); i++) putRule(props, "default." + i, state.defaultRules.get(i));
            props.setProperty("app.count", String.valueOf(state.apps.size()));
            int appIndex = 0;
            for (Map.Entry<String, AppConfig> entry : state.apps.entrySet()) {
                String prefix = "app." + appIndex++;
                props.setProperty(prefix + ".package", entry.getKey());
                AppConfig app = entry.getValue();
                props.setProperty(prefix + ".default.count", String.valueOf(app.appliedDefaults.size()));
                for (int i = 0; i < app.appliedDefaults.size(); i++) putRule(props, prefix + ".default." + i, app.appliedDefaults.get(i));
                props.setProperty(prefix + ".custom.count", String.valueOf(app.customRules.size()));
                for (int i = 0; i < app.customRules.size(); i++) putRule(props, prefix + ".custom." + i, app.customRules.get(i));
                props.setProperty(prefix + ".suppressed.count", String.valueOf(app.suppressedDefaults.size()));
                int j = 0; for (String key : app.suppressedDefaults) props.setProperty(prefix + ".suppressed." + j++, key);
            }
            return propertiesBytes(props);
        }

        private ManagerState parseState(byte[] raw) throws Exception {
            return parseState(new String(raw, StandardCharsets.ISO_8859_1));
        }

        private ManagerState parseState(String raw) throws Exception {
            Properties props = new Properties(); props.load(new ByteArrayInputStream(raw.getBytes(StandardCharsets.ISO_8859_1)));
            if (!"THM-STATE-2".equals(props.getProperty("format"))) throw new Exception("Manager 内部规则数据库版本不受支持。");
            ManagerState state = new ManagerState();
            int defaults = Integer.parseInt(props.getProperty("default.count", "0"));
            for (int i = 0; i < defaults; i++) state.defaultRules.add(readRule(props, "default." + i, "默认规则"));
            int apps = Integer.parseInt(props.getProperty("app.count", "0"));
            for (int a = 0; a < apps; a++) {
                String prefix = "app." + a; String pkg = props.getProperty(prefix + ".package", "");
                if (pkg.isEmpty()) continue;
                AppConfig app = new AppConfig();
                int dc = Integer.parseInt(props.getProperty(prefix + ".default.count", "0"));
                for (int i = 0; i < dc; i++) app.appliedDefaults.add(readRule(props, prefix + ".default." + i, "默认规则"));
                int cc = Integer.parseInt(props.getProperty(prefix + ".custom.count", "0"));
                for (int i = 0; i < cc; i++) app.customRules.add(readRule(props, prefix + ".custom." + i, "应用专属"));
                int sc = Integer.parseInt(props.getProperty(prefix + ".suppressed.count", "0"));
                for (int i = 0; i < sc; i++) app.suppressedDefaults.add(props.getProperty(prefix + ".suppressed." + i, ""));
                state.apps.put(pkg, app);
            }
            return state;
        }

        private void putRule(Properties props, String prefix, RuleEntry rule) {
            props.setProperty(prefix + ".type", rule.type); props.setProperty(prefix + ".value", rule.value);
        }

        private RuleEntry readRule(Properties props, String prefix, String origin) {
            String type = props.getProperty(prefix + ".type", RuleEntry.BLACK);
            String value = props.getProperty(prefix + ".value", "");
            return new RuleEntry(RuleEntry.WHITE.equals(type) ? RuleEntry.WHITE : RuleEntry.BLACK, value, origin);
        }

        private byte[] propertiesBytes(Properties props) throws Exception {
            ByteArrayOutputStream out = new ByteArrayOutputStream(); props.store(out, "TargetedHide Manager internal data"); return out.toByteArray();
        }

        private Properties loadProperties(byte[] raw) throws Exception {
            Properties props = new Properties(); props.load(new ByteArrayInputStream(raw)); return props;
        }
    }
}
