package it.pik.mmst.db;

import it.pik.mmst.model.Candle;
import it.pik.mmst.model.enums.CandleType;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Candle entities in SQLite.
 */
public class CandleRepository {

    private final DatabaseManager dbManager;

    public CandleRepository() {
        this(DatabaseManager.getInstance());
    }

    public CandleRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public int saveBatch(String symbol, String sessionDate, List<Candle> candles) throws SQLException {
        if (candles == null || candles.isEmpty()) {
            return 0;
        }
        String sym = (symbol != null && !symbol.isBlank()) ? symbol : "DEFAULT";
        String date = (sessionDate != null && !sessionDate.isBlank()) ? sessionDate : "TODAY";

        String sql = """
            INSERT OR REPLACE INTO candles
            (id, symbol, session_date, candle_type, time, aperture, closure, pick_max, pick_min,
             volumes, upper_band, lower_band, supertrend, price_step, closed, trade, sequence)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int count = 0;
                for (Candle c : candles) {
                    ps.setInt(1, c.getId());
                    ps.setString(2, c.getSymbol() != null && !c.getSymbol().isBlank() ? c.getSymbol() : sym);
                    ps.setString(3, date);
                    ps.setInt(4, c.getCandleType() != null ? c.getCandleType().getCode() : CandleType.VOLUME.getCode());
                    ps.setString(5, c.getTime() != null ? c.getTime() : "");
                    ps.setDouble(6, c.getAperture());
                    ps.setDouble(7, c.getClosure());
                    ps.setDouble(8, c.getPickMax());
                    ps.setDouble(9, c.getPickMin());
                    ps.setDouble(10, c.getVolumes());
                    ps.setDouble(11, c.getUpperBand());
                    ps.setDouble(12, c.getLowerBand());
                    ps.setDouble(13, c.getSupertrend());
                    ps.setDouble(14, c.getPriceStep());
                    ps.setInt(15, c.isClosed() ? 1 : 0);
                    ps.setInt(16, c.getTrade());
                    ps.setInt(17, c.getSequence());
                    ps.addBatch();
                    count++;
                    if (count % 500 == 0) {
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

    public List<Candle> findBySession(String symbol, String sessionDate, CandleType candleType) throws SQLException {
        List<Candle> result = new ArrayList<>();
        String sql = """
            SELECT id, symbol, candle_type, time, aperture, closure, pick_max, pick_min,
                   volumes, upper_band, lower_band, supertrend, price_step, closed, trade, sequence
            FROM candles
            WHERE symbol = ? AND session_date = ? AND candle_type = ?
            ORDER BY id ASC;
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, sessionDate);
            ps.setInt(3, candleType != null ? candleType.getCode() : CandleType.VOLUME.getCode());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Candle c = new Candle();
                    c.setId(rs.getInt("id"));
                    c.setSymbol(rs.getString("symbol"));
                    c.setCandleType(CandleType.fromCode(rs.getInt("candle_type")));
                    c.setTime(rs.getString("time"));
                    c.setAperture(rs.getDouble("aperture"));
                    c.setClosure(rs.getDouble("closure"));
                    c.setPickMax(rs.getDouble("pick_max"));
                    c.setPickMin(rs.getDouble("pick_min"));
                    c.setVolumes(rs.getDouble("volumes"));
                    c.setUpperBand(rs.getDouble("upper_band"));
                    c.setLowerBand(rs.getDouble("lower_band"));
                    c.setSupertrend(rs.getDouble("supertrend"));
                    c.setPriceStep(rs.getDouble("price_step"));
                    c.setClosed(rs.getInt("closed") == 1, rs.getInt("trade"));
                    c.setSequence(rs.getInt("sequence"));
                    result.add(c);
                }
            }
        }
        return result;
    }
}
