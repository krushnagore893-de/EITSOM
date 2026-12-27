package com.eitsom.util;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Input validation, email normalization, and enum whitelisting helpers.
 */
public final class ValidationUtil {

    // Clean RFC-aligned email pattern: supports subdomains, +, _, ., - and 2+ char TLDs
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9._%+-]{0,62}[A-Za-z0-9])?@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\\.[A-Za-z]{2,24}$");

    // Invisible Unicode whitespace / zero-width chars often pasted from browsers or docs
    private static final Pattern INVISIBLE_CHARS =
            Pattern.compile("[\\u00A0\\u1680\\u2000-\\u200D\\u202F\\u205F\\u3000\\uFEFF]");

    public static final Set<String> ROLES = Set.of("ADMIN", "TECHNICIAN", "EMPLOYEE");
    public static final Set<String> EMPLOYMENT_STATUSES = Set.of("ACTIVE", "ON_LEAVE", "TERMINATED");
    public static final Set<String> TECH_SPECIALIZATIONS = Set.of(
            "HARDWARE", "SOFTWARE", "NETWORK", "SECURITY", "CLOUD", "GENERAL");
    public static final Set<String> TECH_SKILL_LEVELS = Set.of("L1", "L2", "L3");
    public static final Set<String> TECH_AVAILABILITIES = Set.of("AVAILABLE", "BUSY", "OFFLINE");
    public static final Set<String> TICKET_TYPES = Set.of("INCIDENT", "SERVICE_REQUEST", "PROBLEM");
    public static final Set<String> TICKET_CATEGORIES = Set.of(
            "HARDWARE", "SOFTWARE", "NETWORK", "ACCESS", "EMAIL", "SECURITY", "CLOUD", "OTHER");
    public static final Set<String> PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    public static final Set<String> TICKET_STATUSES = Set.of(
            "OPEN", "IN_PROGRESS", "PENDING", "RESOLVED", "CLOSED");

    public static final Set<String> ASSET_TYPES = Set.of(
            "LAPTOP", "DESKTOP", "MONITOR", "KEYBOARD", "MOUSE", "PRINTER",
            "SERVER", "NETWORK", "MOBILE", "LICENSE", "PERIPHERAL");
    public static final Set<String> ASSET_STATUSES = Set.of(
            "IN_STOCK", "ASSIGNED", "MAINTENANCE", "RETIRED");

    public static final Set<String> CHANGE_TYPES = Set.of("STANDARD", "NORMAL", "EMERGENCY");
    public static final Set<String> RISK_LEVELS = Set.of("LOW", "MEDIUM", "HIGH");
    public static final Set<String> CHANGE_STATUSES = Set.of(
            "DRAFT", "PENDING_APPROVAL", "APPROVED", "REJECTED", "IMPLEMENTED", "ROLLED_BACK");

    public static final Set<String> KB_CATEGORIES = Set.of(
            "HARDWARE", "SOFTWARE", "NETWORK", "ACCESS", "EMAIL", "SECURITY", "CLOUD", "POLICY");
    public static final Set<String> KB_STATUSES = Set.of("DRAFT", "PUBLISHED", "ARCHIVED");

    private ValidationUtil() {
    }

    public static boolean isBlank(String s) {
        return s == null || cleanWhitespace(s).isEmpty();
    }

    public static String cleanWhitespace(String value) {
        if (value == null) return "";
        return INVISIBLE_CHARS.matcher(value).replaceAll(" ").trim();
    }

    public static String sanitizeEmail(String email) {
        if (email == null) return null;
        String cleaned = INVISIBLE_CHARS.matcher(email).replaceAll("").trim().toLowerCase();
        return cleaned.isEmpty() ? null : cleaned;
    }

    public static boolean isValidEmail(String email) {
        String cleaned = sanitizeEmail(email);
        if (cleaned == null || cleaned.length() > 254) {
            return false;
        }
        if (cleaned.contains("..")) {
            return false;
        }
        return EMAIL_PATTERN.matcher(cleaned).matches();
    }

    public static String normalizeEnum(String value, Set<String> allowed, String fallback) {
        if (isBlank(value)) return fallback;
        String upper = cleanWhitespace(value).toUpperCase();
        return allowed.contains(upper) ? upper : null;
    }

    public static Date parseSqlDate(String value) {
        if (isBlank(value)) return null;
        try {
            return Date.valueOf(LocalDate.parse(cleanWhitespace(value)));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static Timestamp parseSqlDateTime(String value) {
        if (isBlank(value)) return null;
        String v = cleanWhitespace(value);
        try {
            if (v.length() == 16 && v.contains("T")) {
                v = v + ":00";
            } else if (v.contains(" ") && !v.contains("T")) {
                v = v.replace(' ', 'T');
            }
            if (v.endsWith("Z")) {
                v = v.substring(0, v.length() - 1);
            }
            return Timestamp.valueOf(LocalDateTime.parse(v));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static String blankToNull(String value) {
        return isBlank(value) ? null : cleanWhitespace(value);
    }
}
