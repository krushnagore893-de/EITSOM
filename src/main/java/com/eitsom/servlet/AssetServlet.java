package com.eitsom.servlet;

import com.eitsom.dao.AssetAssignmentDAO;
import com.eitsom.dao.AssetDAO;
import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.EmployeeDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Asset;
import com.eitsom.model.AssetAssignment;
import com.eitsom.model.Employee;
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
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@WebServlet(name = "AssetServlet", urlPatterns = "/api/assets/*")
public class AssetServlet extends HttpServlet {

    private final AssetDAO assetDAO = new AssetDAO();
    private final AssetAssignmentDAO assignmentDAO = new AssetAssignmentDAO();
    private final EmployeeDAO employeeDAO = new EmployeeDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final NotificationService notificationService = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                boolean mineOnly = "true".equalsIgnoreCase(req.getParameter("mine"));
                Integer assignedOnly = (mineOnly || !AuthFilter.isStaff(user)) ? user.getId() : null;
                List<Asset> assets = assetDAO.findAll(
                        req.getParameter("search"),
                        req.getParameter("type"),
                        req.getParameter("status"),
                        assignedOnly
                );
                ResponseUtil.sendOk(resp, assets.stream().map(Asset::toMap).toList());
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid asset ID");
                return;
            }
            Asset asset = assetDAO.findById(id);
            if (asset == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Asset not found");
                return;
            }
            if (!AuthFilter.isStaff(user) && !Integer.valueOf(user.getId()).equals(asset.getAssignedTo())) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if ("assignments".equals(sub)) {
                List<AssetAssignment> history = assignmentDAO.findByAssetId(id);
                ResponseUtil.sendOk(resp, history.stream().map(AssetAssignment::toMap).toList());
                return;
            }
            ResponseUtil.sendOk(resp, asset.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load IT assets");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can register or assign assets");
            return;
        }
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "assign".equals(sub)) {
                handleAssign(req, resp, user, id);
                return;
            }
            if (id != null && "unassign".equals(sub)) {
                handleUnassign(req, resp, user, id);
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

        Asset asset = buildFromBody(new Asset(), body, resp);
        if (asset == null) return;

        try {
            Asset created = assetDAO.create(asset);
            if (created.getAssignedTo() != null) {
                syncAssignmentHistoryAndNotify(created, user.getId(), "Initial assignment");
            }
            auditDAO.log(user.getId(), user.getEmail(), "ASSET_CREATED", "ASSET",
                    created.getAssetTag(), "Registered asset: " + created.getName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Asset " + created.getAssetTag() + " registered");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Asset tag or serial number already exists");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to register asset");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can update assets");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid asset ID");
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
            Asset existing = assetDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Asset not found");
                return;
            }
            Integer prevAssignedTo = existing.getAssignedTo();
            Asset updatedModel = buildFromBody(existing, body, resp);
            if (updatedModel == null) return;

            Asset updated = assetDAO.update(updatedModel);
            Integer newAssignedTo = updated.getAssignedTo();
            if (newAssignedTo != null && !newAssignedTo.equals(prevAssignedTo)) {
                syncAssignmentHistoryAndNotify(updated, user.getId(), "Updated via Asset Edit");
            } else if (newAssignedTo == null && prevAssignedTo != null) {
                assignmentDAO.unassignAsset(updated.getId(), "Returned", updated.getStatus(), "Cleared via Asset Edit");
            }
            auditDAO.log(user.getId(), user.getEmail(), "ASSET_UPDATED", "ASSET",
                    updated.getAssetTag(), "Updated asset status to " + updated.getStatus(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Asset tag or serial number already exists");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update asset");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete assets");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid asset ID");
            return;
        }
        try {
            Asset existing = assetDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Asset not found");
                return;
            }
            assetDAO.delete(id);
            auditDAO.log(user.getId(), user.getEmail(), "ASSET_DELETED", "ASSET",
                    existing.getAssetTag(), "Deleted asset: " + existing.getName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK,
                    "Asset " + existing.getAssetTag() + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete asset");
        }
    }

    private Asset buildFromBody(Asset a, Map<String, Object> body, HttpServletResponse resp)
            throws IOException {
        String tag = JsonUtil.getString(body, "assetTag");
        String name = JsonUtil.getString(body, "name");
        if (ValidationUtil.isBlank(tag) || ValidationUtil.isBlank(name)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Asset tag and name are required");
            return null;
        }
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "assetType"),
                ValidationUtil.ASSET_TYPES, a.getAssetType() != null ? a.getAssetType() : "LAPTOP");
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"),
                ValidationUtil.ASSET_STATUSES, a.getStatus() != null ? a.getStatus() : "IN_STOCK");
        if (type == null || status == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid asset type or status");
            return null;
        }

        a.setAssetTag(tag.toUpperCase());
        a.setName(name);
        a.setAssetType(type);
        a.setStatus(status);
        a.setManufacturer(ValidationUtil.blankToNull(JsonUtil.getString(body, "manufacturer")));
        a.setModel(ValidationUtil.blankToNull(JsonUtil.getString(body, "model")));
        a.setSerialNumber(ValidationUtil.blankToNull(JsonUtil.getString(body, "serialNumber")));
        a.setAssignedTo(JsonUtil.getInt(body, "assignedTo"));
        a.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
        a.setLocation(ValidationUtil.blankToNull(JsonUtil.getString(body, "location")));
        a.setPurchaseDate(ValidationUtil.parseSqlDate(JsonUtil.getString(body, "purchaseDate")));
        a.setWarrantyExpiry(ValidationUtil.parseSqlDate(JsonUtil.getString(body, "warrantyExpiry")));
        BigDecimal cost = JsonUtil.getDecimal(body, "cost");
        a.setCost(cost != null && cost.compareTo(BigDecimal.ZERO) >= 0 ? cost : BigDecimal.ZERO);
        a.setNotes(ValidationUtil.blankToNull(JsonUtil.getString(body, "notes")));
        return a;
    }

    private void handleAssign(HttpServletRequest req, HttpServletResponse resp, User actor, int assetId)
            throws IOException {
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        Integer employeeId = JsonUtil.getInt(body, "employeeId");
        Integer userId = JsonUtil.getInt(body, "userId");
        String condition = ValidationUtil.blankToNull(JsonUtil.getString(body, "condition"));
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));

        try {
            Asset asset = assetDAO.findById(assetId);
            if (asset == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Asset not found");
                return;
            }
            Employee emp = null;
            if (employeeId != null) {
                emp = employeeDAO.findById(employeeId);
            } else if (userId != null) {
                emp = employeeDAO.findByUserId(userId);
            }
            if (emp == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Please select a valid employee to assign this asset");
                return;
            }

            AssetAssignment record = assignmentDAO.assignAsset(
                    assetId, emp.getId(), emp.getUserId(), emp.getDepartmentId(),
                    actor.getId(), condition, notes);
            Asset updated = assetDAO.findById(assetId);
            notificationService.notifyAssetAssigned(updated, emp.getUserId());
            auditDAO.log(actor.getId(), actor.getEmail(), "ASSET_ASSIGNED", "ASSET",
                    updated.getAssetTag(),
                    "Assigned " + updated.getAssetTag() + " to " + emp.getFullName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, JsonUtil.mapOf(
                    "asset", updated.toMap(),
                    "assignment", record != null ? record.toMap() : null));
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to assign asset");
        }
    }

    private void handleUnassign(HttpServletRequest req, HttpServletResponse resp, User actor, int assetId)
            throws IOException {
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String condition = ValidationUtil.blankToNull(JsonUtil.getString(body, "conditionOnReturn"));
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "newStatus"),
                ValidationUtil.ASSET_STATUSES, "IN_STOCK");
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));

        try {
            Asset asset = assetDAO.findById(assetId);
            if (asset == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Asset not found");
                return;
            }
            assignmentDAO.unassignAsset(assetId, condition, status, notes);
            Asset updated = assetDAO.findById(assetId);
            auditDAO.log(actor.getId(), actor.getEmail(), "ASSET_UNASSIGNED", "ASSET",
                    updated.getAssetTag(),
                    "Unassigned " + updated.getAssetTag() + " (status -> " + updated.getStatus() + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to unassign asset");
        }
    }

    private void syncAssignmentHistoryAndNotify(Asset asset, int actorUserId, String notes) {
        try {
            Employee emp = employeeDAO.findByUserId(asset.getAssignedTo());
            if (emp != null) {
                assignmentDAO.assignAsset(
                        asset.getId(), emp.getId(), emp.getUserId(),
                        emp.getDepartmentId(), actorUserId, "Good", notes);
                notificationService.notifyAssetAssigned(asset, emp.getUserId());
            } else {
                notificationService.notifyAssetAssigned(asset, asset.getAssignedTo());
            }
        } catch (SQLException ignored) {
            // Keep asset record update intact if optional history table is absent
        }
    }
}
