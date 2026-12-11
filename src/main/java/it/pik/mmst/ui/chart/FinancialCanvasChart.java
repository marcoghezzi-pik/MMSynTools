package it.pik.mmst.ui.chart;

import it.pik.mmst.analysis.IndicatorUtils;
import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Trade;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * High-performance JavaFX Canvas financial chart.
 * Renders candlesticks, Supertrend line, Forecast line, and trade markers.
 * Supports interactive zoom and pan.
 */
public class FinancialCanvasChart extends Pane {

    private final Canvas canvas = new Canvas();
    private final List<Candle> candles = new ArrayList<>();
    private final List<Trade> trades = new ArrayList<>();

    // Viewport & Pan/Zoom state
    private int visibleCount = 60;
    private int startIndex = 0;
    private double candleWidth = 8.0;
    private double candleSpacing = 3.0;

    // Mouse drag pan state
    private double dragStartX = 0;
    private int dragStartIndex = 0;

    // Colors
    private static final Color BG_COLOR = Color.web("#141418");
    private static final Color GRID_COLOR = Color.web("#22222a");
    private static final Color BULLISH_COLOR = Color.web("#26a69a");
    private static final Color BEARISH_COLOR = Color.web("#ef5350");
    private static final Color SUPERTREND_BULL_COLOR = Color.web("#29b6f6");
    private static final Color SUPERTREND_BEAR_COLOR = Color.web("#ab47bc");
    private static final Color FORECAST_COLOR = Color.web("#ffca28");
    private static final Color TEXT_COLOR = Color.web("#a0a0a0");

    public FinancialCanvasChart() {
        getChildren().add(canvas);

        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        widthProperty().addListener((obs, o, n) -> draw());
        heightProperty().addListener((obs, o, n) -> draw());

        // Mouse interactions for pan & zoom
        setOnMousePressed(e -> {
            dragStartX = e.getX();
            dragStartIndex = startIndex;
        });

        setOnMouseDragged(e -> {
            double deltaX = e.getX() - dragStartX;
            double step = candleWidth + candleSpacing;
            int shift = (int) Math.round(deltaX / step);
            setStartIndex(dragStartIndex - shift);
        });

        setOnScroll(e -> {
            if (e.getDeltaY() > 0) {
                // Zoom in
                setVisibleCount(visibleCount - 5);
            } else if (e.getDeltaY() < 0) {
                // Zoom out
                setVisibleCount(visibleCount + 5);
            }
        });
    }

    public synchronized void setCandles(List<Candle> newCandles) {
        candles.clear();
        if (newCandles != null) {
            candles.addAll(newCandles);
        }
        // Auto scroll to latest candles
        scrollToEnd();
        draw();
    }

    public synchronized void updateOrAddCandle(Candle candle) {
        if (candle == null) return;
        if (candles.isEmpty() || candles.get(candles.size() - 1).getId() != candle.getId()) {
            candles.add(candle);
        } else {
            candles.set(candles.size() - 1, candle);
        }
        scrollToEnd();
        draw();
    }

    public synchronized void setTrades(List<Trade> newTrades) {
        trades.clear();
        if (newTrades != null) {
            trades.addAll(newTrades);
        }
        draw();
    }

    public synchronized void scrollToEnd() {
        if (candles.size() > visibleCount) {
            startIndex = candles.size() - visibleCount;
        } else {
            startIndex = 0;
        }
    }

    private void setStartIndex(int index) {
        int maxStart = Math.max(0, candles.size() - visibleCount);
        this.startIndex = Math.max(0, Math.min(index, maxStart));
        draw();
    }

    private void setVisibleCount(int count) {
        this.visibleCount = Math.max(15, Math.min(count, Math.max(15, candles.size())));
        scrollToEnd();
        draw();
    }

    public void draw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = canvas.getGraphicsContext2D();

