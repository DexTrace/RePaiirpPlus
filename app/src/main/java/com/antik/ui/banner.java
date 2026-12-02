package com.antik.ui;

import static com.antik.ui.Ansi.*;

/* Termux-friendly banner for RePairipPlus CLI */
public class banner {
    public static void banner() {
        String S = BRED, T = BWHITE, A = BCYAN, Y = BYELLOW, G = BGREEN;
        System.out.println();
        System.out.println(c(S, "              uuuuuuu"));
        System.out.println(c(S, "          uu$$$$$$$$$$$uu"));
        System.out.println(c(S, "       uu$$$$$$$$$$$$$$$$$uu"));
        System.out.println(c(S, "      u$$$$$$$$$$$$$$$$$$$$$u"));
        System.out.println(c(S, "     u$$$$$$$$$$$$$$$$$$$$$$$$u"));
        System.out.println(c(S, "    u$$$$$") + c(Y, "  Pairip Patcher  ") + c(S, "$$$$$u"));
        System.out.println(c(S, "    u$$$$$$$$$$$$$$$$$$$$$$$$$u"));
        System.out.println(c(S, "    u$$$$$$\"   \"$$$\"   \"$$$$$$u"));
        System.out.println(c(S, "    \"$$$$\"      u$u       $$$$\""));
        System.out.println(c(S, "     $$$u       u$u       u$$$"));
        System.out.println(c(S, "     $$$u      u$$$u      u$$$"));
        System.out.println(c(S, "      \"$$$$uu$$$   $$$uu$$$$\""));
        System.out.println(c(S, "       \"$$$$$$$\"   \"$$$$$$$\""));
        System.out.println(c(S, "         u$$$$$$$u$$$$$$$u"));
        System.out.println(c(S, "          u$\"$\"$\"$\"$\"$\"$u"));
        System.out.println(c(S, "uuu        $$u$ $ $ $ $u$$       uuu"));
        System.out.println(c(S, "u$$$$        $$$$$u$u$u$$$       u$$$$"));
        System.out.println(c(S, " $$$$$uu      \"$$$$$$$$$\"     uu$$$$$$"));
        System.out.println(c(S, "u$$$$$$$$$$$uu    \"\"\"\"\"    uuuu$$$$$$$$$$"));
        System.out.println(c(S, "$$$$\"\"\"$$$$$$$$$$uuu   uu$$$$$$$$$\"\"\"$$$\""));
        System.out.println(c(S, " \"\"\"      \"\"$$$$$$$$$$$uu \"\"$\"\"\""));
        System.out.println(c(S, "          uuuu \"\"$$$$$$$$$$uuu"));
        System.out.println(c(S, " u$$$uuu$$$$$$$$$uu \"\"$$$$$$$$$$$uuu$$$"));
        System.out.println(c(S, " $$$$$$$$$$\"\"\"\"           \"\"$$$$$$$$$$$\""));
        System.out.println(c(S, "  \"$$$$$\"                      \"\"$$$$\"\""));
        System.out.println(c(S, "    $$$\"                         $$$$\""));
        System.out.println();
        System.out.println(c(T, "          Pairip Patcher"));
        System.out.println(c(A, "    ------------------------------"));
        System.out.println(c(BWHITE, "    Dev     : ") + c(G, "Exploitdev"));
        System.out.println(c(BWHITE, "    Version : ") + c(Y, "1.0.0-plus"));
        System.out.println(c(BWHITE, "    Mode    : ") + c(A, "CLI / Android JAR"));
        System.out.println(c(A, "    ------------------------------"));
        System.out.println(c(DIM, "    DEX • Native • XML • Sign"));
        System.out.println();
    }
}
