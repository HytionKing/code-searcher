package com.codesearcher.util;

public class OsUtil {
    private static final String OS = System.getProperty("os.name", "").toLowerCase();

    public static boolean isWindows() {
        return OS.contains("win");
    }

    public static boolean isLinux() {
        return OS.contains("nux") || OS.contains("nix") || OS.contains("mac");
    }

    public static String mvnExecutable(String mavenHome) {
        if (mavenHome == null || mavenHome.trim().isEmpty()) {
            return isWindows() ? "mvn.cmd" : "mvn";
        }
        String sep = isWindows() ? "\\" : "/";
        String exe = isWindows() ? "mvn.cmd" : "mvn";
        return mavenHome + sep + "bin" + sep + exe;
    }
}
