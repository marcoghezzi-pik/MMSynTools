package it.pik.mmst.broker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Windows COM/ActiveX bridge for VisualChart Trader (VCT_Trader.Trader),
 * ported from C++ CVC_Interface::SendOrder.
 * Invokes Windows Script/PowerShell COM automation safely without external native COM dependencies.
 */
public class VisualChartComOrderBridge implements BrokerOrderBridge {

    private static final Logger logger = LoggerFactory.getLogger(VisualChartComOrderBridge.class);
    private final AtomicBoolean connected = new AtomicBoolean(false);

    @Override
    public BrokerType getBrokerType() {
        return BrokerType.VISUAL_CHART_COM;
    }

    @Override
    public String getName() {
        return "VisualChart COM Bridge";
    }

    @Override
    public boolean isConnected() {
        return connected.get();
    }

    @Override
    public synchronized void connect() throws Exception {
        boolean isWindows = System.getProperty("os.name").toLowerCase().contains("win");
        if (!isWindows) {
            throw new UnsupportedOperationException("VisualChart COM automation is Windows-only.");
        }
        String checkScript = "$t = New-Object -ComObject 'VCT_Trader.Trader'; if ($null -eq $t) { exit 1 }";
        CommandResult res = runPowerShell(checkScript);
        if (res.exitCode != 0) {
            throw new IllegalStateException("VisualChart COM 'VCT_Trader.Trader' unavailable: " + res.output);
        }
        connected.set(true);
        logger.info("VisualChartComOrderBridge connected.");
    }

    @Override
    public synchronized void disconnect() {
        connected.set(false);
        logger.info("VisualChartComOrderBridge disconnected.");
    }

    @Override
    public boolean placeLong(String account, String instrument, int quantity, double referencePrice) {
        return dispatchComOrder(account, instrument, 0 /* Buy */, quantity);
    }

    @Override
    public boolean placeShort(String account, String instrument, int quantity, double referencePrice) {
        return dispatchComOrder(account, instrument, 1 /* Sell */, quantity);
    }

    @Override
    public boolean reversePosition(String account, String instrument, int targetDirection, int quantity, double referencePrice) {
        int side = targetDirection >= 0 ? 0 : 1;
        return dispatchComOrder(account, instrument, side, Math.max(1, quantity) * 2);
    }

    @Override
    public boolean goFlat(String account, String instrument, int currentDirection, int quantity, double referencePrice) {
        int side = currentDirection > 0 ? 1 : 0;
        return dispatchComOrder(account, instrument, side, quantity);
    }

    private boolean dispatchComOrder(String account, String instrument, int sideCode, int quantity) {
        if (!connected.get()) return false;
        String safeAcc = sanitize(account);
        String safeInst = sanitize(instrument);
        int qty = Math.max(1, quantity);
        // Matches MonitorDDE VC_Interface::SendOrder(Account, Symbol, VCT_OT_Best=0, Side, Qty, 0, 0, NoRestriction=0, Session=0)
        String script = String.format(
                "$t = New-Object -ComObject 'VCT_Trader.Trader'; "
                        + "$id = $t.SendOrder('%s', '%s', 0, %d, %d.0, 0.0, 0.0, 0, 0); "
                        + "Write-Output $id",
                safeAcc, safeInst, sideCode, qty);
        try {
            CommandResult res = runPowerShell(script);
            if (res.exitCode == 0) {
                logger.info("VisualChart COM order dispatched (side={}, qty={}, inst={}, id={})",
                        sideCode, qty, safeInst, res.output.trim());
                return true;
            }
            logger.error("VisualChart COM SendOrder failed: {}", res.output);
            return false;
        } catch (Exception e) {
            logger.error("VisualChart COM invocation error", e);
            return false;
        }
    }

    private static String sanitize(String input) {
        return input == null ? "" : input.replace("'", "").trim();
    }

    private record CommandResult(int exitCode, String output) {}

    private CommandResult runPowerShell(String script) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.append(line).append(' ');
            }
        }
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        if (!finished) {
            p.destroyForcibly();
            return new CommandResult(-1, "Timed out executing VisualChart COM command");
        }
        return new CommandResult(p.exitValue(), out.toString().trim());
    }
}
