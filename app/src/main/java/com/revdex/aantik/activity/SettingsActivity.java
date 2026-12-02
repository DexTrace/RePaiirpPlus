package com.revdex.aantik.activity;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import com.reandroid.arsc.chunk.TypeBlock;
import com.revdex.aantik.R;
import top.niunaijun.blackbox.core.system.pm.Settings;

/* JADX INFO: loaded from: classes3.dex */
public class SettingsActivity extends AppCompatActivity {
    private View layoutCustomPath;
    private SharedPreferences sp;
    private SwitchCompat switchDefaultPath;
    private SwitchCompat switchDumpOnly;
    private TextView tvCustomPath;

    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        this.sp = getSharedPreferences(TypeBlock.NAME_config, 0);
        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(Settings.TAG);
        }
        toolbar.setNavigationOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.activity.SettingsActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.m131lambda$onCreate$0$comrevdexaantikactivitySettingsActivity(view);
            }
        });
        this.switchDefaultPath = (SwitchCompat) findViewById(R.id.switchDefaultPath);
        this.switchDumpOnly = (SwitchCompat) findViewById(R.id.switchDumpOnly);
        this.tvCustomPath = (TextView) findViewById(R.id.tvCustomPath);
        this.layoutCustomPath = findViewById(R.id.layoutCustomPath);
        boolean isDefault = this.sp.getBoolean("useDefaultPath", true);
        this.switchDefaultPath.setChecked(isDefault);
        boolean isDumpOnly = this.sp.getBoolean("dumpPairipOnly", false);
        this.switchDumpOnly.setChecked(isDumpOnly);
        String currentFolder = this.sp.getString("customPath", "Pairip");
        this.tvCustomPath.setText(currentFolder);
        this.layoutCustomPath.setEnabled(!isDefault);
        this.tvCustomPath.setAlpha(isDefault ? 0.5f : 1.0f);
        this.switchDefaultPath.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.revdex.aantik.activity.SettingsActivity$$ExternalSyntheticLambda1
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                SettingsActivity.this.m132lambda$onCreate$1$comrevdexaantikactivitySettingsActivity(compoundButton, z);
            }
        });
        this.switchDumpOnly.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.revdex.aantik.activity.SettingsActivity$$ExternalSyntheticLambda2
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                SettingsActivity.this.m133lambda$onCreate$2$comrevdexaantikactivitySettingsActivity(compoundButton, z);
            }
        });
        this.layoutCustomPath.setOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.activity.SettingsActivity$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.m134lambda$onCreate$3$comrevdexaantikactivitySettingsActivity(view);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$onCreate$0$com-revdex-aantik-activity-SettingsActivity, reason: not valid java name */
    /* synthetic */ void m131lambda$onCreate$0$comrevdexaantikactivitySettingsActivity(View v) {
        finish();
    }

    /* JADX INFO: renamed from: lambda$onCreate$1$com-revdex-aantik-activity-SettingsActivity, reason: not valid java name */
    /* synthetic */ void m132lambda$onCreate$1$comrevdexaantikactivitySettingsActivity(CompoundButton buttonView, boolean isChecked) {
        this.sp.edit().putBoolean("useDefaultPath", isChecked).apply();
        this.layoutCustomPath.setEnabled(!isChecked);
        this.tvCustomPath.setAlpha(isChecked ? 0.5f : 1.0f);
    }

    /* JADX INFO: renamed from: lambda$onCreate$2$com-revdex-aantik-activity-SettingsActivity, reason: not valid java name */
    /* synthetic */ void m133lambda$onCreate$2$comrevdexaantikactivitySettingsActivity(CompoundButton buttonView, boolean isChecked) {
        this.sp.edit().putBoolean("dumpPairipOnly", isChecked).apply();
    }

    /* JADX INFO: renamed from: lambda$onCreate$3$com-revdex-aantik-activity-SettingsActivity, reason: not valid java name */
    /* synthetic */ void m134lambda$onCreate$3$comrevdexaantikactivitySettingsActivity(View v) {
        showEditPathDialog();
    }

    private void showEditPathDialog() {
        final EditText editText = new EditText(this);
        editText.setText(this.tvCustomPath.getText().toString());
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(1);
        int p = (int) (getResources().getDisplayMetrics().density * 20.0f);
        container.setPadding(p, p, p, p);
        container.addView(editText);
        new AlertDialog.Builder(this).setTitle("Custom Folder Name").setView(container).setPositiveButton("OK", new DialogInterface.OnClickListener() { // from class: com.revdex.aantik.activity.SettingsActivity$$ExternalSyntheticLambda4
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                SettingsActivity.this.m135xdbd8f935(editText, dialogInterface, i);
            }
        }).setNegativeButton("Cancel", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: renamed from: lambda$showEditPathDialog$4$com-revdex-aantik-activity-SettingsActivity, reason: not valid java name */
    /* synthetic */ void m135xdbd8f935(EditText editText, DialogInterface dialog, int which) {
        String newFolder = editText.getText().toString().trim();
        if (!newFolder.isEmpty()) {
            this.tvCustomPath.setText(newFolder);
            this.sp.edit().putString("customPath", newFolder).apply();
        }
    }
}
