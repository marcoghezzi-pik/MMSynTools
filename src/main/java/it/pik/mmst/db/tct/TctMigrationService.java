package it.pik.mmst.db.tct;

import it.pik.mmst.db.TickRepository;
import it.pik.mmst.model.Tick;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Migration service to read legacy binary .tct files (versions 100, 101, 102)
 * from Visual C++ 2008 and import them into SQLite database, or export them.
 */
public class TctMigrationService {

    private static final Logger logger = LoggerFactory.getLogger(TctMigrationService.class);

    private final TickRepository tickRepository;

    public TctMigrationService() {
        this(new TickRepository());
    }

    public TctMigrationService(TickRepository tickRepository) {
        this.tickRepository = tickRepository;
    }

    public static class TctHeader {
        public int version;
        public int tickCount;

        public TctHeader(int version, int tickCount) {
            this.version = version;
            this.tickCount = tickCount;
        }
    }

    /**
     * Reads a legacy binary .tct file and returns the list of parsed Tick objects.
     */
    public List<Tick> readTctFile(File file, String overrideSymbol, String overrideDate) throws IOException {
        if (!file.exists() || file.length() < 8) {
            throw new IOException("File does not exist or is too small to be a valid .tct file: " + file.getAbsolutePath());
        }

        // Auto-detect symbol and date from filename if not overridden
        String fileName = file.getName();
        String symbol = overrideSymbol;
        String date = overrideDate;

        if (symbol == null || symbol.isEmpty()) {
            symbol = parseSymbolFromFileName(fileName);
        }
        if (date == null || date.isEmpty()) {
            date = parseDateFromFileName(fileName);
        }

        byte[] allBytes = Files.readAllBytes(file.toPath());
        ByteBuffer buffer = ByteBuffer.wrap(allBytes).order(ByteOrder.LITTLE_ENDIAN);

        int version = buffer.getInt();
        int nTicks = buffer.getInt();

        logger.info("Reading .tct file: {} | Version: {} | Total Ticks: {}", file.getName(), version, nTicks);

        int tickSize = getTickSize(version);
        List<Tick> ticks = new ArrayList<>(Math.min(nTicks, 100_000));

        for (int i = 0; i < nTicks && buffer.remaining() >= tickSize; i++) {
            Tick tick = parseTick(buffer, version);
            tick.setSymbol(symbol);
            tick.setSessionDate(date);
            ticks.add(tick);
        }

        logger.info("Successfully parsed {} ticks from {}", ticks.size(), file.getName());
        return ticks;
    }

    /**
     * Imports a legacy .tct file directly into SQLite database.
     */
    public int importTctToDatabase(File file, String symbol, String date) throws Exception {
        List<Tick> ticks = readTctFile(file, symbol, date);
        int inserted = tickRepository.saveBatch(ticks);
        logger.info("Imported {} ticks into SQLite for symbol='{}' session_date='{}'", inserted, symbol, date);
        return inserted;
    }

    /**
     * Batch import all .tct files in a directory into SQLite.
     */
    public int importDirectory(File directory) {
        if (!directory.exists() || !directory.isDirectory()) {
            return 0;
        }

        File[] files = directory.listFiles((dir, name) -> name.toLowerCase().endsWith(".tct"));
        if (files == null) {
            return 0;
        }

        int totalImported = 0;
        for (File f : files) {
            try {
                totalImported += importTctToDatabase(f, null, null);
            } catch (Exception e) {
                logger.error("Failed to import .tct file: {}", f.getName(), e);
            }
        }
        return totalImported;
    }

