package com.antik.ui;

/** Simple ANSI colors for CLI output (Android/Termux friendly). */
public final class Ansi {
    public static boolean enabled = !"0".equals(System.getenv("NO_COLOR"));
    public static final String RESET = "\u001B[0m";
    public static final String BOLD = "\u001B[1m";
    public static final String DIM = "\u001B[2m";
    public static final String RED = "\u001B[31m";
    public static final String GREEN = "\u001B[32m";
    public static final String YELLOW = "\u001B[33m";
    public static final String BLUE = "\u001B[34m";
    public static final String MAGENTA = "\u001B[35m";
    public static final String CYAN = "\u001B[36m";
    public static final String WHITE = "\u001B[37m";
    public static final String BRED = "\u001B[91m";
    public static final String BGREEN = "\u001B[92m";
    public static final String BYELLOW = "\u001B[93m";
    public static final String BBLUE = "\u001B[94m";
    public static final String BMAGENTA = "\u001B[95m";
    public static final String BCYAN = "\u001B[96m";
    public static final String BWHITE = "\u001B[97m";

    private Ansi() {}

    public static String c(String color, String text) {
        if (!enabled || color == null) return text == null ? "" : text;
        return color + text + RESET;
    }
    public static void info(String msg) { System.out.println(c(BCYAN, "[INFO] ") + c(WHITE, msg)); }
    public static void ok(String msg) { System.out.println(c(BGREEN, "[ OK ] ") + c(WHITE, msg)); }
    public static void warn(String msg) { System.out.println(c(BYELLOW, "[WARN] ") + c(WHITE, msg)); }
    public static void err(String msg) { System.err.println(c(BRED, "[ERR ] ") + c(WHITE, msg)); }
    public static void step(String tag, String msg) { System.out.println(c(BMAGENTA, "[" + tag + "] ") + c(WHITE, msg)); }
}
