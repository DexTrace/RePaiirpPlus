package com.antik.manifest;

import com.reandroid.apk.ApkModule;
import com.reandroid.app.AndroidManifest;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/* JADX INFO: loaded from: classes3.dex */
public class manifestP {
    public static void patch(ApkModule m) {
        AndroidManifestBlock mf = m.getAndroidManifest();
        if (mf == null) {
            return;
        }
        Boolean extractNativeLibs = mf.isExtractNativeLibs();
        if (extractNativeLibs != null && !extractNativeLibs.booleanValue()) {
            mf.setExtractNativeLibs(true);
        }
        ResXmlElement M_Element = mf.getManifestElement();
        if (M_Element != null) {
            M_Element.removeAttributesWithId(AndroidManifest.ID_requiredSplitTypes);
            M_Element.removeAttributesWithId(AndroidManifest.ID_splitTypes);
            M_Element.removeAttributesWithId(AndroidManifest.ID_isSplitRequired);
            M_Element.removeAttributesWithId(AndroidManifest.ID_isFeatureSplit);
            M_Element.removeAttributesWithName("requiredSplitTypes");
            M_Element.removeAttributesWithName("splitTypes");
            M_Element.removeAttributesWithName("isSplitRequired");
            M_Element.removeAttributesWithName("isFeatureSplit");
            M_Element.removeAttributesWithName("split");
        }

        // Remove PairIP/Google Play Integrity protection components (including newer variants)
        ResXmlElement app = mf.getApplicationElement();
        if (app != null) {
            String pairipAppName = getAttrValue(app, AndroidManifest.ID_name);
            if (pairipAppName == null) pairipAppName = getAttrValueByName(app, "name");
            sanitizePairipAttr(app, AndroidManifest.ID_name);
            sanitizePairipAttrByName(app, "appComponentFactory");
            sanitizePairipAttrByName(app, "backupAgent");
            if (isPairipName(pairipAppName) && getAttrValue(app, AndroidManifest.ID_name) == null && getAttrValueByName(app, "name") == null) {
                String original = findOriginalApplicationName(m, pairipAppName);
                if (original != null && !original.trim().isEmpty()) {
                    try {
                        com.reandroid.arsc.chunk.xml.ResXmlAttribute a = app.getOrCreateAndroidAttribute(AndroidManifest.NAME_name, AndroidManifest.ID_name);
                        if (a != null) a.setValueAsString(original);
                    } catch (Throwable ignored) {}
                }
            }
        }
        removePairipComponents(mf, "activity");
        removePairipComponents(mf, "service");
        removePairipComponents(mf, "receiver");
        removePairipComponents(mf, "provider");
        removePairipComponents(mf, "meta-data");

        List<String> metaDataToRemove = Arrays.asList(
                "com.android.stamp.source", "com.android.stamp.type",
                "com.android.vending.splits", "com.android.vending.derived.apk.id",
                "com.android.dynamic.apk.fused.modules", "com.android.vending.splits.required");
        List<String> activitiesToRemove = Collections.singletonList("com.pairip.licensecheck.LicenseActivity");
        List<String> providersToRemove = Collections.singletonList("com.pairip.licensecheck.LicenseContentProvider");
        List<String> permissionsToRemove = Collections.singletonList("com.android.vending.CHECK_LICENSE");
        RElementsByName(mf, "meta-data", metaDataToRemove);
        RElementsByName(mf, "activity", activitiesToRemove);
        RElementsByName(mf, "provider", providersToRemove);
        RElementsByName(mf, "uses-permission", permissionsToRemove);
        m.setManifest(mf);
    }

    private static boolean isPairipName(String name) {
        if (name == null) return false;
        String n = name.trim();
        if (n.isEmpty()) return false;
        return n.startsWith("com.pairip.") || n.equals("com.pairip") || n.contains(".pairip.")
                || n.contains("pairip.licensecheck") || n.contains("pairip.vmencryption")
                || n.contains("pairip.Vm") || n.contains("Pairip");
    }

    private static void sanitizePairipAttr(ResXmlElement el, int id) {
        if (el == null) return;
        try {
            com.reandroid.arsc.chunk.xml.ResXmlAttribute attr = el.searchAttributeByResourceId(id);
            if (attr != null && isPairipName(attr.getValueAsString())) {
                el.removeAttribute(attr);
            }
        } catch (Throwable ignored) {}
    }

