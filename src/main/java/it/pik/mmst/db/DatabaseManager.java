package it.pik.mmst.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages SQLite local database lifecycle, connection pooling, and schema setup.
 */
public class DatabaseManager {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseManager.class);
    private static DatabaseManager instance;

    private final String dbPath;
    private final String jdbcUrl;

    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            String defaultDir = System.getProperty("user.dir") + File.separator + "data";
            File dir = new File(defaultDir);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String defaultDb = defaultDir + File.separator + "mmst.db";
            instance = new DatabaseManager(defaultDb);
        }
        return instance;
    }

    public static synchronized DatabaseManager init(String dbFilePath) {
        instance = new DatabaseManager(dbFilePath);
        return instance;
    }

    public DatabaseManager(String dbPath) {
        this.dbPath = dbPath;
        this.jdbcUrl = "jdbc:sqlite:" + dbPath;
        initDatabase();
    }

    public Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement stmt = conn.createStatement()) {
            // WAL mode and normal synchronous for ultra-fast trading tick reads & writes
            stmt.execute("PRAGMA journal_mode=WAL;");
            stmt.execute("PRAGMA synchronous=NORMAL;");
            stmt.execute("PRAGMA foreign_keys=ON;");
        }
        return conn;
    }

    private void initDatabase() {
        logger.info("Initializing SQLite database at: {}", dbPath);
        File dbFile = new File(dbPath);
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // Ticks table (replaces .tct files)
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS ticks (
                    id INTEGER NOT NULL,
                    symbol TEXT NOT NULL,
                    session_date TEXT NOT NULL,
                    tick_time TEXT NOT NULL,
                    delta_volume INTEGER NOT NULL,
                    total_volume INTEGER NOT NULL,
                    last_value REAL NOT NULL,
                    double_c_forecast REAL NOT NULL,
                    c_forecast REAL NOT NULL,
                    PRIMARY KEY (symbol, session_date, id)
                );
            """);

            stmt.execute("CREATE INDEX IF NOT EXISTS idx_ticks_sym_date ON ticks(symbol, session_date);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_ticks_time ON ticks(tick_time);");

            // Candles table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS candles (
                    id INTEGER NOT NULL,
                    symbol TEXT NOT NULL,
                    session_date TEXT NOT NULL,
                    candle_type INTEGER NOT NULL,
                    time TEXT NOT NULL,
                    aperture REAL NOT NULL,
                    closure REAL NOT NULL,
                    pick_max REAL NOT NULL,
                    pick_min REAL NOT NULL,
                    volumes REAL NOT NULL,
                    upper_band REAL,
                    lower_band REAL,
                    supertrend REAL,
                    price_step REAL,
                    closed INTEGER NOT NULL,
                    trade INTEGER NOT NULL,
                    sequence INTEGER NOT NULL,
                    PRIMARY KEY (symbol, session_date, candle_type, id)
                );
            """);

            // Trades table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS trades (
                    id INTEGER NOT NULL,
                    symbol TEXT NOT NULL,
                    session_date TEXT NOT NULL,
                    trade_type INTEGER NOT NULL,
                    aperture_candle_id INTEGER NOT NULL,
                    closure_candle_id INTEGER,
                    executed REAL NOT NULL,
                    nt_executed REAL,
                    base_point REAL,
                    pick REAL,
                    roof_value REAL,
                    roof_price_step REAL,
                    gain_loss INTEGER,
                    gain_pick INTEGER,
                    loss_pick INTEGER,
                    atr REAL,
                    supertrend REAL,
                    c_forecast REAL,
                    PRIMARY KEY (symbol, session_date, id)
                );
            """);

            // App & Strategy Settings table (replaces old .ini files)
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS app_settings (
                    section TEXT NOT NULL,
                    key_name TEXT NOT NULL,
                    val_text TEXT,
                    PRIMARY KEY (section, key_name)
                );
            """);

            // Genetic Optimization results
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS optimization_runs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    symbol TEXT NOT NULL,
                    run_date TEXT NOT NULL,
                    mode INTEGER NOT NULL,
                    chromosome_params TEXT NOT NULL,
                    profit INTEGER NOT NULL,
                    operations INTEGER NOT NULL,
                    fitness REAL NOT NULL
                );
            """);

            logger.info("SQLite database schema initialized successfully.");
        } catch (SQLException e) {
            logger.error("Failed to initialize SQLite database", e);
            throw new RuntimeException("SQLite initialization failed", e);
        }
    }

    public String getDbPath() {
        return dbPath;
    }
}
