package top.niunaijun.blackbox;

import android.content.Context;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/** Compile-time stub; runtime provided by integrated original BlackBox dex. */
public class BlackBoxCore {
    private static final BlackBoxCore S = new BlackBoxCore();
    public static BlackBoxCore get() { return S; }

    public void doAttachBaseContext(Context base, ClientConfiguration config) {}
    public void doCreate() {}

    public InstallResult installPackageAsUser(String packageName, int userId) {
        return new InstallResult();
    }
    public InstallResult installPackageAsUser(java.io.File apk, int userId) {
        return installPackageAsUser(apk != null ? apk.getAbsolutePath() : null, userId);
    }
    public void uninstallPackageAsUser(String packageName, int userId) {}
    public boolean launchApk(String packageName, int userId) { return false; }
    public boolean isInstalled(String packageName, int userId) { return false; }
}
