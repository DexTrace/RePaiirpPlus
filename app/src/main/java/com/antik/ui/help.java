package com.antik.ui;

import static com.antik.ui.Ansi.*;

/** CLI help */
public class help {
    public static void help() {
        banner.banner();
        System.out.println(c(BYELLOW, "  USAGE:"));
        System.out.println(c(WHITE,   "    java -jar RePairipPlus.jar ") + c(BCYAN, "-i ") + c(GREEN, "<input> ") + c(BCYAN, "--json ") + c(GREEN, "<pairip.json>"));
        System.out.println();
        System.out.println(c(BYELLOW, "  OPTIONS:"));
        System.out.println(c(BCYAN,   "    -i, --input   ") + c(WHITE, "<path>     Input APK / APKS / XAPK / split bundle"));
        System.out.println(c(BCYAN,   "    --json        ") + c(WHITE, "<path>     PairIP dump JSON (pairip.json / pairip_dump.json)"));
        System.out.println(c(BCYAN,   "    -t            ") + c(WHITE, "<path>     (alias for --json)"));
        System.out.println(c(BCYAN,   "    -o, --output  ") + c(WHITE, "<dir>      Output directory (default: same as input)"));
        System.out.println(c(BCYAN,   "    --root-check  ") + c(WHITE, "           Check root/su availability (UNTESTED)"));
        System.out.println(c(BCYAN,   "    --root-pull   ") + c(WHITE, "<pkg>      Pull pairip_dump.json from rooted device via su (UNTESTED)"));
        System.out.println(c(BCYAN,   "    --root-dump   ") + c(WHITE, "           Instrumented dump: inject scanner+VMRunner, install, launch/watch, pull"));
        System.out.println(c(BCYAN,   "    --root-no-launch") + c(WHITE, "       Install and watch only; launch app manually"));
        System.out.println(c(BCYAN,   "    --root-wait   ") + c(WHITE, "<sec>      Wait seconds for root-dump output (default: 300)"));
        System.out.println(c(BCYAN,   "    -h, --help    ") + c(WHITE, "           Show this help"));
        System.out.println();
        System.out.println(c(BYELLOW, "  EXAMPLES:"));
        System.out.println(c(DIM,     "    # Patch merged APK with dump JSON"));
        System.out.println(c(WHITE,   "    java -jar RePairipPlus.jar -i target.apk --json pairip.json"));
        System.out.println();
        System.out.println(c(DIM,     "    # Merge splits and patch"));
        System.out.println(c(WHITE,   "    java -jar RePairipPlus.jar -i target.apks --json pairip.json"));
        System.out.println();
        System.out.println(c(BYELLOW, "  PIPELINE (serial):"));
        System.out.println(c(GREEN,   "    1) DEX      ") + c(WHITE, "Translation / restore / PairIP class rewrite"));
        System.out.println(c(GREEN,   "    2) Native   ") + c(WHITE, "libpairipcore removal & .so dependency defang/patch"));
        System.out.println(c(GREEN,   "    3) XML      ") + c(WHITE, "Manifest / resources cleanup"));
        System.out.println(c(GREEN,   "    4) Sign     ") + c(WHITE, "APK signing (if enabled)"));
        System.out.println();
        System.out.println(c(CYAN,    "  Dev: ") + c(BGREEN, "Exploitdev"));
        System.out.println();
    }
}
