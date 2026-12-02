package com.revdex.aantik.activity;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.antik.PairipPatchPipeline;
import com.ferfalk.simplesearchview.SimpleSearchView;
import com.reandroid.arsc.chunk.TypeBlock;
import com.revdex.aantik.AppAdapter;
import com.revdex.aantik.FastScrollerRecyclerView;
import com.revdex.aantik.R;
import com.revdex.aantik.activity.DrawerAdapter;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.lingala.zip4j.util.InternalZipConstants;
import org.json.JSONObject;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallResult;
import top.niunaijun.blackbox.utils.FileUtils;

/* JADX INFO: loaded from: classes3.dex */
public class MainActivity extends AppCompatActivity {
    private static final int DUMP_STATUS_INTERVAL_MS = 350;
    private static final long DUMP_TIMEOUT_MS = 300000; // 5 min, allow slow/unstable dumps
    private static final int REQUEST_STORAGE = 100;
    private static final int REQ_IMPORT_DUMP_JSON = 9001;
    private AppAdapter.AppItem pendingImportApp;
    private String activeDumpPackage;
    private AppAdapter adapter;
    private FastScrollerRecyclerView appGrid;
    private List<AppAdapter.AppItem> appList;
    private DrawerAdapter drawerAdapter;
    private List<DrawerAdapter.DrawerItem> drawerItems;
    private DrawerLayout drawerLayout;
    private ListView drawerList;
    private AlertDialog dumpDialog;
    private TextView dumpMessageView;
    private ProgressBar dumpProgressBar;
    private long dumpStartTimeMs;
    private long dumpLastProgressChangeMs;
    private int dumpLastProgressValue = -1;
    private long dumpLastStatusMtime = -1;
    private Runnable dumpStatusPoller;
    private boolean dumpStatusReadInFlight;
    private SimpleSearchView searchView;
    private SwipeRefreshLayout swipeRefresh;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private static final long DUMP_STALL_USE_MS = 45000;
    private final ExecutorService dumpExecutor = Executors.newSingleThreadExecutor();
    private List<AppAdapter.AppItem> fullAppList = new ArrayList();

    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        this.drawerLayout = (DrawerLayout) findViewById(R.id.drawer_layout);
        this.drawerList = (ListView) findViewById(R.id.drawer_list);
        this.searchView = (SimpleSearchView) findViewById(R.id.searchView);
        this.swipeRefresh = (SwipeRefreshLayout) findViewById(R.id.swipeRefresh);
        Toolbar drawerToolbar = (Toolbar) findViewById(R.id.drawer_toolbar);
        if (drawerToolbar != null) {
            drawerToolbar.setNavigationOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda5
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.m118lambda$onCreate$0$comrevdexaantikactivityMainActivity(view);
                }
            });
        }
        setupDrawerList();
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(this, this.drawerLayout, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        this.drawerLayout.addDrawerListener(toggle);
        toggle.syncState();
        reqStoragePermission();
        FastScrollerRecyclerView fastScrollerRecyclerView = (FastScrollerRecyclerView) findViewById(R.id.appGrid);
        this.appGrid = fastScrollerRecyclerView;
        fastScrollerRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        this.appList = new ArrayList();
        AppAdapter appAdapter = new AppAdapter(this, this.appList, new AppAdapter.OnAppClickListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda6
            @Override // com.revdex.aantik.AppAdapter.OnAppClickListener
            public final void onAppClick(AppAdapter.AppItem appItem) {
                MainActivity.this.startDumpFlow(appItem);
            }
        });
        this.adapter = appAdapter;
        this.appGrid.setAdapter(appAdapter);
        this.swipeRefresh.setOnRefreshListener(new SwipeRefreshLayout.OnRefreshListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda7
            @Override // androidx.swiperefreshlayout.widget.SwipeRefreshLayout.OnRefreshListener
            public final void onRefresh() {
                MainActivity.this.loadUserApps();
            }
        });
        this.swipeRefresh.setColorSchemeColors(Color.parseColor("#F792B5"));
        setupSearchView();
        loadUserApps();
    }

    /* JADX INFO: renamed from: lambda$onCreate$0$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m118lambda$onCreate$0$comrevdexaantikactivityMainActivity(View v) {
        this.drawerLayout.closeDrawers();
    }

    private void setupDrawerList() {
        this.drawerItems = new ArrayList();
        final SharedPreferences sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        this.drawerItems.add(new DrawerAdapter.DrawerItem(DrawerAdapter.ItemType.SWITCH, R.drawable.ic_home, "Show Google加固", sp.getBoolean("show_all_apps", false), new DrawerAdapter.OnCheckedChangeListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda1
            @Override // com.revdex.aantik.activity.DrawerAdapter.OnCheckedChangeListener
            public final void onCheckedChanged(boolean z) {
                MainActivity.this.m121lambda$setupDrawerList$1$comrevdexaantikactivityMainActivity(sp, z);
            }
        }));
        this.drawerItems.add(new DrawerAdapter.DrawerItem(DrawerAdapter.ItemType.NORMAL, R.drawable.ic_settings, "Path Settings"));
        this.drawerItems.add(new DrawerAdapter.DrawerItem(DrawerAdapter.ItemType.HEADER, "App Info"));
        this.drawerItems.add(new DrawerAdapter.DrawerItem(DrawerAdapter.ItemType.NORMAL, R.drawable.baseline_info_24, "About"));
        this.drawerItems.add(new DrawerAdapter.DrawerItem(DrawerAdapter.ItemType.NORMAL, R.drawable.ic_telegram, "Join Telegram"));
        DrawerAdapter drawerAdapter = new DrawerAdapter(this, this.drawerItems);
        this.drawerAdapter = drawerAdapter;
        this.drawerList.setAdapter((ListAdapter) drawerAdapter);
        this.drawerList.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda2
            @Override // android.widget.AdapterView.OnItemClickListener
            public final void onItemClick(AdapterView adapterView, View view, int i, long j) {
                MainActivity.this.m122lambda$setupDrawerList$2$comrevdexaantikactivityMainActivity(adapterView, view, i, j);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$setupDrawerList$1$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m121lambda$setupDrawerList$1$comrevdexaantikactivityMainActivity(SharedPreferences sp, boolean isChecked) {
        sp.edit().putBoolean("show_all_apps", isChecked).apply();
        loadUserApps();
    }

    /* JADX INFO: renamed from: lambda$setupDrawerList$2$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m122lambda$setupDrawerList$2$comrevdexaantikactivityMainActivity(AdapterView parent, View view, int position, long id) {
        DrawerAdapter.DrawerItem item = this.drawerItems.get(position);
        if ("Path Settings".equals(item.text)) {
            startActivity(new Intent(this, (Class<?>) SettingsActivity.class));
            this.drawerLayout.closeDrawers();
        } else if ("About".equals(item.text)) {
            startActivity(new Intent(this, (Class<?>) AboutActivity.class));
            this.drawerLayout.closeDrawers();
        } else if ("Join Telegram".equals(item.text)) {
            try {
                Intent intent = new Intent("android.intent.action.VIEW", Uri.parse("https://t.me/RevDex"));
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Unable to open Telegram", 0).show();
            }
            this.drawerLayout.closeDrawers();
        }
    }

    private void setupSearchView() {
        this.searchView.setOnQueryTextListener(new SimpleSearchView.OnQueryTextListener() { // from class: com.revdex.aantik.activity.MainActivity.1
            @Override // com.ferfalk.simplesearchview.SimpleSearchView.OnQueryTextListener
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override // com.ferfalk.simplesearchview.SimpleSearchView.OnQueryTextListener
            public boolean onQueryTextChange(String newText) {
                MainActivity.this.filter(newText);
                return true;
            }

            @Override // com.ferfalk.simplesearchview.SimpleSearchView.OnQueryTextListener
            public boolean onQueryTextCleared() {
                MainActivity.this.filter("");
                return true;
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void filter(String text) {
        List<AppAdapter.AppItem> filteredList = new ArrayList<>();
        for (AppAdapter.AppItem item : this.fullAppList) {
            if (item.getAppName().toLowerCase().contains(text.toLowerCase())) {
                filteredList.add(item);
            }
        }
        this.appList.clear();
        this.appList.addAll(filteredList);
        this.adapter.notifyDataSetChanged();
    }

    @Override // android.app.Activity
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        MenuItem item = menu.findItem(R.id.action_search);
        this.searchView.setMenuItem(item);
        return true;
    }

    @Override // androidx.activity.ComponentActivity, android.app.Activity
    public void onBackPressed() {
        if (this.searchView.isSearchOpen()) {
            this.searchView.closeSearch();
        } else if (this.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            this.drawerLayout.closeDrawer(GravityCompat.START);
        } else {
            super.onBackPressed();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startDumpFlow(final AppAdapter.AppItem app) {
        if (this.activeDumpPackage != null) {
            t(this, "Another process is already running.");
            return;
        }
        this.activeDumpPackage = app.getPackageName();
        this.dumpStartTimeMs = System.currentTimeMillis();
        this.dumpLastProgressChangeMs = System.currentTimeMillis();
        this.dumpLastProgressValue = -1;
        this.dumpLastStatusMtime = -1;
        showDumpDialog(app);
        updateDumpDialog(1, "Preparing dump... 1%");
        this.dumpExecutor.execute(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m128lambda$startDumpFlow$7$comrevdexaantikactivityMainActivity(app);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$startDumpFlow$7$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m128lambda$startDumpFlow$7$comrevdexaantikactivityMainActivity(final AppAdapter.AppItem app) {
        final String error;
        // Preserve any existing dump as fallback before clearing
        final File existingDump = findExistingDump(app.getPackageName());
        clearDumpFiles(app.getPackageName());
        // (Re)install into VM. Prefer merged/single APK override for split apps (BlackBox split support limited).
        {
            this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda8
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.m124lambda$startDumpFlow$3$comrevdexaantikactivityMainActivity();
                }
            });
            try { BlackBoxCore.get().uninstallPackageAsUser(app.getPackageName(), 0); } catch (Throwable ignored) {}
            InstallResult installResult = null;
            java.io.File mergedOverride = null;
            try {
                android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(app.getPackageName(), 0);
                boolean isSplit = (pi != null && pi.applicationInfo != null && pi.applicationInfo.splitSourceDirs != null && pi.applicationInfo.splitSourceDirs.length > 0);
                // Look for a merged/single APK override (helps split apps like KUKU)
                java.util.ArrayList<String> nameList = new java.util.ArrayList<>();
                nameList.add(app.getPackageName() + "-merged.apk");
                nameList.add(app.getPackageName() + ".merged.apk");
                nameList.add(app.getPackageName() + "-merged-signed.apk");
                if ("com.vlv.aravali".equals(app.getPackageName())) {
                    nameList.add("KukuFM-merged.apk");
                    nameList.add("kukufm-merged.apk");
                }
                String[] names = nameList.toArray(new String[0]);
                java.io.File[] bases = new java.io.File[]{
                        new java.io.File(Environment.getExternalStorageDirectory(), "MT2"),
                        new java.io.File(Environment.getExternalStorageDirectory(), "Download"),
                        Environment.getExternalStorageDirectory(),
                        new java.io.File(Environment.getExternalStorageDirectory(), "Pairip"),
                        new java.io.File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + app.getPackageName()),
                        getExternalFilesDir(null),
                };
                for (java.io.File b : bases) {
                    if (b == null) continue;
                    for (String n : names) {
                        java.io.File c = new java.io.File(b, n);
                        if (c.isFile() && c.length() > 1024) { mergedOverride = c; break; }
                    }
                    if (mergedOverride != null) break;
                }
                if (mergedOverride != null) {
                    // Safety: ensure merged APK matches target package before installing
                    boolean matchesTarget = true;
                    try {
                        android.content.pm.PackageInfo mpi = getPackageManager().getPackageArchiveInfo(mergedOverride.getAbsolutePath(), 0);
                        if (mpi == null || mpi.packageName == null || !mpi.packageName.equals(app.getPackageName())) {
                            matchesTarget = false;
                        }
                    } catch (Throwable ignored) { matchesTarget = false; }
                    if (matchesTarget) {
                        final java.io.File mo = mergedOverride;
                        this.uiHandler.post(new Runnable() { @Override public void run() { MainActivity.this.updateDumpDialog(2, "Installing merged APK in VM..."); } });
                        try { installResult = BlackBoxCore.get().installPackageAsUser(mo.getAbsolutePath(), 0); } catch (Throwable ignored) {}
                    } else {
                        mergedOverride = null;
                    }
                }
                if ((installResult == null || !installResult.success) && !isSplit && pi != null && pi.applicationInfo != null && pi.applicationInfo.sourceDir != null) {
                    try { installResult = BlackBoxCore.get().installPackageAsUser(pi.applicationInfo.sourceDir, 0); } catch (Throwable ignored) {}
                }
                // For splits, prefer merged override; if none or failed, try base path then package-name install as last resort
                if ((installResult == null || !installResult.success) && isSplit && pi != null && pi.applicationInfo != null && pi.applicationInfo.sourceDir != null) {
                    try { installResult = BlackBoxCore.get().installPackageAsUser(pi.applicationInfo.sourceDir, 0); } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
            if (installResult == null || !installResult.success) {
                try { installResult = BlackBoxCore.get().installPackageAsUser(app.getPackageName(), 0); } catch (Throwable ignored) {}
            }
            if (installResult == null || !installResult.success) {
                String msg = (installResult != null && installResult.msg != null && !installResult.msg.trim().isEmpty())
                        ? installResult.msg : "Install failed (BlackBox VM could not install the app).";
                try {
                    android.content.pm.PackageInfo pi2 = getPackageManager().getPackageInfo(app.getPackageName(), 0);
                    if (pi2 != null && pi2.applicationInfo != null && pi2.applicationInfo.splitSourceDirs != null && pi2.applicationInfo.splitSourceDirs.length > 0) {
                        msg += " [Split APK detected. Place a merged single APK at /sdcard/MT2/" + app.getPackageName() + "-merged.apk (or KukuFM-merged.apk) and retry.]";
                    }
                } catch (Throwable ignored) {}
                File fallback = existingDump;
                if (fallback != null && fallback.isFile()) {
                    try {
                        File restored = new File(getInternalDumpDir(app.getPackageName()), "pairip_dump.json");
                        FileUtils.copyFile(fallback, restored);
                        fallback = restored;
                    } catch (Exception ignored) { fallback = existingDump; }
                } else {
                    fallback = findExistingDump(app.getPackageName());
                }
                final String finalMsg = msg;
                final File finalFallback = fallback;
                this.uiHandler.post(new Runnable() {
                    @Override public void run() {
                        MainActivity.this.handleInstallFailedWithFallback(app, finalMsg, finalFallback);
                    }
                });
                return;
            }
            app.setInstalled(true);
            this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.m126lambda$startDumpFlow$5$comrevdexaantikactivityMainActivity();
                }
            });
        }
        this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m127lambda$startDumpFlow$6$comrevdexaantikactivityMainActivity(app);
            }
        });
    }

    private File findExistingDump(String packageName) {
        File internal = new File(getInternalDumpDir(packageName), "pairip_dump.json");
        if (internal.isFile() && internal.length() > 0) return internal;
        File external = new File(getExternalOutputDir(packageName), "pairip.json");
        if (external.isFile() && external.length() > 0) return external;
        // common alternate locations
        File alt = new File(Environment.getExternalStorageDirectory(), "Pairip/" + packageName + "/pairip.json");
        if (alt.isFile() && alt.length() > 0) return alt;
        File alt2 = new File(Environment.getExternalStorageDirectory(), "MT2/" + packageName + "/pairip.json");
        if (alt2.isFile() && alt2.length() > 0) return alt2;
        return null;
    }

    /* Offer to patch using an existing dump JSON when BlackBox install fails. */
    private void handleInstallFailedWithFallback(final AppAdapter.AppItem app, String msg, final File dumpFile) {
        AlertDialog d = this.dumpDialog;
        if (d != null) { try { d.dismiss(); } catch (Exception ignored) {} }
        this.dumpDialog = null;
        this.activeDumpPackage = null;
        if (this.dumpStatusPoller != null) this.uiHandler.removeCallbacks(this.dumpStatusPoller);

        if (dumpFile != null && dumpFile.isFile()) {
            new AlertDialog.Builder(this)
                .setTitle("VM install failed")
                .setMessage(msg + "\n\nExisting dump found:\n" + dumpFile.getAbsolutePath() + "\n\nChoose how to continue:")
                .setPositiveButton("Patch with found dump", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        activeDumpPackage = app.getPackageName();
                        dumpStartTimeMs = System.currentTimeMillis();
                        showDumpDialog(app);
                        updateDumpDialog(10, "Using existing dump JSON...");
                        try {
                            File internal = new File(getInternalDumpDir(app.getPackageName()), "pairip_dump.json");
                            if (!dumpFile.getAbsolutePath().equals(internal.getAbsolutePath())) {
                                FileUtils.copyFile(dumpFile, internal);
                            }
                            startPatchFromDump(app, internal);
                        } catch (Exception e) {
                            m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity("Failed to use dump: " + e.getMessage());
                        }
                    }
                })
                .setNeutralButton("Select dump JSON", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        openDumpJsonPicker(app);
                    }
                })
                .setNegativeButton("Cancel", (DialogInterface.OnClickListener) null)
                .show();
        } else {
            new AlertDialog.Builder(this)
                .setTitle("VM install failed")
                .setMessage(msg + "\n\nBlackBox VM cannot install/dump on this device. You can patch without VM by selecting an existing pairip dump JSON (pairip.json / pairip_dump.json).")
                .setPositiveButton("Select dump JSON", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        openDumpJsonPicker(app);
                    }
                })
                .setNegativeButton("Cancel", (DialogInterface.OnClickListener) null)
                .show();
        }
    }

    private void openDumpJsonPicker(AppAdapter.AppItem app) {
        this.pendingImportApp = app;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "*/*"});
            startActivityForResult(Intent.createChooser(intent, "Select pairip dump JSON"), REQ_IMPORT_DUMP_JSON);
        } catch (Exception e) {
            t(this, "Cannot open file picker: " + e.getMessage());
            this.pendingImportApp = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT_DUMP_JSON) {
            final AppAdapter.AppItem app = this.pendingImportApp;
            this.pendingImportApp = null;
            if (resultCode != RESULT_OK || data == null || data.getData() == null || app == null) {
                return;
            }
            final Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            activeDumpPackage = app.getPackageName();
            dumpStartTimeMs = System.currentTimeMillis();
            showDumpDialog(app);
            updateDumpDialog(10, "Importing dump JSON...");
            dumpExecutor.execute(new Runnable() {
                @Override public void run() {
                    try {
                        File internal = new File(getInternalDumpDir(app.getPackageName()), "pairip_dump.json");
                        if (internal.getParentFile() != null) internal.getParentFile().mkdirs();
                        java.io.InputStream in = getContentResolver().openInputStream(uri);
                        if (in == null) throw new IOException("Cannot read selected file");
                        try (java.io.InputStream is = in; java.io.OutputStream os = new java.io.FileOutputStream(internal)) {
                            byte[] buf = new byte[8192]; int r; while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                        }
                        uiHandler.post(new Runnable() {
                            @Override public void run() {
                                updateDumpDialog(20, "Dump imported. Starting patch...");
                                startPatchFromDump(app, internal);
                            }
                        });
                    } catch (final Exception e) {
                        uiHandler.post(new Runnable() {
                            @Override public void run() {
                                m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity("Failed to import dump: " + e.getMessage());
                            }
                        });
                    }
                }
            });
        }
    }

    /* JADX INFO: renamed from: lambda$startDumpFlow$3$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m124lambda$startDumpFlow$3$comrevdexaantikactivityMainActivity() {
        updateDumpDialog(2, "Installing in VM... 2%");
    }

    /* JADX INFO: renamed from: lambda$startDumpFlow$5$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m126lambda$startDumpFlow$5$comrevdexaantikactivityMainActivity() {
        this.adapter.notifyDataSetChanged();
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX INFO: renamed from: launchDump, reason: merged with bridge method [inline-methods] */
    public void m127lambda$startDumpFlow$6$comrevdexaantikactivityMainActivity(AppAdapter.AppItem app) {
        if (!app.getPackageName().equals(this.activeDumpPackage)) {
            return;
        }
        updateDumpDialog(3, "Launching dumper... 3%");
        boolean launched = BlackBoxCore.get().launchApk(app.getPackageName(), 0);
        refreshList();
        if (!launched) {
            m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity("Unable to start the dumper.");
        } else {
            startDumpStatusPolling(app);
        }
    }

    /* JADX INFO: renamed from: com.revdex.aantik.activity.MainActivity$2, reason: invalid class name */
    class AnonymousClass2 implements Runnable {
        final /* synthetic */ AppAdapter.AppItem val$app;

        AnonymousClass2(AppAdapter.AppItem appItem) {
            this.val$app = appItem;
        }

        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.dumpDialog != null && MainActivity.this.activeDumpPackage != null) {
                long elapsed = System.currentTimeMillis() - MainActivity.this.dumpStartTimeMs;
                if (elapsed > MainActivity.DUMP_TIMEOUT_MS) {
                    File usable = MainActivity.this.resolveBestUsableDump(this.val$app.getPackageName());
                    if (usable != null) {
                        MainActivity.this.updateDumpDialog(20, "Dump stalled; using captured dump...");
                        MainActivity.this.beginPatchSession(this.val$app);
                    } else {
                        MainActivity.this.m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity("Dump timed out.");
                    }
                    return;
                }
                if (MainActivity.this.dumpStatusReadInFlight) {
                    MainActivity.this.uiHandler.postDelayed(this, 350L);
                    return;
                }
                MainActivity.this.dumpStatusReadInFlight = true;
                ExecutorService executorService = MainActivity.this.dumpExecutor;
                final AppAdapter.AppItem appItem = this.val$app;
                executorService.execute(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$2$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        AnonymousClass2.this.m130lambda$run$1$comrevdexaantikactivityMainActivity$2(appItem);
                    }
                });
            }
        }

        /* JADX INFO: renamed from: lambda$run$1$com-revdex-aantik-activity-MainActivity$2, reason: not valid java name */
        /* synthetic */ void m130lambda$run$1$comrevdexaantikactivityMainActivity$2(final AppAdapter.AppItem app) {
            final DumpStatus status = MainActivity.this.readDumpStatus(app.getPackageName());
            MainActivity.this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$2$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    AnonymousClass2.this.m129lambda$run$0$comrevdexaantikactivityMainActivity$2(app, status);
                }
            });
        }

        /* JADX INFO: renamed from: lambda$run$0$com-revdex-aantik-activity-MainActivity$2, reason: not valid java name */
        /* synthetic */ void m129lambda$run$0$comrevdexaantikactivityMainActivity$2(AppAdapter.AppItem app, DumpStatus status) {
            MainActivity.this.dumpStatusReadInFlight = false;
            if (MainActivity.this.dumpDialog == null || MainActivity.this.activeDumpPackage == null || !app.getPackageName().equals(MainActivity.this.activeDumpPackage)) {
                return;
            }
            long now = System.currentTimeMillis();
            if (status == null) {
                long elapsed2 = now - MainActivity.this.dumpStartTimeMs;
                File usable = MainActivity.this.resolveBestUsableDump(app.getPackageName());
                if (usable != null && elapsed2 > 15000) {
                    MainActivity.this.updateDumpDialog(20, "Using available dump JSON...");
                    MainActivity.this.beginPatchSession(app);
                    return;
                }
                if (elapsed2 > 120000) {
                    MainActivity.this.m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity(
                        "Unable to start dumper in VM (no status after 120s). Target app may have crashed (common with PairIP/native checks). Try again, or import pairip_dump.json manually.");
                    return;
                }
                MainActivity.this.updateDumpDialog(3, "Launching dumper... 3%");
                MainActivity.this.uiHandler.postDelayed(MainActivity.this.dumpStatusPoller, 350L);
            } else {
                // track progress/status changes to detect stalled VM (target app died but status left as running)
                try {
                    File sf = MainActivity.this.resolveDumpFile(app.getPackageName(), "pairip_status.json");
                    long mtime = (sf != null && sf.exists()) ? sf.lastModified() : -1;
                    int sig = status.progress * 100000 + status.processedEntries;
                    if (mtime != MainActivity.this.dumpLastStatusMtime || sig != MainActivity.this.dumpLastProgressValue) {
                        MainActivity.this.dumpLastStatusMtime = mtime;
                        MainActivity.this.dumpLastProgressValue = sig;
                        MainActivity.this.dumpLastProgressChangeMs = now;
                    }
                } catch (Throwable ignored) {}
                if (status.isFinished()) {
                    if ("done".equals(status.state)) {
                        MainActivity.this.beginPatchSession(app);
                        return;
                    } else {
                        File usableErr = MainActivity.this.resolveBestUsableDump(app.getPackageName());
                        if (usableErr != null) {
                            MainActivity.this.updateDumpDialog(20, "Using captured dump JSON...");
                            MainActivity.this.beginPatchSession(app);
                            return;
                        }
                        MainActivity mainActivity = MainActivity.this;
                        mainActivity.m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity(mainActivity.resolveDumpMessage(status));
                        return;
                    }
                }
                int progress = Math.max(1, status.progress);
                File usableStall = MainActivity.this.resolveBestUsableDump(app.getPackageName());
                long sinceChange = now - MainActivity.this.dumpLastProgressChangeMs;
                if (usableStall != null && sinceChange > DUMP_STALL_USE_MS) {
                    MainActivity.this.updateDumpDialog(progress, "Dump stalled; using captured dump (" + progress + "%)...");
                    MainActivity.this.beginPatchSession(app);
                    return;
                }
                if (usableStall == null && sinceChange > 180000) {
                    MainActivity.this.m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity(
                        "Dump stalled for 180s with no usable dump. Target likely crashed or PairIP blocked decryption in VM. Check logcat for PairipScanner/libpairipcore, then retry.");
                    return;
                }
                MainActivity.this.updateDumpDialog(progress, "Dumping JSON... " + progress + "%");
                MainActivity.this.uiHandler.postDelayed(MainActivity.this.dumpStatusPoller, 350L);
            }
        }
    }

    private void startDumpStatusPolling(AppAdapter.AppItem app) {
        stopDumpStatusPolling();
        AnonymousClass2 anonymousClass2 = new AnonymousClass2(app);
        this.dumpStatusPoller = anonymousClass2;
        this.uiHandler.postDelayed(anonymousClass2, 350L);
    }

    private void stopDumpStatusPolling() {
        Runnable runnable = this.dumpStatusPoller;
        if (runnable != null) {
            this.uiHandler.removeCallbacks(runnable);
            this.dumpStatusPoller = null;
        }
        this.dumpStatusReadInFlight = false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void beginPatchSession(final AppAdapter.AppItem app) {
        stopDumpStatusPolling();
        updateDumpDialog(1, "JSON dump complete. Preparing patch...");
        File dumpFile = resolveBestUsableDump(app.getPackageName());
        if (dumpFile == null || !dumpFile.isFile()) {
            dumpFile = resolveDumpFile(app.getPackageName(), "pairip_dump.json");
        }
        final File finalDumpFile = dumpFile;
        if (finalDumpFile == null || !finalDumpFile.isFile()) {
            m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity("Dump JSON not found. Try dumping again or import pairip_dump.json manually.");
            return;
        }
        SharedPreferences sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        final boolean dumpOnly = sp.getBoolean("dumpPairipOnly", false);
        this.dumpExecutor.execute(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m113xac9d956(dumpOnly, app, finalDumpFile);
            }
        });
    }

    /** Start patching directly from an existing dump file (fallback when VM dump unavailable). */
    private void startPatchFromDump(final AppAdapter.AppItem app, final File dumpFile) {
        stopDumpStatusPolling();
        SharedPreferences sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        final boolean dumpOnly = sp.getBoolean("dumpPairipOnly", false);
        this.dumpExecutor.execute(new Runnable() {
            @Override public void run() {
                MainActivity.this.m113xac9d956(dumpOnly, app, dumpFile);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$beginPatchSession$13$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m113xac9d956(boolean dumpOnly, final AppAdapter.AppItem app, final File dumpFile) {
        try {
            if (dumpOnly) {
                File outputDir = getExternalOutputDir(app.getPackageName());
                if (!outputDir.exists() && !outputDir.mkdirs()) {
                    throw new IOException("Unable to create output directory: " + outputDir.getAbsolutePath());
                }
                File targetJson = new File(outputDir, "pairip.json");
                FileUtils.copyFile(dumpFile, targetJson);
                this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda16
                    @Override // java.lang.Runnable
                    public final void run() {
                        MainActivity.this.m114xf22c9818(app, dumpFile);
                    }
                });
                return;
            }
            final File outputFile = PairipPatchPipeline.patchInstalledPackage(this, app.getPackageName(), app.getSourceApkPath(), app.getSplitApkPaths(), dumpFile, getExternalOutputDir(app.getPackageName()), new PairipPatchPipeline.ProgressCallback() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda17
                @Override // com.antik.PairipPatchPipeline.ProgressCallback
                public final void onProgress(int i, String str) {
                    MainActivity.this.m110x64e95853(app, i, str);
                }
            });
            this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda18
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.m111xf1898354(app, dumpFile, outputFile);
                }
            });
        } catch (Exception e) {
            final String message = e.getMessage() != null ? e.getMessage() : "Patch failed.";
            this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda19
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity(message);
                }
            });
        }
    }

    /* JADX INFO: renamed from: lambda$beginPatchSession$8$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m114xf22c9818(AppAdapter.AppItem app, File dumpFile) {
        completePatchSession(app.getPackageName(), dumpFile, null);
    }

    /* JADX INFO: renamed from: lambda$beginPatchSession$10$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m110x64e95853(final AppAdapter.AppItem app, final int progress, final String message) {
        this.uiHandler.post(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m115x7eccc319(app, progress, message);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$beginPatchSession$9$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m115x7eccc319(AppAdapter.AppItem app, int progress, String message) {
        if (this.dumpDialog == null || this.activeDumpPackage == null || !app.getPackageName().equals(this.activeDumpPackage)) {
            return;
        }
        updateDumpDialog(progress, message);
    }

    /* JADX INFO: renamed from: lambda$beginPatchSession$11$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m111xf1898354(AppAdapter.AppItem app, File dumpFile, File outputFile) {
        completePatchSession(app.getPackageName(), dumpFile, outputFile);
    }

    private void completePatchSession(String packageName, File dumpFile, File outputFile) {
        this.activeDumpPackage = null;
        this.dumpStartTimeMs = 0L;
        dismissDumpDialog();
        refreshList();
        showPatchSuccessDialog(packageName, dumpFile, outputFile);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX INFO: renamed from: failDump, reason: merged with bridge method [inline-methods] and merged with bridge method [inline-methods] */
    public void m125lambda$startDumpFlow$4$comrevdexaantikactivityMainActivity(String message) {
        stopDumpStatusPolling();
        this.activeDumpPackage = null;
        this.dumpStartTimeMs = 0L;
        dismissDumpDialog();
        showErrorDialog(message);
    }

    private void showDumpDialog(AppAdapter.AppItem app) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(1);
        int padding = dp(20);
        container.setPadding(padding, padding, padding, padding);
        TextView textView = new TextView(this);
        this.dumpMessageView = textView;
        textView.setTextSize(15.0f);
        this.dumpMessageView.setTextColor(Color.parseColor("#757575"));
        this.dumpMessageView.setText("Preparing dump...");
        container.addView(this.dumpMessageView, new LinearLayout.LayoutParams(-1, -2));
        ProgressBar progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        this.dumpProgressBar = progressBar;
        progressBar.setMax(100);
        this.dumpProgressBar.setProgress(1);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(-1, -2);
        progressParams.topMargin = dp(14);
        container.addView(this.dumpProgressBar, progressParams);
        AlertDialog alertDialogCreate = new AlertDialog.Builder(this).setTitle(app.getAppName()).setView(container).setCancelable(false).create();
        this.dumpDialog = alertDialogCreate;
        alertDialogCreate.setCanceledOnTouchOutside(false);
        this.dumpDialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda13
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                MainActivity.this.m123lambda$showDumpDialog$14$comrevdexaantikactivityMainActivity(dialogInterface);
            }
        });
        this.dumpDialog.show();
    }

    /* JADX INFO: renamed from: lambda$showDumpDialog$14$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m123lambda$showDumpDialog$14$comrevdexaantikactivityMainActivity(DialogInterface dialog) {
        stopDumpStatusPolling();
        this.activeDumpPackage = null;
        this.dumpStartTimeMs = 0L;
        this.dumpDialog = null;
        this.dumpProgressBar = null;
        this.dumpMessageView = null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateDumpDialog(int progress, String message) {
        if (this.dumpDialog == null) {
            return;
        }
        ProgressBar progressBar = this.dumpProgressBar;
        if (progressBar != null) {
            progressBar.setProgress(Math.max(1, Math.min(100, progress)));
        }
        TextView textView = this.dumpMessageView;
        if (textView != null) {
            textView.setText(message);
        }
    }

    private void dismissDumpDialog() {
        AlertDialog alertDialog = this.dumpDialog;
        if (alertDialog == null) {
            return;
        }
        alertDialog.dismiss();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String resolveDumpMessage(DumpStatus status) {
        if ("error".equals(status.state)) {
            return status.message.isEmpty() ? "Process failed." : status.message;
        }
        if ("done".equals(status.state)) {
            return "Dump complete";
        }
        return "Dumping JSON...";
    }

    private boolean isUsableDumpJson(File f) {
        if (f == null || !f.isFile() || f.length() < 16) return false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            StringBuilder b = new StringBuilder();
            char[] buf = new char[4096];
            int r = reader.read(buf);
            if (r <= 0) return false;
            b.append(buf, 0, r);
            // quick sanity: JSON object/array start
            String s = b.toString().trim();
            return s.startsWith("{") || s.startsWith("[");
        } catch (Exception e) {
            return false;
        }
    }

    private File resolveBestUsableDump(String packageName) {
        File[] candidates = new File[] {
            resolveDumpFile(packageName, "pairip_dump.json"),
            new File(getInternalDumpDir(packageName), "pairip_dump.json"),
            new File(getExternalFilesDir(null), "Pairip/" + packageName + "/pairip_dump.json"),
            new File(Environment.getExternalStorageDirectory(), "Pairip/" + packageName + "/pairip_dump.json"),
            new File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + packageName + "/pairip_dump.json"),
            new File(Environment.getExternalStorageDirectory(), "MT2/Pairip/" + packageName + "/pairip_dump.json"),
            new File(getExternalOutputDir(packageName), "pairip.json"),
            findExistingDump(packageName)
        };
        File best = null;
        for (File c : candidates) {
            if (isUsableDumpJson(c)) {
                if (best == null || c.length() > best.length()) best = c;
            }
        }
        return best;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public DumpStatus readDumpStatus(String packageName) {
        File statusFile = resolveDumpFile(packageName, "pairip_status.json");
        if (statusFile == null || !statusFile.exists()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(statusFile), StandardCharsets.UTF_8))) {
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            JSONObject jsonObject = new JSONObject(builder.toString());
            return DumpStatus.fromJson(jsonObject);
        } catch (Exception e) {
            return null;
        }
    }

    private File resolveDumpFile(String packageName, String name) {
        File[] candidates = new File[] {
            new File(getInternalDumpDir(packageName), name),
            new File(getExternalFilesDir(null), "Pairip/" + packageName + "/" + name),
            new File(Environment.getExternalStorageDirectory(), "Pairip/" + packageName + "/" + name),
            new File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + packageName + "/" + name),
            new File(Environment.getExternalStorageDirectory(), "MT2/Pairip/" + packageName + "/" + name)
        };
        File best = null;
        for (File c : candidates) {
            if (c != null && c.isFile()) {
                if (best == null || c.length() > best.length()) best = c;
            }
        }
        if (best != null) return best;
        // return best candidate path for existence checks/writes context
        return candidates[0];
    }

    private void clearDumpFiles(String packageName) {
        File internalDir = getInternalDumpDir(packageName);
        if (!internalDir.exists()) {
            internalDir.mkdirs();
        }
        deleteIfExists(new File(internalDir, "pairip_dump.json"));
        deleteIfExists(new File(internalDir, "pairip_status.json"));
        deleteIfExists(new File(new File(getExternalFilesDir(null), "Pairip/" + packageName), "pairip_dump.json"));
        deleteIfExists(new File(new File(getExternalFilesDir(null), "Pairip/" + packageName), "pairip_status.json"));
        deleteIfExists(new File(new File(Environment.getExternalStorageDirectory(), "Pairip/" + packageName), "pairip_dump.json"));
        deleteIfExists(new File(new File(Environment.getExternalStorageDirectory(), "Pairip/" + packageName), "pairip_status.json"));
        deleteIfExists(new File(new File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + packageName), "pairip_dump.json"));
        deleteIfExists(new File(new File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + packageName), "pairip_status.json"));
        File externalDir = getExternalOutputDir(packageName);
        if (!externalDir.exists()) {
            externalDir.mkdirs();
        }
        deleteIfExists(new File(externalDir, packageName + "_patched.apk"));
    }

    private File getInternalDumpDir(String packageName) {
        return new File(getFilesDir(), "Pairip/" + packageName);
    }

    private File getExternalOutputDir(String packageName) {
        SharedPreferences sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        boolean useDefault = sp.getBoolean("useDefaultPath", true);
        String folder = useDefault ? "MT2" : sp.getString("customPath", "Pairip");
        return new File(Environment.getExternalStorageDirectory(), folder + InternalZipConstants.ZIP_FILE_SEPARATOR + packageName);
    }

    private void deleteIfExists(File file) {
        if (file.exists()) {
            file.delete();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showPatchSuccessDialog(String packageName, File dumpFile, File outputFile) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("Process completed").setPositiveButton("CONFIRM", (DialogInterface.OnClickListener) null);
        if (outputFile != null) {
            builder.setMessage("Repack :\n" + outputFile.getAbsolutePath());
        } else {
            builder.setMessage("Dump JSON :\n" + new File(getExternalOutputDir(packageName), "pairip.json").getAbsolutePath());
        }
        builder.show();
    }

    private void showErrorDialog(String message) {
        new AlertDialog.Builder(this).setTitle("Process failed").setMessage(message).setPositiveButton("OK", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void loadUserApps() {
        SharedPreferences sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        final boolean filterPairIP = sp.getBoolean("show_all_apps", true);
        new Thread(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m117lambda$loadUserApps$16$comrevdexaantikactivityMainActivity(filterPairIP);
            }
        }).start();
    }

    /* JADX INFO: renamed from: lambda$loadUserApps$16$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m117lambda$loadUserApps$16$comrevdexaantikactivityMainActivity(boolean filterPairIP) {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> installedApps = pm.getInstalledApplications(128);
        final List<AppAdapter.AppItem> filteredList = new ArrayList<>();
        String self = getPackageName();
        for (ApplicationInfo appInfo : installedApps) {
            if ((appInfo.flags & 1) != 0) continue; // skip system
            if (self.equals(appInfo.packageName)) continue;
            boolean isPairIP = isPairipProtectedApp(appInfo);
            // filterPairIP=true => show detected PairIP apps; false => show all user apps
            if (!filterPairIP || isPairIP) {
                addAppToList(pm, appInfo, filteredList);
            }
        }
        runOnUiThread(new Runnable() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.m116lambda$loadUserApps$15$comrevdexaantikactivityMainActivity(filteredList);
            }
        });
    }

    private boolean isPairipProtectedApp(ApplicationInfo appInfo) {
        try {
            if ("com.pairip.application.Application".equals(appInfo.className)) return true;
        } catch (Throwable ignored) {}
        // quick manifest/application checks via meta/component hints are limited here; scan apk for strong markers
        try {
            java.util.List<String> apks = new java.util.ArrayList<>();
            if (appInfo.sourceDir != null) apks.add(appInfo.sourceDir);
            if (appInfo.splitSourceDirs != null) {
                for (String s : appInfo.splitSourceDirs) if (s != null) apks.add(s);
            }
            for (String apkPath : apks) {
                if (apkHasPairipMarkers(apkPath)) return true;
            }
        } catch (Throwable ignored) {}
        // native lib dir hint
        try {
            if (appInfo.nativeLibraryDir != null) {
                File nd = new File(appInfo.nativeLibraryDir);
                if (nd.isDirectory()) {
                    File[] fs = nd.listFiles();
                    if (fs != null) {
                        for (File f : fs) {
                            String n = f.getName();
                            if (n != null && n.contains("pairipcore")) return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean apkHasPairipMarkers(String apkPath) {
        if (apkPath == null) return false;
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(apkPath);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            int checked = 0;
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                String n = e.getName();
                if (n == null) continue;
                // native core lib (any abi/split)
                if (n.endsWith("/libpairipcore.so") || n.equals("libpairipcore.so") || n.contains("libpairipcore")) return true;
                // common PairIP class markers in dex (names appear in dex string pool; cheap heuristic: entry names won't show, so check specific known filenames/assets)
                if (n.startsWith("assets/") && n.toLowerCase().contains("pairip")) return true;
                if (n.equals("classes.dex") || n.startsWith("classes") && n.endsWith(".dex")) {
                    // lightweight: scan dex bytes for "pairipcore" / "com/pairip" string refs
                    if (e.getSize() > 0 && e.getSize() < 25_000_000) {
                        try (java.io.InputStream is = zf.getInputStream(e)) {
                            if (streamContainsMarker(is, e.getSize())) return true;
                        } catch (Throwable ignored) {}
                    }
                }
                // avoid scanning too many non-dex entries
                if (++checked > 4000) break;
            }
        } catch (Throwable ignored) {
        } finally {
            if (zf != null) try { zf.close(); } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean streamContainsMarker(java.io.InputStream is, long size) {
        try {
            byte[] needle1 = "libpairipcore".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] needle2 = "com/pairip".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] needle3 = "pairip/license".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] buf = new byte[8192];
            // simple rolling search with overlap
            byte[] prev = new byte[32];
            int prevLen = 0;
            int r;
            while ((r = is.read(buf)) != -1) {
                if (indexOf(buf, r, needle1, prev, prevLen) >= 0) return true;
                if (indexOf(buf, r, needle2, prev, prevLen) >= 0) return true;
                if (indexOf(buf, r, needle3, prev, prevLen) >= 0) return true;
                int keep = Math.min(31, r);
                System.arraycopy(buf, r - keep, prev, 0, keep);
                prevLen = keep;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private int indexOf(byte[] buf, int len, byte[] needle, byte[] prev, int prevLen) {
        if (needle.length == 0) return 0;
        // search in prev+buf window
        int total = prevLen + len;
        // build temp window only conceptually by checking boundary; for simplicity scan buf and boundary
        // boundary
        for (int start = Math.max(0, prevLen - needle.length + 1); start < prevLen; start++) {
            int j = 0;
            int i = start;
            while (j < needle.length) {
                byte b = (i < prevLen) ? prev[i] : buf[i - prevLen];
                if (b != needle[j]) break;
                i++; j++;
            }
            if (j == needle.length) return start - prevLen;
        }
        // in buf
        outer: for (int i = 0; i <= len - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (buf[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    /* JADX INFO: renamed from: lambda$loadUserApps$15$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m116lambda$loadUserApps$15$comrevdexaantikactivityMainActivity(List filteredList) {
        this.appList.clear();
        this.appList.addAll(filteredList);
        this.fullAppList.clear();
        this.fullAppList.addAll(filteredList);
        this.adapter.notifyDataSetChanged();
        this.swipeRefresh.setRefreshing(false);
    }

    private void addAppToList(PackageManager pm, ApplicationInfo appInfo, List<AppAdapter.AppItem> list) {
        String name = appInfo.loadLabel(pm).toString();
        String packageName = appInfo.packageName;
        Drawable icon = appInfo.loadIcon(pm);
        boolean installed = BlackBoxCore.get().isInstalled(packageName, 0);
        list.add(new AppAdapter.AppItem(name, packageName, icon, installed, appInfo.sourceDir, appInfo.splitSourceDirs));
    }

    private void refreshList() {
        for (AppAdapter.AppItem item : this.appList) {
            item.setInstalled(BlackBoxCore.get().isInstalled(item.getPackageName(), 0));
        }
        this.adapter.notifyDataSetChanged();
    }

    private void reqStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Android 11 R changes").setMessage("Android 11 introduce a new file-management way called \"Scoped Storage\". You need to grant a special permission!").setPositiveButton("OK", new DialogInterface.OnClickListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda14
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    MainActivity.this.m119x7cf5cc6b(dialogInterface, i);
                }
            }).setNegativeButton("CANCLE", (DialogInterface.OnClickListener) null).setNeutralButton("NOT REMIND", new DialogInterface.OnClickListener() { // from class: com.revdex.aantik.activity.MainActivity$$ExternalSyntheticLambda15
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    MainActivity.this.m120x995f76c(dialogInterface, i);
                }
            }).create();
            if (!getSharedPreferences(TypeBlock.NAME_config, 0).getBoolean("permissionNotRemind", false)) {
                dialog.show();
                return;
            }
            return;
        }
        if (Build.VERSION.SDK_INT < 30 && ContextCompat.checkSelfPermission(this, "android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
            ActivityCompat.requestPermissions(this, new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 100);
        }
    }

    /* JADX INFO: renamed from: lambda$reqStoragePermission$17$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m119x7cf5cc6b(DialogInterface dia, int which) {
        Intent intent = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION");
        intent.setData(Uri.parse(new StringBuffer().append("package:").append(getPackageName()).toString()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            e.printStackTrace();
            startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
        }
    }

    /* JADX INFO: renamed from: lambda$reqStoragePermission$18$com-revdex-aantik-activity-MainActivity, reason: not valid java name */
    /* synthetic */ void m120x995f76c(DialogInterface dia, int which) {
        getSharedPreferences(TypeBlock.NAME_config, 0).edit().putBoolean("permissionNotRemind", true).apply();
    }

    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, android.app.Activity
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100) {
            if (grantResults.length > 0 && grantResults[0] == 0) {
                t(this, "Storage permission granted");
            } else {
                t(this, "Storage permission denied");
            }
        }
    }

    @Override // androidx.appcompat.app.AppCompatActivity, androidx.fragment.app.FragmentActivity, android.app.Activity
    protected void onDestroy() {
        stopDumpStatusPolling();
        this.dumpExecutor.shutdownNow();
        super.onDestroy();
    }

    private static void t(Context context, String text) {
        TextView aa = new TextView(context);
        aa.setText(text);
        aa.setPadding(20, 10, 20, 10);
        aa.setTextSize(15.0f);
        aa.setTextColor(Color.parseColor("#303030"));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor("#FAFAFA"));
        gd.setCornerRadii(new float[]{10.0f, 10.0f, 0.0f, 0.0f, 10.0f, 10.0f, 0.0f, 0.0f});
        gd.setStroke(4, Color.parseColor("#303030"), 2.0f, 2.0f);
        aa.setBackground(gd);
        Toast rrr = new Toast(context);
        rrr.setDuration(1);
        rrr.setView(aa);
        rrr.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class DumpStatus {
        private final String message;
        private final int progress;
        private final String state;
        final int processedEntries;

        private DumpStatus(String state, int progress, String message, int processedEntries) {
            this.state = state;
            this.progress = progress;
            this.message = message;
            this.processedEntries = processedEntries;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public boolean isFinished() {
            return "done".equals(this.state) || "error".equals(this.state);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public static DumpStatus fromJson(JSONObject jsonObject) {
            return new DumpStatus(jsonObject.optString("state"), jsonObject.optInt(NotificationCompat.CATEGORY_PROGRESS), jsonObject.optString("message"), jsonObject.optInt("processedEntries", 0));
        }
    }
}
