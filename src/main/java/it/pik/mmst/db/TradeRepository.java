package it.pik.mmst.db;

import it.pik.mmst.model.Trade;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Trade entities in SQLite.
 */
public class TradeRepository {

    private final DatabaseManager dbManager;

    public TradeRepository() {
        this(DatabaseManager.getInstance());
    }

    public TradeRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void save(String symbol, String sessionDate, Trade trade) throws SQLException {
        if (trade == null) return;
        String sym = (symbol != null && !symbol.isBlank()) ? symbol : "DEFAULT";
        String date = (sessionDate != null && !sessionDate.isBlank()) ? sessionDate : "TODAY";

        String sql = """
            INSERT OR REPLACE INTO trades
            (id, symbol, session_date, trade_type, aperture_candle_id, closure_candle_id,
             executed, nt_executed, base_point, pick, roof_value, roof_price_step,
             gain_loss, gain_pick, loss_pick, atr, supertrend, c_forecast)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindTrade(ps, sym, date, trade);
            ps.executeUpdate();
        }
    }

    public int saveBatch(String symbol, String sessionDate, List<Trade> trades) throws SQLException {
        if (trades == null || trades.isEmpty()) return 0;
        String sym = (symbol != null && !symbol.isBlank()) ? symbol : "DEFAULT";
        String date = (sessionDate != null && !sessionDate.isBlank()) ? sessionDate : "TODAY";

        String sql = """
            INSERT OR REPLACE INTO trades
            (id, symbol, session_date, trade_type, aperture_candle_id, closure_candle_id,
             executed, nt_executed, base_point, pick, roof_value, roof_price_step,
             gain_loss, gain_pick, loss_pick, atr, supertrend, c_forecast)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int count = 0;
                for (Trade t : trades) {
                    bindTrade(ps, sym, date, t);
                    ps.addBatch();
                    count++;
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

    private void bindTrade(PreparedStatement ps, String sym, String date, Trade t) throws SQLException {
        ps.setInt(1, t.getId());
        ps.setString(2, t.getSymbol() != null && !t.getSymbol().isBlank() ? t.getSymbol() : sym);
        ps.setString(3, date);
        ps.setInt(4, t.getTradeType());
        ps.setInt(5, t.getApertureCandleId());
        ps.setInt(6, t.getClosureCandleId());
        ps.setDouble(7, t.getExecuted());
        ps.setDouble(8, t.getNtExecuted());
        ps.setDouble(9, t.getBasePoint());
        ps.setDouble(10, t.getPick());
        ps.setDouble(11, t.getRoofValue());
        ps.setDouble(12, t.getRoofPriceStep());
        ps.setInt(13, t.getGainLoss());
        ps.setInt(14, t.getGainPick());
        ps.setInt(15, t.getLossPick());
        ps.setDouble(16, t.getAtr());
        ps.setDouble(17, t.getSupertrend());
        ps.setDouble(18, t.getCForecast());
    }

    public List<Trade> findBySession(String symbol, String sessionDate) throws SQLException {
        List<Trade> result = new ArrayList<>();
        String sql = """
            SELECT id, symbol, trade_type, aperture_candle_id, closure_candle_id,
                   executed, nt_executed, base_point, pick, roof_value, roof_price_step,
                   gain_loss, gain_pick, loss_pick, atr, supertrend, c_forecast
            FROM trades
            WHERE symbol = ? AND session_date = ?
            ORDER BY id ASC;
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, sessionDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Trade t = new Trade();
                    t.setId(rs.getInt("id"));
                    t.setSymbol(rs.getString("symbol"));
                    t.setTradeType(rs.getInt("trade_type"));
                    t.setApertureCandleId(rs.getInt("aperture_candle_id"));
                    t.setClosureCandleId(rs.getInt("closure_candle_id"));
                    t.setExecuted(rs.getDouble("executed"));
                    t.setNtExecuted(rs.getDouble("nt_executed"));
                    t.setBasePoint(rs.getDouble("base_point"));
                    t.setPick(rs.getDouble("pick"));
                    t.setRoofValue(rs.getDouble("roof_value"));
                    t.setRoofPriceStep(rs.getDouble("roof_price_step"));
                    t.setGainLoss(rs.getInt("gain_loss"));
                    t.setGainPick(rs.getInt("gain_pick"));
                    t.setLossPick(rs.getInt("loss_pick"));
                    t.setAtr(rs.getDouble("atr"));
                    t.setSupertrend(rs.getDouble("supertrend"));
                    t.setCForecast(rs.getDouble("c_forecast"));
                    result.add(t);
                }
            }
        }
        return result;
    }
}
