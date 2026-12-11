package it.pik.mmst.db;

import it.pik.mmst.model.Tick;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Tick entities in SQLite.
 * Provides high-speed batch inserts and indexed retrieval for simulation and live monitoring.
 */
public class TickRepository {

    private static final Logger logger = LoggerFactory.getLogger(TickRepository.class);
    private final DatabaseManager dbManager;

    public TickRepository() {
        this(DatabaseManager.getInstance());
    }

    public TickRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void save(Tick tick) throws SQLException {
        String sql = """
            INSERT OR REPLACE INTO ticks 
            (id, symbol, session_date, tick_time, delta_volume, total_volume, last_value, double_c_forecast, c_forecast)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setStatementParams(ps, tick);
            ps.executeUpdate();
        }
    }

    public int saveBatch(List<Tick> ticks) throws SQLException {
        if (ticks == null || ticks.isEmpty()) {
            return 0;
        }

        String sql = """
            INSERT OR REPLACE INTO ticks 
            (id, symbol, session_date, tick_time, delta_volume, total_volume, last_value, double_c_forecast, c_forecast)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int count = 0;
                for (Tick tick : ticks) {
                    setStatementParams(ps, tick);
                    ps.addBatch();
                    count++;
                    if (count % 1000 == 0) {
                        ps.executeBatch();
                    }
                }
                ps.executeBatch();
                conn.commit();
                return count;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private void setStatementParams(PreparedStatement ps, Tick tick) throws SQLException {
        ps.setLong(1, tick.getId());
        ps.setString(2, tick.getSymbol() != null ? tick.getSymbol() : "DEFAULT");
        ps.setString(3, tick.getSessionDate() != null ? tick.getSessionDate() : "TODAY");
        ps.setString(4, tick.getTime() != null ? tick.getTime() : "");
        ps.setInt(5, tick.getDeltaVolume());
        ps.setInt(6, tick.getTotalVolume());
        ps.setDouble(7, tick.getLastValue());
        ps.setDouble(8, tick.getDoubleCForecast());
        ps.setDouble(9, tick.getCForecast());
    }

    public List<Tick> findBySymbolAndDate(String symbol, String sessionDate) throws SQLException {
        List<Tick> result = new ArrayList<>();
        String sql = """
            SELECT id, symbol, session_date, tick_time, delta_volume, total_volume, 
                   last_value, double_c_forecast, c_forecast
            FROM ticks
            WHERE symbol = ? AND session_date = ?
            ORDER BY id ASC;
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, sessionDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Tick tick = mapResultSet(rs);
                    result.add(tick);
                }
            }
        }
        return result;
    }

    public List<Tick> findLatestTicks(String symbol, int limit) throws SQLException {
        List<Tick> result = new ArrayList<>();
        String sql = """
            SELECT id, symbol, session_date, tick_time, delta_volume, total_volume, 
                   last_value, double_c_forecast, c_forecast
            FROM ticks
            WHERE symbol = ?
            ORDER BY id DESC
            LIMIT ?;
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(0, mapResultSet(rs)); // Keep in ascending order
                }
            }
        }
        return result;
    }

    public List<String> getDistinctSymbols() throws SQLException {
        List<String> symbols = new ArrayList<>();
        String sql = "SELECT DISTINCT symbol FROM ticks ORDER BY symbol ASC;";
        try (Connection conn = dbManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                symbols.add(rs.getString("symbol"));
            }
        }
        return symbols;
    }

    public List<String> getDistinctDates(String symbol) throws SQLException {
        List<String> dates = new ArrayList<>();
        String sql = "SELECT DISTINCT session_date FROM ticks WHERE symbol = ? ORDER BY session_date DESC;";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    dates.add(rs.getString("session_date"));
                }
            }
        }
        return dates;
    }

    public long countTicks(String symbol, String sessionDate) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ticks WHERE symbol = ? AND session_date = ?;";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, sessionDate);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        }
        return 0;
    }

    public void deleteSession(String symbol, String sessionDate) throws SQLException {
        String sql = "DELETE FROM ticks WHERE symbol = ? AND session_date = ?;";
        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, sessionDate);
            ps.executeUpdate();
        }
    }

    private Tick mapResultSet(ResultSet rs) throws SQLException {
        Tick t = new Tick();
        t.setId(rs.getLong("id"));
        t.setSymbol(rs.getString("symbol"));
        t.setSessionDate(rs.getString("session_date"));
        t.setTime(rs.getString("tick_time"));
        t.setDeltaVolume(rs.getInt("delta_volume"));
        t.setTotalVolume(rs.getInt("total_volume"));
        t.setLastValue(rs.getDouble("last_value"));
        t.setDoubleCForecast(rs.getDouble("double_c_forecast"));
        t.setCForecast(rs.getDouble("c_forecast"));
        return t;
    }
}
