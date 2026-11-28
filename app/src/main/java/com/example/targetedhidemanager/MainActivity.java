package com.example.targetedhidemanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A local GUI for editing the official TargetedHide config files.
 * It does not patch or replace the TargetedHide Zygisk module.
 */
public class MainActivity extends Activity {
    private static final int BLUE = Color.rgb(49, 94, 178);
    private static final int BG = Color.rgb(245, 247, 251);
    private static final int TEXT = Color.rgb(29, 37, 51);
    private static final int MUTED = Color.rgb(104, 116, 135);
    private static final String STORAGE_ROOT = "/storage/emulated/0";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private RootShell rootShell;
    private ConfigStore configStore;
    private LinearLayout appRows;
    private EditText searchInput;
    private TextView moduleStatus;
    private TextView selectionStatus;
    private List<AppEntry> allApps = new ArrayList<>();
    private final Set<String> selectedTargets = new LinkedHashSet<>();
    private String statusMessage = "正在检查 Root 和 TargetedHide…";
    private boolean rootReady = false;
    private boolean moduleReady = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        rootShell = new RootShell();
        configStore = new ConfigStore(this, rootShell);
        buildHome();
        refreshState();
        loadInstalledApps();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void buildHome() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(10));
        TextView title = text("TargetedHide Manager", 24, TEXT, true);
        TextView subtitle = text("按应用管理文件与文件夹可见范围", 13, MUTED, false);
        header.addView(title);
        header.addView(subtitle);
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
        TextView info = text("只修改 /data/adb/modules/targetedhide/config/ 下的配置，不修改内核、Zygisk 或模块二进制。", 12, MUTED, false);
        info.setPadding(0, dp(6), 0, 0);
        statusCard.addView(moduleStatus);
        statusCard.addView(info);
        body.addView(statusCard, matchWrap());

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button saveTargets = button("保存目标应用", true);
        saveTargets.setOnClickListener(v -> saveTargetList());
        Button refresh = button("刷新状态", false);
        refresh.setOnClickListener(v -> refreshState());
        Button restore = button("恢复上次备份", false);
        restore.setOnClickListener(v -> confirmRestore());
        actions.addView(saveTargets, new LinearLayout.LayoutParams(0, dp(46), 1));
        addSpace(actions, 7);
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(46), 1));
        addSpace(actions, 7);
        actions.addView(restore, new LinearLayout.LayoutParams(0, dp(46), 1));
        LinearLayout.LayoutParams actionParams = matchWrap();
        actionParams.topMargin = dp(10);
        body.addView(actions, actionParams);

        selectionStatus = text("已选择 0 个目标应用", 14, TEXT, true);
        LinearLayout.LayoutParams selectParams = matchWrap();
        selectParams.topMargin = dp(20);
        body.addView(selectionStatus, selectParams);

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

        TextView foot = text("提示：先勾选应用并保存目标列表，再进入该应用的「规则」设置。白名单模式会隐藏选定范围目录，再使用 ! 例外放行所选文件/子目录。当前版本仅提供内部共享存储路径选择。", 12, MUTED, false);
        foot.setPadding(dp(3), dp(15), dp(3), 0);
        body.addView(foot);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderApps(); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void refreshState() {
        moduleStatus.setText("正在检查 Root 和 TargetedHide…");
        executor.execute(() -> {
            RootShell.Result root = rootShell.run("id");
            boolean hasRoot = root.exitCode == 0 && root.output.contains("uid=0");
            boolean hasModule = false;
            String detail = "";
            if (hasRoot) {
                RootShell.Result module = rootShell.run("[ -f " + RootShell.quote(ConfigStore.MODULE_DIR + "/module.prop") + " ] && [ -d " + RootShell.quote(ConfigStore.CONFIG_DIR) + " ]");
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
                moduleStatus.setTextColor((r && m) ? Color.rgb(24, 126, 76) : Color.rgb(174, 89, 25));
                loadTargetsFromDevice();
            });
        });
    }

    private void loadTargetsFromDevice() {
        if (!rootReady || !moduleReady) return;
        executor.execute(() -> {
            try {
                String raw = configStore.readText("target.txt");
                Set<String> targets = ConfigStore.parseTargetList(raw);
                runOnUiThread(() -> {
                    selectedTargets.clear();
                    selectedTargets.addAll(targets);
                    updateSelectionStatus();
                    renderApps();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("读取 target.txt 失败：" + e.getMessage()));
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
                    boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    items.add(new AppEntry(label, ai.packageName, icon, system));
                }
            } catch (Exception ignored) {}
            Collator collator = Collator.getInstance(Locale.getDefault());
            items.sort((a, b) -> {
                int c = collator.compare(a.label, b.label);
                return c != 0 ? c : a.packageName.compareTo(b.packageName);
            });
            final List<AppEntry> result = items;
            runOnUiThread(() -> {
                allApps = result;
                renderApps();
            });
        });
    }

    private void renderApps() {
        if (appRows == null) return;
        appRows.removeAllViews();
        String q = searchInput == null ? "" : searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (AppEntry app : allApps) {
            if (!q.isEmpty() && !app.label.toLowerCase(Locale.ROOT).contains(q) && !app.packageName.toLowerCase(Locale.ROOT).contains(q)) continue;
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
            check.setChecked(selectedTargets.contains(app.packageName));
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
        if (selectionStatus != null) selectionStatus.setText("已选择 " + selectedTargets.size() + " 个目标应用（勾选后点击「保存目标应用」）");
    }

    private void saveTargetList() {
        if (!rootReady || !moduleReady) { toast("请先确认 Root 和 TargetedHide 模块状态正常。"); return; }
        Set<String> copy = new LinkedHashSet<>(selectedTargets);
        setBusy(true);
        executor.execute(() -> {
            try {
                configStore.saveTargets(copy);
                runOnUiThread(() -> { setBusy(false); toast("目标应用列表已保存。"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("保存失败", e); });
            }
        });
    }

    private void showRuleEditor(AppEntry app) {
        if (!rootReady || !moduleReady) { toast("请先确认 Root 和 TargetedHide 模块状态正常。"); return; }
        setBusy(true);
        executor.execute(() -> {
            try {
                AppRule loaded = configStore.readRule(app.packageName);
                runOnUiThread(() -> { setBusy(false); buildRuleDialog(app, loaded); });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("无法读取现有规则", e); });
            }
        });
    }

    private void buildRuleDialog(AppEntry app, AppRule initial) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(10), dp(18), dp(8));

        TextView target = text(app.label + "\n" + app.packageName, 13, TEXT, true);
        form.addView(target);
        String noteText = "此处只管理这个应用的独立规则文件。保存时会自动把该应用加入 target.txt。";
        if (initial.globalRulesWillBeOverridden) noteText += "\n注意：当前应用尚无独立规则，但公共 path.txt 含有规则；保存后此应用将改用独立规则，不再继承 path.txt。";
        TextView note = text(noteText, 11, initial.globalRulesWillBeOverridden ? Color.rgb(174, 89, 25) : MUTED, false);
        note.setPadding(0, dp(5), 0, dp(8));
        form.addView(note);

        RadioGroup modeGroup = new RadioGroup(this);
        modeGroup.setOrientation(RadioGroup.VERTICAL);
        RadioButton black = new RadioButton(this);
        black.setText("黑名单：隐藏我选中的路径");
        black.setId(View.generateViewId());
        RadioButton white = new RadioButton(this);
        white.setText("白名单：只允许范围内我选中的项目");
        white.setId(View.generateViewId());
        modeGroup.addView(black);
        modeGroup.addView(white);
        modeGroup.check(initial.whitelist ? white.getId() : black.getId());
        form.addView(modeGroup);

        TextView explanation = text("", 11, MUTED, false);
        explanation.setPadding(0, dp(5), 0, dp(8));
        form.addView(explanation);
        TextView previewLabel = text("将写入 TargetedHide 的规则预览", 12, TEXT, true);
        form.addView(previewLabel);
        TextView preview = text("", 10, MUTED, false);
        preview.setPadding(dp(10), dp(9), dp(10), dp(9));
        preview.setBackground(roundRect(Color.rgb(245, 247, 251), 8, Color.rgb(230, 234, 241)));
        LinearLayout.LayoutParams previewParams = matchWrap(); previewParams.topMargin = dp(5); previewParams.bottomMargin = dp(10);
        form.addView(preview, previewParams);

        LinearLayout whitePanel = new LinearLayout(this);
        whitePanel.setOrientation(LinearLayout.VERTICAL);
        TextView baseLabel = text("白名单范围（先隐藏这个目录）", 13, TEXT, true);
        whitePanel.addView(baseLabel);
        TextView baseValue = text(initial.basePath == null ? "尚未选择范围目录" : initial.basePath, 11, MUTED, false);
        baseValue.setPadding(0, dp(6), 0, dp(6));
        whitePanel.addView(baseValue);
        Button pickBase = button("选择范围目录", false);
        whitePanel.addView(pickBase);
        TextView allowedTitle = text("允许访问的文件 / 子目录", 13, TEXT, true);
        LinearLayout.LayoutParams atp = matchWrap(); atp.topMargin = dp(10); whitePanel.addView(allowedTitle, atp);
        LinearLayout allowedRows = new LinearLayout(this); allowedRows.setOrientation(LinearLayout.VERTICAL);
        whitePanel.addView(allowedRows);
        Button addAllowed = button("＋ 添加允许项目", true);
        LinearLayout.LayoutParams aap = matchWrap(); aap.topMargin = dp(7); whitePanel.addView(addAllowed, aap);
        form.addView(whitePanel);

        LinearLayout blackPanel = new LinearLayout(this);
        blackPanel.setOrientation(LinearLayout.VERTICAL);
        TextView blackTitle = text("需要隐藏的文件 / 文件夹", 13, TEXT, true);
        blackPanel.addView(blackTitle);
        LinearLayout hiddenRows = new LinearLayout(this); hiddenRows.setOrientation(LinearLayout.VERTICAL);
        blackPanel.addView(hiddenRows);
        Button addHidden = button("＋ 添加隐藏项目", true);
        LinearLayout.LayoutParams ahp = matchWrap(); ahp.topMargin = dp(7); blackPanel.addView(addHidden, ahp);
        form.addView(blackPanel);

        AppRule working = initial.copy();
        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            boolean isWhite = modeGroup.getCheckedRadioButtonId() == white.getId();
            working.whitelist = isWhite;
            explanation.setText(isWhite
                    ? "白名单规则会生成：范围目录一条隐藏规则 + 每个允许项目一条 ! 例外规则。不要把整个内部存储根目录作为范围。"
                    : "黑名单规则会逐项隐藏所选文件或文件夹；未列出的路径不受这份规则影响。");
            whitePanel.setVisibility(isWhite ? View.VISIBLE : View.GONE);
            blackPanel.setVisibility(isWhite ? View.GONE : View.VISIBLE);
            baseValue.setText(working.basePath == null ? "尚未选择范围目录" : working.basePath);
            preview.setText(working.toConfig());
            allowedRows.removeAllViews();
            for (String path : new ArrayList<>(working.allowedPaths)) allowedRows.addView(pathRow(path, () -> { working.allowedPaths.remove(path); render[0].run(); }));
            hiddenRows.removeAllViews();
            for (String path : new ArrayList<>(working.hiddenPaths)) hiddenRows.addView(pathRow(path, () -> { working.hiddenPaths.remove(path); render[0].run(); }));
        };

        pickBase.setOnClickListener(v -> showPathPicker(STORAGE_ROOT, true, chosen -> {
            if (!isSafeStoragePath(chosen) || chosen.equals(STORAGE_ROOT)) { toast("请选内部存储根目录下面的具体文件夹，不要选择整个内部存储。"); return; }
            working.basePath = chosen;
            working.allowedPaths.clear();
            render[0].run();
        }));
        addAllowed.setOnClickListener(v -> {
            if (working.basePath == null) { toast("请先选择白名单范围目录。"); return; }
            showPathPicker(working.basePath, true, chosen -> {
                if (!isStrictChild(working.basePath, chosen)) { toast("允许项目必须位于白名单范围目录内部，不能选择范围目录本身。"); return; }
                if (!working.allowedPaths.contains(chosen)) working.allowedPaths.add(chosen);
                render[0].run();
            });
        });
        addHidden.setOnClickListener(v -> showPathPicker(STORAGE_ROOT, true, chosen -> {
            if (!isSafeStoragePath(chosen)) { toast("目前只允许选择内部共享存储中的路径。"); return; }
            if (!working.hiddenPaths.contains(chosen)) working.hiddenPaths.add(chosen);
            render[0].run();
        }));
        modeGroup.setOnCheckedChangeListener((group, checkedId) -> render[0].run());
        render[0].run();

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("配置存储规则")
                .setView(scroll)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存并应用", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            working.whitelist = modeGroup.getCheckedRadioButtonId() == white.getId();
            String validation = working.validate();
            if (validation != null) { toast(validation); return; }
            if (working.whitelist && working.allowedPaths.isEmpty()) {
                new AlertDialog.Builder(this).setTitle("白名单没有允许项目")
                        .setMessage("保存后，该应用在这个范围目录内将看不到任何文件或子目录。仍然保存吗？")
                        .setNegativeButton("返回修改", null)
                        .setPositiveButton("仍然保存", (dd, which) -> saveRuleAndClose(app, working, dialog))
                        .show();
            } else saveRuleAndClose(app, working, dialog);
        }));
        dialog.show();
    }

    private void saveRuleAndClose(AppEntry app, AppRule rule, AlertDialog dialog) {
        if (app.system) {
            new AlertDialog.Builder(this)
                    .setTitle("配置系统应用？")
                    .setMessage("你选择的是系统应用。TargetedHide 会向目标进程注入 Hook；某些系统应用可能因此异常或闪退。建议只对普通用户应用启用。仍要继续配置「" + app.label + "」吗？")
                    .setNegativeButton("先不配置", null)
                    .setPositiveButton("继续", (d, w) -> performSaveRule(app, rule, dialog))
                    .show();
            return;
        }
        performSaveRule(app, rule, dialog);
    }

    private void performSaveRule(AppEntry app, AppRule rule, AlertDialog dialog) {
        setBusy(true);
        executor.execute(() -> {
            try {
                configStore.saveRule(app.packageName, rule);
                runOnUiThread(() -> {
                    setBusy(false);
                    dialog.dismiss();
                    selectedTargets.add(app.packageName);
                    renderApps();
                    toast("规则已保存。请强行停止并重新打开「" + app.label + "」使规则重新加载。");
                });
            } catch (Exception e) {
                runOnUiThread(() -> { setBusy(false); showError("保存规则失败", e); });
            }
        });
    }

    private View pathRow(String path, Runnable remove) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(4), dp(5));
        row.setBackground(roundRect(Color.rgb(245, 247, 251), 8, Color.rgb(230, 234, 241)));
        TextView label = text(path, 11, TEXT, false);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        Button delete = button("移除", false);
        delete.setMinWidth(dp(48));
        delete.setOnClickListener(v -> remove.run());
        row.addView(delete);
        LinearLayout.LayoutParams p = matchWrap(); p.topMargin = dp(5); return rowWithParams(row, p);
    }

    private View rowWithParams(View view, LinearLayout.LayoutParams params) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.addView(view, params);
        return wrapper;
    }

    private interface PathCallback { void onSelected(String path); }

    private void showPathPicker(String startPath, boolean allowDirectory, PathCallback callback) {
        final String[] current = {startPath};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView location = text("点文件夹进入；点“选择当前文件夹”可选中当前目录；点文件可直接选择。\n" + current[0], 11, MUTED, false);
        location.setPadding(0, 0, 0, dp(8));
        box.addView(location);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        Button parent = button("上一级", false);
        Button chooseCurrent = button("选择当前文件夹", true);
        controls.addView(parent, new LinearLayout.LayoutParams(0, dp(42), 1));
        addSpace(controls, 8);
        controls.addView(chooseCurrent, new LinearLayout.LayoutParams(0, dp(42), 1));
        box.addView(controls);
        ListView list = new ListView(this);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(-1, dp(360));
        listParams.topMargin = dp(8);
        box.addView(list, listParams);
        AlertDialog picker = new AlertDialog.Builder(this).setTitle("选择文件或文件夹").setView(box).setNegativeButton("取消", null).create();

        Runnable reload = new Runnable() {
            @Override public void run() {
                location.setText("点文件夹进入；点“选择当前文件夹”可选中当前目录；点文件可直接选择。\n" + current[0]);
                parent.setEnabled(!current[0].equals(STORAGE_ROOT));
                parent.setOnClickListener(v -> {
                    if (current[0].equals(STORAGE_ROOT)) return;
                    int slash = current[0].lastIndexOf('/');
                    String p = slash <= STORAGE_ROOT.length() ? STORAGE_ROOT : current[0].substring(0, slash);
                    if (!p.startsWith(STORAGE_ROOT)) p = STORAGE_ROOT;
                    current[0] = p;
                    run();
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
                            if (entry.directory) {
                                current[0] = current[0].equals("/") ? "/" + entry.name : current[0] + "/" + entry.name;
                                run();
                            } else {
                                String chosen = current[0] + "/" + entry.name;
                                picker.dismiss(); callback.onSelected(chosen);
                            }
                        });
                        list.setOnItemLongClickListener((parentView, view, position, id) -> {
                            RootShell.Entry entry = entries.get(position);
                            if (entry.directory && allowDirectory) {
                                String chosen = current[0] + "/" + entry.name;
                                picker.dismiss(); callback.onSelected(chosen); return true;
                            }
                            return false;
                        });
                    });
                });
            }
        };
        picker.setOnShowListener(d -> reload.run());
        picker.show();
    }

    private class PathAdapter extends BaseAdapter {
        private final List<RootShell.Entry> entries;
        PathAdapter(List<RootShell.Entry> items) { entries = items; }
        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int position) { return entries.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position, View convertView, ViewGroup parent) {
            RootShell.Entry entry = entries.get(position);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            TextView mark = text(entry.directory ? "▰" : "▱", 19, entry.directory ? BLUE : MUTED, true);
            mark.setPadding(0, 0, dp(12), 0);
            TextView name = text(entry.name, 14, TEXT, false);
            row.addView(mark);
            row.addView(name);
            return row;
        }
    }

    private void confirmRestore() {
        if (!rootReady || !moduleReady) { toast("Root 或 TargetedHide 模块不可用。"); return; }
        new AlertDialog.Builder(this).setTitle("恢复上次配置备份")
                .setMessage("这会覆盖 target.txt 和上次备份中涉及的应用规则文件。建议仅在需要撤销最近一次修改时使用。")
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复", (d, w) -> {
                    setBusy(true);
                    executor.execute(() -> {
                        try { configStore.restoreLastBackup(); runOnUiThread(() -> { setBusy(false); refreshState(); toast("已恢复上次备份。"); }); }
                        catch (Exception e) { runOnUiThread(() -> { setBusy(false); showError("恢复失败", e); }); }
                    });
                }).show();
    }

    private void setBusy(boolean busy) {
        runOnUiThread(() -> {
            if (moduleStatus != null && busy) moduleStatus.setText("正在处理配置，请不要强行关闭应用…");
            if (moduleStatus != null && !busy) moduleStatus.setText(statusMessage);
        });
    }

    private void showError(String title, Exception e) {
        new AlertDialog.Builder(this).setTitle(title)
                .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                .setPositiveButton("知道了", null).show();
    }

    private boolean isSafeStoragePath(String path) {
        return path != null && path.startsWith(STORAGE_ROOT + "/") && !path.contains("/../") && !path.endsWith("/..");
    }

    private boolean isStrictChild(String base, String path) {
        return base != null && path != null && path.startsWith(base.endsWith("/") ? base : base + "/") && !path.equals(base);
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.WHITE : TEXT);
        button.setBackground(roundRect(primary ? BLUE : Color.WHITE, 10, primary ? BLUE : Color.rgb(222, 228, 237)));
        return button;
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setBackground(roundRect(Color.WHITE, 13, Color.rgb(231, 235, 242)));
        return layout;
    }

    private GradientDrawable roundRect(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private void addSpace(LinearLayout parent, int widthDp) { View gap = new View(this); parent.addView(gap, new LinearLayout.LayoutParams(dp(widthDp), 1)); }

    private static class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;
        final boolean system;
        AppEntry(String label, String packageName, Drawable icon, boolean system) {
            this.label = label; this.packageName = packageName; this.icon = icon; this.system = system;
        }
    }

    private static class AppRule {
        boolean whitelist;
        boolean globalRulesWillBeOverridden;
        String basePath;
        final List<String> hiddenPaths = new ArrayList<>();
        final List<String> allowedPaths = new ArrayList<>();
        AppRule copy() {
            AppRule r = new AppRule(); r.whitelist = whitelist; r.globalRulesWillBeOverridden = globalRulesWillBeOverridden; r.basePath = basePath;
            r.hiddenPaths.addAll(hiddenPaths); r.allowedPaths.addAll(allowedPaths); return r;
        }
        String validate() {
            if (whitelist) {
                if (basePath == null || basePath.trim().isEmpty()) return "请先选择白名单范围目录。";
                if (!basePath.startsWith(STORAGE_ROOT + "/") || basePath.equals(STORAGE_ROOT)) return "白名单范围必须是内部存储根目录下的具体目录。";
                for (String p : allowedPaths) if (!p.startsWith(basePath + "/")) return "白名单项目必须位于范围目录内部：" + p;
            } else {
                for (String p : hiddenPaths) if (!p.startsWith(STORAGE_ROOT + "/")) return "隐藏规则必须位于内部共享存储中：" + p;
            }
            return null;
        }
        String toConfig() {
            StringBuilder out = new StringBuilder();
            out.append("# Managed by TargetedHide Manager. Edit with care.\n");
            if (whitelist) {
                out.append(basePath).append('\n');
                for (String p : allowedPaths) out.append('!').append(p).append('\n');
            } else {
                for (String p : hiddenPaths) out.append(p).append('\n');
            }
            return out.toString();
        }
    }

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

        boolean fileExists(String path) {
            return run("[ -f " + quote(path) + " ]").exitCode == 0;
        }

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

        static String quote(String value) {
            return "'" + value.replace("'", "'\\''") + "'";
        }
    }

    private static class ConfigStore {
        static final String MODULE_DIR = "/data/adb/modules/targetedhide";
        static final String CONFIG_DIR = MODULE_DIR + "/config";
        private final File backupDir;
        private final RootShell shell;

        ConfigStore(MainActivity activity, RootShell rootShell) {
            backupDir = new File(activity.getFilesDir(), "config-backups");
            if (!backupDir.exists()) backupDir.mkdirs();
            shell = rootShell;
        }

        String readText(String name) throws Exception { return shell.readText(CONFIG_DIR + "/" + name); }

        static Set<String> parseTargetList(String text) {
            Set<String> out = new LinkedHashSet<>();
            for (String line : text.split("\\r?\\n")) {
                String value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) continue;
                out.add(value);
            }
            return out;
        }

        void saveTargets(Set<String> targets) throws Exception {
            String path = CONFIG_DIR + "/target.txt";
            backup(Collections.singletonList(path));
            String old = shell.readText(path);
            StringBuilder out = new StringBuilder();
            for (String line : old.split("\\r?\\n")) if (line.trim().startsWith("#")) out.append(line).append('\n');
            if (out.length() > 0) out.append('\n');
            List<String> sorted = new ArrayList<>(targets); Collections.sort(sorted);
            for (String pkg : sorted) out.append(pkg).append('\n');
            shell.writeBytes(path, out.toString().getBytes(StandardCharsets.UTF_8));
        }

        AppRule readRule(String packageName) throws Exception {
            String path = CONFIG_DIR + "/" + packageName + ".txt";
            boolean ownFileExists = shell.fileExists(path);
            String raw = shell.readText(path);
            AppRule rule = new AppRule();
            if (!ownFileExists) {
                String global = shell.readText(CONFIG_DIR + "/path.txt");
                for (String line : global.split("\\r?\\n")) {
                    String value = line.trim();
                    if (!value.isEmpty() && !value.startsWith("#")) { rule.globalRulesWillBeOverridden = true; break; }
                }
            }
            List<String> positives = new ArrayList<>();
            List<String> exceptions = new ArrayList<>();
            for (String line : raw.split("\\r?\\n")) {
                String s = line.trim();
                if (s.isEmpty() || s.startsWith("#")) continue;
                if (s.startsWith("!")) exceptions.add(s.substring(1));
                else positives.add(s);
            }
            for (String s : positives) if (!s.startsWith("/")) throw new Exception("现有规则包含非路径项目，管理器暂时无法安全转换：" + s + "。请先备份并手动处理。");
            for (String s : exceptions) if (!s.startsWith("/")) throw new Exception("现有例外规则不是文件路径，管理器暂时无法安全转换：" + s);
            if (!exceptions.isEmpty()) {
                if (positives.size() != 1) throw new Exception("现有文件包含多个隐藏范围和例外规则，暂不自动改写，以免改变现有规则。请先手动整理为一个白名单范围。");
                String base = positives.get(0);
                for (String e : exceptions) if (!(e.startsWith(base.endsWith("/") ? base : base + "/"))) throw new Exception("现有例外路径不在同一个隐藏范围内，暂不自动改写：" + e);
                rule.whitelist = true;
                rule.basePath = base;
                rule.allowedPaths.addAll(exceptions);
            } else {
                rule.whitelist = false;
                rule.hiddenPaths.addAll(positives);
            }
            return rule;
        }

        void saveRule(String packageName, AppRule rule) throws Exception {
            String targetPath = CONFIG_DIR + "/target.txt";
            String rulePath = CONFIG_DIR + "/" + packageName + ".txt";
            backup(Arrays.asList(targetPath, rulePath));
            String oldTargets = shell.readText(targetPath);
            Set<String> targets = parseTargetList(oldTargets);
            targets.add(packageName);
            StringBuilder targetOut = new StringBuilder();
            for (String line : oldTargets.split("\\r?\\n")) if (line.trim().startsWith("#")) targetOut.append(line).append('\n');
            if (targetOut.length() > 0) targetOut.append('\n');
            List<String> sorted = new ArrayList<>(targets); Collections.sort(sorted);
            for (String pkg : sorted) targetOut.append(pkg).append('\n');
            try {
                shell.writeBytes(targetPath, targetOut.toString().getBytes(StandardCharsets.UTF_8));
                shell.writeBytes(rulePath, rule.toConfig().getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                try { restoreLastBackup(); } catch (Exception rollback) {
                    throw new Exception(e.getMessage() + "；自动回滚也失败：" + rollback.getMessage(), e);
                }
                throw new Exception(e.getMessage() + "；已尝试自动恢复写入前备份。", e);
            }
        }

        private void backup(List<String> paths) throws Exception {
            Properties props = new Properties();
            props.setProperty("created", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
            props.setProperty("count", String.valueOf(paths.size()));
            for (int i = 0; i < paths.size(); i++) {
                String p = paths.get(i);
                byte[] bytes = shell.readBytesIfExists(p);
                props.setProperty("path." + i, p);
                props.setProperty("exists." + i, bytes == null ? "false" : "true");
                if (bytes != null) props.setProperty("data." + i, android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
            }
            File backup = new File(backupDir, "last.properties");
            try (FileOutputStream out = new FileOutputStream(backup)) { props.store(out, "TargetedHide Manager automatic backup"); }
        }

        void restoreLastBackup() throws Exception {
            File backup = new File(backupDir, "last.properties");
            if (!backup.isFile()) throw new Exception("没有找到可恢复的备份。");
            Properties props = new Properties();
            try (FileInputStream in = new FileInputStream(backup)) { props.load(in); }
            int count = Integer.parseInt(props.getProperty("count", "0"));
            for (int i = 0; i < count; i++) {
                String path = props.getProperty("path." + i, "");
                if (!path.startsWith(CONFIG_DIR + "/")) throw new Exception("备份路径校验失败，已中止恢复。");
                if (Boolean.parseBoolean(props.getProperty("exists." + i, "false"))) {
                    byte[] data = android.util.Base64.decode(props.getProperty("data." + i, ""), android.util.Base64.DEFAULT);
                    shell.writeBytes(path, data);
                } else shell.writeBytes(path, null);
            }
        }
    }
}
