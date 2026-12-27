package com.eitsom.service;

import com.eitsom.dao.NotificationDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.dao.UserDAO;
import com.eitsom.model.Asset;
import com.eitsom.model.ChangeRequest;
import com.eitsom.model.Ticket;
import com.eitsom.model.User;
import java.sql.SQLException;
import java.util.List;

/**
 * Reusable notification orchestration service backed by MySQL.
 * Honors toggles configured in system_settings.
 */
public class NotificationService {

    private final NotificationDAO notificationDAO = new NotificationDAO();
    private final UserDAO userDAO = new UserDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    private boolean isEnabled() {
        return settingsDAO.getBoolean("notifications.enabled", true);
    }

    public void notifyTicketCreated(Ticket ticket) {
        if (!isEnabled() || !settingsDAO.getBoolean("notifications.on_ticket_create", true)) {
            return;
        }
        // Confirm creation to requester
        notificationDAO.create(
                ticket.getRequesterId(),
                ticket.getId(),
                "TICKET_CREATED",
                "Ticket Created: " + ticket.getTicketNumber(),
                "Your " + ticket.getPriority() + " request \"" + ticket.getTitle() + "\" has been logged."
        );

        // Notify assigned technician if pre-assigned
        if (ticket.getAssigneeId() != null && ticket.getAssigneeId() != ticket.getRequesterId()) {
            notifyTicketAssigned(ticket, ticket.getAssigneeId());
        } else {
            // Otherwise notify admins for triage
            try {
                List<User> admins = userDAO.findAdmins();
                for (User admin : admins) {
                    if (admin.getId() != ticket.getRequesterId()) {
                        notificationDAO.create(
                                admin.getId(),
                                ticket.getId(),
                                "TICKET_CREATED",
                                "New Unassigned Ticket: " + ticket.getTicketNumber(),
                                ticket.getRequesterName() + " submitted \"" + ticket.getTitle() + "\" (" + ticket.getPriority() + ")."
                        );
                    }
                }
            } catch (SQLException ignored) {
            }
        }
    }

    public void notifyTicketAssigned(Ticket ticket, int technicianUserId) {
        if (!isEnabled() || !settingsDAO.getBoolean("notifications.on_ticket_assign", true)) {
            return;
        }
        notificationDAO.create(
                technicianUserId,
                ticket.getId(),
                "TICKET_ASSIGNED",
                "Assigned to You: " + ticket.getTicketNumber(),
                "You have been assigned \"" + ticket.getTitle() + "\" (" + ticket.getPriority() + ")."
        );
        if (ticket.getRequesterId() != technicianUserId) {
            String techName = ticket.getAssigneeName() != null ? ticket.getAssigneeName() : "a technician";
            notificationDAO.create(
                    ticket.getRequesterId(),
                    ticket.getId(),
                    "TICKET_ASSIGNED",
                    "Ticket Assigned: " + ticket.getTicketNumber(),
                    "Your ticket is now assigned to " + techName + "."
            );
        }
    }

    public void notifyTicketStatusUpdated(Ticket ticket, String oldStatus, int actorUserId) {
        if (!isEnabled() || !settingsDAO.getBoolean("notifications.on_status_change", true)) {
            return;
        }
        String newStatus = ticket.getStatus();
        boolean resolved = "RESOLVED".equals(newStatus) || "CLOSED".equals(newStatus);
        String type = resolved ? "TICKET_RESOLVED" : "TICKET_STATUS_UPDATED";
        String title = resolved
                ? "Ticket Resolved: " + ticket.getTicketNumber()
                : "Status Updated: " + ticket.getTicketNumber();
        String msg = "Ticket \"" + ticket.getTitle() + "\" moved from " + oldStatus + " to " + newStatus + ".";

        if (ticket.getRequesterId() != actorUserId) {
            notificationDAO.create(ticket.getRequesterId(), ticket.getId(), type, title, msg);
        }
        if (ticket.getAssigneeId() != null && ticket.getAssigneeId() != actorUserId) {
            notificationDAO.create(ticket.getAssigneeId(), ticket.getId(), type, title, msg);
        }
        if (resolved) {
            try {
                for (User admin : userDAO.findAdmins()) {
                    if (admin.getId() != actorUserId && admin.getId() != ticket.getRequesterId()) {
                        notificationDAO.create(admin.getId(), ticket.getId(), type, title, msg);
                    }
                }
            } catch (SQLException ignored) {
            }
        }
    }

    public void notifyTicketComment(Ticket ticket, int authorId, String authorName, boolean isInternal) {
        if (!isEnabled()) {
            return;
        }
        String title = (isInternal ? "Internal Note on " : "New Reply on ") + ticket.getTicketNumber();
        String msg = authorName + " commented on \"" + ticket.getTitle() + "\".";
        if (!isInternal && ticket.getRequesterId() != authorId) {
            notificationDAO.create(ticket.getRequesterId(), ticket.getId(), "TICKET_STATUS_UPDATED", title, msg);
        }
        if (ticket.getAssigneeId() != null && ticket.getAssigneeId() != authorId) {
            notificationDAO.create(ticket.getAssigneeId(), ticket.getId(), "TICKET_STATUS_UPDATED", title, msg);
        }
    }

    public void notifyAssetAssigned(Asset asset, int employeeUserId) {
        if (!isEnabled()) {
            return;
        }
        notificationDAO.create(
                employeeUserId,
                null,
                "ASSET_ASSIGNED",
                "Asset Assigned: " + asset.getAssetTag(),
                asset.getName() + " (" + asset.getAssetType() + ") has been assigned to you."
        );
    }

    public void notifyChangeSubmitted(ChangeRequest cr) {
        if (!isEnabled()) {
            return;
        }
        try {
            for (User admin : userDAO.findAdmins()) {
                if (admin.getId() != cr.getRequestedBy()) {
                    notificationDAO.create(
                            admin.getId(),
                            null,
                            "SYSTEM",
                            "CAB Approval Requested: " + cr.getChangeNumber(),
                            cr.getRequestedByName() + " submitted \"" + cr.getTitle() + "\" (" + cr.getRiskLevel() + " risk)."
                    );
                }
            }
        } catch (SQLException ignored) {
        }
    }

    public void notifyChangeDecision(ChangeRequest cr, int actorUserId) {
        if (!isEnabled()) {
            return;
        }
        if (cr.getRequestedBy() != actorUserId) {
            notificationDAO.create(
                    cr.getRequestedBy(),
                    null,
                    "SYSTEM",
                    "Change " + cr.getChangeNumber() + " " + cr.getStatus(),
                    "Your RFC \"" + cr.getTitle() + "\" was updated to " + cr.getStatus() + " by CAB."
            );
        }
    }
}
