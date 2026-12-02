package com.revdex.aantik;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

/* JADX INFO: loaded from: classes3.dex */
public class AppAdapter extends RecyclerView.Adapter<AppAdapter.AppViewHolder> {
    private final List<AppItem> appList;
    private final Context context;
    private final OnAppClickListener listener;

    public interface OnAppClickListener {
        void onAppClick(AppItem appItem);
    }

    public AppAdapter(Context context, List<AppItem> appList, OnAppClickListener listener) {
        this.context = context;
        this.appList = appList;
        this.listener = listener;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public AppViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(this.context).inflate(R.layout.cjump, parent, false);
        return new AppViewHolder(view);
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public void onBindViewHolder(AppViewHolder holder, int position) {
        final AppItem app = this.appList.get(position);
        holder.appIcon.setImageDrawable(app.getIcon());
        holder.appName.setText(app.getAppName());
        holder.appStatus.setText(app.isInstalled() ? "Installed in VM" : "Install and dump");
        holder.itemView.setOnClickListener(new View.OnClickListener() { // from class: com.revdex.aantik.AppAdapter$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                AppAdapter.this.m107lambda$onBindViewHolder$0$comrevdexaantikAppAdapter(app, view);
            }
        });
    }

    /* JADX INFO: renamed from: lambda$onBindViewHolder$0$com-revdex-aantik-AppAdapter, reason: not valid java name */
    /* synthetic */ void m107lambda$onBindViewHolder$0$comrevdexaantikAppAdapter(AppItem app, View v) {
        OnAppClickListener onAppClickListener = this.listener;
        if (onAppClickListener != null) {
            onAppClickListener.onAppClick(app);
        }
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public int getItemCount() {
        return this.appList.size();
    }

    static class AppViewHolder extends RecyclerView.ViewHolder {
        ImageView appIcon;
        TextView appName;
        TextView appStatus;

        AppViewHolder(View itemView) {
            super(itemView);
            this.appIcon = (ImageView) itemView.findViewById(R.id.appIcon);
            this.appName = (TextView) itemView.findViewById(R.id.appName);
            this.appStatus = (TextView) itemView.findViewById(R.id.appStatus);
        }
    }

    public static class AppItem {
        private String appName;
        private Drawable icon;
        private boolean installed;
        private String packageName;
        private String sourceApkPath;
        private String[] splitApkPaths;

        public AppItem(String appName, String packageName, Drawable icon, boolean installed, String sourceApkPath, String[] splitApkPaths) {
            this.appName = appName;
            this.packageName = packageName;
            this.icon = icon;
            this.installed = installed;
            this.sourceApkPath = sourceApkPath;
            this.splitApkPaths = splitApkPaths != null ? (String[]) splitApkPaths.clone() : new String[0];
        }

        public String getAppName() {
            return this.appName;
        }

        public String getPackageName() {
            return this.packageName;
        }

        public Drawable getIcon() {
            return this.icon;
        }

        public boolean isInstalled() {
            return this.installed;
        }

        public String getSourceApkPath() {
            return this.sourceApkPath;
        }

        public String[] getSplitApkPaths() {
            return (String[]) this.splitApkPaths.clone();
        }

        public void setInstalled(boolean installed) {
            this.installed = installed;
        }
    }
}
