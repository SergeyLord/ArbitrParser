package dev.sergeylord.ui;

import dev.sergeylord.config.AppDefaults;
import dev.sergeylord.config.AppVersion;
import dev.sergeylord.config.UserSettings;
import dev.sergeylord.excel.ExcelFileGuard;
import dev.sergeylord.excel.ExcelPathFinder;
import dev.sergeylord.excel.StatusExcelWriter;
import dev.sergeylord.history.DailyParsedStore;
import dev.sergeylord.history.RunHistoryStore;
import dev.sergeylord.history.RunRecord;
import dev.sergeylord.kad.KadCase;
import dev.sergeylord.kad.KadSearchClient;
import dev.sergeylord.update.AppUpdater;
import dev.sergeylord.update.GitHubRelease;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Главный экран: ИНН, Excel, кнопка прогона, история. */
public final class MainView {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Stage stage;
    private final BorderPane root = new BorderPane();
    private final TextField innField = new TextField();
    private final TextField excelField = new TextField();
    private final TextArea statusLabel = new TextArea("");
    private final Label progressLabel = new Label("");
    private final ProgressBar progressBar = new ProgressBar(0);
    private final Button runButton = new Button("Запустить прогон");
    private final TextField limitField = new TextField("3");
    private final ComboBox<Integer> yearFromBox = new ComboBox<>();
    private final ObservableList<RunRecord> historyRows = FXCollections.observableArrayList();
    private final RunHistoryStore historyStore = new RunHistoryStore();
    private final DailyParsedStore dailyParsedStore = new DailyParsedStore();
    private final Label dailyParsedLabel = new Label();
    private final Button clearDailyButton = new Button("Почистить все");
    private final Button updateButton = new Button("Обновить");
    private final Label versionLabel = new Label();
    private final UserSettings settings;
    private final AppUpdater appUpdater = new AppUpdater();

    public MainView(Stage stage) {
        this.stage = stage;
        this.settings = UserSettings.load();
        buildUi();
        loadInitialState();
        reloadHistory();
        refreshDailyParsedLabel();
    }

    public BorderPane getRoot() {
        return root;
    }

    private void buildUi() {
        root.setTop(buildTopBar());
        root.setCenter(buildCenter());
        root.setBottom(buildBottomBar());
        root.getStyleClass().add("root");
    }

