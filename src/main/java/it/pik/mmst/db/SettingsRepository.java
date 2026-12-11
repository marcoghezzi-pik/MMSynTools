package it.pik.mmst.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/**
 * Repository for key-value configuration storage in SQLite.
 * Replaces C++ Win32 GetPrivateProfileString and WritePrivateProfileString (.ini files).
 */
public class SettingsRepository {

    private static final Logger logger = LoggerFactory.getLogger(SettingsRepository.class);
    private final DatabaseManager dbManager;

    public SettingsRepository() {
        this(DatabaseManager.getInstance());
    }

    public SettingsRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void setProperty(String section, String key, String value) {
        String sql = "INSERT OR REPLACE INTO app_settings (section, key_name, val_text) VALUES (?, ?, ?);";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, section);
            ps.setString(2, key);
            ps.setString(3, value);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.error("Error setting property [{}] {}={}", section, key, value, e);
        }
    }

    public String getProperty(String section, String key, String defaultValue) {
        String sql = "SELECT val_text FROM app_settings WHERE section = ? AND key_name = ?;";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, section);
            ps.setString(2, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String val = rs.getString(1);
                    return val != null ? val : defaultValue;
                }
            }
        } catch (SQLException e) {
            logger.error("Error reading property [{}] {}", section, key, e);
        }
        return defaultValue;
    }

    public int getInt(String section, String key, int defaultValue) {
        String val = getProperty(section, key, null);
        if (val == null) return defaultValue;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public double getDouble(String section, String key, double defaultValue) {
        String val = getProperty(section, key, null);
        if (val == null) return defaultValue;
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public boolean getBoolean(String section, String key, boolean defaultValue) {
        String val = getProperty(section, key, null);
        if (val == null) return defaultValue;
        return "1".equals(val) || "true".equalsIgnoreCase(val);
    }

    public Map<String, String> getSection(String section) {
        Map<String, String> map = new HashMap<>();
        String sql = "SELECT key_name, val_text FROM app_settings WHERE section = ?;";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, section);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString(1), rs.getString(2));
                }
            }
        } catch (SQLException e) {
            logger.error("Error getting section [{}]", section, e);
        }
        return map;
    }
}
