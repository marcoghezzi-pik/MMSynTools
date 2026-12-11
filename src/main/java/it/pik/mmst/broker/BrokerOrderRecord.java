package it.pik.mmst.broker;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Immutable record representing an order dispatched to a broker bridge.
 */
public record BrokerOrderRecord(
        long id,
        String timestamp,
        BrokerType brokerType,
        String account,
        String instrument,
        String command,
        String action,
        int quantity,
        double referencePrice,
        boolean accepted,
        String message
) {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static BrokerOrderRecord create(long id, BrokerType brokerType, String account, String instrument,
                                           String command, String action, int quantity, double referencePrice,
                                           boolean accepted, String message) {
        return new BrokerOrderRecord(
                id,
                LocalTime.now().format(TIME_FMT),
                brokerType,
                account != null ? account : "",
                instrument != null ? instrument : "",
                command,
                action,
                quantity,
                referencePrice,
                accepted,
                message != null ? message : ""
        );
    }
}
