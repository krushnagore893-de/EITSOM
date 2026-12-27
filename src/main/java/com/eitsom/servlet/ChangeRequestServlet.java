package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.ChangeRequestDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.ChangeRequest;
import com.eitsom.model.User;
import com.eitsom.service.NotificationService;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.ResponseUtil;
import com.eitsom.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@WebServlet(name = "ChangeRequestServlet", urlPatterns = "/api/changes/*")
public class ChangeRequestServlet extends HttpServlet {

    private final ChangeRequestDAO changeDAO = new ChangeRequestDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final NotificationService notificationService = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Change Management is restricted to IT staff");
            return;
        }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                List<ChangeRequest> list = changeDAO.findAll(
                        req.getParameter("search"),
                        req.getParameter("status"),
                        req.getParameter("riskLevel")
                );
                ResponseUtil.sendOk(resp, list.stream().map(ChangeRequest::toMap).toList());
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid change ID");
                return;
            }
            ChangeRequest cr = changeDAO.findById(id);
            if (cr == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Change request not found");
                return;
            }
            ResponseUtil.sendOk(resp, cr.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load change requests");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "decision".equals(sub)) {
                handleDecision(req, resp, user, id);
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }

        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can submit change requests");
            return;
        }

        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        ChangeRequest cr = populate(new ChangeRequest(), body, resp);
        if (cr == null) return;
        cr.setRequestedBy(user.getId());
        cr.setStatus("PENDING_APPROVAL");

        try {
            ChangeRequest created = changeDAO.create(cr);
            notificationService.notifyChangeSubmitted(created);
            auditDAO.log(user.getId(), user.getEmail(), "CHANGE_CREATED", "CHANGE",
                    created.getChangeNumber(), "Submitted RFC: " + created.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Change request " + created.getChangeNumber() + " submitted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create change request");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can update change requests");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid change ID");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        try {
            ChangeRequest existing = changeDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Change request not found");
                return;
            }
            ChangeRequest updatedModel = populate(existing, body, resp);
            if (updatedModel == null) return;

            String status = JsonUtil.getString(body, "status");
            if (!ValidationUtil.isBlank(status)) {
                String norm = ValidationUtil.normalizeEnum(status, ValidationUtil.CHANGE_STATUSES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid status");
                    return;
                }
                if (("APPROVED".equals(norm) || "REJECTED".equals(norm)) && !AuthFilter.isAdmin(user)) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                            "Only Change Advisory Board (Admin) can approve or reject RFCs");
                    return;
                }
                updatedModel.setStatus(norm);
            }

            ChangeRequest updated = changeDAO.update(updatedModel);
            auditDAO.log(user.getId(), user.getEmail(), "CHANGE_UPDATED", "CHANGE",
                    updated.getChangeNumber(), "Updated RFC status to " + updated.getStatus(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update change request");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete change requests");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid change ID");
            return;
        }
        try {
            ChangeRequest existing = changeDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Change request not found");
                return;
            }
            changeDAO.delete(id);
            auditDAO.log(user.getId(), user.getEmail(), "CHANGE_DELETED", "CHANGE",
                    existing.getChangeNumber(), "Deleted RFC: " + existing.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK,
                    "Change request " + existing.getChangeNumber() + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete change request");
        }
    }

    private void handleDecision(HttpServletRequest req, HttpServletResponse resp, User user, int id)
            throws IOException {
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators (CAB approvers) can approve or reject changes");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String decision = JsonUtil.getString(body, "decision");
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));
        String newStatus;
        if ("APPROVE".equalsIgnoreCase(decision) || "APPROVED".equalsIgnoreCase(decision)) {
            newStatus = "APPROVED";
        } else if ("REJECT".equalsIgnoreCase(decision) || "REJECTED".equalsIgnoreCase(decision)) {
            newStatus = "REJECTED";
        } else if ("IMPLEMENTED".equalsIgnoreCase(decision)) {
            newStatus = "IMPLEMENTED";
        } else if ("ROLLED_BACK".equalsIgnoreCase(decision)) {
            newStatus = "ROLLED_BACK";
        } else {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Decision must be APPROVE, REJECT, IMPLEMENTED, or ROLLED_BACK");
            return;
        }

        try {
            ChangeRequest updated = changeDAO.recordDecision(id, newStatus, user.getId(), notes);
            if (updated == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Change request not found");
                return;
            }
            notificationService.notifyChangeDecision(updated, user.getId());
            auditDAO.log(user.getId(), user.getEmail(), "CHANGE_" + newStatus, "CHANGE",
                    updated.getChangeNumber(), "CAB decision: " + newStatus,
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to record CAB decision");
        }
    }

    private ChangeRequest populate(ChangeRequest cr, Map<String, Object> body, HttpServletResponse resp)
            throws IOException {
        String title = JsonUtil.getString(body, "title");
        String description = JsonUtil.getString(body, "description");
        if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(description)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Title and description are required");
            return null;
        }
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "changeType"),
                ValidationUtil.CHANGE_TYPES, cr.getChangeType() != null ? cr.getChangeType() : "NORMAL");
        String risk = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "riskLevel"),
                ValidationUtil.RISK_LEVELS, cr.getRiskLevel() != null ? cr.getRiskLevel() : "MEDIUM");
        String impact = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "impact"),
                ValidationUtil.RISK_LEVELS, cr.getImpact() != null ? cr.getImpact() : "MEDIUM");
        if (type == null || risk == null || impact == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid change type, risk level, or impact");
            return null;
        }

        cr.setTitle(title);
        cr.setDescription(description);
        cr.setChangeType(type);
        cr.setRiskLevel(risk);
        cr.setImpact(impact);
        cr.setScheduledStart(ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledStart")));
        cr.setScheduledEnd(ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledEnd")));
        cr.setRollbackPlan(ValidationUtil.blankToNull(JsonUtil.getString(body, "rollbackPlan")));
        return cr;
    }
}
