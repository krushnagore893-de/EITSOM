package com.eitsom.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Map;

/**
 * Shared HTTP / JSON response helpers for all EITSOM Servlets.
 */
public final class ResponseUtil {

    private ResponseUtil() {
    }

    public static void sendJson(HttpServletResponse resp, int status, Object payload) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        PrintWriter out = resp.getWriter();
        out.write(JsonUtil.toJson(payload));
        out.flush();
    }

    public static void sendOk(HttpServletResponse resp, Object data) throws IOException {
        sendJson(resp, HttpServletResponse.SC_OK, JsonUtil.mapOf("success", true, "data", data));
    }

    public static void sendCreated(HttpServletResponse resp, Object data, String message) throws IOException {
        sendJson(resp, HttpServletResponse.SC_CREATED,
                JsonUtil.mapOf("success", true, "message", message, "data", data));
    }

    public static void sendMessage(HttpServletResponse resp, int status, String message) throws IOException {
        sendJson(resp, status, JsonUtil.mapOf("success", true, "message", message));
    }

    public static void sendError(HttpServletResponse resp, int status, String message) throws IOException {
        sendJson(resp, status, JsonUtil.mapOf("success", false, "error", message));
    }

    public static Map<String, Object> readJsonBody(HttpServletRequest req) throws IOException {
        String contentType = req.getContentType();
        if (contentType != null && contentType.toLowerCase().contains("application/x-www-form-urlencoded")) {
            Map<String, Object> form = new java.util.LinkedHashMap<>();
            req.getParameterMap().forEach((k, v) -> {
                if (v != null && v.length > 0) {
                    form.put(k, v[0]);
                }
            });
            return form;
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        String raw = sb.toString();
        if (raw.trim().isEmpty() && !req.getParameterMap().isEmpty()) {
            Map<String, Object> form = new java.util.LinkedHashMap<>();
            req.getParameterMap().forEach((k, v) -> {
                if (v != null && v.length > 0) {
                    form.put(k, v[0]);
                }
            });
            return form;
        }
        return JsonUtil.parseObject(raw);
    }

    /**
     * Parses "/123" or "/123/comments" -> 123. Returns null if not numeric.
     */
    public static Integer parsePathId(String pathInfo) {
        if (pathInfo == null || pathInfo.equals("/")) {
            return null;
        }
        String trimmed = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        int slash = trimmed.indexOf('/');
        String segment = slash >= 0 ? trimmed.substring(0, slash) : trimmed;
        try {
            int id = Integer.parseInt(segment);
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Parses "/123/comments" -> "comments". Returns null if no sub-resource.
     */
    public static String parseSubResource(String pathInfo) {
        if (pathInfo == null) return null;
        String trimmed = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        int slash = trimmed.indexOf('/');
        if (slash < 0 || slash + 1 >= trimmed.length()) return null;
        String sub = trimmed.substring(slash + 1);
        int nextSlash = sub.indexOf('/');
        return nextSlash >= 0 ? sub.substring(0, nextSlash) : sub;
    }

    public static int parseIntParam(HttpServletRequest req, String name, int defaultValue) {
        String raw = req.getParameter(name);
        if (raw == null || raw.trim().isEmpty()) return defaultValue;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static String getClientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.trim().isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
