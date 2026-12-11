package it.pik.mmst.ui.controller;

import it.pik.mmst.broker.BrokerManager;
import it.pik.mmst.broker.BrokerOrderRecord;
import it.pik.mmst.broker.BrokerType;
import it.pik.mmst.db.*;
import it.pik.mmst.db.tct.TctMigrationService;
import it.pik.mmst.engine.SimulationEngine;
import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingEngineListener;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.engine.ga.Chromosome;
import it.pik.mmst.engine.ga.GeneticOptimizer;
import it.pik.mmst.engine.rto.RealTimeOptimizer;
import it.pik.mmst.feed.FeedFactory;
import it.pik.mmst.feed.MarketDataFeed;
import it.pik.mmst.feed.MarketDataListener;
import it.pik.mmst.feed.SimulationFeed;
import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.Trade;
import it.pik.mmst.model.enums.CandleType;
import it.pik.mmst.model.enums.ConnectionType;
import it.pik.mmst.model.enums.MMType;
import it.pik.mmst.model.enums.OptimizeMode;
import it.pik.mmst.ui.chart.FinancialCanvasChart;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * Main Controller for MMSynTools desktop trading workstation.
 * Integrates Market Data Feeds (DDE/Simulation/Socket), Trading Engine,
 * SQLite persistence, Genetic Optimizer, Real-Time Optimizer, and Interactive Financial Canvas.
 */
public class MainViewController extends BorderPane {

    private static final Logger logger = LoggerFactory.getLogger(MainViewController.class);

    // Core Components
    private final DatabaseManager dbManager = DatabaseManager.getInstance();
    private final TickRepository tickRepository = new TickRepository(dbManager);
    private final CandleRepository candleRepository = new CandleRepository(dbManager);
    private final TradeRepository tradeRepository = new TradeRepository(dbManager);
    private final OptimizationRunRepository optimizationRunRepository = new OptimizationRunRepository(dbManager);
    private final SettingsRepository settingsRepository = new SettingsRepository(dbManager);
    private final TctMigrationService tctMigrationService = new TctMigrationService(tickRepository);

    private final TradingStrategyConfig strategyConfig = new TradingStrategyConfig();
    private final TradingEngine tradingEngine = new TradingEngine(strategyConfig);
    private final SimulationEngine simulationEngine = new SimulationEngine(tradingEngine);
    private final BrokerManager brokerManager = new BrokerManager();

    private MarketDataFeed activeFeed;
    private String socketHost = "localhost";
    private int socketPort = 9999;
    private String activeSessionDate = LocalDate.now().toString();
    private int lastKnownEnginePosition = 0;

    // UI Elements
    private FinancialCanvasChart chart;
    private ComboBox<ConnectionType> feedComboBox;
    private ComboBox<String> symbolComboBox;
    private ComboBox<String> sessionDateComboBox;
    private Button connectButton;
    private Label positionBadge;
    private Label floatingGainLabel;
    private Label totalProfitLabel;
    private Label statusLabel;
    private Label tickCounterLabel;
    private ProgressBar simulationProgressBar;

    // Tables
    private final ObservableList<Tick> tickTableItems = FXCollections.observableArrayList();
    private final ObservableList<Trade> tradeTableItems = FXCollections.observableArrayList();
    private final ObservableList<Chromosome> chromosomeTableItems = FXCollections.observableArrayList();
    private final ObservableList<RealTimeOptimizer.ScanResult> rtoTableItems = FXCollections.observableArrayList();
    private final ObservableList<BrokerOrderRecord> brokerOrderItems = FXCollections.observableArrayList();
    private final ObservableList<String> dbSessionsItems = FXCollections.observableArrayList();

    public MainViewController() {
        loadSettings();
        tradingEngine.applyConfigAndReset();
        initUI();
        initTradingEngineListeners();
    }

    private void initUI() {
        setTop(new VBox(createMenuBar(), createToolBar()));

        // Center: SplitPane with Chart on top and Tabs on bottom
        SplitPane splitPane = new SplitPane();
        splitPane.setOrientation(javafx.geometry.Orientation.VERTICAL);
        splitPane.setDividerPositions(0.55);

        chart = new FinancialCanvasChart();
        VBox chartBox = new VBox(chart);
        VBox.setVgrow(chart, Priority.ALWAYS);
        chartBox.getStyleClass().add("chart-container");

        TabPane tabPane = createTabPane();

        splitPane.getItems().addAll(chartBox, tabPane);
        setCenter(splitPane);

        setBottom(createStatusBar());
    }

    private MenuBar createMenuBar() {
        MenuBar menuBar = new MenuBar();

        // File Menu
        Menu fileMenu = new Menu("File");
        MenuItem importTctItem = new MenuItem("Import .tct File to SQLite...");
        importTctItem.setOnAction(e -> onImportTctFile());

        MenuItem importDirItem = new MenuItem("Batch Import .tct Directory...");
        importDirItem.setOnAction(e -> onBatchImportTctDirectory());

        MenuItem exportTctItem = new MenuItem("Export Session to .tct...");
        exportTctItem.setOnAction(e -> onExportSessionToTct());

        MenuItem exitItem = new MenuItem("Exit");
        exitItem.setOnAction(e -> {
            shutdown();
            Platform.exit();
        });

        fileMenu.getItems().addAll(importTctItem, importDirItem, exportTctItem, new SeparatorMenuItem(), exitItem);

        // Feed Menu
        Menu feedMenu = new Menu("Feeds");
        for (ConnectionType ct : ConnectionType.values()) {
            MenuItem mi = new MenuItem(ct.getDescription());
            mi.setOnAction(e -> {
                feedComboBox.setValue(ct);
                onConnectClicked();
            });
            feedMenu.getItems().add(mi);
        }

        // Simulation Menu
        Menu simMenu = new Menu("Simulation");
        MenuItem playItem = new MenuItem("Play");
        playItem.setOnAction(e -> simulationEngine.play());
        MenuItem pauseItem = new MenuItem("Pause");
        pauseItem.setOnAction(e -> simulationEngine.pause());
        MenuItem stepItem = new MenuItem("Step");
        stepItem.setOnAction(e -> simulationEngine.step());
        MenuItem goToRevItem = new MenuItem("Go to Next Reverse");
        goToRevItem.setOnAction(e -> simulationEngine.goToReverse());
        MenuItem fastSimItem = new MenuItem("Fast Simulation (End)");
        fastSimItem.setOnAction(e -> simulationEngine.goToTheEnd());

        simMenu.getItems().addAll(playItem, pauseItem, stepItem, goToRevItem, fastSimItem);

        // Help Menu
        Menu helpMenu = new Menu("Help");
        MenuItem aboutItem = new MenuItem("About MMSynTools & Architecture...");
        aboutItem.setOnAction(e -> onShowAboutDialog());
        helpMenu.getItems().add(aboutItem);

        menuBar.getMenus().addAll(fileMenu, feedMenu, simMenu, helpMenu);
        return menuBar;
    }

