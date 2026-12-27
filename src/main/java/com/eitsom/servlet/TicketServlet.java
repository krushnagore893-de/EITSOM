package com.eitsom.servlet;

import com.eitsom.dao.AssetDAO;
import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.dao.TechnicianDAO;
import com.eitsom.dao.TicketDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Asset;
import com.eitsom.model.AuditLog;
import com.eitsom.model.Technician;
import com.eitsom.model.Ticket;
import com.eitsom.model.TicketComment;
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

@WebServlet(name = "TicketServlet", urlPatterns = "/api/tickets/*")
public class TicketServlet extends HttpServlet {

    private final TicketDAO ticketDAO = new TicketDAO();
    private final AssetDAO assetDAO = new AssetDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final TechnicianDAO technicianDAO = new TechnicianDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();
    private final NotificationService notificationService = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                Integer requesterOnlyId = "EMPLOYEE".equals(user.getRole()) ? user.getId() : null;
                Integer assigneeOnlyId = AuthFilter.isTechnician(user) ? user.getId() : null;
                String assigneeFilter = AuthFilter.isAdmin(user) ? req.getParameter("assigneeId") : null;

                List<Ticket> tickets = ticketDAO.findAll(
                        req.getParameter("search"),
                        req.getParameter("status"),
                        req.getParameter("priority"),
                        req.getParameter("category"),
                        req.getParameter("type"),
                        requesterOnlyId,
                        assigneeOnlyId,
                        assigneeFilter,
                        req.getParameter("sortBy"),
                        req.getParameter("sortDir")
                );
                List<Map<String, Object>> data = tickets.stream().map(Ticket::toMap).toList();
                ResponseUtil.sendOk(resp, data);
                return;
            }

            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
                return;
            }

            Ticket ticket = ticketDAO.findById(id);
            if (ticket == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            if (!canAccessTicket(user, ticket)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }

            String sub = ResponseUtil.parseSubResource(pathInfo);
            if ("comments".equals(sub)) {
                boolean includeInternal = AuthFilter.isStaff(user);
                List<TicketComment> comments = ticketDAO.findComments(id, includeInternal);
                ResponseUtil.sendOk(resp, comments.stream().map(TicketComment::toMap).toList());
                return;
            }
            if ("history".equals(sub)) {
                List<AuditLog> history = auditDAO.findByEntity("TICKET", ticket.getTicketNumber(), 50);
                ResponseUtil.sendOk(resp, history.stream().map(AuditLog::toMap).toList());
                return;
            }

            Map<String, Object> payload = ticket.toMap();
            List<TicketComment> comments = ticketDAO.findComments(id, AuthFilter.isStaff(user));
            payload.put("comments", comments.stream().map(TicketComment::toMap).toList());
            try {
                List<AuditLog> history = auditDAO.findByEntity("TICKET", ticket.getTicketNumber(), 30);
                payload.put("history", history.stream().map(AuditLog::toMap).toList());
            } catch (SQLException ignored) {
                payload.put("history", List.of());
            }
            ResponseUtil.sendOk(resp, payload);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error while loading tickets");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "comments".equals(sub)) {
                handleAddComment(req, resp, user, id);
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }

        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String title = JsonUtil.getString(body, "title");
        String description = JsonUtil.getString(body, "description");
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "type"),
                ValidationUtil.TICKET_TYPES, "INCIDENT");
        String category = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"),
                ValidationUtil.TICKET_CATEGORIES, "OTHER");
        String defaultPriority = ValidationUtil.normalizeEnum(
                settingsDAO.getValue("sla.default_priority", "MEDIUM"),
                ValidationUtil.PRIORITIES, "MEDIUM");
        String priority = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "priority"),
                ValidationUtil.PRIORITIES, defaultPriority != null ? defaultPriority : "MEDIUM");

        if (ValidationUtil.isBlank(title) || title.length() < 4) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Ticket title must be at least 4 characters");
            return;
        }
        if (ValidationUtil.isBlank(description)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Ticket description is required");
            return;
        }
        if (type == null || category == null || priority == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid type, category, or priority value");
            return;
        }

        Ticket ticket = new Ticket();
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setType(type);
        ticket.setCategory(category);
        ticket.setPriority(priority);
        ticket.setRequesterId(user.getId());

        Integer deptId = JsonUtil.getInt(body, "departmentId");
        ticket.setDepartmentId(deptId != null ? deptId : user.getDepartmentId());

        if (AuthFilter.isStaff(user)) {
            ticket.setAssigneeId(JsonUtil.getInt(body, "assigneeId"));
        }

        // Validate optional assetId without ever creating or assigning an asset
        Integer assetId = JsonUtil.getInt(body, "assetId");
        try {
            if (assetId != null) {
                Asset selectedAsset = assetDAO.findById(assetId);
                if (selectedAsset == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                            "Selected asset was not found");
                    return;
                }
                if (!AuthFilter.isStaff(user)
                        && !Integer.valueOf(user.getId()).equals(selectedAsset.getAssignedTo())) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                            "You can only select an asset that is assigned to you");
                    return;
                }
                ticket.setAssetId(assetId);
            }

            // Honor sla.auto_assign_enabled when no assignee was chosen manually
            if (ticket.getAssigneeId() == null
                    && settingsDAO.getBoolean("sla.auto_assign_enabled", false)) {
                try {
                    List<Technician> available = technicianDAO.findAll(null, null, "AVAILABLE");
                    for (Technician tech : available) {
                        int activeLoad = tech.getOpenTickets() + tech.getInProgressTickets();
                        if (tech.isUserActive() && activeLoad < tech.getMaxActiveTickets()) {
                            ticket.setAssigneeId(tech.getUserId());
                            break;
                        }
                    }
                } catch (SQLException ignored) {
                    // Continue unassigned if technician table is unavailable
                }
            }

            Ticket created = ticketDAO.create(ticket);
            notificationService.notifyTicketCreated(created);
            auditDAO.log(user.getId(), user.getEmail(), "TICKET_CREATED", "TICKET",
                    created.getTicketNumber(),
                    "Created " + created.getPriority() + " " + created.getType() + ": " + created.getTitle()
                            + (created.getAssetTag() != null ? " (Asset: " + created.getAssetTag() + ")" : ""),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Ticket " + created.getTicketNumber() + " created");
        } catch (SQLException e) {
            getServletContext().log("TicketServlet POST error: " + e.getMessage(), e);
            String msg = e.getErrorCode() == 1054
                    ? "Database schema upgrade needed (run database/add_ticket_asset_id.sql to link assets to tickets)."
                    : "Failed to create ticket";
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, msg);
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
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
            Ticket existing = ticketDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }

            boolean isStaff = AuthFilter.isStaff(user);
            if (!canAccessTicket(user, existing)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }

            String oldStatus = existing.getStatus();
            Integer oldAssigneeId = existing.getAssigneeId();

            String title = JsonUtil.getString(body, "title");
            if (!ValidationUtil.isBlank(title)) existing.setTitle(title);

            String description = JsonUtil.getString(body, "description");
            if (!ValidationUtil.isBlank(description)) existing.setDescription(description);

            String type = JsonUtil.getString(body, "type");
            if (!ValidationUtil.isBlank(type)) {
                String norm = ValidationUtil.normalizeEnum(type, ValidationUtil.TICKET_TYPES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket type");
                    return;
                }
                existing.setType(norm);
            }

            String category = JsonUtil.getString(body, "category");
            if (!ValidationUtil.isBlank(category)) {
                String norm = ValidationUtil.normalizeEnum(category, ValidationUtil.TICKET_CATEGORIES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid category");
                    return;
                }
                existing.setCategory(norm);
            }

            if (isStaff) {
                String priority = JsonUtil.getString(body, "priority");
                if (!ValidationUtil.isBlank(priority)) {
                    String norm = ValidationUtil.normalizeEnum(priority, ValidationUtil.PRIORITIES, null);
                    if (norm == null) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid priority");
                        return;
                    }
                    existing.setPriority(norm);
                }

                String status = JsonUtil.getString(body, "status");
                if (!ValidationUtil.isBlank(status)) {
                    String norm = ValidationUtil.normalizeEnum(status, ValidationUtil.TICKET_STATUSES, null);
                    if (norm == null) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid status");
                        return;
                    }
                    existing.setStatus(norm);
                }

                if (body.containsKey("assigneeId")) {
                    existing.setAssigneeId(JsonUtil.getInt(body, "assigneeId"));
                }
                if (body.containsKey("departmentId")) {
                    existing.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
                }
                if (body.containsKey("assetId")) {
                    Integer nextAssetId = JsonUtil.getInt(body, "assetId");
                    if (nextAssetId != null && assetDAO.findById(nextAssetId) == null) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Selected asset was not found");
                        return;
                    }
                    existing.setAssetId(nextAssetId);
                }
                if (body.containsKey("resolutionSummary")) {
                    existing.setResolutionSummary(
                            ValidationUtil.blankToNull(JsonUtil.getString(body, "resolutionSummary")));
                }
            }

            String newStatus = existing.getStatus();
            boolean toResolved = "RESOLVED".equals(newStatus) || "CLOSED".equals(newStatus);
            boolean toClosed = "CLOSED".equals(newStatus);
            boolean reopened = ("RESOLVED".equals(oldStatus) || "CLOSED".equals(oldStatus))
                    && ("OPEN".equals(newStatus) || "IN_PROGRESS".equals(newStatus) || "PENDING".equals(newStatus));

            Ticket updated = ticketDAO.update(existing, toResolved, toClosed, reopened);
            if (updated.getAssigneeId() != null && !updated.getAssigneeId().equals(oldAssigneeId)) {
                notificationService.notifyTicketAssigned(updated, updated.getAssigneeId());
            }
            if (!oldStatus.equals(updated.getStatus())) {
                notificationService.notifyTicketStatusUpdated(updated, oldStatus, user.getId());
            }
            auditDAO.log(user.getId(), user.getEmail(), "TICKET_UPDATED", "TICKET",
                    updated.getTicketNumber(),
                    "Updated ticket (status: " + oldStatus + " -> " + updated.getStatus() + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update ticket");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete tickets");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
            return;
        }
        try {
            Ticket existing = ticketDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            ticketDAO.delete(id);
            auditDAO.log(user.getId(), user.getEmail(), "TICKET_DELETED", "TICKET",
                    existing.getTicketNumber(), "Deleted ticket: " + existing.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK,
                    "Ticket " + existing.getTicketNumber() + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete ticket");
        }
    }

    private void handleAddComment(HttpServletRequest req, HttpServletResponse resp, User user, int ticketId)
            throws IOException {
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String commentText = JsonUtil.getString(body, "body");
        if (ValidationUtil.isBlank(commentText)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Comment cannot be empty");
            return;
        }

        try {
            Ticket ticket = ticketDAO.findById(ticketId);
            if (ticket == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            if (!canAccessTicket(user, ticket)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }
            boolean requestedInternal = Boolean.TRUE.equals(JsonUtil.getBoolean(body, "internal"));
            boolean isInternal = AuthFilter.isStaff(user) && requestedInternal;

            TicketComment created = ticketDAO.addComment(ticketId, user.getId(), commentText, isInternal);
            notificationService.notifyTicketComment(ticket, user.getId(), user.getFullName(), isInternal);
            auditDAO.log(user.getId(), user.getEmail(),
                    isInternal ? "TICKET_INTERNAL_NOTE" : "TICKET_COMMENT",
                    "TICKET", ticket.getTicketNumber(),
                    "Added " + (isInternal ? "internal note" : "comment"),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(), "Comment added");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to add comment");
        }
    }

    private boolean canAccessTicket(User user, Ticket ticket) {
        if (AuthFilter.isAdmin(user)) return true;
        if (AuthFilter.isTechnician(user)) {
            return Integer.valueOf(user.getId()).equals(ticket.getAssigneeId())
                    || ticket.getRequesterId() == user.getId();
        }
        return ticket.getRequesterId() == user.getId();
    }
}
