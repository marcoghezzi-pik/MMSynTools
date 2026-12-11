package it.pik.mmst.broker;

/**
 * Abstraction for dispatching live or paper trading orders to external platforms.
 */
public interface BrokerOrderBridge {

    BrokerType getBrokerType();

    String getName();

    boolean isConnected();

    void connect() throws Exception;

    void disconnect();

    boolean placeLong(String account, String instrument, int quantity, double referencePrice);

    boolean placeShort(String account, String instrument, int quantity, double referencePrice);

    boolean reversePosition(String account, String instrument, int targetDirection, int quantity, double referencePrice);

    boolean goFlat(String account, String instrument, int currentDirection, int quantity, double referencePrice);
}
