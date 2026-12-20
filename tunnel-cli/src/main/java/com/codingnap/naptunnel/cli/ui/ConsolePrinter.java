package com.codingnap.naptunnel.cli.ui;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class ConsolePrinter {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ConsolePrinter() {
    }

    public static void printBanner(String publicUrl, String localTarget, String sessionId) {
        System.out.println();
        System.out.println("============================================================");
        System.out.println("  NapTunnel - Session Online");
        System.out.println("============================================================");
        System.out.println("  Forwarding:  " + publicUrl + "  ->  " + localTarget);
        System.out.println("  Session ID:  " + sessionId);
        System.out.println("  Press Ctrl+C to stop.");
        System.out.println("============================================================");
        System.out.println();
    }

    public static void printRequest(String method, String path, int status, long durationMs) {
        String time = LocalTime.now().format(TIME_FMT);
        System.out.printf("[%s] %-6s %-40s -> %d (%dms)%n", time, method, path, status, durationMs);
    }

    public static void printInfo(String message) {
        String time = LocalTime.now().format(TIME_FMT);
        System.out.printf("[%s] INFO  %s%n", time, message);
    }

    public static void printError(String message) {
        String time = LocalTime.now().format(TIME_FMT);
        System.err.printf("[%s] ERROR %s%n", time, message);
    }
}