        // Background
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, w, h);

        if (candles.isEmpty()) {
            gc.setFill(TEXT_COLOR);
            gc.fillText("No market data available. Connect to feed or start simulation.", w / 2 - 160, h / 2);
            return;
        }

        int start = Math.max(0, Math.min(startIndex, candles.size() - 1));
        int end = Math.min(candles.size(), start + visibleCount);
        int count = end - start;
        if (count <= 0) return;

        // Find min and max price across visible candles
        double minPrice = Double.MAX_VALUE;
        double maxPrice = Double.MIN_VALUE;

        for (int i = start; i < end; i++) {
            Candle c = candles.get(i);
            if (c.getPickMin() != IndicatorUtils.UNDEF_VALUE && c.getPickMin() < minPrice) {
                minPrice = c.getPickMin();
            }
            if (c.getPickMax() != IndicatorUtils.UNDEF_VALUE && c.getPickMax() > maxPrice) {
                maxPrice = c.getPickMax();
            }
        }

        if (minPrice == Double.MAX_VALUE || maxPrice == Double.MIN_VALUE || Math.abs(maxPrice - minPrice) < 0.0001) {
            minPrice -= 5.0;
            maxPrice += 5.0;
        } else {
            // Margin
            double pad = (maxPrice - minPrice) * 0.08;
            minPrice -= pad;
            maxPrice += pad;
        }

        double priceRange = maxPrice - minPrice;
        double rightMargin = 65.0;
        double bottomMargin = 25.0;
        double plotW = w - rightMargin;
        double plotH = h - bottomMargin;

        candleWidth = Math.max(2.0, (plotW / count) - 2.0);
        candleSpacing = 2.0;

        // Draw horizontal grid lines and price labels
        gc.setStroke(GRID_COLOR);
        gc.setLineWidth(1.0);
        gc.setFill(TEXT_COLOR);

        int gridLines = 6;
        for (int i = 0; i <= gridLines; i++) {
            double y = (plotH / gridLines) * i;
            gc.strokeLine(0, y, plotW, y);

            double priceAtY = maxPrice - (i * (priceRange / gridLines));
            gc.fillText(String.format("%.2f", priceAtY), plotW + 8, y + 4);
        }

        // Draw Candles
        double prevSTX = -1, prevSTY = -1;
        double prevFCX = -1, prevFCY = -1;

        for (int i = 0; i < count; i++) {
            int candleIdx = start + i;
            Candle c = candles.get(candleIdx);

            double x = i * (candleWidth + candleSpacing) + (candleSpacing / 2.0);
            double centerX = x + (candleWidth / 2.0);

            double openY = plotH - ((c.getAperture() - minPrice) / priceRange * plotH);
            double closeY = plotH - ((c.getClosure() - minPrice) / priceRange * plotH);
            double highY = plotH - ((c.getPickMax() - minPrice) / priceRange * plotH);
            double lowY = plotH - ((c.getPickMin() - minPrice) / priceRange * plotH);

            boolean isBullish = c.isBullish();
            Color candleColor = isBullish ? BULLISH_COLOR : BEARISH_COLOR;

            // Wick
            gc.setStroke(candleColor);
            gc.setLineWidth(1.2);
            gc.strokeLine(centerX, highY, centerX, lowY);

            // Body
            double bodyTop = Math.min(openY, closeY);
            double bodyHeight = Math.max(2.0, Math.abs(openY - closeY));

            gc.setFill(candleColor);
            gc.fillRect(x, bodyTop, candleWidth, bodyHeight);

            // Supertrend Point
            if (c.getSupertrend() != IndicatorUtils.UNDEF_VALUE) {
                double stY = plotH - ((c.getSupertrend() - minPrice) / priceRange * plotH);
                Color stColor = c.getClosure() >= c.getSupertrend() ? SUPERTREND_BULL_COLOR : SUPERTREND_BEAR_COLOR;
                if (prevSTX >= 0) {
                    gc.setStroke(stColor);
                    gc.setLineWidth(2.0);
                    gc.strokeLine(prevSTX, prevSTY, centerX, stY);
                }
                prevSTX = centerX;
                prevSTY = stY;
            }

            // Time Series Forecast Line
            if (c.getCForecast() != IndicatorUtils.UNDEF_VALUE) {
                double fcY = plotH - ((c.getCForecast() - minPrice) / priceRange * plotH);
                if (prevFCX >= 0) {
                    gc.setStroke(FORECAST_COLOR);
                    gc.setLineWidth(1.5);
                    gc.strokeLine(prevFCX, prevFCY, centerX, fcY);
                }
                prevFCX = centerX;
                prevFCY = fcY;
            }

            // Draw timestamp every few candles
            if (i % Math.max(1, count / 7) == 0 && c.getTime() != null && !c.getTime().isEmpty()) {
                gc.setFill(TEXT_COLOR);
                gc.fillText(c.getTime(), x - 10, h - 6);
            }
        }

        // Draw Trade Execution Markers (Entry arrows + Exit markers)
        for (Trade t : trades) {
            int entryColIdx = findCandleIndexById(t.getApertureCandleId(), start, end);
            if (entryColIdx >= 0) {
                double markerX = entryColIdx * (candleWidth + candleSpacing) + (candleWidth / 2.0);
                double markerY = plotH - ((t.getExecuted() - minPrice) / priceRange * plotH);

                if (t.isLong()) {
                    // Green arrow up
                    gc.setFill(Color.web("#00e676"));
                    gc.fillPolygon(
                            new double[]{markerX, markerX - 6, markerX + 6},
                            new double[]{markerY + 6, markerY + 16, markerY + 16},
                            3
                    );
                } else if (t.isShort()) {
                    // Red arrow down
                    gc.setFill(Color.web("#ff1744"));
                    gc.fillPolygon(
                            new double[]{markerX, markerX - 6, markerX + 6},
                            new double[]{markerY - 6, markerY - 16, markerY - 16},
                            3
                    );
                }
            }

            if (t.getRoofValue() != Trade.UNDEF_VALUE && t.getClosureCandleId() > 0) {
                int exitColIdx = findCandleIndexById(t.getClosureCandleId(), start, end);
                if (exitColIdx >= 0) {
                    double exitX = exitColIdx * (candleWidth + candleSpacing) + (candleWidth / 2.0);
                    double exitY = plotH - ((t.getRoofValue() - minPrice) / priceRange * plotH);
                    gc.setStroke(t.getGainLoss() >= 0 ? Color.web("#00e676") : Color.web("#ff5252"));
                    gc.setLineWidth(1.5);
                    gc.strokeLine(exitX - 4, exitY - 4, exitX + 4, exitY + 4);
                    gc.strokeLine(exitX - 4, exitY + 4, exitX + 4, exitY - 4);
                }
            }
        }

        // Top Header Info
        Candle latest = candles.get(candles.size() - 1);
        gc.setFill(TEXT_COLOR);
        String header = String.format("Candles: %d | Last: %.2f | O: %.2f H: %.2f L: %.2f C: %.2f | ST: %.2f | FC: %.2f",
                candles.size(), latest.getClosure(), latest.getAperture(),
                latest.getPickMax(), latest.getPickMin(), latest.getClosure(),
                latest.getSupertrend() != IndicatorUtils.UNDEF_VALUE ? latest.getSupertrend() : 0.0,
                latest.getCForecast() != IndicatorUtils.UNDEF_VALUE ? latest.getCForecast() : 0.0);
        gc.fillText(header, 12, 18);
    }

    private int findCandleIndexById(int candleId, int start, int end) {
        for (int i = start; i < end; i++) {
            if (candles.get(i).getId() == candleId) {
                return i - start;
            }
        }
        return -1;
    }
}