    private ToolBar createToolBar() {
        ToolBar toolBar = new ToolBar();

        feedComboBox = new ComboBox<>(FXCollections.observableArrayList(ConnectionType.values()));
        feedComboBox.setValue(ConnectionType.SIMULATION);

        symbolComboBox = new ComboBox<>();
        symbolComboBox.setEditable(true);
        symbolComboBox.setPrefWidth(100);

        sessionDateComboBox = new ComboBox<>();
        sessionDateComboBox.setEditable(true);
        sessionDateComboBox.setPrefWidth(115);

        refreshSymbolsList();
        if (!symbolComboBox.getItems().isEmpty()) {
            symbolComboBox.setValue(symbolComboBox.getItems().get(0));
        } else {
            symbolComboBox.setValue(strategyConfig.getSymbol() != null ? strategyConfig.getSymbol() : "FIB");
        }
        refreshDatesForSelectedSymbol();

        symbolComboBox.setOnAction(e -> refreshDatesForSelectedSymbol());

        connectButton = new Button("Connect");
        connectButton.getStyleClass().add("button-primary");
        connectButton.setOnAction(e -> onConnectClicked());

        positionBadge = new Label("FLAT");
        positionBadge.getStyleClass().add("badge-flat");

        floatingGainLabel = new Label("P&L: 0 pt");
        floatingGainLabel.setStyle("-fx-font-weight: bold; -fx-padding: 0 10 0 10;");

        totalProfitLabel = new Label("Total: 0 pt");
        totalProfitLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #00e676;");

        Button goLongBtn = new Button("Long");
        goLongBtn.getStyleClass().add("button-success");
        goLongBtn.setOnAction(e -> {
            Tick last = tradingEngine.getTicksManager().getLastTick();
            double price = last != null ? last.getLastValue() : 10000.0;
            tradingEngine.reverseToLong(price, "Manual UI Long");
        });

        Button goShortBtn = new Button("Short");
        goShortBtn.getStyleClass().add("button-danger");
        goShortBtn.setOnAction(e -> {
            Tick last = tradingEngine.getTicksManager().getLastTick();
            double price = last != null ? last.getLastValue() : 10000.0;
            tradingEngine.reverseToShort(price, "Manual UI Short");
        });

        Button goFlatBtn = new Button("Flat");
        goFlatBtn.setOnAction(e -> {
            Tick last = tradingEngine.getTicksManager().getLastTick();
            double price = last != null ? last.getLastValue() : 10000.0;
            tradingEngine.goFlat(price, "Manual UI Flat");
        });

        toolBar.getItems().addAll(
                new Label("Feed:"), feedComboBox,
                new Label("Symbol:"), symbolComboBox,
                new Label("Date:"), sessionDateComboBox,
                connectButton,
                new Separator(),
                new Label("Pos:"), positionBadge,
                floatingGainLabel, totalProfitLabel,
                new Separator(),
                goLongBtn, goShortBtn, goFlatBtn
        );

        return toolBar;
    }

    private TabPane createTabPane() {
        TabPane tabPane = new TabPane();

        Tab ticksTab = new Tab("Live Ticks Monitor", createTicksTableView());
        ticksTab.setClosable(false);

        Tab tradesTab = new Tab("Trades History", createTradesTableView());
        tradesTab.setClosable(false);

        Tab simTab = new Tab("Simulation Controls", createSimulationPanel());
        simTab.setClosable(false);

        Tab gaTab = new Tab("Genetic Optimizer", createGeneticOptimizerPanel());
        gaTab.setClosable(false);

        Tab rtoTab = new Tab("Real-Time Optimizer", createRealTimeOptimizerPanel());
        rtoTab.setClosable(false);

        Tab dbTab = new Tab("SQLite & TCT Manager", createDatabasePanel());
        dbTab.setClosable(false);

        Tab brokerTab = new Tab("Broker Execution", createBrokerPanel());
        brokerTab.setClosable(false);

        Tab paramsTab = new Tab("Strategy Settings", createStrategyParametersPanel());
        paramsTab.setClosable(false);

        tabPane.getTabs().addAll(ticksTab, tradesTab, simTab, gaTab, rtoTab, brokerTab, dbTab, paramsTab);
        return tabPane;
    }

