package com.antik.DexPatcher.Translation;

import com.reandroid.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes3.dex */
public class TranslationData {
    public final Map<String, Entry> entries = new HashMap();
    public boolean hasMethods;

    public static class Entry {
        public final Map<String, String> fields;
        public final String type;

        public Entry(String type, Map<String, String> fields) {
            this.type = type;
            this.fields = fields;
        }
    }

    public TranslationData(File jsonFile) throws Exception {
        this.hasMethods = false;
        String content = readText(jsonFile);
        JSONObject json = new JSONObject(content);
        for (String className : json.keySet()) {
            String rawClassName = className.trim();
            JSONObject classObj = json.getJSONObject(className);
            String type = normalizeFieldType(classObj.getString("type"));
            if ("java.lang.reflect.Method".equals(type)) {
                this.hasMethods = true;
            }
            JSONObject fieldsObj = classObj.getJSONObject("fields");
            Map<String, String> fields = new HashMap<>();
            for (String fieldName : fieldsObj.keySet()) {
                fields.put(fieldName, fieldsObj.getString(fieldName));
            }
            this.entries.put(rawClassName, new Entry(type, fields));
        }
    }

    private static String readText(File file) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        }
        return output.toString("UTF-8");
    }

    public static String normalizeClassName(String className) {
        String normalized = className.trim();
        if (normalized.isEmpty()) {
            return normalized;
        }
        if (normalized.startsWith("L") && normalized.endsWith(";")) {
            return "L" + normalized.substring(1, normalized.length() - 1).replace('.', '/').replace('\\', '/') + ";";
        }
        if (!normalized.startsWith("[")) {
            return "L" + normalized.replace('.', '/').replace('\\', '/') + ";";
        }
        return normalized.replace('.', '/').replace('\\', '/');
    }

    private static String normalizeFieldType(String type) {
        if ("Ljava/lang/String;".equals(type)) {
            return "java.lang.String";
        }
        if ("Ljava/lang/reflect/Method;".equals(type)) {
            return "java.lang.reflect.Method";
        }
        return type;
    }
}
