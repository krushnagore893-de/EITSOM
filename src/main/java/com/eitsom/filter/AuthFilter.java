
package com.eitsom.filter;

import com.eitsom.model.User;
import com.eitsom.util.ResponseUtil;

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

        // Public API routes
        if (path.equals("/api/health")
                || path.startsWith("/api/auth/")) {
            chain.doFilter(request, response);
            return;
        }

        HttpSession session = req.getSession(false);

        User currentUser = session == null
                ? null
                : convertUser(session.getAttribute(SESSION_USER_KEY));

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

    private static User convertUser(Object obj) {

        if (obj instanceof User) {
            return (User) obj;
        }

        if (!(obj instanceof Map)) {
            return null;
        }

        Map<?, ?> map = (Map<?, ?>) obj;

        User user = new User();

        Object id = map.get("id");
        if (id instanceof Number) {
            user.setId(((Number) id).intValue());
        }

        Object fullName = map.get("fullName");
        Object email = map.get("email");
        Object role = map.get("role");

        user.setFullName(
                fullName == null ? "" : fullName.toString()
        );

        user.setEmail(
                email == null ? "" : email.toString()
        );

        user.setRole(
                role == null
                        ? "EMPLOYEE"
                        : role.toString().trim().toUpperCase()
        );

        return user;
    }

    public static User getCurrentUser(HttpServletRequest req) {

        Object attr = req.getAttribute("currentUser");

        if (attr instanceof User) {
            return (User) attr;
        }

        HttpSession session = req.getSession(false);

        return session == null
                ? null
                : convertUser(session.getAttribute(SESSION_USER_KEY));
    }

    public static boolean isAdmin(User user) {

        return user != null
                && "ADMIN".equalsIgnoreCase(user.getRole());
    }

    // AGENT and TECHNICIAN are both treated as technical staff
    public static boolean isTechnician(User user) {

        if (user == null || user.getRole() == null) {
            return false;
        }

        String role = user.getRole().trim().toUpperCase();

        return "TECHNICIAN".equals(role)
                || "AGENT".equals(role);
    }

    public static boolean isStaff(User user) {

        return isAdmin(user) || isTechnician(user);
    }
}