    private Pane createBrokerPanel() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(10));

        HBox controls = new HBox(10);
        controls.setAlignment(Pos.CENTER_LEFT);

        ComboBox<BrokerType> brokerCombo = new ComboBox<>(FXCollections.observableArrayList(BrokerType.values()));
        brokerCombo.setValue(brokerManager.getBrokerType());

        TextField accountField = new TextField(brokerManager.getAccount());
        accountField.setPromptText("Account (e.g. Sim101)");
        accountField.setPrefWidth(120);

        TextField instrumentField = new TextField(brokerManager.getInstrument());
        instrumentField.setPromptText("Instrument (e.g. MES 03-27)");
        instrumentField.setPrefWidth(140);

        Spinner<Integer> qtySpinner = new Spinner<>(1, 100, brokerManager.getQuantity());
        qtySpinner.setPrefWidth(75);

        CheckBox routeInSimCheck = new CheckBox("Route in Sim");
        routeInSimCheck.setSelected(brokerManager.isRouteInSimulation());

        Button connectBrokerBtn = new Button("Connect Broker");
        connectBrokerBtn.getStyleClass().add("button-primary");
        Label brokerStatusLabel = new Label("Broker: Disabled");

        brokerManager.addListener(new BrokerManager.BrokerListener() {
            @Override
            public void onOrderDispatched(BrokerOrderRecord record) {
                Platform.runLater(() -> brokerOrderItems.add(0, record));
            }

            @Override
            public void onBrokerStatusChanged(String statusMessage, boolean connected) {
                Platform.runLater(() -> {
                    brokerStatusLabel.setText(statusMessage);
                    connectBrokerBtn.setText(connected ? "Disconnect Broker" : "Connect Broker");
                });
            }
        });

        connectBrokerBtn.setOnAction(e -> {
            if (brokerManager.isConnected()) {
                brokerManager.disconnect();
                return;
            }
            brokerManager.configure(
                    brokerCombo.getValue(),
                    accountField.getText(),
                    instrumentField.getText(),
                    qtySpinner.getValue(),
                    routeInSimCheck.isSelected()
            );
            saveSettings();
            try {
                brokerManager.connect();
            } catch (Exception ex) {
                Alert alert = new Alert(Alert.AlertType.ERROR, "Broker connection failed: " + ex.getMessage());
                alert.showAndWait();
            }
        });

        controls.getChildren().addAll(
                new Label("Broker:"), brokerCombo,
                new Label("Account:"), accountField,
                new Label("Instrument:"), instrumentField,
                new Label("Qty:"), qtySpinner,
                routeInSimCheck,
                connectBrokerBtn,
                brokerStatusLabel
        );

        TableView<BrokerOrderRecord> table = new TableView<>(brokerOrderItems);
        TableColumn<BrokerOrderRecord, Number> idCol = new TableColumn<>("Order #");
        idCol.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().id()));
        idCol.setPrefWidth(65);
        TableColumn<BrokerOrderRecord, String> timeCol = new TableColumn<>("Time");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().timestamp()));
        timeCol.setPrefWidth(80);
        TableColumn<BrokerOrderRecord, String> cmdCol = new TableColumn<>("Command");
        cmdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().command()));
        cmdCol.setPrefWidth(90);
        TableColumn<BrokerOrderRecord, String> actCol = new TableColumn<>("Action");
        actCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().action()));
        actCol.setPrefWidth(70);
        TableColumn<BrokerOrderRecord, Number> qtyCol = new TableColumn<>("Qty");
        qtyCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().quantity()));
        qtyCol.setPrefWidth(55);
        TableColumn<BrokerOrderRecord, Number> priceCol = new TableColumn<>("Ref Price");
        priceCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().referencePrice()));
        priceCol.setPrefWidth(90);
        TableColumn<BrokerOrderRecord, String> statusCol = new TableColumn<>("Status / Message");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().message()));
        statusCol.setPrefWidth(320);

        table.getColumns().setAll(Arrays.asList(idCol, timeCol, cmdCol, actCol, qtyCol, priceCol, statusCol));
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(controls, table);
        return root;
    }

    private TableView<Tick> createTicksTableView() {
        TableView<Tick> table = new TableView<>(tickTableItems);

        TableColumn<Tick, Number> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getId()));
        idCol.setPrefWidth(60);

        TableColumn<Tick, String> timeCol = new TableColumn<>("Time");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTime()));
        timeCol.setPrefWidth(90);

        TableColumn<Tick, Number> lastCol = new TableColumn<>("Last Price");
        lastCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getLastValue()));
        lastCol.setPrefWidth(90);

        TableColumn<Tick, Number> deltaVolCol = new TableColumn<>("Delta Vol");
        deltaVolCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getDeltaVolume()));
        deltaVolCol.setPrefWidth(75);

        TableColumn<Tick, Number> totVolCol = new TableColumn<>("Total Vol");
        totVolCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getTotalVolume()));
        totVolCol.setPrefWidth(85);

        TableColumn<Tick, Number> fcCol = new TableColumn<>("CForecast");
        fcCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getCForecast()));
        fcCol.setPrefWidth(90);

        TableColumn<Tick, Number> doubleFcCol = new TableColumn<>("2x Forecast");
        doubleFcCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getDoubleCForecast()));
        doubleFcCol.setPrefWidth(90);

        table.getColumns().setAll(Arrays.asList(idCol, timeCol, lastCol, deltaVolCol, totVolCol, fcCol, doubleFcCol));
        return table;
    }

    private TableView<Trade> createTradesTableView() {
        TableView<Trade> table = new TableView<>(tradeTableItems);

        TableColumn<Trade, Number> idCol = new TableColumn<>("Trade #");
        idCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getId()));
        idCol.setPrefWidth(70);

        TableColumn<Trade, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().isLong() ? "LONG" : "SHORT"));
        typeCol.setPrefWidth(80);

        TableColumn<Trade, Number> entryCol = new TableColumn<>("Entry Price");
        entryCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getExecuted()));
        entryCol.setPrefWidth(95);

        TableColumn<Trade, Number> exitCol = new TableColumn<>("Exit Price");
        exitCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getRoofValue()));
        exitCol.setPrefWidth(95);

        TableColumn<Trade, Number> pnlCol = new TableColumn<>("P&L (pts)");
        pnlCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getGainLoss()));
        pnlCol.setPrefWidth(85);

        TableColumn<Trade, Number> gainPkCol = new TableColumn<>("Gain Pick");
        gainPkCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getGainPick()));
        gainPkCol.setPrefWidth(80);

        TableColumn<Trade, Number> lossPkCol = new TableColumn<>("Loss Pick");
        lossPkCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getLossPick()));
        lossPkCol.setPrefWidth(80);

        TableColumn<Trade, Number> entryCandleCol = new TableColumn<>("Entry Candle");
        entryCandleCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getApertureCandleId()));
        entryCandleCol.setPrefWidth(95);

        TableColumn<Trade, Number> exitCandleCol = new TableColumn<>("Exit Candle");
        exitCandleCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getClosureCandleId()));
        exitCandleCol.setPrefWidth(95);

        table.getColumns().setAll(Arrays.asList(
                idCol, typeCol, entryCol, exitCol, pnlCol, gainPkCol, lossPkCol, entryCandleCol, exitCandleCol));
        return table;
    }

    private Pane createSimulationPanel() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(12));

        Button playBtn = new Button("Play");
        playBtn.getStyleClass().add("button-success");
        playBtn.setOnAction(e -> simulationEngine.play());

        Button pauseBtn = new Button("Pause");
        pauseBtn.setOnAction(e -> simulationEngine.pause());

        Button stepBtn = new Button("Step");
        stepBtn.setOnAction(e -> simulationEngine.step());

        Button revBtn = new Button("Go Reverse");
        revBtn.setOnAction(e -> simulationEngine.goToReverse());

        Button fastBtn = new Button("Fast Sim");
        fastBtn.setOnAction(e -> simulationEngine.goToTheEnd());

        Button resetBtn = new Button("Reset");
        resetBtn.setOnAction(e -> resetWorkspaceState());

        ComboBox<Integer> speedCombo = new ComboBox<>(FXCollections.observableArrayList(1, 2, 5, 10, 25));
        speedCombo.setValue(1);
        speedCombo.setOnAction(e -> simulationEngine.setSpeed(speedCombo.getValue()));

        TextField gotoField = new TextField();
        gotoField.setPromptText("Go to tick...");
        gotoField.setPrefWidth(85);
        Button gotoBtn = new Button("Go");
        gotoBtn.setOnAction(e -> {
            try {
                int tickNum = Integer.parseInt(gotoField.getText().trim());
                simulationEngine.goToTick(tickNum);
            } catch (NumberFormatException ignored) {
            }
        });

        simulationProgressBar = new ProgressBar(0.0);
        simulationProgressBar.setPrefWidth(200);

        tickCounterLabel = new Label("Tick: 0 / 0");

        simulationEngine.setListener(new SimulationEngine.SimulationListener() {
            @Override
            public void onProgress(int currentTickIndex, int totalTicks, Tick currentTick) {
                Platform.runLater(() -> {
                    double progress = totalTicks > 0 ? (double) currentTickIndex / totalTicks : 0.0;
                    simulationProgressBar.setProgress(progress);
                    tickCounterLabel.setText(String.format("Tick: %d / %d", currentTickIndex, totalTicks));
                });
            }

            @Override
            public void onSimulationFinished(int totalTicks, int profit, int operations) {
                Platform.runLater(() -> {
                    simulationProgressBar.setProgress(1.0);
                    tickCounterLabel.setText(String.format("Done! %d ticks | Profit: %d pt | Ops: %d",
                            totalTicks, profit, operations));
                    persistSimulationArtifacts();
                });
            }
        });

        box.getChildren().addAll(playBtn, pauseBtn, stepBtn, revBtn, fastBtn, resetBtn,
                new Label("Speed:"), speedCombo,
                gotoField, gotoBtn,
                simulationProgressBar, tickCounterLabel);

        return box;
    }

    private Pane createGeneticOptimizerPanel() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(10));

        HBox topBox = new HBox(12);
        topBox.setAlignment(Pos.CENTER_LEFT);

        Spinner<Integer> popSizeSpinner = new Spinner<>(10, 100, 30);
        Spinner<Integer> genSpinner = new Spinner<>(5, 50, 15);
        Button runGaBtn = new Button("Run Optimization (GA)");
        runGaBtn.getStyleClass().add("button-primary");

        ProgressBar gaProgress = new ProgressBar(0.0);
        gaProgress.setPrefWidth(200);
        Label gaStatusLabel = new Label("Ready");

        Button applyBestBtn = new Button("Apply Best Parameters");
        applyBestBtn.setOnAction(e -> {
            if (!chromosomeTableItems.isEmpty()) {
                Chromosome best = chromosomeTableItems.get(0);
                applyConfigParameters(best.getConfig());
                Alert alert = new Alert(Alert.AlertType.INFORMATION, "Applied best parameters: " + best.getConfig());
                alert.showAndWait();
            }
        });

        topBox.getChildren().addAll(
                new Label("Population:"), popSizeSpinner,
                new Label("Generations:"), genSpinner,
                runGaBtn, gaProgress, gaStatusLabel, applyBestBtn
        );

        TableView<Chromosome> table = new TableView<>(chromosomeTableItems);
        TableColumn<Chromosome, Number> rankCol = new TableColumn<>("Rank");
        rankCol.setCellValueFactory(d -> new SimpleIntegerProperty(chromosomeTableItems.indexOf(d.getValue()) + 1));
        rankCol.setPrefWidth(55);

        TableColumn<Chromosome, Number> profitCol = new TableColumn<>("Profit (pts)");
        profitCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getProfit()));
        profitCol.setPrefWidth(90);

        TableColumn<Chromosome, Number> opsCol = new TableColumn<>("Operations");
        opsCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getOperationsCount()));
        opsCol.setPrefWidth(85);

        TableColumn<Chromosome, Number> fitCol = new TableColumn<>("Fitness");
        fitCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().getFitness()));
        fitCol.setPrefWidth(85);

        TableColumn<Chromosome, String> paramsCol = new TableColumn<>("Parameters");
        paramsCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getConfig().toString()));
        paramsCol.setPrefWidth(420);

        table.getColumns().setAll(Arrays.asList(rankCol, profitCol, opsCol, fitCol, paramsCol));
        VBox.setVgrow(table, Priority.ALWAYS);

        runGaBtn.setOnAction(e -> {
            List<Tick> ticks = collectCurrentTicks();
            if (ticks.isEmpty()) {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Load simulation ticks from SQLite first before running GA.");
                alert.showAndWait();
                return;
            }

            final List<Tick> optimizationTicks = ticks;
            runGaBtn.setDisable(true);
            chromosomeTableItems.clear();

            Thread gaThread = new Thread(() -> {
                GeneticOptimizer optimizer = new GeneticOptimizer(
                        optimizationTicks,
                        popSizeSpinner.getValue(),
                        genSpinner.getValue(),
                        0.15,
                        (gen, totalGen, bestChr) -> Platform.runLater(() -> {
                            double prog = (double) gen / totalGen;
                            gaProgress.setProgress(prog);
                            gaStatusLabel.setText(String.format("Gen %d/%d | Best Profit: %d pt",
                                    gen, totalGen, bestChr.getProfit()));
                        })
                );

                List<Chromosome> results = optimizer.runOptimization();
                if (!results.isEmpty()) {
                    try {
                        optimizationRunRepository.saveRun(
                                strategyConfig.getSymbol(), OptimizeMode.ROSSA_DOUBLE_TRIX, results.get(0));
                    } catch (SQLException ex) {
                        logger.warn("Could not persist GA run to SQLite", ex);
                    }
                }

                Platform.runLater(() -> {
                    chromosomeTableItems.setAll(results);
                    runGaBtn.setDisable(false);
                    gaProgress.setProgress(1.0);
                    gaStatusLabel.setText("Optimization Completed!");
                });
            }, "genetic-optimizer-worker");
            gaThread.setDaemon(true);
            gaThread.start();
        });

        root.getChildren().addAll(topBox, table);
        return root;
    }

    private Pane createRealTimeOptimizerPanel() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(10));

        HBox controls = new HBox(12);
        controls.setAlignment(Pos.CENTER_LEFT);

        ComboBox<OptimizeMode> modeCombo = new ComboBox<>(FXCollections.observableArrayList(OptimizeMode.values()));
        modeCombo.setValue(OptimizeMode.ROSSA_DOUBLE_TRIX);

        Spinner<Integer> windowSpinner = new Spinner<>(50, 5000, 300, 50);
        windowSpinner.setPrefWidth(95);

        Button runRtoBtn = new Button("Run RT Scan");
        runRtoBtn.getStyleClass().add("button-primary");

        Button applyBestRtoBtn = new Button("Apply Best RT Config");
        Label rtoSummaryLabel = new Label("Ready for Real-Time Optimization scan.");

        applyBestRtoBtn.setOnAction(e -> {
            if (!rtoTableItems.isEmpty()) {
                RealTimeOptimizer.ScanResult best = rtoTableItems.get(0);
                applyConfigParameters(best.config());
                Alert alert = new Alert(Alert.AlertType.INFORMATION, "Applied RT Optimizer parameters: " + best.config());
                alert.showAndWait();
            }
        });

        controls.getChildren().addAll(
                new Label("Mode:"), modeCombo,
                new Label("Window Ticks:"), windowSpinner,
                runRtoBtn, applyBestRtoBtn
        );

        TableView<RealTimeOptimizer.ScanResult> table = new TableView<>(rtoTableItems);

        TableColumn<RealTimeOptimizer.ScanResult, Number> rankCol = new TableColumn<>("Rank");
        rankCol.setCellValueFactory(d -> new SimpleIntegerProperty(rtoTableItems.indexOf(d.getValue()) + 1));
        rankCol.setPrefWidth(55);

        TableColumn<RealTimeOptimizer.ScanResult, Number> profitCol = new TableColumn<>("Profit (pts)");
        profitCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().profit()));
        profitCol.setPrefWidth(90);

        TableColumn<RealTimeOptimizer.ScanResult, Number> opsCol = new TableColumn<>("Operations");
        opsCol.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().operations()));
        opsCol.setPrefWidth(85);

        TableColumn<RealTimeOptimizer.ScanResult, Number> scoreCol = new TableColumn<>("Score");
        scoreCol.setCellValueFactory(d -> new SimpleDoubleProperty(d.getValue().score()));
        scoreCol.setPrefWidth(85);

        TableColumn<RealTimeOptimizer.ScanResult, String> cfgCol = new TableColumn<>("Candidate Parameters");
        cfgCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().config().toString()));
        cfgCol.setPrefWidth(460);

        table.getColumns().setAll(Arrays.asList(rankCol, profitCol, opsCol, scoreCol, cfgCol));
        VBox.setVgrow(table, Priority.ALWAYS);

        runRtoBtn.setOnAction(e -> {
            List<Tick> ticks = collectCurrentTicks();
            if (ticks.size() < 10) {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Need at least 10 ticks loaded or received before running RT scan.");
                alert.showAndWait();
                return;
            }

            runRtoBtn.setDisable(true);
            rtoTableItems.clear();
            OptimizeMode selectedMode = modeCombo.getValue();
            int windowSize = windowSpinner.getValue();

            Thread rtoThread = new Thread(() -> {
                RealTimeOptimizer rto = new RealTimeOptimizer(strategyConfig, selectedMode, windowSize);
                RealTimeOptimizer.RealTimeDecision decision = rto.analyze(ticks);

                if (decision.bestScan() != null) {
                    try {
                        Chromosome c = new Chromosome(0, decision.bestScan().config());
                        c.evaluateFitness(decision.bestScan().profit(), decision.bestScan().operations());
                        optimizationRunRepository.saveRun(strategyConfig.getSymbol(), selectedMode, c);
                    } catch (SQLException ex) {
                        logger.warn("Failed saving RT optimization run", ex);
                    }
                }

                Platform.runLater(() -> {
                    rtoTableItems.setAll(decision.allScans());
                    rtoSummaryLabel.setText(decision.summary()
                            + (decision.reverseRecommended() ? " | Reverse Signal: YES" : " | Reverse Signal: HOLD"));
                    runRtoBtn.setDisable(false);
                });
            }, "rt-optimizer-worker");
            rtoThread.setDaemon(true);
            rtoThread.start();
        });

        root.getChildren().addAll(controls, rtoSummaryLabel, table);
        return root;
    }

    private Pane createDatabasePanel() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(12));

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_LEFT);

        Label dbPathLbl = new Label("DB: " + dbManager.getDbPath());
        dbPathLbl.setStyle("-fx-font-style: italic; -fx-text-fill: #8888aa;");

        Button importTctBtn = new Button("Import .tct File...");
        importTctBtn.getStyleClass().add("button-primary");
        importTctBtn.setOnAction(e -> onImportTctFile());

        Button batchImportBtn = new Button("Batch Import Directory...");
        batchImportBtn.setOnAction(e -> onBatchImportTctDirectory());

        Button refreshBtn = new Button("Refresh Sessions");
        refreshBtn.setOnAction(e -> refreshDatabaseSessions());

        actions.getChildren().addAll(importTctBtn, batchImportBtn, refreshBtn, dbPathLbl);

        ListView<String> sessionsListView = new ListView<>(dbSessionsItems);
        VBox.setVgrow(sessionsListView, Priority.ALWAYS);

        sessionsListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                String selected = sessionsListView.getSelectionModel().getSelectedItem();
                if (selected != null) {
                    loadSessionIntoSimulation(selected);
                }
            }
        });

        refreshDatabaseSessions();
        root.getChildren().addAll(actions, new Label("Available Sessions in Local SQLite Database (Double-click to load):"), sessionsListView);
        return root;
    }

    private ScrollPane createStrategyParametersPanel() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        grid.setPadding(new Insets(12));

        TextField candleSizeField = new TextField(String.valueOf(strategyConfig.getCandleSize()));
        TextField cPeriodsField = new TextField(String.valueOf(strategyConfig.getcPeriods()));
        TextField stPeriodsField = new TextField(String.valueOf(strategyConfig.getSupertrendPeriods()));
        TextField stMultField = new TextField(String.valueOf(strategyConfig.getSupertrendMult()));
        TextField ds1Field = new TextField(String.valueOf(strategyConfig.getDs1()));
        TextField ds3Field = new TextField(String.valueOf(strategyConfig.getDs3()));

        TextField doubleCandleSizeField = new TextField(String.valueOf(strategyConfig.getDoubleCandleSize()));
        TextField doubleCPeriodsField = new TextField(String.valueOf(strategyConfig.getDoubleCPeriods()));
        TextField trixCandleSizeField = new TextField(String.valueOf(strategyConfig.getTrixCandleSize()));
        TextField trixCPeriodsField = new TextField(String.valueOf(strategyConfig.getTrixCPeriods()));
        TextField maxLossField = new TextField(String.valueOf(strategyConfig.getMaxLoss()));
        TextField delayTicksField = new TextField(String.valueOf(strategyConfig.getReverseDelayTicks()));

        CheckBox delayEnabledCheck = new CheckBox("Enable Reverse Delay");
        delayEnabledCheck.setSelected(strategyConfig.isReverseConDelay());
        CheckBox mtfFilterCheck = new CheckBox("Multi-Timeframe Filter (2x / Trix)");
        mtfFilterCheck.setSelected(strategyConfig.isUseMultiTimeframeFilter());
        CheckBox autoTradeCheck = new CheckBox("Auto-Trading Enabled");
        autoTradeCheck.setSelected(strategyConfig.isAutoTradingEnabled());

        ComboBox<CandleType> candleTypeCombo = new ComboBox<>(FXCollections.observableArrayList(CandleType.values()));
        candleTypeCombo.setValue(strategyConfig.getCandleType());

        ComboBox<MMType> mmTypeCombo = new ComboBox<>(FXCollections.observableArrayList(MMType.values()));
        mmTypeCombo.setValue(strategyConfig.getMmType());

        TextField socketHostField = new TextField(socketHost);
        TextField socketPortField = new TextField(String.valueOf(socketPort));
        TextField thermStepField = new TextField(String.valueOf(strategyConfig.getThermometerStep()));
        TextField eclissi90Field = new TextField(String.valueOf(strategyConfig.getEclissi90()));
        TextField s3pNegField = new TextField(String.valueOf(strategyConfig.getS3pNeg()));

        CheckBox eclissiCheck = new CheckBox("Eclissi");
        eclissiCheck.setSelected(strategyConfig.isEclissiEnabled());
        CheckBox spvCheck = new CheckBox("SPV");
        spvCheck.setSelected(strategyConfig.isSpvEnabled());
        CheckBox spv8Check = new CheckBox("SPV8");
        spv8Check.setSelected(strategyConfig.isSpv8Enabled());
        CheckBox s3pCheck = new CheckBox("S3P");
        s3pCheck.setSelected(strategyConfig.isS3pEnabled());
        CheckBox scCheck = new CheckBox("SC");
        scCheck.setSelected(strategyConfig.isScEnabled());
        CheckBox teamCheck = new CheckBox("Team Multi-TF");
        teamCheck.setSelected(strategyConfig.isTeamEnabled());

        // Left column (Primary Strategy)
        grid.add(new Label("Candle Size (Volume / Ticks):"), 0, 0);
        grid.add(candleSizeField, 1, 0);
        grid.add(new Label("Forecast Periods (cPeriods):"), 0, 1);
        grid.add(cPeriodsField, 1, 1);
        grid.add(new Label("Supertrend Periods:"), 0, 2);
        grid.add(stPeriodsField, 1, 2);
        grid.add(new Label("Supertrend Multiplier:"), 0, 3);
        grid.add(stMultField, 1, 3);
        grid.add(new Label("Delta Threshold 1 (DS1):"), 0, 4);
        grid.add(ds1Field, 1, 4);
        grid.add(new Label("Delta Threshold 3 (DS3):"), 0, 5);
        grid.add(ds3Field, 1, 5);
        grid.add(new Label("Candle Type:"), 0, 6);
        grid.add(candleTypeCombo, 1, 6);
        grid.add(new Label("Forecast / MA Type:"), 0, 7);
        grid.add(mmTypeCombo, 1, 7);

        // Right column (2x/Trix, Risk & Socket Feed)
        grid.add(new Label("Double Candle Size:"), 2, 0);
        grid.add(doubleCandleSizeField, 3, 0);
        grid.add(new Label("Double cPeriods:"), 2, 1);
        grid.add(doubleCPeriodsField, 3, 1);
        grid.add(new Label("Trix Candle Size:"), 2, 2);
        grid.add(trixCandleSizeField, 3, 2);
        grid.add(new Label("Trix cPeriods:"), 2, 3);
        grid.add(trixCPeriodsField, 3, 3);
        grid.add(new Label("Max Loss Stop (0=Off):"), 2, 4);
        grid.add(maxLossField, 3, 4);
        grid.add(new Label("Reverse Delay Ticks:"), 2, 5);
        grid.add(delayTicksField, 3, 5);
        grid.add(new Label("TCP Socket Host:"), 2, 6);
        grid.add(socketHostField, 3, 6);
        grid.add(new Label("TCP Socket Port:"), 2, 7);
        grid.add(socketPortField, 3, 7);

        HBox flagsBox = new HBox(15, delayEnabledCheck, mtfFilterCheck, autoTradeCheck);
        grid.add(flagsBox, 0, 8, 3, 1);

        grid.add(new Label("Thermometer Step:"), 0, 9);
        grid.add(thermStepField, 1, 9);
        grid.add(new Label("Eclissi90 / S3pNeg:"), 2, 9);
        grid.add(new HBox(8, eclissi90Field, s3pNegField), 3, 9);

        HBox secRulesBox = new HBox(12, new Label("Secondary Rules:"), eclissiCheck, spvCheck, spv8Check, s3pCheck, scCheck, teamCheck);
        secRulesBox.setAlignment(Pos.CENTER_LEFT);
        grid.add(secRulesBox, 0, 10, 3, 1);

        Button saveBtn = new Button("Apply & Save Parameters");
        saveBtn.getStyleClass().add("button-primary");
        saveBtn.setOnAction(e -> {
            try {
                strategyConfig.setCandleSize(Double.parseDouble(candleSizeField.getText().trim()));
                strategyConfig.setcPeriods(Integer.parseInt(cPeriodsField.getText().trim()));
                strategyConfig.setSupertrendPeriods(Integer.parseInt(stPeriodsField.getText().trim()));
                strategyConfig.setSupertrendMult(Double.parseDouble(stMultField.getText().trim()));
                strategyConfig.setDs1(Double.parseDouble(ds1Field.getText().trim()));
                strategyConfig.setDs3(Double.parseDouble(ds3Field.getText().trim()));
                strategyConfig.setCandleType(candleTypeCombo.getValue());
                strategyConfig.setMmType(mmTypeCombo.getValue());

                strategyConfig.setDoubleCandleSize(Double.parseDouble(doubleCandleSizeField.getText().trim()));
                strategyConfig.setDoubleCPeriods(Integer.parseInt(doubleCPeriodsField.getText().trim()));
                strategyConfig.setTrixCandleSize(Double.parseDouble(trixCandleSizeField.getText().trim()));
                strategyConfig.setTrixCPeriods(Integer.parseInt(trixCPeriodsField.getText().trim()));
                strategyConfig.setMaxLoss(Integer.parseInt(maxLossField.getText().trim()));
                strategyConfig.setReverseConDelay(delayEnabledCheck.isSelected());
                strategyConfig.setReverseDelayTicks(Integer.parseInt(delayTicksField.getText().trim()));
                strategyConfig.setUseMultiTimeframeFilter(mtfFilterCheck.isSelected());
                strategyConfig.setAutoTradingEnabled(autoTradeCheck.isSelected());
                strategyConfig.setThermometerStep(Double.parseDouble(thermStepField.getText().trim()));
                strategyConfig.setEclissi90(Integer.parseInt(eclissi90Field.getText().trim()));
                strategyConfig.setS3pNeg(Integer.parseInt(s3pNegField.getText().trim()));
                strategyConfig.setEclissiEnabled(eclissiCheck.isSelected());
                strategyConfig.setSpvEnabled(spvCheck.isSelected());
                strategyConfig.setSpv8Enabled(spv8Check.isSelected());
                strategyConfig.setS3pEnabled(s3pCheck.isSelected());
                strategyConfig.setScEnabled(scCheck.isSelected());
                strategyConfig.setTeamEnabled(teamCheck.isSelected());

                String host = socketHostField.getText().trim();
                int port = Integer.parseInt(socketPortField.getText().trim());
                if (!host.isEmpty()) this.socketHost = host;
                if (port > 0 && port <= 65535) this.socketPort = port;

                saveSettings();
                resetWorkspaceState();
                Alert alert = new Alert(Alert.AlertType.INFORMATION, "Strategy parameters saved and applied.");
                alert.showAndWait();
            } catch (Exception ex) {
                Alert alert = new Alert(Alert.AlertType.ERROR, "Invalid parameters: " + ex.getMessage());
                alert.showAndWait();
            }
        });

        grid.add(saveBtn, 3, 10);
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private HBox createStatusBar() {
        HBox bar = new HBox(20);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("status-bar");

        statusLabel = new Label("Ready | Database Connected");
        bar.getChildren().add(statusLabel);
        return bar;
    }

    private void initTradingEngineListeners() {
        tradingEngine.addListener(new TradingEngineListener() {
            @Override
            public void onTickProcessed(Tick tick, Candle candle, double cForecast, double supertrend) {
                Platform.runLater(() -> {
                    tickTableItems.add(0, tick);
                    if (tickTableItems.size() > 500) {
                        tickTableItems.remove(tickTableItems.size() - 1);
                    }

                    chart.updateOrAddCandle(candle);

                    floatingGainLabel.setText(String.format("P&L: %d pt", tradingEngine.getGain()));
                    totalProfitLabel.setText(String.format("Total: %d pt", tradingEngine.getTotalProfit()));
                });
            }

            @Override
            public void onCandleClosed(Candle closedCandle, Candle newCandle) {
                Platform.runLater(() -> chart.setCandles(tradingEngine.getCandleManager().getAllCandles()));
            }

            @Override
            public void onPositionChanged(int newPosition, double executedPrice, String reason) {
                int prevPos = lastKnownEnginePosition;
                lastKnownEnginePosition = newPosition;
                boolean isSim = activeFeed == null || activeFeed instanceof SimulationFeed;
                brokerManager.dispatchPositionChange(prevPos, newPosition, executedPrice, isSim);

                Platform.runLater(() -> {
                    if (newPosition == 1) {
                        positionBadge.setText("LONG @" + executedPrice);
                        positionBadge.getStyleClass().setAll("badge-long");
                    } else if (newPosition == -1) {
                        positionBadge.setText("SHORT @" + executedPrice);
                        positionBadge.getStyleClass().setAll("badge-short");
                    } else {
                        positionBadge.setText("FLAT");
                        positionBadge.getStyleClass().setAll("badge-flat");
                    }
                    statusLabel.setText("Position Signal: " + reason + " at " + executedPrice);
                });
            }

            @Override
            public void onTradeExecuted(Trade trade) {
                if (activeFeed != null && !(activeFeed instanceof SimulationFeed)) {
                    try {
                        tradeRepository.save(strategyConfig.getSymbol(), activeSessionDate, trade);
                    } catch (SQLException ex) {
                        logger.warn("Could not persist trade to SQLite", ex);
                    }
                }
                Platform.runLater(() -> {
                    tradeTableItems.setAll(tradingEngine.getTradeManager().getAllTrades());
                    FXCollections.reverse(tradeTableItems);
                    chart.setTrades(tradingEngine.getTradeManager().getAllTrades());
                });
            }
        });
    }

    private void onConnectClicked() {
        if (activeFeed != null && activeFeed.isConnected()) {
            activeFeed.disconnect();
            connectButton.setText("Connect");
            connectButton.getStyleClass().setAll("button", "button-primary");
            statusLabel.setText("Disconnected.");
            return;
        }

        ConnectionType type = feedComboBox.getValue();
        String symbol = symbolComboBox.getValue() != null ? symbolComboBox.getValue().trim() : "FIB";
        String selectedDate = sessionDateComboBox.getValue();
        strategyConfig.setSymbol(symbol);
        activeSessionDate = (selectedDate != null && !selectedDate.isBlank()) ? selectedDate : LocalDate.now().toString();
        saveSettings();

        resetWorkspaceState();

        activeFeed = FeedFactory.createFeed(type, tickRepository, socketHost, socketPort);
        activeFeed.addListener(new MarketDataListener() {
            @Override
            public void onTickReceived(Tick tick) {
                if (tick.getSessionDate() == null || tick.getSessionDate().isBlank()) {
                    tick.setSessionDate(activeSessionDate);
                }
                tradingEngine.onTick(tick);
                if (!(activeFeed instanceof SimulationFeed)) {
                    try {
                        tickRepository.save(tick);
                    } catch (SQLException ex) {
                        logger.warn("Failed to persist live tick to SQLite", ex);
                    }
                }
            }

            @Override
            public void onStatusChanged(String statusMessage, boolean connected) {
                Platform.runLater(() -> {
                    statusLabel.setText(statusMessage);
                    if (connected) {
                        connectButton.setText("Disconnect");
                        connectButton.getStyleClass().setAll("button", "button-danger");
                    } else {
                        connectButton.setText("Connect");
                        connectButton.getStyleClass().setAll("button", "button-primary");
                    }
                });
            }

            @Override
            public void onError(String errorMessage, Throwable throwable) {
                Platform.runLater(() -> {
                    Alert alert = new Alert(Alert.AlertType.ERROR, errorMessage);
                    alert.showAndWait();
                });
            }
        });

        try {
            if (activeFeed instanceof SimulationFeed sf) {
                sf.connect(symbol, selectedDate);
                simulationEngine.loadTicks(sf.getLoadedTicks());
                tickCounterLabel.setText(String.format("Tick: 0 / %d", sf.getLoadedTicks().size()));
            } else {
                activeSessionDate = LocalDate.now().toString();
                activeFeed.connect(symbol);
            }
        } catch (Exception ex) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Connection failed: " + ex.getMessage());
            alert.showAndWait();
        }
    }

    private void onImportTctFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select legacy .tct binary file to import into SQLite");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Ticks File (*.tct)", "*.tct"));

        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file != null) {
            try {
                int imported = tctMigrationService.importTctToDatabase(file, null, null);
                refreshSymbolsList();
                refreshDatesForSelectedSymbol();
                refreshDatabaseSessions();
                Alert alert = new Alert(Alert.AlertType.INFORMATION,
                        String.format("Successfully imported %d ticks from %s into SQLite database!", imported, file.getName()));
                alert.showAndWait();
            } catch (Exception ex) {
                Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to import .tct file: " + ex.getMessage());
                alert.showAndWait();
            }
        }
    }

    private void onBatchImportTctDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select Directory containing .tct files");
        File dir = chooser.showDialog(getScene().getWindow());
        if (dir != null) {
            int imported = tctMigrationService.importDirectory(dir);
            refreshSymbolsList();
            refreshDatesForSelectedSymbol();
            refreshDatabaseSessions();
            Alert alert = new Alert(Alert.AlertType.INFORMATION,
                    String.format("Batch import complete! %d ticks saved into SQLite from %s", imported, dir.getAbsolutePath()));
            alert.showAndWait();
        }
    }

    private void onExportSessionToTct() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save session as legacy .tct file");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Ticks File (*.tct)", "*.tct"));
        chooser.setInitialFileName(symbolComboBox.getValue() + "_export.tct");

        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file != null) {
            try {
                List<Tick> ticks = tradingEngine.getTicksManager().getAllTicks();
                tctMigrationService.exportToTct(ticks, file);
                Alert alert = new Alert(Alert.AlertType.INFORMATION, "Exported " + ticks.size() + " ticks to " + file.getName());
                alert.showAndWait();
            } catch (Exception ex) {
                Alert alert = new Alert(Alert.AlertType.ERROR, "Export error: " + ex.getMessage());
                alert.showAndWait();
            }
        }
    }

    private void refreshSymbolsList() {
        try {
            List<String> symbols = tickRepository.getDistinctSymbols();
            symbolComboBox.getItems().setAll(symbols);
        } catch (Exception ignored) {
        }
    }

    private void refreshDatesForSelectedSymbol() {
        try {
            String sym = symbolComboBox.getValue();
            if (sym == null || sym.isBlank()) {
                sessionDateComboBox.getItems().clear();
                return;
            }
            List<String> dates = tickRepository.getDistinctDates(sym.trim());
            sessionDateComboBox.getItems().setAll(dates);
            if (!dates.isEmpty()) {
                sessionDateComboBox.setValue(dates.get(0));
            }
        } catch (Exception ignored) {
        }
    }

    private void refreshDatabaseSessions() {
        dbSessionsItems.clear();
        try {
            List<String> symbols = tickRepository.getDistinctSymbols();
            for (String sym : symbols) {
                List<String> dates = tickRepository.getDistinctDates(sym);
                for (String d : dates) {
                    long count = tickRepository.countTicks(sym, d);
                    dbSessionsItems.add(String.format("Symbol: %-10s | Date: %-12s | Ticks: %d", sym, d, count));
                }
            }
        } catch (Exception ex) {
            logger.error("Error refreshing sessions", ex);
        }
    }

    private void loadSessionIntoSimulation(String sessionLine) {
        try {
            String[] parts = sessionLine.split("\\|");
            String sym = parts[0].replace("Symbol:", "").trim();
            String date = parts[1].replace("Date:", "").trim();

            List<Tick> ticks = tickRepository.findBySymbolAndDate(sym, date);
            symbolComboBox.setValue(sym);
            refreshDatesForSelectedSymbol();
            sessionDateComboBox.setValue(date);
            feedComboBox.setValue(ConnectionType.SIMULATION);
            strategyConfig.setSymbol(sym);
            activeSessionDate = date;

            resetWorkspaceState();
            simulationEngine.loadTicks(ticks);
            tickCounterLabel.setText(String.format("Tick: 0 / %d", ticks.size()));
            simulationProgressBar.setProgress(0.0);

            statusLabel.setText(String.format("Loaded session %s (%s) with %d ticks into simulation.", sym, date, ticks.size()));
        } catch (Exception ex) {
            logger.error("Error loading session", ex);
        }
    }

    private List<Tick> collectCurrentTicks() {
        List<Tick> ticks = tradingEngine.getTicksManager().getAllTicks();
        if (ticks.isEmpty() && activeFeed instanceof SimulationFeed sf) {
            ticks = sf.getLoadedTicks();
        }
        return ticks;
    }

    private void applyConfigParameters(TradingStrategyConfig source) {
        if (source == null) return;
        strategyConfig.setCandleSize(source.getCandleSize());
        strategyConfig.setcPeriods(source.getcPeriods());
        strategyConfig.setSupertrendPeriods(source.getSupertrendPeriods());
        strategyConfig.setSupertrendMult(source.getSupertrendMult());
        strategyConfig.setDoubleCandleSize(source.getDoubleCandleSize());
        strategyConfig.setDoubleCPeriods(source.getDoubleCPeriods());
        strategyConfig.setTrixCandleSize(source.getTrixCandleSize());
        strategyConfig.setTrixCPeriods(source.getTrixCPeriods());
        strategyConfig.setDs1(source.getDs1());
        strategyConfig.setDs3(source.getDs3());
        strategyConfig.setUseMultiTimeframeFilter(source.isUseMultiTimeframeFilter());
        saveSettings();
        resetWorkspaceState();
    }

    private void resetWorkspaceState() {
        simulationEngine.pause();
        tradingEngine.applyConfigAndReset();
        lastKnownEnginePosition = 0;
        tickTableItems.clear();
        tradeTableItems.clear();
        chart.setCandles(List.of());
        chart.setTrades(List.of());
        positionBadge.setText("FLAT");
        positionBadge.getStyleClass().setAll("badge-flat");
        floatingGainLabel.setText("P&L: 0 pt");
        totalProfitLabel.setText("Total: 0 pt");
        if (simulationProgressBar != null) {
            simulationProgressBar.setProgress(0.0);
        }
    }

    private void persistSimulationArtifacts() {
        try {
            String sym = strategyConfig.getSymbol();
            List<Candle> candles = tradingEngine.getCandleManager().getAllCandles();
            List<Trade> trades = tradingEngine.getTradeManager().getAllTrades();
            if (!candles.isEmpty()) {
                candleRepository.saveBatch(sym, activeSessionDate, candles);
            }
            if (!trades.isEmpty()) {
                tradeRepository.saveBatch(sym, activeSessionDate, trades);
            }
        } catch (SQLException ex) {
            logger.warn("Could not persist simulation candles/trades to SQLite", ex);
        }
    }

    private void saveSettings() {
        settingsRepository.setProperty("Strategy", "Symbol", strategyConfig.getSymbol());
        settingsRepository.setProperty("Strategy", "CandleType", String.valueOf(strategyConfig.getCandleType().getCode()));
        settingsRepository.setProperty("Strategy", "MMType", String.valueOf(strategyConfig.getMmType().getCode()));
        settingsRepository.setProperty("Strategy", "CandleSize", String.valueOf(strategyConfig.getCandleSize()));
        settingsRepository.setProperty("Strategy", "cPeriods", String.valueOf(strategyConfig.getcPeriods()));
        settingsRepository.setProperty("Strategy", "stPeriods", String.valueOf(strategyConfig.getSupertrendPeriods()));
        settingsRepository.setProperty("Strategy", "stMult", String.valueOf(strategyConfig.getSupertrendMult()));
        settingsRepository.setProperty("Strategy", "DoubleCandleSize", String.valueOf(strategyConfig.getDoubleCandleSize()));
        settingsRepository.setProperty("Strategy", "DoubleCPeriods", String.valueOf(strategyConfig.getDoubleCPeriods()));
        settingsRepository.setProperty("Strategy", "TrixCandleSize", String.valueOf(strategyConfig.getTrixCandleSize()));
        settingsRepository.setProperty("Strategy", "TrixCPeriods", String.valueOf(strategyConfig.getTrixCPeriods()));
        settingsRepository.setProperty("Strategy", "ds1", String.valueOf(strategyConfig.getDs1()));
        settingsRepository.setProperty("Strategy", "ds3", String.valueOf(strategyConfig.getDs3()));
        settingsRepository.setProperty("Strategy", "MaxLoss", String.valueOf(strategyConfig.getMaxLoss()));
        settingsRepository.setProperty("Strategy", "ReverseConDelay", String.valueOf(strategyConfig.isReverseConDelay()));
        settingsRepository.setProperty("Strategy", "ReverseDelayTicks", String.valueOf(strategyConfig.getReverseDelayTicks()));
        settingsRepository.setProperty("Strategy", "UseMtfFilter", String.valueOf(strategyConfig.isUseMultiTimeframeFilter()));
        settingsRepository.setProperty("Strategy", "AutoTrading", String.valueOf(strategyConfig.isAutoTradingEnabled()));
        settingsRepository.setProperty("Strategy", "ThermometerStep", String.valueOf(strategyConfig.getThermometerStep()));
        settingsRepository.setProperty("Strategy", "EclissiEnabled", String.valueOf(strategyConfig.isEclissiEnabled()));
        settingsRepository.setProperty("Strategy", "Eclissi90", String.valueOf(strategyConfig.getEclissi90()));
        settingsRepository.setProperty("Strategy", "SpvEnabled", String.valueOf(strategyConfig.isSpvEnabled()));
        settingsRepository.setProperty("Strategy", "Spv8Enabled", String.valueOf(strategyConfig.isSpv8Enabled()));
        settingsRepository.setProperty("Strategy", "S3pEnabled", String.valueOf(strategyConfig.isS3pEnabled()));
        settingsRepository.setProperty("Strategy", "S3pNeg", String.valueOf(strategyConfig.getS3pNeg()));
        settingsRepository.setProperty("Strategy", "ScEnabled", String.valueOf(strategyConfig.isScEnabled()));
        settingsRepository.setProperty("Strategy", "TeamEnabled", String.valueOf(strategyConfig.isTeamEnabled()));
        settingsRepository.setProperty("Feed", "SocketHost", socketHost);
        settingsRepository.setProperty("Feed", "SocketPort", String.valueOf(socketPort));
        settingsRepository.setProperty("Broker", "Type", String.valueOf(brokerManager.getBrokerType().getCode()));
        settingsRepository.setProperty("Broker", "Account", brokerManager.getAccount());
        settingsRepository.setProperty("Broker", "Instrument", brokerManager.getInstrument());
        settingsRepository.setProperty("Broker", "Quantity", String.valueOf(brokerManager.getQuantity()));
        settingsRepository.setProperty("Broker", "RouteInSim", String.valueOf(brokerManager.isRouteInSimulation()));
    }

    private void loadSettings() {
        strategyConfig.setSymbol(settingsRepository.getProperty("Strategy", "Symbol", "FIB"));
        strategyConfig.setCandleType(CandleType.fromCode(settingsRepository.getInt("Strategy", "CandleType", CandleType.VOLUME.getCode())));
        strategyConfig.setMmType(MMType.fromCode(settingsRepository.getInt("Strategy", "MMType", MMType.TIME_SERIES.getCode())));
        strategyConfig.setCandleSize(settingsRepository.getDouble("Strategy", "CandleSize", 100.0));
        strategyConfig.setcPeriods(settingsRepository.getInt("Strategy", "cPeriods", 14));
        strategyConfig.setSupertrendPeriods(settingsRepository.getInt("Strategy", "stPeriods", 10));
        strategyConfig.setSupertrendMult(settingsRepository.getDouble("Strategy", "stMult", 3.0));
        strategyConfig.setDoubleCandleSize(settingsRepository.getDouble("Strategy", "DoubleCandleSize", 200.0));
        strategyConfig.setDoubleCPeriods(settingsRepository.getInt("Strategy", "DoubleCPeriods", 20));
        strategyConfig.setTrixCandleSize(settingsRepository.getDouble("Strategy", "TrixCandleSize", 400.0));
        strategyConfig.setTrixCPeriods(settingsRepository.getInt("Strategy", "TrixCPeriods", 30));
        strategyConfig.setDs1(settingsRepository.getDouble("Strategy", "ds1", 1.0));
        strategyConfig.setDs3(settingsRepository.getDouble("Strategy", "ds3", 3.0));
        strategyConfig.setMaxLoss(settingsRepository.getInt("Strategy", "MaxLoss", 0));
        strategyConfig.setReverseConDelay(settingsRepository.getBoolean("Strategy", "ReverseConDelay", false));
        strategyConfig.setReverseDelayTicks(settingsRepository.getInt("Strategy", "ReverseDelayTicks", 0));
        strategyConfig.setUseMultiTimeframeFilter(settingsRepository.getBoolean("Strategy", "UseMtfFilter", false));
        strategyConfig.setAutoTradingEnabled(settingsRepository.getBoolean("Strategy", "AutoTrading", true));
        strategyConfig.setThermometerStep(settingsRepository.getDouble("Strategy", "ThermometerStep", 5.0));
        strategyConfig.setEclissiEnabled(settingsRepository.getBoolean("Strategy", "EclissiEnabled", false));
        strategyConfig.setEclissi90(settingsRepository.getInt("Strategy", "Eclissi90", 50));
        strategyConfig.setSpvEnabled(settingsRepository.getBoolean("Strategy", "SpvEnabled", false));
        strategyConfig.setSpv8Enabled(settingsRepository.getBoolean("Strategy", "Spv8Enabled", false));
        strategyConfig.setS3pEnabled(settingsRepository.getBoolean("Strategy", "S3pEnabled", false));
        strategyConfig.setS3pNeg(settingsRepository.getInt("Strategy", "S3pNeg", 30));
        strategyConfig.setScEnabled(settingsRepository.getBoolean("Strategy", "ScEnabled", false));
        strategyConfig.setTeamEnabled(settingsRepository.getBoolean("Strategy", "TeamEnabled", false));
        socketHost = settingsRepository.getProperty("Feed", "SocketHost", "localhost");
        socketPort = settingsRepository.getInt("Feed", "SocketPort", 9999);
        brokerManager.configure(
                BrokerType.fromCode(settingsRepository.getInt("Broker", "Type", BrokerType.NONE.getCode())),
                settingsRepository.getProperty("Broker", "Account", ""),
                settingsRepository.getProperty("Broker", "Instrument", ""),
                settingsRepository.getInt("Broker", "Quantity", 1),
                settingsRepository.getBoolean("Broker", "RouteInSim", false)
        );
    }

    public void shutdown() {
        logger.info("Shutting down MMSynTools controller...");
        simulationEngine.shutdown();
        brokerManager.disconnect();
        if (activeFeed != null && activeFeed.isConnected()) {
            activeFeed.disconnect();
        }
    }

    private void onShowAboutDialog() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("About MMSynTools");
        alert.setHeaderText("MMSynTools - Financial Trading Engine & Workstation");
        alert.setContentText("""
            Java 21 + JavaFX port of MonitorDDE C++ Visual Studio 2008 project.

            Key Highlights:
            • Root Package: it.pik.mmst
            • GUI: JavaFX with interactive Financial Canvas charts
            • Persistence: Local SQLite database (Ticks, Candles, Trades, Settings, Optimization Runs)
            • TCT Migration: Bidirectional binary parser supporting v100, v101, v102
            • Genetic Algorithm & Real-Time Optimizer (OptimizeMode)
            • Feeds: Windows JNA DDE (ProRealTime / VisualChart), TCP Sockets, SQLite Simulation
            """);
        alert.showAndWait();
    }
}
