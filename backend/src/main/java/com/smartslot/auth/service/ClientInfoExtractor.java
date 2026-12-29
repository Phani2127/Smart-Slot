package com.smartslot.auth.service;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Lightweight, dependency-free User-Agent and client IP helper for session tracking.
 */
public final class ClientInfoExtractor {

    private static final int MAX_UA_LEN = 500;
    private static final int MAX_IP_LEN = 64;

    private ClientInfoExtractor() {
    }

    public static String extractUserAgent(HttpServletRequest request) {
        if (request == null) return null;
        String ua = request.getHeader("User-Agent");
        if (ua == null || ua.isBlank()) return null;
        ua = ua.trim();
        return ua.length() > MAX_UA_LEN ? ua.substring(0, MAX_UA_LEN) : ua;
    }

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) return null;
        String cfIp = request.getHeader("CF-Connecting-IP");
        if (cfIp != null && !cfIp.isBlank()) {
            return truncate(cfIp.trim(), MAX_IP_LEN);
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first, MAX_IP_LEN);
            }
        }
        String remote = request.getRemoteAddr();
        if (remote == null || remote.isBlank()) return null;
        if ("0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote)) {
            return "127.0.0.1";
        }
        return truncate(remote.trim(), MAX_IP_LEN);
    }

    public static String describeDevice(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Unknown device";
        }
        String ua = userAgent.toLowerCase();

        String browser;
        if (ua.contains("edg/") || ua.contains("edga/") || ua.contains("edgios/")) {
            browser = "Edge";
        } else if (ua.contains("opr/") || ua.contains("opera")) {
            browser = "Opera";
        } else if (ua.contains("chrome/") || ua.contains("crios/")) {
            browser = "Chrome";
        } else if (ua.contains("firefox/") || ua.contains("fxios/")) {
            browser = "Firefox";
        } else if (ua.contains("safari/")) {
            browser = "Safari";
        } else if (ua.contains("curl/")) {
            browser = "cURL";
        } else if (ua.contains("postman")) {
            browser = "Postman";
        } else {
            browser = "Browser";
        }

        String os;
        if (ua.contains("iphone")) {
            os = "iPhone";
        } else if (ua.contains("ipad")) {
            os = "iPad";
        } else if (ua.contains("android")) {
            os = "Android";
        } else if (ua.contains("windows")) {
            os = "Windows";
        } else if (ua.contains("mac os x") || ua.contains("macintosh")) {
            os = "macOS";
        } else if (ua.contains("cros")) {
            os = "ChromeOS";
        } else if (ua.contains("linux")) {
            os = "Linux";
        } else {
            os = null;
        }

        return os == null ? browser : browser + " on " + os;
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
