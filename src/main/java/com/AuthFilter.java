
package com;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.Map;

/**
 * Enforces session authentication on all protected /api/* routes.
 * Public routes: /api/health and /api/auth/*
 */
public class AuthFilter implements Filter {

    public static final String SESSION_USER_KEY = "eitsom_user";

    @Override
    public void doFilter(ServletRequest request,
                         ServletResponse response,
                         FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        String path = req.getRequestURI()
                .substring(req.getContextPath().length());

        if (path.equals("/api/health")
                || path.startsWith("/api/auth/")) {
            chain.doFilter(request, response);
            return;
        }

        HttpSession session = req.getSession(false);

        @SuppressWarnings("unchecked")
        Map<String, Object> currentUser = session == null
                ? null
                : (Map<String, Object>) session.getAttribute(SESSION_USER_KEY);

        if (currentUser == null) {
            ResponseUtil.sendError(
                    resp,
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required. Please sign in."
            );
            return;
        }

        req.setAttribute("currentUser", currentUser);
        chain.doFilter(request, response);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> getCurrentUser(
            HttpServletRequest req) {

        Object attr = req.getAttribute("currentUser");

        if (attr instanceof Map<?, ?> m) {
            return (Map<String, Object>) m;
        }

        HttpSession session = req.getSession(false);

        if (session == null) {
            return null;
        }

        Object sess = session.getAttribute(SESSION_USER_KEY);

        return sess instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : null;
    }

    public static int getUserId(Map<String, Object> user) {
        Object id = user == null ? null : user.get("id");

        return id instanceof Number n ? n.intValue() : 0;
    }

    public static String getUserRole(Map<String, Object> user) {
        Object role = user == null ? null : user.get("role");

        return role == null
                ? ""
                : String.valueOf(role).toUpperCase();
    }

    public static String getUserEmail(Map<String, Object> user) {
        Object email = user == null ? null : user.get("email");

        return email == null ? "" : String.valueOf(email);
    }

    public static String getUserName(Map<String, Object> user) {
        Object name = user == null ? null : user.get("fullName");

        return name == null ? "" : String.valueOf(name);
    }

    public static Integer getUserDeptId(Map<String, Object> user) {
        Object dept = user == null ? null : user.get("departmentId");

        return dept instanceof Number n ? n.intValue() : null;
    }

    public static boolean isAdmin(Map<String, Object> user) {
        return "ADMIN".equals(getUserRole(user));
    }

    public static boolean isTechnician(Map<String, Object> user) {
        String role = getUserRole(user);

        return "TECHNICIAN".equals(role)
                || "AGENT".equals(role);
    }

    public static boolean isStaff(Map<String, Object> user) {
        return isAdmin(user) || isTechnician(user);
    }
}