    private static void sanitizePairipAttrByName(ResXmlElement el, String name) {
        if (el == null || name == null) return;
        try {
            com.reandroid.arsc.chunk.xml.ResXmlAttribute attr = el.searchAttributeByName(name);
            if (attr != null && isPairipName(attr.getValueAsString())) {
                el.removeAttribute(attr);
            }
        } catch (Throwable ignored) {}
        // fallback: scan
        try {
            for (int i = el.getAttributeCount() - 1; i >= 0; i--) {
                com.reandroid.arsc.chunk.xml.ResXmlAttribute a = el.getAttributeAt(i);
                if (a != null && name.equals(a.getName()) && isPairipName(a.getValueAsString())) {
                    el.removeAttribute(a);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void removePairipComponents(AndroidManifestBlock mf, String tag) {
        Iterator<ResXmlElement> it = mf.getApplicationElementsByTag(tag);
        List<ResXmlElement> toRemove = new ArrayList<>();
        while (it != null && it.hasNext()) {
            ResXmlElement element = it.next();
            String name = AndroidManifestBlock.getAndroidNameValue(element);
            if (isPairipName(name)) {
                toRemove.add(element);
            }
        }
        for (ResXmlElement e : toRemove) {
            try { e.removeSelf(); } catch (Throwable ignored) {}
        }
    }

    private static void RElementsByName(AndroidManifestBlock mf, String tag, List<String> namesToRemove) {
        Iterator<ResXmlElement> Y_rator;
        if ("uses-permission".equals(tag)) {
            Y_rator = mf.getManifestElement().getElements(tag);
        } else {
            Y_rator = mf.getApplicationElementsByTag(tag);
        }
        List<ResXmlElement> elementsToRemove = new ArrayList<>();
        while (Y_rator.hasNext()) {
            ResXmlElement element = Y_rator.next();
            String name = AndroidManifestBlock.getAndroidNameValue(element);
            if (namesToRemove.contains(name)) {
                elementsToRemove.add(element);
            }
        }
        Iterator<ResXmlElement> it = elementsToRemove.iterator();
        while (it.hasNext()) {
            it.next().removeSelf();
        }
    }

    private static String getAttrValue(ResXmlElement el, int id) {
        if (el == null) return null;
        try {
            com.reandroid.arsc.chunk.xml.ResXmlAttribute a = el.searchAttributeByResourceId(id);
            if (a != null) return a.getValueAsString();
        } catch (Throwable ignored) {}
        return null;
    }
    private static String getAttrValueByName(ResXmlElement el, String name) {
        if (el == null || name == null) return null;
        try {
            com.reandroid.arsc.chunk.xml.ResXmlAttribute a = el.searchAttributeByName(name);
            if (a != null) return a.getValueAsString();
        } catch (Throwable ignored) {}
        try {
            for (int i = 0; i < el.getAttributeCount(); i++) {
                com.reandroid.arsc.chunk.xml.ResXmlAttribute a = el.getAttributeAt(i);
                if (a != null && name.equals(a.getName())) return a.getValueAsString();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String findOriginalApplicationName(ApkModule m, String pairipAppName) {
        try {
            String pkg = null;
            try { pkg = m.getPackageName(); } catch (Throwable ignored) {}
            String pairipType = pairipAppName != null && pairipAppName.startsWith("L") ? pairipAppName : "L" + (pairipAppName == null ? "" : pairipAppName.replace('.', '/')) + ";";
            String best = null;
            for (com.reandroid.archive.InputSource s : m.getInputSources()) {
                String n = s.getName();
                if (n == null || !n.endsWith(".dex")) continue;
                byte[] db;
                try (java.io.InputStream in = s.openStream()) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192]; int r; while ((r=in.read(b))!=-1) bos.write(b,0,r); db = bos.toByteArray();
                }
                java.io.File td = java.io.File.createTempFile("mfp",".dex");
                try {
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(td)) { fos.write(db); }
                    org.jf.dexlib2.iface.DexFile df = org.jf.dexlib2.DexFileFactory.loadDexFile(td, org.jf.dexlib2.Opcodes.getDefault());
                    for (org.jf.dexlib2.iface.ClassDef c : df.getClasses()) {
                        String t = c.getType();
                        if (t == null) continue;
                        if (t.equals(pairipType)) {
                            String sup = c.getSuperclass();
                            if (sup != null && !sup.equals("Ljava/lang/Object;") && !sup.equals("Landroid/app/Application;") && !sup.equals("Landroidx/multidex/MultiDexApplication;") && !isPairipName(typeToClass(sup))) {
                                return typeToClass(sup);
                            }
                        }
                        String sup = c.getSuperclass();
                        if (sup != null && (sup.equals("Landroid/app/Application;") || sup.equals("Landroidx/multidex/MultiDexApplication;") || sup.endsWith("/MultiDexApplication;"))) {
                            String cn = typeToClass(t);
                            if (!isPairipName(cn) && pkg != null && cn.startsWith(pkg)) { best = cn; }
                        }
                    }
                } finally { td.delete(); }
            }
            return best;
        } catch (Throwable t) { return null; }
    }

    private static String typeToClass(String type) {
        if (type == null) return null;
        if (type.startsWith("L") && type.endsWith(";")) return type.substring(1, type.length()-1).replace('/', '.');
        return type;
    }
}
