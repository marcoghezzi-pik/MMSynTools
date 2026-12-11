package it.pik.mmst;

import it.pik.mmst.db.DatabaseManager;
import it.pik.mmst.db.TickRepository;
import it.pik.mmst.db.tct.TctMigrationService;
import it.pik.mmst.model.Tick;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TctMigrationTest {

    private File tempDbFile;
    private File tempTctFile;
    private DatabaseManager dbManager;
    private TickRepository repository;
    private TctMigrationService migrationService;

    @BeforeEach
    public void setup() throws Exception {
        tempDbFile = File.createTempFile("test_mmst", ".db");
        tempTctFile = File.createTempFile("FIB_2022 03 08", ".tct");

        dbManager = DatabaseManager.init(tempDbFile.getAbsolutePath());
        repository = new TickRepository(dbManager);
        migrationService = new TctMigrationService(repository);
    }

    @AfterEach
    public void cleanup() {
        if (tempDbFile != null && tempDbFile.exists()) tempDbFile.delete();
        if (tempTctFile != null && tempTctFile.exists()) tempTctFile.delete();
    }

    @Test
    public void testExportAndImportTctBinary() throws Exception {
        List<Tick> sourceTicks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            Tick t = new Tick(i, "09:30:" + String.format("%02d", i), 24500.0 + i, 24510.0, 24505.0);
            t.setSymbol("FIB");
            t.setSessionDate("2022 03 08");
            t.setDeltaVolume(2);
            t.setTotalVolume(100 + (i * 2));
            sourceTicks.add(t);
        }

        // Export to .tct
        migrationService.exportToTct(sourceTicks, tempTctFile);
        assertTrue(tempTctFile.exists());
        assertTrue(tempTctFile.length() > 0);

        // Read back from .tct
        List<Tick> parsedTicks = migrationService.readTctFile(tempTctFile, "FIB", "2022 03 08");
        assertEquals(50, parsedTicks.size());

        Tick first = parsedTicks.get(0);
        assertEquals(0, first.getId());
        assertEquals("09:30:00", first.getTime());
        assertEquals(24500.0, first.getLastValue(), 0.001);
        assertEquals(2, first.getDeltaVolume());
        assertEquals(100, first.getTotalVolume());

        // Import directly into SQLite database
        int importedCount = migrationService.importTctToDatabase(tempTctFile, "FIB", "2022 03 08");
        assertEquals(50, importedCount);

        // Verify in SQLite
        List<Tick> dbTicks = repository.findBySymbolAndDate("FIB", "2022 03 08");
        assertEquals(50, dbTicks.size());
        assertEquals(24500.0, dbTicks.get(0).getLastValue(), 0.001);
    }
}