    /**
     * Exports ticks from SQLite to a legacy .tct binary file (version 102).
     */
    public void exportToTct(List<Tick> ticks, File outputFile) throws IOException {
        if (outputFile.getParentFile() != null) {
            outputFile.getParentFile().mkdirs();
        }

        int version = Tick.CURRENT_TICK_VERSION; // 102
        int count = ticks != null ? ticks.size() : 0;

        try (DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(outputFile)))) {
            // Write Little-Endian header
            dos.writeInt(Integer.reverseBytes(version));
            dos.writeInt(Integer.reverseBytes(count));

            if (ticks != null) {
                for (Tick t : ticks) {
                    ByteBuffer bb = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
                    bb.putInt((int) t.getId());

                    // Time char[16]
                    byte[] timeBytes = new byte[16];
                    if (t.getTime() != null) {
                        byte[] strBytes = t.getTime().getBytes(StandardCharsets.US_ASCII);
                        System.arraycopy(strBytes, 0, timeBytes, 0, Math.min(strBytes.length, 15));
                    }
                    bb.put(timeBytes);

                    bb.putInt(t.getDeltaVolume());
                    bb.putInt(t.getTotalVolume());
                    bb.putDouble(t.getLastValue());

                    // 3 pointers (12 bytes dummy)
                    bb.putInt(0);
                    bb.putInt(0);
                    bb.putInt(0);

                    bb.putDouble(t.getDoubleCForecast());
                    bb.putDouble(t.getCForecast());

                    dos.write(bb.array());
                }
            }
        }
        logger.info("Exported {} ticks to {}", count, outputFile.getAbsolutePath());
    }

    private Tick parseTick(ByteBuffer buffer, int version) {
        Tick tick = new Tick();

        if (version <= 100) {
            tick.setId(buffer.getInt() & 0xFFFFFFFFL);

            byte[] timeBytes = new byte[256];
            buffer.get(timeBytes);
            tick.setTime(extractCString(timeBytes));

            tick.setDeltaVolume(buffer.getInt());
            tick.setTotalVolume(buffer.getInt());
            tick.setLastValue(buffer.getDouble());

            // 3 x DWORD pointers
            buffer.getInt();
            buffer.getInt();
            buffer.getInt();

            tick.setDoubleCForecast(Tick.UNDEF_VALUE);
            tick.setCForecast(Tick.UNDEF_VALUE);
        } else if (version == 101) {
            tick.setId(buffer.getInt() & 0xFFFFFFFFL);

            byte[] timeBytes = new byte[256];
            buffer.get(timeBytes);
            tick.setTime(extractCString(timeBytes));

            tick.setDeltaVolume(buffer.getInt());
            tick.setTotalVolume(buffer.getInt());
            tick.setLastValue(buffer.getDouble());

            // 3 x DWORD pointers
            buffer.getInt();
            buffer.getInt();
            buffer.getInt();

            buffer.getInt(); // version int
            buffer.getInt(); // dummy int
            tick.setDoubleCForecast(buffer.getDouble());
            tick.setCForecast(buffer.getDouble());
        } else { // version 102+
            tick.setId(buffer.getInt() & 0xFFFFFFFFL);

            byte[] timeBytes = new byte[16];
            buffer.get(timeBytes);
            tick.setTime(extractCString(timeBytes));

            tick.setDeltaVolume(buffer.getInt());
            tick.setTotalVolume(buffer.getInt());
            tick.setLastValue(buffer.getDouble());

            // 3 x DWORD pointers (12 bytes)
            buffer.getInt();
            buffer.getInt();
            buffer.getInt();

            tick.setDoubleCForecast(buffer.getDouble());
            tick.setCForecast(buffer.getDouble());
        }

        return tick;
    }

    private int getTickSize(int version) {
        if (version <= 100) {
            return 288;
        } else if (version == 101) {
            return 312;
        } else {
            return 64;
        }
    }

    private String extractCString(byte[] bytes) {
        int length = 0;
        while (length < bytes.length && bytes[length] != 0) {
            length++;
        }
        return new String(bytes, 0, length, StandardCharsets.ISO_8859_1).trim();
    }

    public static String parseSymbolFromFileName(String fileName) {
        if (fileName == null || fileName.isEmpty()) return "DEFAULT";
        String clean = fileName.replace(".tct", "");
        int idx = clean.indexOf('_');
        if (idx > 0) {
            return clean.substring(0, idx).trim();
        }
        return clean.trim();
    }

    public static String parseDateFromFileName(String fileName) {
        if (fileName == null || fileName.isEmpty()) return "TODAY";
        String clean = fileName.replace(".tct", "");
        int idx = clean.indexOf('_');
        if (idx >= 0 && idx + 1 < clean.length()) {
            return clean.substring(idx + 1).trim();
        }
        return "TODAY";
    }
}
