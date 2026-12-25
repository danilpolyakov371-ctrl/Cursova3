package ua.vntu.courseplayer.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.media.AudioEqualizer;
import javafx.scene.media.EqualizerBand;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import ua.vntu.courseplayer.model.MediaTrack;
import ua.vntu.courseplayer.service.DeviceMediaScanner;
import ua.vntu.courseplayer.service.HistoryStorage;
import ua.vntu.courseplayer.service.AlbumStorage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

public class PlayerView extends BorderPane {

    private final DeviceMediaScanner scanner = new DeviceMediaScanner();
    private final HistoryStorage historyStorage = new HistoryStorage();
    private final AlbumStorage albumStorage = new AlbumStorage();

    private final ObservableList<MediaTrack> allTracks = FXCollections.observableArrayList();
    private final ObservableList<MediaTrack> visibleTracks = FXCollections.observableArrayList();

    private final TextField searchField = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final ComboBox<String> themeSelector = new ComboBox<>();
    private final CheckBox includeVideosCheckBox = new CheckBox("Відео");
    private final ListView<MediaTrack> trackListView = new ListView<>(visibleTracks);
    private final ObservableList<String> albumNames = FXCollections.observableArrayList();
    private final ObservableList<MediaTrack> albumTracks = FXCollections.observableArrayList();
    private final ListView<String> albumListView = new ListView<>(albumNames);
    private final ListView<MediaTrack> albumTracksView = new ListView<>(albumTracks);
    private final ListView<HistoryStorage.HistoryEntry> historyListView = new ListView<>();
    private TabPane libraryTabs;
    private final Button fullscreenButton = new Button("На весь екран");
    private final Button equalizerButton = new Button("Еквалайзер");

    private final MediaView mediaView = new MediaView();
    private final StackPane mediaContainer = new StackPane();
    private final VBox fullscreenOverlay = new VBox(8);
    private final BorderPane fullscreenPane = new BorderPane();
    private final VBox audioPlaceholder = new VBox(8);

    private final Label titleLabel = new Label("Оберіть трек або відео");
    private final Label subtitleLabel = new Label("Подвійний клік по файлу у списку для запуску");
    private final Label currentTimeLabel = new Label("00:00");
    private final Label totalTimeLabel = new Label("00:00");

    private final Slider progressSlider = new Slider(0, 1, 0);
    private final Slider volumeSlider = new Slider(0, 1, 0.75);
    private final Button playPauseBtn = new Button("▶ Грати");

    private MediaPlayer currentPlayer;
    private boolean isSeeking = false;
    private final Map<Double, Double> equalizerGains = new HashMap<>();
    private final Preferences preferences = Preferences.userNodeForPackage(PlayerView.class);
    private boolean darkTheme;
    private VBox centerPane;
    private Node normalLeftPane;
    private Node normalRightPane;
    private Insets normalPadding;
    private Stage fullscreenStage;
    private boolean videoFullscreen;
    private HBox progressBox;
    private HBox controls;
    private HBox settingsBar;

