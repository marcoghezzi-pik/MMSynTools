package it.pik.mmst.feed;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.BaseTSD;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.ConnectionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Windows DDE (Dynamic Data Exchange) Feed Adapter for ProRealTime, VisualChart, and NetTrader.
 * Uses JNA bindings to Windows DDEML (user32.dll) with a dedicated message-loop thread
 * to establish a DDE conversation, subscribe via XTYP_ADVSTART, and convert incoming
 * Last, Volume, and Time values into Tick events.
 */
public class WindowsDdeFeed implements MarketDataFeed {

    private static final Logger logger = LoggerFactory.getLogger(WindowsDdeFeed.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    // Win32 DDEML constants
    private static final int APPCMD_CLIENTONLY = 0x00000010;
    private static final int CP_WINANSI = 1004;
    private static final int CF_TEXT = 1;
    private static final int XTYP_ADVSTART = 0x1030;
    private static final int XTYP_ADVDATA = 0x4010;
    private static final int XTYP_REQUEST = 0x20B0;
    private static final int XTYP_DISCONNECT = 0x80C2;
    private static final int DDE_FACK = 0x8000;
    private static final int TIMEOUT_ASYNC = 0xFFFFFFFF;
    private static final int REQUEST_TIMEOUT_MS = 500;

    /**
     * JNA interface for Windows DDEML functions in user32.dll.
     */
    public interface DdemlUser32 extends StdCallLibrary {
        DdemlUser32 INSTANCE = Native.load("user32", DdemlUser32.class);

        interface DdeCallback extends StdCallCallback {
            Pointer callback(int uType, int uFmt, Pointer hconv, Pointer hsz1, Pointer hsz2,
                             Pointer hdata, BaseTSD.ULONG_PTR dwData1, BaseTSD.ULONG_PTR dwData2);
        }

        int DdeInitializeA(IntByReference pidInst, DdeCallback pfnCallback, int afCmd, int ulRes);

        boolean DdeUninitialize(int idInst);

        Pointer DdeCreateStringHandleA(int idInst, String psz, int iCodePage);

        boolean DdeFreeStringHandle(int idInst, Pointer hsz);

        Pointer DdeConnect(int idInst, Pointer hszService, Pointer hszTopic, Pointer pCC);

        boolean DdeDisconnect(Pointer hConv);

        Pointer DdeClientTransaction(Pointer pData, int cbData, Pointer hConv, Pointer hszItem,
                                     int wFmt, int wType, int dwTimeout, IntByReference pdwResult);

        int DdeQueryStringA(int idInst, Pointer hsz, byte[] psz, int cchMax, int iCodePage);

        int DdeGetData(Pointer hData, byte[] pDst, int cbMax, int cbOff);

        boolean DdeFreeDataHandle(Pointer hData);

        int DdeGetLastError(int idInst);
    }

    private final ConnectionType connectionType;
    private final String serviceName;
    private final List<MarketDataListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private String currentSymbol = "";
    private Thread ddeThread;
    private long tickIdCounter = 1;

    // Latest cached fields for feeds that push Last/Volume/Time asynchronously (e.g., VisualChart 4)
    private volatile double lastVcValue = Tick.UNDEF_VALUE;
    private volatile int lastVcVolume = 0;
    private volatile int lastKnownTotalVolume = 0;

    public WindowsDdeFeed(ConnectionType connectionType) {
        this.connectionType = connectionType != null ? connectionType : ConnectionType.PROREAL;
        this.serviceName = resolveServiceName(this.connectionType);
    }

    public static String resolveServiceName(ConnectionType type) {
        return switch (type) {
            case PROREAL -> "prortdde";
            case VISUAL_CHART_4, VISUAL_CHART_5 -> "RS";
            case NET_TRADER -> "console";
            default -> "prortdde";
        };
    }

    public static String resolveTopicName(ConnectionType type, String symbol) {
        String cleanSym = (symbol != null && !symbol.isBlank()) ? symbol.trim() : "FIB";
        return switch (type) {
            case PROREAL -> cleanSym.contains("|") ? cleanSym.substring(0, cleanSym.indexOf('|')).trim() : cleanSym;
            case VISUAL_CHART_4, VISUAL_CHART_5 -> "Cot";
            case NET_TRADER -> "realtime";
            default -> cleanSym;
        };
    }

    public static String resolveLastItem(ConnectionType type, String symbol) {
        String cleanSym = (symbol != null && !symbol.isBlank()) ? symbol.trim() : "FIB";
        return switch (type) {
            case PROREAL -> "Last";
            case VISUAL_CHART_4, VISUAL_CHART_5 -> cleanSym + ":Last";
            case NET_TRADER -> cleanSym + "|Last";
            default -> "Last";
        };
    }

    static String resolveTimeItem(ConnectionType type, String symbol) {
        String cleanSym = (symbol != null && !symbol.isBlank()) ? symbol.trim() : "FIB";
        return switch (type) {
            case PROREAL -> "Time";
            case VISUAL_CHART_4, VISUAL_CHART_5 -> cleanSym + ":Time";
            case NET_TRADER -> cleanSym + "|datetime";
            default -> "Time";
        };
    }

    static String resolveVolumeItem(ConnectionType type, String symbol) {
        String cleanSym = (symbol != null && !symbol.isBlank()) ? symbol.trim() : "FIB";
        return switch (type) {
            case PROREAL -> "Volume";
            case VISUAL_CHART_4, VISUAL_CHART_5 -> cleanSym + ":Volume";
            case NET_TRADER -> cleanSym + "|totalvolume";
            default -> "Volume";
        };
    }

    @Override
    public ConnectionType getConnectionType() {
        return connectionType;
    }

    @Override
    public String getName() {
        return "Windows DDE Feed [" + connectionType.getDescription() + " / " + serviceName + "]";
    }

    @Override
    public synchronized void connect(String symbol) throws Exception {
        if (connected.get()) {
            return;
        }
        this.currentSymbol = (symbol != null && !symbol.isBlank()) ? symbol.trim() : "FIB";
        this.lastVcValue = Tick.UNDEF_VALUE;
        this.lastVcVolume = 0;
        this.lastKnownTotalVolume = 0;

        logger.info("Connecting to DDE Server '{}' for symbol '{}' ({})...",
                serviceName, currentSymbol, connectionType);

        boolean isWindows = System.getProperty("os.name").toLowerCase().contains("win");
        if (!isWindows) {
            notifyError("DDE is only supported natively on Microsoft Windows.", null);
            throw new UnsupportedOperationException("DDE is a Windows-only IPC mechanism.");
        }

        CountDownLatch initLatch = new CountDownLatch(1);
        AtomicReference<Throwable> initError = new AtomicReference<>();

        ddeThread = new Thread(() -> runDdeClientLoop(initLatch, initError), "win-dde-" + currentSymbol);
        ddeThread.setDaemon(true);
        ddeThread.start();

        boolean completed = initLatch.await(5, TimeUnit.SECONDS);
        if (!completed) {
            disconnect();
            throw new IllegalStateException("Timed out waiting for DDE connection to " + serviceName);
        }
        if (initError.get() != null) {
            Throwable err = initError.get();
            throw new IllegalStateException("DDE connection failed: " + err.getMessage(), err);
        }
    }

    private void runDdeClientLoop(CountDownLatch initLatch, AtomicReference<Throwable> initError) {
        final DdemlUser32 dde = DdemlUser32.INSTANCE;
        final IntByReference idInstRef = new IntByReference(0);

        final String topicName = resolveTopicName(connectionType, currentSymbol);
        final String lastItemName = resolveLastItem(connectionType, currentSymbol);
        final String timeItemName = resolveTimeItem(connectionType, currentSymbol);
        final String volumeItemName = resolveVolumeItem(connectionType, currentSymbol);

        final Pointer[] hConvHolder = new Pointer[1];
        final Pointer[] hszTimeHolder = new Pointer[1];
        final Pointer[] hszVolumeHolder = new Pointer[1];

        DdemlUser32.DdeCallback callback = (uType, uFmt, hconv, hsz1, hsz2, hdata, dwData1, dwData2) -> {
            int idInst = idInstRef.getValue();
            if (uType == XTYP_DISCONNECT) {
                logger.warn("DDE server {} disconnected.", serviceName);
                connected.set(false);
                notifyStatus("DDE Server disconnected (" + serviceName + ")", false);
                return Pointer.NULL;
            }

            if (uType != XTYP_ADVDATA || hdata == null) {
                return new Pointer(DDE_FACK);
            }

            try {
                String item = queryHsz(dde, idInst, hsz2);
                String rawValue = readDdeString(dde, hdata);
                if (rawValue == null || rawValue.isEmpty()) {
                    return new Pointer(DDE_FACK);
                }

                if (connectionType == ConnectionType.VISUAL_CHART_4 || connectionType == ConnectionType.VISUAL_CHART_5) {
                    handleVisualChartAdvise(item, rawValue, lastItemName, volumeItemName, timeItemName);
                } else {
                    if (lastItemName.equalsIgnoreCase(item)) {
                        double price = parseDdeDouble(rawValue);
                        if (price > 0.0) {
                            String volStr = requestItem(dde, hConvHolder[0], hszVolumeHolder[0]);
                            int vol = parseDdeInt(volStr);
                            if (vol <= 0 && lastKnownTotalVolume > 0) {
                                vol = lastKnownTotalVolume + 1;
                            }
                            lastKnownTotalVolume = Math.max(lastKnownTotalVolume, vol);

                            String timeStr = requestItem(dde, hConvHolder[0], hszTimeHolder[0]);
                            if (timeStr == null || timeStr.isBlank()) {
                                timeStr = LocalTime.now().format(TIME_FMT);
                            }
                            onDdeData(timeStr, price, vol);
                        }
                    }
                }
            } catch (Exception ex) {
                logger.debug("Error processing DDE XTYP_ADVDATA", ex);
            }

            return new Pointer(DDE_FACK);
        };

        int initResult = dde.DdeInitializeA(idInstRef, callback, APPCMD_CLIENTONLY, 0);
        if (initResult != 0) {
            initError.set(new IllegalStateException("DdeInitializeA failed with code " + initResult));
            initLatch.countDown();
            return;
        }

        int idInst = idInstRef.getValue();
        Pointer hszService = dde.DdeCreateStringHandleA(idInst, serviceName, CP_WINANSI);
        Pointer hszTopic = dde.DdeCreateStringHandleA(idInst, topicName, CP_WINANSI);
        Pointer hszLast = dde.DdeCreateStringHandleA(idInst, lastItemName, CP_WINANSI);
        Pointer hszTime = dde.DdeCreateStringHandleA(idInst, timeItemName, CP_WINANSI);
        Pointer hszVolume = dde.DdeCreateStringHandleA(idInst, volumeItemName, CP_WINANSI);

        hszTimeHolder[0] = hszTime;
        hszVolumeHolder[0] = hszVolume;

        Pointer hConv = dde.DdeConnect(idInst, hszService, hszTopic, Pointer.NULL);
        dde.DdeFreeStringHandle(idInst, hszService);
        dde.DdeFreeStringHandle(idInst, hszTopic);

        if (hConv == null) {
            int err = dde.DdeGetLastError(idInst);
            dde.DdeFreeStringHandle(idInst, hszLast);
            dde.DdeFreeStringHandle(idInst, hszTime);
            dde.DdeFreeStringHandle(idInst, hszVolume);
            dde.DdeUninitialize(idInst);
            String msg = String.format("DdeConnect failed for service='%s', topic='%s' (DDEML error=%d). Ensure %s is running and DDE is enabled.",
                    serviceName, topicName, err, connectionType.getDescription());
            initError.set(new IllegalStateException(msg));
            notifyError(msg, null);
            initLatch.countDown();
            return;
        }

        hConvHolder[0] = hConv;

        // Subscribe to Last updates (and Volume/Time for VisualChart)
        Pointer hAdvLast = dde.DdeClientTransaction(Pointer.NULL, -1, hConv, hszLast, CF_TEXT, XTYP_ADVSTART, TIMEOUT_ASYNC, null);
        if (hAdvLast != null) dde.DdeFreeDataHandle(hAdvLast);

        if (connectionType == ConnectionType.VISUAL_CHART_4 || connectionType == ConnectionType.VISUAL_CHART_5) {
            Pointer hAdvVol = dde.DdeClientTransaction(Pointer.NULL, -1, hConv, hszVolume, CF_TEXT, XTYP_ADVSTART, TIMEOUT_ASYNC, null);
            if (hAdvVol != null) dde.DdeFreeDataHandle(hAdvVol);
            Pointer hAdvTime = dde.DdeClientTransaction(Pointer.NULL, -1, hConv, hszTime, CF_TEXT, XTYP_ADVSTART, TIMEOUT_ASYNC, null);
            if (hAdvTime != null) dde.DdeFreeDataHandle(hAdvTime);
        }

        connected.set(true);
        notifyStatus("DDE Connected to " + serviceName + " (Topic: " + topicName + ", Symbol: " + currentSymbol + ")", true);
        logger.info("DDE Feed initialized: service={}, topic={}, symbol={}", serviceName, topicName, currentSymbol);
        initLatch.countDown();

        // Win32 message pump required for DDEML callbacks on the initializing thread
        WinUser.MSG msg = new WinUser.MSG();
        while (connected.get()) {
            while (User32.INSTANCE.PeekMessage(msg, null, 0, 0, 1)) {
                User32.INSTANCE.TranslateMessage(msg);
                User32.INSTANCE.DispatchMessage(msg);
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        // Cleanup DDEML resources on the same thread that initialized them
        if (hConv != null) {
            dde.DdeDisconnect(hConv);
        }
        dde.DdeFreeStringHandle(idInst, hszLast);
        dde.DdeFreeStringHandle(idInst, hszTime);
        dde.DdeFreeStringHandle(idInst, hszVolume);
        dde.DdeUninitialize(idInst);
        logger.info("DDE thread cleaned up and stopped for {}.", currentSymbol);
    }

    private void handleVisualChartAdvise(String item, String rawValue,
                                         String lastItemName, String volumeItemName, String timeItemName) {
        if (lastItemName.equalsIgnoreCase(item)) {
            double v = parseDdeDouble(rawValue);
            if (v > 0.0) {
                lastVcValue = v;
            }
        } else if (volumeItemName.equalsIgnoreCase(item)) {
            int vol = parseDdeInt(rawValue);
            if (vol >= 0) {
                lastVcVolume = vol;
            }
        } else if (timeItemName.equalsIgnoreCase(item)) {
            if (lastVcValue != Tick.UNDEF_VALUE && lastVcValue > 0.0) {
                onDdeData(rawValue, lastVcValue, lastVcVolume);
            }
        }
    }

    private static String queryHsz(DdemlUser32 dde, int idInst, Pointer hsz) {
        if (hsz == null) return "";
        byte[] buf = new byte[256];
        int len = dde.DdeQueryStringA(idInst, hsz, buf, buf.length, CP_WINANSI);
        return len > 0 ? new String(buf, 0, len, StandardCharsets.ISO_8859_1).trim() : "";
    }

    private static String readDdeString(DdemlUser32 dde, Pointer hData) {
        if (hData == null) return null;
        byte[] buf = new byte[1024];
        int len = dde.DdeGetData(hData, buf, buf.length, 0);
        if (len <= 0) return null;
        int actualLen = 0;
        while (actualLen < len && actualLen < buf.length && buf[actualLen] != 0) {
            actualLen++;
        }
        return new String(buf, 0, actualLen, StandardCharsets.ISO_8859_1).trim();
    }

    private static String requestItem(DdemlUser32 dde, Pointer hConv, Pointer hszItem) {
        if (hConv == null || hszItem == null) return null;
        Pointer hData = dde.DdeClientTransaction(Pointer.NULL, -1, hConv, hszItem, CF_TEXT, XTYP_REQUEST, REQUEST_TIMEOUT_MS, null);
        if (hData == null) return null;
        try {
            return readDdeString(dde, hData);
        } finally {
            dde.DdeFreeDataHandle(hData);
        }
    }

    /**
     * Parses numeric DDE strings handling Italian/European formatting (e.g. "24.500,50" -> 24500.50).
     */
    public static double parseDdeDouble(String raw) {
        if (raw == null || raw.isBlank()) return 0.0;
        String cleaned = raw.trim().replace(" ", "");
        if (cleaned.contains(",") && cleaned.contains(".")) {
            // Assume dot is thousands separator and comma is decimal separator
            cleaned = cleaned.replace(".", "").replace(",", ".");
        } else if (cleaned.contains(",")) {
            cleaned = cleaned.replace(",", ".");
        }
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    static int parseDdeInt(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        String cleaned = raw.trim().replace(".", "").replace(",", "").replace(" ", "");
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Called when a DDE data event arrives from the Windows DdeCallback (or unit tests).
     */
    public synchronized void onDdeData(String timeStr, double lastValue, int totalVolume) {
        if (!connected.get()) return;

        Tick tick = new Tick();
        tick.setId(tickIdCounter++);
        tick.setSymbol(currentSymbol);
        tick.setTime(timeStr != null ? timeStr : "");
        tick.setLastValue(lastValue);
        tick.setTotalVolume(totalVolume);

        for (MarketDataListener l : listeners) {
            l.onTickReceived(tick);
        }
    }

    /**
     * Package-private hook for testing callback emission without a live Windows DDE server.
     */
    void setConnectedForTesting(String symbol, boolean state) {
        this.currentSymbol = symbol != null ? symbol : "FIB";
        this.connected.set(state);
    }

    @Override
    public synchronized void disconnect() {
        if (connected.compareAndSet(true, false)) {
            if (ddeThread != null && ddeThread.isAlive()) {
                try {
                    ddeThread.join(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            ddeThread = null;
            notifyStatus("DDE Disconnected from " + serviceName, false);
            logger.info("DDE Feed disconnected from {}.", serviceName);
        }
    }

    @Override
    public boolean isConnected() {
        return connected.get();
    }

    @Override
    public void addListener(MarketDataListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    @Override
    public void removeListener(MarketDataListener listener) {
        listeners.remove(listener);
    }

    private void notifyStatus(String msg, boolean conn) {
        for (MarketDataListener l : listeners) {
            l.onStatusChanged(msg, conn);
        }
    }

    private void notifyError(String err, Throwable t) {
        for (MarketDataListener l : listeners) {
            l.onError(err, t);
        }
    }
}