    private HBox buildBottomBar() {
        versionLabel.setText("v" + AppVersion.current());
        versionLabel.getStyleClass().add("status-muted");

        updateButton.getStyleClass().add("button-secondary");
        updateButton.setTooltip(new Tooltip(
                "Проверить GitHub и поставить свежий релиз.\n"
                        + "Работает из установленного ArbitrParser.exe."));
        updateButton.setOnAction(e -> startUpdateCheck());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(12, versionLabel, spacer, updateButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 14, 16));
        bar.getStyleClass().add("bottom-bar");
        return bar;
    }

    private VBox buildTopBar() {
        Label title = new Label("ArbitrParser");
        title.getStyleClass().add("top-title");
        Label sub = new Label("Парсинг kad.arbitr.ru → Excel · автообновление из GitHub (1.5.2)");
        sub.getStyleClass().add("top-subtitle");
        VBox box = new VBox(4, title, sub);
        box.getStyleClass().add("top-bar");
        return box;
    }

    private VBox buildCenter() {
        VBox center = new VBox(14);
        center.setPadding(new Insets(16));

        VBox formCard = new VBox(12);
        formCard.getStyleClass().add("card");

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        ColumnConstraints c0 = new ColumnConstraints();
        c0.setPercentWidth(14);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(66);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(20);
        form.getColumnConstraints().addAll(c0, c1, c2);

        Label innLabel = new Label("ИНН");
        innLabel.getStyleClass().add("section-label");
        innField.setPromptText(AppDefaults.DEFAULT_INN);
        form.add(innLabel, 0, 0);
        form.add(innField, 1, 0, 2, 1);

        Label excelLabel = new Label("Excel");
        excelLabel.getStyleClass().add("section-label");
        excelField.setPromptText("Файл не найден — выберите «" + AppDefaults.EXCEL_FILE_NAME + "»");
        Button browse = new Button("Обзор…");
        browse.getStyleClass().add("button-secondary");
        browse.setMaxWidth(Double.MAX_VALUE);
        browse.setOnAction(e -> browseExcel());
        form.add(excelLabel, 0, 1);
        form.add(excelField, 1, 1);
        form.add(browse, 2, 1);

        runButton.getStyleClass().add("button-primary");
        runButton.setPrefWidth(180);
        runButton.setOnAction(e -> startRun());

        Label limitLabel = new Label("Лимит");
        limitLabel.getStyleClass().add("section-label");
        limitField.setPrefWidth(64);
        limitField.setPromptText("3");
        limitField.setTooltip(new Tooltip(
                "Сколько дел обработать за прогон. 0 = все найденные.\n"
                        + "Уже обработанные сегодня по этому ИНН пропускаются — "
                        + "следующий запуск берёт следующие N дел. Сброс на новый день."));
        HBox limitBox = new HBox(6, limitLabel, limitField);
        limitBox.setAlignment(Pos.CENTER_LEFT);

        Label yearLabel = new Label("Парсить начиная с");
        yearLabel.getStyleClass().add("section-label");
        int currentYear = LocalDate.now().getYear();
        List<Integer> years = new ArrayList<>();
        for (int y = currentYear; y >= 2010; y--) {
            years.add(y);
        }
        yearFromBox.setItems(FXCollections.observableArrayList(years));
        yearFromBox.setValue(2025);
        yearFromBox.setPrefWidth(88);
        yearFromBox.setTooltip(new Tooltip(
                "Брать дела с годом регистрации не раньше выбранного (по дате в списке КАД)."));
        HBox yearBox = new HBox(6, yearLabel, yearFromBox);
        yearBox.setAlignment(Pos.CENTER_LEFT);

        Button rulesButton = new Button("ПРАВИЛА");
        rulesButton.getStyleClass().add("button-secondary");
        rulesButton.setOnAction(e -> RulesDialog.show(stage));

        Button excelButton = new Button("EXCEL");
        excelButton.getStyleClass().add("button-secondary");
        excelButton.setOnAction(e -> openExcelFile());

        statusLabel.getStyleClass().addAll("status-area", "status-muted");
        statusLabel.setEditable(false);
        statusLabel.setWrapText(true);
        statusLabel.setFocusTraversable(true);
        statusLabel.setPrefRowCount(3);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setPromptText("Статус… (можно выделить и Ctrl+C)");
        progressLabel.getStyleClass().add("status-muted");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(14);
        progressBar.setProgress(0);
        progressBar.setVisible(false);
        progressLabel.setVisible(false);
        HBox.setHgrow(progressBar, Priority.ALWAYS);

        HBox actions = new HBox(12, runButton, limitBox, yearBox, rulesButton, excelButton);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox progressBox = new VBox(4, progressLabel, progressBar);
        formCard.getChildren().addAll(form, actions, statusLabel, progressBox);

        VBox historyCard = new VBox(10);
        historyCard.getStyleClass().add("card");
        VBox.setVgrow(historyCard, Priority.ALWAYS);

        Label historyTitle = new Label("История запусков");
        historyTitle.getStyleClass().add("section-label");

        TableView<RunRecord> table = buildHistoryTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        HBox.setHgrow(table, Priority.ALWAYS);

        dailyParsedLabel.getStyleClass().add("daily-parsed-link");
        dailyParsedLabel.setTooltip(new Tooltip(
                "Дела, уже обработанные сегодня по текущему ИНН.\n"
                        + "Клик — список номеров (можно убрать по одному).\n"
                        + "На новый день счётчик сбрасывается сам."));
        dailyParsedLabel.setOnMouseClicked(e -> openDailyParsedDialog());

        clearDailyButton.getStyleClass().add("button-secondary");
        clearDailyButton.setMaxWidth(Double.MAX_VALUE);
        clearDailyButton.setTooltip(new Tooltip(
                "Сбросить сегодняшнюю историю по текущему ИНН — следующий прогон начнёт с начала."));
        clearDailyButton.setOnAction(e -> clearDailyParsed());

        VBox dailySide = new VBox(10, dailyParsedLabel, clearDailyButton);
        dailySide.setAlignment(Pos.TOP_CENTER);
        dailySide.setMinWidth(132);
        dailySide.setPrefWidth(140);
        dailySide.getStyleClass().add("daily-parsed-side");

        HBox historyBody = new HBox(14, table, dailySide);
        HBox.setHgrow(table, Priority.ALWAYS);
        VBox.setVgrow(historyBody, Priority.ALWAYS);

        historyCard.getChildren().addAll(historyTitle, historyBody);

        innField.textProperty().addListener((obs, o, n) -> refreshDailyParsedLabel());

        center.getChildren().addAll(formCard, historyCard);
        VBox.setVgrow(historyCard, Priority.ALWAYS);
        return center;
    }

    private TableView<RunRecord> buildHistoryTable() {
        TableView<RunRecord> table = new TableView<>(historyRows);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Пока запусков не было"));
        table.setSortPolicy(tv -> false); // порядок только по времени добавления (новые сверху)

        TableColumn<RunRecord, String> started = col("Время", r -> formatIso(r.startedAtIso()));
        TableColumn<RunRecord, String> inn = col("ИНН", RunRecord::inn);
        TableColumn<RunRecord, String> status = col("Статус", RunRecord::status);
        TableColumn<RunRecord, String> cases = col("Дел", r -> String.valueOf(r.casesFound()));
        TableColumn<RunRecord, String> dur = col("Длит.", r -> formatDuration(r.durationMs()));
        TableColumn<RunRecord, String> msg = col("Сообщение", RunRecord::message);

        started.setMaxWidth(160);
        inn.setMaxWidth(120);
        status.setMaxWidth(100);
        cases.setMaxWidth(70);
        dur.setMaxWidth(90);

        table.getColumns().add(started);
        table.getColumns().add(inn);
        table.getColumns().add(status);
        table.getColumns().add(cases);
        table.getColumns().add(dur);
        table.getColumns().add(msg);
        return table;
    }

    private static TableColumn<RunRecord, String> col(String title, java.util.function.Function<RunRecord, String> getter) {
        TableColumn<RunRecord, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new SimpleStringProperty(getter.apply(cd.getValue())));
        c.setSortable(false);
        c.setReorderable(false);
        return c;
    }

    private void loadInitialState() {
        String inn = settings.inn == null || settings.inn.isBlank()
                ? AppDefaults.DEFAULT_INN
                : settings.inn.trim();
        innField.setText(inn);

        Path excel = null;
        if (settings.excelPath != null && !settings.excelPath.isBlank()) {
            Path saved = Path.of(settings.excelPath);
            if (Files.isRegularFile(saved)) {
                excel = saved;
            }
        }
        if (excel == null) {
            try {
                excel = ExcelPathFinder.find().orElse(null);
            } catch (Exception e) {
                // Поиск не должен валить старт UI
                excel = null;
            }
        }
        excelField.setText(excel == null ? "" : excel.toString());
        limitField.setText(String.valueOf(Math.max(0, settings.caseLimit)));
        int y = settings.yearFrom > 0 ? settings.yearFrom : 2025;
        if (!yearFromBox.getItems().contains(y)) {
            yearFromBox.getItems().add(0, y);
        }
        yearFromBox.setValue(y);
    }

    private void browseExcel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите «" + AppDefaults.EXCEL_FILE_NAME + "»");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx")
        );
        var file = chooser.showOpenDialog(stage);
        if (file != null) {
            excelField.setText(file.getAbsolutePath());
            persistSettings();
        }
    }

    private void openExcelFile() {
        String excelPath = excelField.getText() == null ? "" : excelField.getText().trim();
        if (excelPath.isBlank() || !Files.isRegularFile(Path.of(excelPath))) {
            alert("Сначала укажите существующий Excel-файл");
            return;
        }
        try {
            java.awt.Desktop.getDesktop().open(Path.of(excelPath).toFile());
        } catch (Exception e) {
            alert("Не удалось открыть файл: " + e.getMessage());
        }
    }

    private void startRun() {
        String inn = innField.getText() == null ? "" : innField.getText().trim();
        if (inn.isBlank()) {
            alert("Укажите ИНН");
            return;
        }

        String excelPath = excelField.getText() == null ? "" : excelField.getText().trim();
        if (excelPath.isBlank() || !Files.isRegularFile(Path.of(excelPath))) {
            alert("Укажите существующий Excel-файл («" + AppDefaults.EXCEL_FILE_NAME + "»)");
            return;
        }
        Path excel = Path.of(excelPath);
        if (!ExcelFileGuard.isWritable(excel)) {
            setStatus("running", "Закрываю Excel (с сохранением)…");
            if (!ExcelFileGuard.ensureWritable(excel)) {
                alert("Не удалось закрыть Excel-файл:\n" + excel.getFileName()
                        + "\n\nЗакройте его вручную и повторите прогон.");
                setStatus("idle", "");
                return;
            }
        }
        final int caseLimit = parseCaseLimit();
        final int yearFrom = yearFromBox.getValue() == null ? 2025 : yearFromBox.getValue();
        // При лимите N пропускаем уже спарсенные сегодня — следующий прогон берёт следующие N.
        final Set<String> skipToday = caseLimit > 0
                ? new LinkedHashSet<>(dailyParsedStore.keysForToday(inn))
                : Set.of();
        persistSettings();

        runButton.setDisable(true);
        showProgress(0, 1, "Открываю КАД…");
        String skipHint = skipToday.isEmpty() ? "" : (", уже сегодня: " + skipToday.size());
        setStatus("running", (caseLimit <= 0 ? "Прогон (все" : "Прогон (лимит " + caseLimit)
                + ", с " + yearFrom + skipHint + ")…");

        Task<RunRecord> task = new Task<>() {
            @Override
            protected RunRecord call() {
                Instant started = Instant.now();
                String startedIso = started.toString();
                try (KadSearchClient client = new KadSearchClient(false)) {
                    updateMessage("Сессия КАД…");
                    Platform.runLater(() -> showProgress(0, 1, "Сессия КАД…"));
                    client.warmUp();

                    updateMessage(skipToday.isEmpty()
                            ? "Поиск дел…"
                            : "Поиск дел (пропуск " + skipToday.size() + " уже сегодня)…");
                    Platform.runLater(() -> showProgress(0, 1,
                            skipToday.isEmpty() ? "Поиск дел…" : "Поиск следующих дел…"));
                    List<KadCase> cases = client.searchByParticipant(
                            inn, caseLimit, yearFrom, skipToday);

                    if (cases.isEmpty() && caseLimit > 0 && !skipToday.isEmpty()) {
                        Instant finished = Instant.now();
                        return new RunRecord(
                                UUID.randomUUID().toString(),
                                startedIso,
                                finished.toString(),
                                inn,
                                excelPath,
                                "OK",
                                0,
                                Duration.between(started, finished).toMillis(),
                                "[лимит " + caseLimit + ", с " + yearFrom + "] "
                                        + "За сегодня уже обработаны все дела по этому ИНН "
                                        + "(отмечено: " + skipToday.size()
                                        + "). Счётчик сбросится завтра."
                        );
                    }

                    Path docsDir = Path.of(excelPath).toAbsolutePath().getParent()
                            .resolve("kad.arbitr документы");
                    Files.createDirectories(docsDir);

                    updateMessage("Карточки и документы…");
                    cases = client.enrichWithHearings(cases, docsDir, (current, total, msg) -> {
                        updateMessage(msg);
                        updateProgress(current, total);
                        Platform.runLater(() -> showProgress(current, total, msg));
                    });

                    long withHearing = cases.stream()
                            .filter(KadCase::hasNextHearing)
                            .count();
                    long withClaimSum = cases.stream()
                            .filter(c -> c.claimSum() != null && !c.claimSum().isBlank())
                            .count();
                    long withDocs = cases.stream()
                            .filter(c -> c.documents() != null && !c.documents().isBlank())
                            .count();

                    updateMessage("Запись в Excel…");
                    Platform.runLater(() -> showProgress(1, 1, "Запись в Excel…"));
                    int written = StatusExcelWriter.write(Path.of(excelPath), cases, inn);

                    if (caseLimit > 0 && !cases.isEmpty()) {
                        List<String> keys = new ArrayList<>();
                        for (KadCase c : cases) {
                            String key = KadSearchClient.dailyKey(c);
                            if (key != null) {
                                keys.add(key);
                            }
                        }
                        dailyParsedStore.markToday(inn, keys);
                    }

                    Instant finished = Instant.now();
                    int doneToday = caseLimit > 0
                            ? dailyParsedStore.keysForToday(inn).size()
                            : 0;

                    return new RunRecord(
                            UUID.randomUUID().toString(),
                            startedIso,
                            finished.toString(),
                            inn,
                            excelPath,
                            "OK",
                            cases.size(),
                            Duration.between(started, finished).toMillis(),
                            (caseLimit <= 0 ? "[все" : "[лимит " + caseLimit)
                                    + ", с " + yearFrom
                                    + (skipToday.isEmpty() ? "" : ", пропуск ранее сегодня " + skipToday.size())
                                    + "] "
                                    + "Дел в пачке: " + cases.size()
                                    + (caseLimit > 0 ? ", всего за сегодня: " + doneToday : "")
                                    + ", заседаний: " + withHearing
                                    + ", сумма иска: " + withClaimSum
                                    + ", с документами: " + withDocs
                                    + ", строк в Excel: " + written
                                    + " → " + Path.of(excelPath).getFileName()
                    );
                } catch (Exception e) {
                    Instant finished = Instant.now();
                    return new RunRecord(
                            UUID.randomUUID().toString(),
                            startedIso,
                            finished.toString(),
                            inn,
                            excelPath,
                            "ERROR",
                            0,
                            Duration.between(started, finished).toMillis(),
                            humanizeError(e)
                    );
                }
            }
        };

        task.messageProperty().addListener((obs, o, n) -> {
            if (n != null && !n.isBlank()) {
                setStatus("running", n);
            }
        });

        task.setOnSucceeded(e -> {
            RunRecord record = task.getValue();
            historyStore.add(record);
            reloadHistory();
            refreshDailyParsedLabel();
            runButton.setDisable(false);
            hideProgress();
            if ("OK".equals(record.status())) {
                setStatus("ok", record.message());
            } else {
                setStatus("error", record.message());
            }
        });

        task.setOnFailed(e -> {
            runButton.setDisable(false);
            hideProgress();
            Throwable err = task.getException();
            setStatus("error", err == null ? "Ошибка" : humanizeError(err));
        });

        Thread t = new Thread(task, "kad-run");
        t.setDaemon(true);
        t.start();
    }

    private void reloadHistory() {
        historyRows.setAll(historyStore.loadNewestFirst());
    }

    private String currentInn() {
        String inn = innField.getText() == null ? "" : innField.getText().trim();
        return inn.isBlank() ? AppDefaults.DEFAULT_INN : inn;
    }

    private void refreshDailyParsedLabel() {
        int n = dailyParsedStore.keysForToday(currentInn()).size();
        dailyParsedLabel.setText("Запаршено: " + n);
        clearDailyButton.setDisable(n == 0);
    }

    private void openDailyParsedDialog() {
        DailyParsedDialog.show(stage, dailyParsedStore, currentInn(), this::refreshDailyParsedLabel);
    }

    private void clearDailyParsed() {
        String inn = currentInn();
        int n = dailyParsedStore.keysForToday(inn).size();
        if (n == 0) {
            refreshDailyParsedLabel();
            return;
        }
        dailyParsedStore.clearToday(inn);
        refreshDailyParsedLabel();
        setStatus("muted", "Сегодняшняя история по ИНН " + inn + " очищена (" + n + ").");
    }

    private void persistSettings() {
        settings.inn = innField.getText() == null ? AppDefaults.DEFAULT_INN : innField.getText().trim();
        settings.excelPath = excelField.getText() == null ? "" : excelField.getText().trim();
        settings.caseLimit = parseCaseLimit();
        settings.yearFrom = yearFromBox.getValue() == null ? 2025 : yearFromBox.getValue();
        settings.save();
    }

    private static String humanizeError(Throwable e) {
        String msg = e.getMessage() == null ? e.toString() : e.getMessage();
        if (msg.contains("429")) {
            return "429: сайт ограничил частоту запросов";
        }
        return msg;
    }

    /** 0 = все дела; пустое/битое → 3. */
    private int parseCaseLimit() {
        String raw = limitField.getText() == null ? "" : limitField.getText().trim();
        if (raw.isBlank()) {
            return 3;
        }
        try {
            return Math.max(0, Integer.parseInt(raw));
        } catch (NumberFormatException e) {
            return 3;
        }
    }

    private void setStatus(String kind, String text) {
        statusLabel.getStyleClass().removeAll("status-ok", "status-error", "status-running", "status-muted");
        switch (kind) {
            case "ok" -> statusLabel.getStyleClass().add("status-ok");
            case "error" -> statusLabel.getStyleClass().add("status-error");
            case "running" -> statusLabel.getStyleClass().add("status-running");
            default -> statusLabel.getStyleClass().add("status-muted");
        }
        statusLabel.setText(text == null ? "" : text);
    }

    private void showProgress(int current, int total, String message) {
        progressBar.setVisible(true);
        progressLabel.setVisible(true);
        double pct = total <= 0 ? 0 : (double) current / (double) total;
        progressBar.setProgress(Math.max(0, Math.min(1, pct)));
        int percent = (int) Math.round(pct * 100);
        progressLabel.setText(message + "  —  " + current + " / " + total + " (" + percent + "%)");
    }

    private void hideProgress() {
        progressBar.setProgress(0);
        progressBar.setVisible(false);
        progressLabel.setVisible(false);
        progressLabel.setText("");
    }

    private void startUpdateCheck() {
        updateButton.setDisable(true);
        setStatus("running", "Проверяю обновления на GitHub…");

        Task<AppUpdater.CheckResult> checkTask = new Task<>() {
            @Override
            protected AppUpdater.CheckResult call() throws Exception {
                return appUpdater.check();
            }
        };

        checkTask.setOnSucceeded(e -> {
            updateButton.setDisable(false);
            AppUpdater.CheckResult result = checkTask.getValue();
            onUpdateCheckDone(result);
        });
        checkTask.setOnFailed(e -> {
            updateButton.setDisable(false);
            Throwable err = checkTask.getException();
            String msg = formatUpdateError(err, "Не удалось проверить обновления");
            setStatus("error", msg);
            alert(msg);
        });

        Thread t = new Thread(checkTask, "update-check");
        t.setDaemon(true);
        t.start();
    }

    private void onUpdateCheckDone(AppUpdater.CheckResult result) {
        if (result == null) {
            setStatus("error", "Пустой ответ при проверке обновлений");
            return;
        }
        String current = result.currentVersion();
        GitHubRelease latest = result.latest();
        if (!result.updateAvailable()) {
            setStatus("ok", "Уже актуальная версия: " + current
                    + " (GitHub: " + latest.tagName() + ")");
            alert("Установлена актуальная версия " + current
                    + ".\nНа GitHub сейчас: " + latest.tagName());
            return;
        }
        if (result.installDir().isEmpty()) {
            setStatus("muted", "Найден релиз " + latest.tagName()
                    + ", но обновление только из ArbitrParser.exe");
            alert("Доступна версия " + latest.tagName()
                    + " (сейчас " + current + ").\n\n"
                    + "Автообновление работает из установленного ArbitrParser.exe,\n"
                    + "а не из запуска через Gradle/IDE.\n\n"
                    + "Скачай вручную:\n"
                    + "https://github.com/" + AppDefaults.GITHUB_OWNER + "/"
                    + AppDefaults.GITHUB_REPO + "/releases/latest");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Обновление");
        confirm.setHeaderText("Доступна " + latest.tagName());
        confirm.setContentText(
                "Сейчас: " + current + "\n"
                        + "Новая: " + latest.tagName() + " (" + latest.zipName() + ")\n\n"
                        + "Скачать, закрыть программу и обновить файлы?"
        );
        confirm.initOwner(stage);
        var choice = confirm.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.OK) {
            setStatus("muted", "Обновление отменено");
            return;
        }
        startUpdateDownload(latest);
    }

    private void startUpdateDownload(GitHubRelease release) {
        updateButton.setDisable(true);
        runButton.setDisable(true);
        setStatus("running", "Скачиваю " + release.zipName() + "…");

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                appUpdater.downloadAndLaunchUpdater(release, msg ->
                        Platform.runLater(() -> setStatus("running", msg)));
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            setStatus("ok", "Обновление запущено — закрываю программу…");
            Platform.exit();
            System.exit(0);
        });
        task.setOnFailed(e -> {
            updateButton.setDisable(false);
            runButton.setDisable(false);
            Throwable err = task.getException();
            String msg = formatUpdateError(err, "Ошибка обновления");
            setStatus("error", msg);
            alert(msg);
        });

        Thread t = new Thread(task, "update-download");
        t.setDaemon(true);
        t.start();
    }

    private static String formatUpdateError(Throwable err, String fallback) {
        if (err == null) {
            return fallback;
        }
        Throwable root = err;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String msg = root.getMessage();
        if (msg == null || msg.isBlank()) {
            msg = root.toString();
        }
        // Часто Windows отдаёт только путь (как у java.base) — добавим класс ошибки
        if (!msg.contains(" ") && msg.contains(":\\")) {
            return root.getClass().getSimpleName() + ": " + msg
                    + "\n\nЧаще всего это сбой распаковки runtime (папка legal/java.base).";
        }
        return msg;
    }

    private void alert(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING, msg == null ? "" : msg);
        a.setHeaderText(null);
        a.setTitle("ArbitrParser");
        a.showAndWait();
    }

    private static String formatIso(String iso) {
        try {
            return TIME_FMT.format(Instant.parse(iso));
        } catch (Exception e) {
            return iso == null ? "" : iso;
        }
    }

    private static String formatDuration(long ms) {
        if (ms < 1000) {
            return ms + " мс";
        }
        long sec = ms / 1000;
        if (sec < 60) {
            return sec + " с";
        }
        return (sec / 60) + " м " + (sec % 60) + " с";
    }
}
