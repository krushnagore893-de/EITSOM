package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Asset;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class AssetDAO {

    private static final String SELECT_BASE = """
            SELECT a.id, a.asset_tag, a.name, a.asset_type, a.manufacturer, a.model,
                   a.serial_number, a.status, a.assigned_to, u.full_name AS assigned_to_name,
                   a.department_id, d.name AS department_name, a.location,
                   a.purchase_date, a.warranty_expiry, a.cost, a.notes, a.created_at, a.updated_at
            FROM assets a
            LEFT JOIN users u ON a.assigned_to = u.id
            LEFT JOIN departments d ON a.department_id = d.id
            """;

    public List<Asset> findAll(String search, String type, String status, Integer assignedOnlyUserId)
            throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (assignedOnlyUserId != null) {
            sql.append(" AND a.assigned_to = ? ");
            params.add(assignedOnlyUserId);
        }
        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(a.asset_tag) LIKE ? OR LOWER(a.name) LIKE ? OR LOWER(COALESCE(a.serial_number,'')) LIKE ? OR LOWER(COALESCE(a.manufacturer,'')) LIKE ? OR LOWER(COALESCE(a.model,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (type != null && !type.isBlank() && !type.equalsIgnoreCase("ALL")) {
            sql.append(" AND a.asset_type = ? ");
            params.add(type.trim().toUpperCase());
        }
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            sql.append(" AND a.status = ? ");
            params.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY a.created_at DESC, a.id DESC ");

        List<Asset> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public Asset findById(int id) throws SQLException {
        String sql = SELECT_BASE + " WHERE a.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Asset create(Asset a) throws SQLException {
        String sql = """
                INSERT INTO assets (
                    asset_tag, name, asset_type, manufacturer, model, serial_number, status,
                    assigned_to, department_id, location, purchase_date, warranty_expiry, cost, notes
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindFields(ps, a);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return findById(keys.getInt(1));
                }
            }
        }
        return null;
    }

    public Asset update(Asset a) throws SQLException {
        String sql = """
                UPDATE assets
                SET asset_tag = ?, name = ?, asset_type = ?, manufacturer = ?, model = ?,
                    serial_number = ?, status = ?, assigned_to = ?, department_id = ?,
                    location = ?, purchase_date = ?, warranty_expiry = ?, cost = ?, notes = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindFields(ps, a);
            ps.setInt(15, a.getId());
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(a.getId()) : null;
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM assets WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private void bindFields(PreparedStatement ps, Asset a) throws SQLException {
        ps.setString(1, a.getAssetTag().toUpperCase());
        ps.setString(2, a.getName());
        ps.setString(3, a.getAssetType());
        ps.setString(4, a.getManufacturer());
        ps.setString(5, a.getModel());
        ps.setString(6, a.getSerialNumber());
        ps.setString(7, a.getStatus());
        if (a.getAssignedTo() != null) {
            ps.setInt(8, a.getAssignedTo());
        } else {
            ps.setNull(8, Types.INTEGER);
        }
        if (a.getDepartmentId() != null) {
            ps.setInt(9, a.getDepartmentId());
        } else {
            ps.setNull(9, Types.INTEGER);
        }
        ps.setString(10, a.getLocation());
        if (a.getPurchaseDate() != null) {
            ps.setDate(11, a.getPurchaseDate());
        } else {
            ps.setNull(11, Types.DATE);
        }
        if (a.getWarrantyExpiry() != null) {
            ps.setDate(12, a.getWarrantyExpiry());
        } else {
            ps.setNull(12, Types.DATE);
        }
        ps.setBigDecimal(13, a.getCost() != null ? a.getCost() : BigDecimal.ZERO);
        ps.setString(14, a.getNotes());
    }

    private Asset mapRow(ResultSet rs) throws SQLException {
        Asset a = new Asset();
        a.setId(rs.getInt("id"));
        a.setAssetTag(rs.getString("asset_tag"));
        a.setName(rs.getString("name"));
        a.setAssetType(rs.getString("asset_type"));
        a.setManufacturer(rs.getString("manufacturer"));
        a.setModel(rs.getString("model"));
        a.setSerialNumber(rs.getString("serial_number"));
        a.setStatus(rs.getString("status"));
        int assignedTo = rs.getInt("assigned_to");
        a.setAssignedTo(rs.wasNull() ? null : assignedTo);
        a.setAssignedToName(rs.getString("assigned_to_name"));
        int deptId = rs.getInt("department_id");
        a.setDepartmentId(rs.wasNull() ? null : deptId);
        a.setDepartmentName(rs.getString("department_name"));
        a.setLocation(rs.getString("location"));
        a.setPurchaseDate(rs.getDate("purchase_date"));
        a.setWarrantyExpiry(rs.getDate("warranty_expiry"));
        a.setCost(rs.getBigDecimal("cost"));
        a.setNotes(rs.getString("notes"));
        a.setCreatedAt(rs.getTimestamp("created_at"));
        a.setUpdatedAt(rs.getTimestamp("updated_at"));
        return a;
    }
}
