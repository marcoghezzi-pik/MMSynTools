package it.pik.mmst.db;

import it.pik.mmst.engine.ga.Chromosome;
import it.pik.mmst.model.enums.OptimizeMode;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Genetic / Real-Time Optimization runs in SQLite.
 */
public class OptimizationRunRepository {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final DatabaseManager dbManager;

    public record OptimizationRunRecord(
            long id,
            String symbol,
            String runDate,
            OptimizeMode mode,
            String chromosomeParams,
            int profit,
            int operations,
            double fitness
    ) {}

    public OptimizationRunRepository() {
        this(DatabaseManager.getInstance());
    }

    public OptimizationRunRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void saveRun(String symbol, OptimizeMode mode, Chromosome best) throws SQLException {
        if (best == null) return;
        String sql = """
            INSERT INTO optimization_runs (symbol, run_date, mode, chromosome_params, profit, operations, fitness)
            VALUES (?, ?, ?, ?, ?, ?, ?);
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, (symbol != null && !symbol.isBlank()) ? symbol : "DEFAULT");
            ps.setString(2, LocalDateTime.now().format(TS_FMT));
            ps.setInt(3, mode != null ? mode.getCode() : OptimizeMode.ROSSA_DOUBLE_TRIX.getCode());
            ps.setString(4, best.getConfig().toString());
            ps.setInt(5, best.getProfit());
            ps.setInt(6, best.getOperationsCount());
            ps.setDouble(7, best.getFitness());
            ps.executeUpdate();
        }
    }

    public List<OptimizationRunRecord> findRecentRuns(String symbol, int limit) throws SQLException {
        List<OptimizationRunRecord> runs = new ArrayList<>();
        String sql = """
            SELECT id, symbol, run_date, mode, chromosome_params, profit, operations, fitness
            FROM optimization_runs
            WHERE symbol = ?
            ORDER BY id DESC
            LIMIT ?;
        """;

        try (Connection conn = dbManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setInt(2, limit > 0 ? limit : 20);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    runs.add(new OptimizationRunRecord(
                            rs.getLong("id"),
                            rs.getString("symbol"),
                            rs.getString("run_date"),
                            OptimizeMode.fromCode(rs.getInt("mode")),
                            rs.getString("chromosome_params"),
                            rs.getInt("profit"),
                            rs.getInt("operations"),
                            rs.getDouble("fitness")
                    ));
                }
            }
        }
        return runs;
    }
}