    public PlayerView() {
        setPadding(new Insets(12));
        darkTheme = "dark".equals(preferences.get("theme", "dark"));
        try {
            albumStorage.load();
        } catch (IOException ex) {
            showAlbumError("Не вдалося завантажити альбоми: " + ex.getMessage());
        }

        // --- ЛІВА ПАНЕЛЬ: ПОШУК ТА МЕДІАТЕКА ---
        searchField.setPromptText("Пошук за назвою...");
        searchField.textProperty().addListener((obs, o, n) -> applyFilter());

        Button scanDeviceBtn = new Button("🔄 Сканувати");
        Button addFolderBtn = new Button("📁 Тека");
        scanDeviceBtn.setOnAction(e -> runAutoScan());
        addFolderBtn.setOnAction(e -> chooseFolderAndScan());
        styleSecondaryButton(scanDeviceBtn);
        styleSecondaryButton(addFolderBtn);

        categoryFilter.getItems().addAll("Усі", "Аудіо / Загальне", "Відео", "Rock", "Jazz", "Electronic", "Classical", "Podcasts");
        categoryFilter.setValue("Усі");
        categoryFilter.setMaxWidth(Double.MAX_VALUE);
        categoryFilter.setOnAction(e -> applyFilter());

        includeVideosCheckBox.setSelected(true);
        includeVideosCheckBox.setTooltip(new Tooltip("Показувати відеофайли у медіатеці"));
        includeVideosCheckBox.setOnAction(e -> applyFilter());

        themeSelector.getItems().addAll("Темна", "Світла");
        themeSelector.setValue(darkTheme ? "Темна" : "Світла");
        themeSelector.setOnAction(e -> {
            darkTheme = "Темна".equals(themeSelector.getValue());
            try {
                preferences.put("theme", darkTheme ? "dark" : "light");
                preferences.flush();
            } catch (BackingStoreException ex) {
                showAlbumError("Не вдалося зберегти тему: " + ex.getMessage());
            }
            applyTheme();
        });
        equalizerButton.setDisable(true);
        equalizerButton.setOnAction(e -> showEqualizer());
        styleSecondaryButton(equalizerButton);

        HBox scanBar = new HBox(8, scanDeviceBtn, addFolderBtn);
        HBox.setHgrow(scanDeviceBtn, Priority.ALWAYS);
        HBox.setHgrow(addFolderBtn, Priority.ALWAYS);
        scanDeviceBtn.setMaxWidth(Double.MAX_VALUE);
        addFolderBtn.setMaxWidth(Double.MAX_VALUE);

        Label libHeader = createSectionHeader("Медіатека");
        trackListView.setStyle("-fx-control-inner-background: #20232b; -fx-background-color: #20232b; -fx-border-color: #2c313c; -fx-border-radius: 6;");
        trackListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        trackListView.setTooltip(new Tooltip("Вибирайте кілька треків через Ctrl або Shift"));
        VBox.setVgrow(trackListView, Priority.ALWAYS);

        trackListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                playSelected();
            }
        });

        VBox leftPane = new VBox(8, libHeader, scanBar, searchField, categoryFilter, trackListView);
        leftPane.setPrefWidth(320);
        leftPane.setPadding(new Insets(0, 12, 0, 0));

        Label albumHeader = createSectionHeader("Мої альбоми");
        albumListView.setPrefHeight(130);
        albumTracksView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        albumListView.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldAlbum, newAlbum) -> refreshAlbumTracks());
        albumTracksView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                playAlbumTrack();
            }
        });

        Button createAlbumButton = new Button("Створити альбом");
        Button addTracksButton = new Button("Додати вибрані пісні");
        Button removeTracksButton = new Button("Прибрати з альбому");
        styleSecondaryButton(createAlbumButton);
        styleSecondaryButton(addTracksButton);
        styleSecondaryButton(removeTracksButton);
        createAlbumButton.setOnAction(e -> createAlbum());
        addTracksButton.setOnAction(e -> addSelectedTracksToAlbum());
        removeTracksButton.setOnAction(e -> removeSelectedTracksFromAlbum());

        VBox albumPane = new VBox(8, albumHeader, createAlbumButton, albumListView,
                addTracksButton, removeTracksButton, createSectionHeader("Пісні альбому"), albumTracksView);
        albumPane.setPadding(new Insets(8));
        VBox.setVgrow(albumTracksView, Priority.ALWAYS);

        Tab tracksTab = new Tab("Треки", leftPane);
        Tab albumsTab = new Tab("Альбоми", albumPane);
        tracksTab.setClosable(false);
        albumsTab.setClosable(false);
        libraryTabs = new TabPane(tracksTab, albumsTab);
        libraryTabs.setPrefWidth(340);
        libraryTabs.setPadding(new Insets(0, 12, 0, 0));
        libraryTabs.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) Platform.runLater(this::applyTheme);
        });

        // --- ЦЕНТРАЛЬНА ПАНЕЛЬ: АУДІО-КАРТКА АБО ВІДЕО ---
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 20));
        titleLabel.setStyle("-fx-text-fill: #f0f2f5;");
        titleLabel.setWrapText(true);
        subtitleLabel.setStyle("-fx-text-fill: #9aa3b2; -fx-font-size: 13px;");

        Label discIcon = new Label("♪");
        discIcon.setStyle("-fx-font-size: 64px; -fx-text-fill: #4f8cff;");
        discIcon.getStyleClass().add("accent-icon");
        audioPlaceholder.setAlignment(Pos.CENTER);
        audioPlaceholder.getChildren().addAll(discIcon, titleLabel, subtitleLabel);
        audioPlaceholder.setPadding(new Insets(24));

        mediaView.setPreserveRatio(true);
        mediaView.fitWidthProperty().bind(mediaContainer.widthProperty().subtract(16));
        mediaView.fitHeightProperty().bind(mediaContainer.heightProperty().subtract(16));
        mediaView.setVisible(false);

        fullscreenButton.setTooltip(new Tooltip("Відкрити відео на весь екран"));
        fullscreenButton.setVisible(false);
        fullscreenButton.managedProperty().bind(fullscreenButton.visibleProperty());
        fullscreenButton.setOnAction(e -> toggleVideoFullscreen());
        StackPane.setAlignment(fullscreenButton, Pos.TOP_RIGHT);
        StackPane.setMargin(fullscreenButton, new Insets(12));

        mediaContainer.getStyleClass().add("surface");
        fullscreenOverlay.setPadding(new Insets(6, 10, 6, 10));
        fullscreenOverlay.setMaxWidth(900);
        fullscreenOverlay.setAlignment(Pos.CENTER);
        fullscreenOverlay.setStyle("-fx-background-color: transparent;");
        fullscreenOverlay.setVisible(false);
        fullscreenOverlay.managedProperty().bind(fullscreenOverlay.visibleProperty());
        fullscreenOverlay.setPrefWidth(900);
        fullscreenOverlay.setMaxWidth(900);
        mediaContainer.getChildren().addAll(audioPlaceholder, mediaView, fullscreenButton);
        VBox.setVgrow(mediaContainer, Priority.ALWAYS);

        // Прогрес-бар із коректною перемоткою
        currentTimeLabel.setStyle("-fx-text-fill: #c8d0dc;");
        totalTimeLabel.setStyle("-fx-text-fill: #c8d0dc;");
        HBox.setHgrow(progressSlider, Priority.ALWAYS);
        progressSlider.setMaxWidth(Double.MAX_VALUE);

        progressSlider.setOnMousePressed(e -> isSeeking = true);
        progressSlider.setOnMouseReleased(e -> {
            seekToSlider();
            isSeeking = false;
        });
        progressSlider.setOnMouseClicked(e -> seekToSlider());

        progressBox = new HBox(10, currentTimeLabel, progressSlider, totalTimeLabel);
        progressBox.setAlignment(Pos.CENTER);
        progressBox.setMaxWidth(Double.MAX_VALUE);

        // Кнопки керування
        Button prevBtn = new Button("⏮");
        Button back10Btn = new Button("-10с");
        Button fwd10Btn = new Button("+10с");
        Button nextBtn = new Button("⏭");
        Button stopBtn = new Button("⏹");

        styleSecondaryButton(prevBtn);
        styleSecondaryButton(back10Btn);
        styleSecondaryButton(fwd10Btn);
        styleSecondaryButton(nextBtn);
        styleSecondaryButton(stopBtn);
        playPauseBtn.setStyle("-fx-background-color: #4f8cff; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 18; -fx-background-radius: 8; -fx-cursor: hand;");

        prevBtn.setOnAction(e -> playPrev());
        back10Btn.setOnAction(e -> skipSeconds(-10));
        fwd10Btn.setOnAction(e -> skipSeconds(10));
        nextBtn.setOnAction(e -> playNext());
        stopBtn.setOnAction(e -> stopPlayback());
        playPauseBtn.setOnAction(e -> togglePlayPause());

        volumeSlider.setPrefWidth(110);
        volumeSlider.valueProperty().addListener((obs, o, n) -> {
            if (currentPlayer != null) currentPlayer.setVolume(n.doubleValue());
        });

        Label volIcon = new Label("🔊");
        volIcon.setStyle("-fx-text-fill: #c8d0dc;");

        controls = new HBox(8, prevBtn, back10Btn, playPauseBtn, stopBtn, fwd10Btn, nextBtn,
                new Region(), volIcon, volumeSlider);
        HBox.setHgrow(controls.getChildren().get(6), Priority.ALWAYS);
        controls.setAlignment(Pos.CENTER);
        controls.setPadding(new Insets(10, 14, 10, 14));
        controls.setMaxWidth(Double.MAX_VALUE);
        controls.getStyleClass().add("surface");

        Label themeLabel = new Label("Тема");
        settingsBar = new HBox(8, new Region(), themeLabel, themeSelector, equalizerButton);
        HBox.setHgrow(settingsBar.getChildren().get(0), Priority.ALWAYS);
        settingsBar.setAlignment(Pos.CENTER_RIGHT);
        centerPane = new VBox(12, settingsBar, mediaContainer, progressBox, controls);

        // --- ПРАВА ПАНЕЛЬ: ІСТОРІЯ ---
        Label histHeader = createSectionHeader("Історія");
        Button clearHistBtn = new Button("Очистити");
        styleSecondaryButton(clearHistBtn);
        clearHistBtn.setOnAction(e -> {
            historyStorage.clear();
            refreshHistory();
        });
        HBox histTop = new HBox(8, histHeader, new Region(), clearHistBtn);
        HBox.setHgrow(histTop.getChildren().get(1), Priority.ALWAYS);
        histTop.setAlignment(Pos.CENTER_LEFT);

        historyListView.setStyle("-fx-control-inner-background: #20232b; -fx-background-color: #20232b; -fx-border-color: #2c313c; -fx-border-radius: 6;");
        historyListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                playHistorySelected();
            }
        });
        historyListView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                playHistorySelected();
            }
        });
        VBox.setVgrow(historyListView, Priority.ALWAYS);

        VBox rightPane = new VBox(8, histTop, historyListView);
        rightPane.setPrefWidth(250);
        rightPane.setPadding(new Insets(0, 0, 0, 12));

        setLeft(libraryTabs);
        setCenter(centerPane);
        setRight(rightPane);

        addEventFilter(KeyEvent.KEY_PRESSED, this::handleArrowSeek);
        applyTheme();
        refreshHistory();
        refreshAlbumList(null);
        runAutoScan();
    }

    private Label createSectionHeader(String text) {
        Label label = new Label(text);
        label.setFont(Font.font("System", FontWeight.BOLD, 15));
        label.setStyle("-fx-text-fill: #f0f2f5;");
        return label;
    }

    private void styleSecondaryButton(Button btn) {
        String background = darkTheme ? "#2a2e38" : "#e4e8ef";
        String foreground = darkTheme ? "#e6e9ef" : "#20232b";
        btn.setStyle("-fx-background-color: " + background + "; -fx-text-fill: " + foreground
                + "; -fx-padding: 7 12; -fx-background-radius: 8; -fx-cursor: hand;");
    }

    private void applyTheme() {
        String background = darkTheme ? "#181a20" : "#f3f5f8";
        String surface = darkTheme ? "#20232b" : "#ffffff";
        String border = darkTheme ? "#2c313c" : "#d6dbe4";
        String primaryText = darkTheme ? "#f0f2f5" : "#20232b";
        String secondaryText = darkTheme ? "#9aa3b2" : "#606b7a";
        String controlBackground = darkTheme ? "#2a2e38" : "#e4e8ef";
        setStyle("-fx-background-color: " + background + ";");
        applyThemeToNode(this, surface, border, primaryText, secondaryText, controlBackground);
        applyLibraryTabsTheme(surface, controlBackground, primaryText, border);
    }

    private void applyLibraryTabsTheme(String surface, String controlBackground,
                                       String primaryText, String border) {
        libraryTabs.applyCss();
        styleLookupNodes(".tab-header-area", "-fx-background-color: " + surface + ";");
        styleLookupNodes(".tab-header-background", "-fx-background-color: " + surface + ";");
        styleLookupNodes(".tab-content-area", "-fx-background-color: " + surface + ";"
                + " -fx-border-color: " + border + ";");
        for (Node tab : libraryTabs.lookupAll(".tab")) {
            String tabBackground = tab.getStyleClass().contains("selected") ? controlBackground : surface;
            tab.setStyle("-fx-background-color: " + tabBackground + ";"
                    + " -fx-border-color: " + border + ";");
        }
        styleLookupNodes(".tab-label", "-fx-text-fill: " + primaryText + ";");
    }

    private void styleLookupNodes(String selector, String style) {
        for (Node node : libraryTabs.lookupAll(selector)) {
            node.setStyle(style);
        }
    }

    private void applyThemeToNode(Node node, String surface, String border,
                                  String primaryText, String secondaryText, String controlBackground) {
        if (node instanceof TabPane) {
            node.setStyle("-fx-background-color: " + surface + ";");
            for (Tab tab : ((TabPane) node).getTabs()) {
                if (tab.getContent() != null) {
                    applyThemeToNode(tab.getContent(), surface, border, primaryText,
                            secondaryText, controlBackground);
                }
            }
        } else if (node == mediaContainer || node.getStyleClass().contains("surface")) {
            node.setStyle("-fx-background-color: " + surface
                    + "; -fx-background-radius: 10; -fx-border-color: " + border
                    + "; -fx-border-radius: 10;");
        } else if (node instanceof ListView<?>) {
            node.setStyle("-fx-control-inner-background: " + surface + "; -fx-background-color: "
                    + surface + "; -fx-border-color: " + border + "; -fx-border-radius: 6;");
        } else if (node instanceof Label) {
            if (node.getStyleClass().contains("accent-icon")) {
                node.setStyle("-fx-font-size: 64px; -fx-text-fill: #4f8cff;");
            } else {
                String color = node == subtitleLabel || node == currentTimeLabel || node == totalTimeLabel
                        ? secondaryText : primaryText;
                String fontSize = node == subtitleLabel ? " -fx-font-size: 13px;" : "";
                node.setStyle("-fx-text-fill: " + color + ";" + fontSize);
            }
        } else if (node instanceof Button) {
            Button button = (Button) node;
            if (button == playPauseBtn) {
                button.setStyle("-fx-background-color: #4f8cff; -fx-text-fill: white; -fx-font-weight: bold;"
                        + " -fx-padding: 8 18; -fx-background-radius: 8; -fx-cursor: hand;");
            } else {
                String background = darkTheme ? "#2a2e38" : "#e4e8ef";
                String foreground = darkTheme ? "#e6e9ef" : "#20232b";
                button.setStyle("-fx-background-color: " + background + "; -fx-text-fill: " + foreground
                        + "; -fx-padding: 7 12; -fx-background-radius: 8; -fx-cursor: hand;");
            }
        } else if (node instanceof TextField || node instanceof ComboBox<?> || node instanceof CheckBox) {
            String promptStyle = node instanceof TextField
                    ? " -fx-prompt-text-fill: " + secondaryText + ";" : "";
            node.setStyle("-fx-control-inner-background: " + surface + "; -fx-background-color: "
                    + controlBackground + "; -fx-text-fill: " + primaryText + ";" + promptStyle);
        }

        if (node instanceof Parent && !(node instanceof Control)) {
            for (Node child : ((Parent) node).getChildrenUnmodifiable()) {
                applyThemeToNode(child, surface, border, primaryText, secondaryText, controlBackground);
            }
        }
    }

    private void showEqualizer() {
        if (currentPlayer == null) return;

        AudioEqualizer equalizer = currentPlayer.getAudioEqualizer();
        equalizer.setEnabled(true);
        List<Slider> bandSliders = new ArrayList<>();
        List<EqualizerBand> bands = new ArrayList<>(equalizer.getBands());
        HBox bandsBox = new HBox(8);
        bandsBox.setAlignment(Pos.CENTER);

        for (EqualizerBand band : bands) {
            Label gainLabel = new Label(String.format("%.0f dB", band.getGain()));
            Slider slider = new Slider(EqualizerBand.MIN_GAIN, EqualizerBand.MAX_GAIN, band.getGain());
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(150);
            slider.setShowTickMarks(true);
            slider.setMajorTickUnit(6);
            slider.valueProperty().addListener((obs, oldValue, newValue) -> {
                band.setGain(newValue.doubleValue());
                equalizerGains.put(band.getCenterFrequency(), newValue.doubleValue());
                gainLabel.setText(String.format("%.0f dB", newValue.doubleValue()));
            });

            double frequency = band.getCenterFrequency();
            String frequencyLabel = frequency >= 1000
                    ? String.format("%.1f kHz", frequency / 1000)
                    : String.format("%.0f Hz", frequency);
            VBox bandBox = new VBox(6, gainLabel, slider, new Label(frequencyLabel));
            bandBox.setAlignment(Pos.CENTER);
            bandSliders.add(slider);
            bandsBox.getChildren().add(bandBox);
        }

        Button resetButton = new Button("Скинути");
        ComboBox<String> presets = new ComboBox<>();
        presets.getItems().addAll("Поточні", "Рівний", "Баси", "Вокал", "Високі частоти");
        presets.setValue("Поточні");
        presets.setOnAction(e -> {
            String preset = presets.getValue();
            if ("Поточні".equals(preset)) return;
            for (int i = 0; i < bands.size(); i++) {
                bandSliders.get(i).setValue(getPresetGain(preset, bands.get(i).getCenterFrequency()));
            }
        });
        Label helpText = new Label("Повзунки змінюють рівень частот у dB: зліва баси, справа високі. "
                + "0 dB — без змін. Оберіть готовий пресет або налаштуйте вручну.");
        helpText.setWrapText(true);
        helpText.setMaxWidth(560);
        resetButton.setOnAction(e -> {
            presets.setValue("Рівний");
            bandSliders.forEach(slider -> slider.setValue(0));
        });
        VBox content = new VBox(12, helpText, presets, bandsBox, resetButton);
        content.setAlignment(Pos.CENTER);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Еквалайзер");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(Math.max(480, equalizer.getBands().size() * 58));
        String dialogBackground = darkTheme ? "#20232b" : "#ffffff";
        dialog.getDialogPane().setStyle("-fx-background-color: " + dialogBackground + ";");
        applyThemeToNode(dialog.getDialogPane(), dialogBackground,
                darkTheme ? "#2c313c" : "#d6dbe4",
                darkTheme ? "#f0f2f5" : "#20232b",
                darkTheme ? "#9aa3b2" : "#606b7a",
                darkTheme ? "#2a2e38" : "#e4e8ef");
        dialog.showAndWait();
    }

    private double getPresetGain(String preset, double frequency) {
        switch (preset) {
            case "Баси":
                if (frequency <= 125) return 6;
                if (frequency <= 500) return 3;
                return 0;
            case "Вокал":
                if (frequency < 250) return -2;
                if (frequency <= 2000) return 4;
                if (frequency <= 4000) return 2;
                return 0;
            case "Високі частоти":
                if (frequency < 500) return -2;
                if (frequency >= 2000) return 5;
                return 0;
            case "Рівний":
            default:
                return 0;
        }
    }

    private void toggleVideoFullscreen() {
        if (videoFullscreen) {
            fullscreenStage.setFullScreen(false);
            restoreVideoLayout();
            return;
        }
        if (getScene() == null || !(getScene().getWindow() instanceof Stage)) return;

        Stage stage = (Stage) getScene().getWindow();
        if (fullscreenStage == null) {
            fullscreenStage = stage;
            stage.fullScreenProperty().addListener((obs, wasFullscreen, isFullscreen) -> {
                if (!isFullscreen && videoFullscreen) {
                    restoreVideoLayout();
                }
            });
        }

        normalLeftPane = getLeft();
        normalRightPane = getRight();
        normalPadding = getPadding();
        centerPane.getChildren().remove(settingsBar);
        centerPane.getChildren().remove(progressBox);
        centerPane.getChildren().remove(controls);
        fullscreenOverlay.getChildren().setAll(progressBox, controls, fullscreenButton);
        fullscreenOverlay.setVisible(true);
        fullscreenOverlay.setStyle("-fx-background-color: transparent;");
        progressBox.setStyle("-fx-background-color: transparent;");
        controls.setStyle("-fx-background-color: transparent;");
        controls.setPadding(new Insets(4));
        fullscreenOverlay.setAlignment(Pos.CENTER);
        mediaContainer.setStyle("-fx-background-color: transparent;"
                + " -fx-border-color: transparent;");
        fullscreenButton.setStyle("-fx-background-color: transparent;"
                + " -fx-text-fill: white; -fx-padding: 7 12;"
                + " -fx-cursor: hand;");
        fullscreenPane.setCenter(mediaContainer);
        fullscreenPane.setBottom(fullscreenOverlay);
        BorderPane.setAlignment(fullscreenOverlay, Pos.BOTTOM_CENTER);
        BorderPane.setMargin(fullscreenOverlay, new Insets(0, 16, 4, 16));
        setLeft(null);
        setRight(null);
        setPadding(Insets.EMPTY);
        setCenter(fullscreenPane);
        videoFullscreen = true;
        stage.setFullScreenExitHint("");
        fullscreenButton.setTooltip(new Tooltip("Вийти з повноекранного режиму"));
        fullscreenButton.setText("Вийти з повного екрана");
        stage.setFullScreen(true);
    }

    private void restoreVideoLayout() {
        if (!videoFullscreen) return;

        fullscreenOverlay.getChildren().clear();
        fullscreenOverlay.setVisible(false);
        fullscreenPane.setCenter(null);
        fullscreenPane.setBottom(null);
        if (!mediaContainer.getChildren().contains(fullscreenButton)) {
            mediaContainer.getChildren().add(fullscreenButton);
        }
        centerPane.getChildren().setAll(settingsBar, mediaContainer, progressBox, controls);
        setLeft(normalLeftPane);
        setRight(normalRightPane);
        setCenter(centerPane);
        setPadding(normalPadding);
        applyTheme();
        videoFullscreen = false;
        fullscreenButton.setTooltip(new Tooltip("Відкрити відео на весь екран"));
        fullscreenButton.setText("На весь екран");
    }

    private void runAutoScan() {
        List<MediaTrack> found = scanner.scanDeviceDefaultFolders();
        allTracks.setAll(found);
        applyFilter();
        refreshAlbumTracks();
        if (currentPlayer == null) {
            subtitleLabel.setText("Знайдено файлів на пристрої: " + found.size());
        }
    }

    private void chooseFolderAndScan() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Оберіть теку з аудіо/відео");
        File dir = chooser.showDialog(getScene().getWindow());
        if (dir != null) {
            List<MediaTrack> extra = scanner.scanFolders(List.of(dir.toPath()));
            for (MediaTrack t : extra) {
                boolean exists = allTracks.stream().anyMatch(x -> x.getPath().equals(t.getPath()));
                if (!exists) allTracks.add(t);
            }
            applyFilter();
            refreshAlbumTracks();
        }
    }

    private void createAlbum() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Новий альбом");
        dialog.setHeaderText("Створити альбом із вибраних треків");
        dialog.setContentText("Назва альбому:");
        dialog.showAndWait().ifPresent(name -> {
            List<Path> selectedPaths = trackListView.getSelectionModel().getSelectedItems().stream()
                    .map(MediaTrack::getPath)
                    .collect(Collectors.toList());
            try {
                albumStorage.createAlbum(name, selectedPaths);
                refreshAlbumList(name.trim());
            } catch (IllegalArgumentException | IOException ex) {
                showAlbumError(ex.getMessage());
            }
        });
    }

    private void addSelectedTracksToAlbum() {
        String album = albumListView.getSelectionModel().getSelectedItem();
        List<Path> selectedPaths = trackListView.getSelectionModel().getSelectedItems().stream()
                .map(MediaTrack::getPath)
                .collect(Collectors.toList());
        if (album == null) {
            showAlbumError("Спочатку виберіть альбом.");
            return;
        }
        if (selectedPaths.isEmpty()) {
            showAlbumError("Перейдіть на вкладку «Треки» та виберіть одну або кілька пісень.");
            return;
        }
        try {
            albumStorage.addTracks(album, selectedPaths);
            refreshAlbumTracks();
        } catch (IllegalArgumentException | IOException ex) {
            showAlbumError(ex.getMessage());
        }
    }

    private void removeSelectedTracksFromAlbum() {
        String album = albumListView.getSelectionModel().getSelectedItem();
        List<Path> selectedPaths = albumTracksView.getSelectionModel().getSelectedItems().stream()
                .map(MediaTrack::getPath)
                .collect(Collectors.toList());
        if (album == null || selectedPaths.isEmpty()) {
            showAlbumError("Виберіть пісні, які потрібно прибрати з альбому.");
            return;
        }
        try {
            albumStorage.removeTracks(album, selectedPaths);
            refreshAlbumTracks();
        } catch (IllegalArgumentException | IOException ex) {
            showAlbumError(ex.getMessage());
        }
    }

    private void refreshAlbumList(String albumToSelect) {
        String selected = albumToSelect != null
                ? albumToSelect : albumListView.getSelectionModel().getSelectedItem();
        albumNames.setAll(albumStorage.getAlbumNames());
        if (selected != null && albumNames.contains(selected)) {
            albumListView.getSelectionModel().select(selected);
        } else if (!albumNames.isEmpty()) {
            albumListView.getSelectionModel().selectFirst();
        } else {
            albumTracks.clear();
        }
        refreshAlbumTracks();
    }

    private void refreshAlbumTracks() {
        String album = albumListView.getSelectionModel().getSelectedItem();
        if (album == null) {
            albumTracks.clear();
            return;
        }
        Set<Path> paths = albumStorage.getTrackPaths(album);
        albumTracks.setAll(allTracks.stream()
                .filter(track -> paths.contains(track.getPath().toAbsolutePath().normalize()))
                .sorted((first, second) -> String.CASE_INSENSITIVE_ORDER.compare(
                        first.getTitle(), second.getTitle()))
                .collect(Collectors.toList()));
    }

    private void playAlbumTrack() {
        MediaTrack track = albumTracksView.getSelectionModel().getSelectedItem();
        if (track != null) playTrack(track);
    }

    private void showAlbumError(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING, message, ButtonType.OK);
        alert.setHeaderText("Альбоми");
        alert.show();
    }

    private void applyFilter() {
        String selected = categoryFilter.getValue();
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();

        visibleTracks.setAll(allTracks.stream()
                .filter(t -> includeVideosCheckBox.isSelected() || !t.isVideo())
                .filter(t -> selected == null || "Усі".equals(selected) || t.getCategory().equalsIgnoreCase(selected))
                .filter(t -> query.isEmpty() || t.getTitle().toLowerCase().contains(query))
                .collect(Collectors.toList()));
    }

    private void playSelected() {
        MediaTrack track = trackListView.getSelectionModel().getSelectedItem();
        if (track == null && !visibleTracks.isEmpty()) {
            track = visibleTracks.get(0);
            trackListView.getSelectionModel().select(0);
        }
        if (track == null) return;

        playTrack(track);
    }

    private void playHistorySelected() {
        HistoryStorage.HistoryEntry entry = historyListView.getSelectionModel().getSelectedItem();
        if (entry == null) return;

        MediaTrack track;
        Path path = entry.getPath();
        if (path == null) {
            track = allTracks.stream()
                    .filter(candidate -> candidate.getTitle().equalsIgnoreCase(entry.getTitle()))
                    .findFirst()
                    .orElse(null);
            if (track == null) {
                subtitleLabel.setText("Track is no longer available.");
                return;
            }
        } else {
            try {
                if (!Files.isRegularFile(path)) {
                    throw new IOException("Файл більше недоступний: " + path);
                }
                track = allTracks.stream()
                    .filter(candidate -> candidate.getPath().toAbsolutePath().normalize()
                            .equals(path.toAbsolutePath().normalize()))
                    .findFirst()
                    .orElse(null);
                if (track == null) {
                    String fileName = path.getFileName().toString();
                    int dot = fileName.lastIndexOf('.');
                    String format = dot >= 0 ? fileName.substring(dot + 1) : "";
                    String title = dot > 0 ? fileName.substring(0, dot) : fileName;
                    boolean video = "mp4".equalsIgnoreCase(format)
                            || "m4v".equalsIgnoreCase(format)
                            || "flv".equalsIgnoreCase(format);
                    track = new MediaTrack(title, "History", format, path, Files.size(path), video);
                }
            } catch (IOException ex) {
                titleLabel.setText(entry.getTitle());
                subtitleLabel.setText(ex.getMessage());
                return;
            }
        }
        trackListView.getSelectionModel().clearSelection();
        playTrack(track);
    }

    private void playTrack(MediaTrack track) {
        if (videoFullscreen && !track.isVideo()) {
            fullscreenStage.setFullScreen(false);
            restoreVideoLayout();
        }
        if (currentPlayer != null) {
            currentPlayer.stop();
            currentPlayer.dispose();
            currentPlayer = null;
        }
        equalizerButton.setDisable(true);

        try {
            Media media = new Media(track.getPath().toUri().toString());
            media.setOnError(() -> showPlaybackError(track,
                    media.getError() == null ? null : media.getError().getMessage()));
            MediaPlayer player = new MediaPlayer(media);
            currentPlayer = player;
            player.setOnError(() -> showPlaybackError(track,
                    player.getError() == null ? null : player.getError().getMessage()));
            AudioEqualizer equalizer = player.getAudioEqualizer();
            equalizer.setEnabled(true);
            for (EqualizerBand band : equalizer.getBands()) {
                band.setGain(equalizerGains.getOrDefault(band.getCenterFrequency(), 0.0));
            }
            equalizerButton.setDisable(equalizer.getBands().isEmpty());
            currentPlayer.setVolume(volumeSlider.getValue());
            mediaView.setMediaPlayer(currentPlayer);
            fullscreenButton.setVisible(track.isVideo());

            if (track.isVideo()) {
                audioPlaceholder.setVisible(false);
                mediaView.setVisible(true);
            } else {
                mediaView.setVisible(false);
                audioPlaceholder.setVisible(true);
            }

            final MediaTrack activeTrack = track;
            currentPlayer.setOnReady(() -> {
                Duration total = currentPlayer.getTotalDuration();
                totalTimeLabel.setText(formatDuration(total));
                progressSlider.setMin(0);
                progressSlider.setMax(total != null && total.toSeconds() > 0 ? total.toSeconds() : 1);
                progressSlider.setValue(0);
            });

            currentPlayer.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
                if (!isSeeking && newTime != null) {
                    currentTimeLabel.setText(formatDuration(newTime));
                    progressSlider.setValue(newTime.toSeconds());
                }
            });

            currentPlayer.setOnEndOfMedia(this::playNext);
            currentPlayer.play();

            titleLabel.setText(activeTrack.getTitle());
            subtitleLabel.setText(activeTrack.getCategory() + " • " + activeTrack.getFormat().toUpperCase() + " • " + activeTrack.getFormattedSize());
            playPauseBtn.setText("⏸ Пауза");

            historyStorage.appendPlayed(activeTrack.getTitle(), activeTrack.getPath());
            refreshHistory();
        } catch (Exception ex) {
            mediaView.setVisible(false);
            audioPlaceholder.setVisible(true);
            fullscreenButton.setVisible(false);
            titleLabel.setText("Не вдалося відтворити файл");
            subtitleLabel.setText(ex.getMessage());
            playPauseBtn.setText("▶ Грати");
        }
    }

    private void showPlaybackError(MediaTrack track, String detail) {
        if (videoFullscreen) {
            fullscreenStage.setFullScreen(false);
            restoreVideoLayout();
        }
        equalizerButton.setDisable(true);
        mediaView.setVisible(false);
        audioPlaceholder.setVisible(true);
        fullscreenButton.setVisible(false);
        titleLabel.setText(track.getTitle());
        String message = track.isVideo()
                ? "Не вдалося відкрити відео. Спробуйте MP4 (H.264/AAC)."
                : "Не вдалося відтворити файл.";
        subtitleLabel.setText(detail == null || detail.isBlank() ? message : message + " " + detail);
        playPauseBtn.setText("▶ Грати");
    }

    private void togglePlayPause() {
        if (currentPlayer == null) {
            playSelected();
            return;
        }
        MediaPlayer.Status status = currentPlayer.getStatus();
        if (status == MediaPlayer.Status.PLAYING) {
            currentPlayer.pause();
            playPauseBtn.setText("▶ Грати");
        } else {
            currentPlayer.play();
            playPauseBtn.setText("⏸ Пауза");
        }
    }

    private void stopPlayback() {
        if (currentPlayer != null) {
            currentPlayer.stop();
            currentTimeLabel.setText("00:00");
            progressSlider.setValue(0);
            playPauseBtn.setText("▶ Грати");
        }
    }

    private void seekToSlider() {
        if (currentPlayer != null && currentPlayer.getTotalDuration() != null
                && !currentPlayer.getTotalDuration().isUnknown()) {
            double sec = progressSlider.getValue();
            currentPlayer.seek(Duration.seconds(sec));
            currentTimeLabel.setText(formatDuration(Duration.seconds(sec)));
        }
    }

    private void handleArrowSeek(KeyEvent event) {
        if (currentPlayer == null || event.getTarget() instanceof TextInputControl
                || event.getTarget() instanceof ComboBoxBase<?>) {
            return;
        }
        if (event.getCode() == KeyCode.LEFT) {
            skipSeconds(-10);
            event.consume();
        } else if (event.getCode() == KeyCode.RIGHT) {
            skipSeconds(10);
            event.consume();
        }
    }

    private void skipSeconds(double delta) {
        if (currentPlayer == null || currentPlayer.getTotalDuration() == null
                || currentPlayer.getTotalDuration().isUnknown()) {
            return;
        }
        double target = currentPlayer.getCurrentTime().toSeconds() + delta;
        double max = currentPlayer.getTotalDuration().toSeconds();
        target = Math.max(0, Math.min(target, max));
        currentPlayer.seek(Duration.seconds(target));
        currentTimeLabel.setText(formatDuration(Duration.seconds(target)));
        progressSlider.setValue(target);
    }

    private void playNext() {
        if (visibleTracks.isEmpty()) return;
        int nextIdx = (trackListView.getSelectionModel().getSelectedIndex() + 1) % visibleTracks.size();
        trackListView.getSelectionModel().select(nextIdx);
        playSelected();
    }

    private void playPrev() {
        if (visibleTracks.isEmpty()) return;
        int idx = trackListView.getSelectionModel().getSelectedIndex();
        int prevIdx = (idx <= 0 ? visibleTracks.size() - 1 : idx - 1);
        trackListView.getSelectionModel().select(prevIdx);
        playSelected();
    }

    private String formatDuration(Duration d) {
        if (d == null || d.isUnknown() || d.isIndefinite()) return "00:00";
        int totalSec = (int) Math.floor(d.toSeconds());
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format("%02d:%02d", min, sec);
    }

    private void refreshHistory() {
        historyListView.getItems().setAll(historyStorage.readAll());
    }

}
