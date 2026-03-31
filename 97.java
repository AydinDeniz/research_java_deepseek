import javafx.application.*;
import javafx.collections.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.media.*;
import javafx.stage.*;
import java.io.*;
import java.sql.*;
import java.util.*;
import javafx.util.Duration;

public class MediaPlayerApp extends Application {
    private MediaPlayer mediaPlayer;
    private ListView<String> playlistView = new ListView<>();
    private ObservableList<String> playlist = FXCollections.observableArrayList();
    private H2Database db = new H2Database();
    private Slider volumeSlider = new Slider(0, 100, 50);
    private Slider timeSlider = new Slider();
    private Label statusLabel = new Label("Ready");

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        db.initialize();
        playlist.addAll(db.loadPlaylist());
        
        BorderPane root = new BorderPane();
        root.setTop(createMenuBar(stage));
        root.setCenter(createMediaArea());
        root.setBottom(createControlBar());
        
        Scene scene = new Scene(root, 800, 600);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> db.savePreferences(volumeSlider.getValue(), scene.getWidth(), scene.getHeight()));
        stage.show();
        loadPreferences(scene);
    }

    private MenuBar createMenuBar(Stage stage) {
        MenuItem openItem = new MenuItem("Add Media");
        openItem.setOnAction(e -> {
            File file = new FileChooser().showOpenDialog(stage);
            if (file != null) {
                playlist.add(file.getAbsolutePath());
                db.saveToPlaylist(file.getAbsolutePath());
            }
        });
        return new MenuBar(new Menu("File", null, openItem));
    }

    private HBox createControlBar() {
        Button playBtn = new Button("▶");
        playBtn.setOnAction(e -> togglePlayback());
        
        timeSlider.setPrefWidth(400);
        timeSlider.valueProperty().addListener((obs, old, newVal) -> {
            if (timeSlider.isValueChanging()) {
                mediaPlayer.seek(Duration.seconds(newVal.doubleValue()));
            }
        });

        volumeSlider.valueProperty().addListener((obs, old, newVal) -> {
            if (mediaPlayer != null) mediaPlayer.setVolume(newVal.doubleValue()/100);
        });

        return new HBox(10, playBtn, timeSlider, new Label("Volume:"), volumeSlider, statusLabel);
    }

    private StackPane createMediaArea() {
        StackPane mediaPane = new StackPane();
        mediaPane.setPadding(new Insets(10));
        playlistView.setItems(playlist);
        playlistView.getSelectionModel().selectedItemProperty().addListener((obs, old, newFile) -> {
            if (newFile != null) playMedia(newFile);
        });
        mediaPane.getChildren().add(playlistView);
        return mediaPane;
    }

    private void playMedia(String path) {
        if (mediaPlayer != null) mediaPlayer.dispose();
        Media media = new Media(new File(path).toURI().toString());
        mediaPlayer = new MediaPlayer(media);
        mediaPlayer.currentTimeProperty().addListener((obs, old, newVal) -> 
            timeSlider.setValue(newVal.toSeconds()));
        mediaPlayer.setOnReady(() -> {
            timeSlider.setMax(media.getDuration().toSeconds());
            statusLabel.setText("Playing: " + new File(path).getName());
        });
        mediaPlayer.play();
    }

    private void togglePlayback() {
        if (mediaPlayer != null) {
            if (mediaPlayer.getStatus() == MediaPlayer.Status.PLAYING) {
                mediaPlayer.pause();
            } else {
                mediaPlayer.play();
            }
        }
    }

    private void loadPreferences(Scene scene) {
        double[] prefs = db.loadPreferences();
        if (prefs != null) {
            volumeSlider.setValue(prefs[0]);
            scene.getWindow().setWidth(prefs[1]);
            scene.getWindow().setHeight(prefs[2]);
        }
    }

    class H2Database {
        private Connection conn;

        void initialize() {
            try {
                conn = DriverManager.getConnection("jdbc:h2:~/mediaprefs;DB_CLOSE_DELAY=-1");
                conn.createStatement().execute("CREATE TABLE IF NOT EXISTS playlist (path VARCHAR(255))");
                conn.createStatement().execute("CREATE TABLE IF NOT EXISTS prefs (key VARCHAR(50), value DOUBLE)");
            } catch (SQLException e) { e.printStackTrace(); }
        }

        List<String> loadPlaylist() {
            List<String> paths = new ArrayList<>();
            try (ResultSet rs = conn.createStatement().executeQuery("SELECT path FROM playlist")) {
                while (rs.next()) paths.add(rs.getString(1));
            } catch (SQLException e) { e.printStackTrace(); }
            return paths;
        }

        void saveToPlaylist(String path) {
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO playlist VALUES (?)")) {
                ps.setString(1, path);
                ps.execute();
            } catch (SQLException e) { e.printStackTrace(); }
        }

        void savePreferences(double volume, double width, double height) {
            try {
                conn.createStatement().execute("DELETE FROM prefs");
                savePref("volume", volume);
                savePref("width", width);
                savePref("height", height);
            } catch (SQLException e) { e.printStackTrace(); }
        }

        double[] loadPreferences() {
            try (ResultSet rs = conn.createStatement().executeQuery(
                "SELECT key, value FROM prefs")) {
                double[] prefs = new double[3];
                while (rs.next()) {
                    String key = rs.getString(1);
                    double val = rs.getDouble(2);
                    if (key.equals("volume")) prefs[0] = val;
                    if (key.equals("width")) prefs[1] = val;
                    if (key.equals("height")) prefs[2] = val;
                }
                return prefs;
            } catch (SQLException e) { return null; }
        }

        private void savePref(String key, double value) throws SQLException {
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO prefs VALUES (?, ?)")) {
                ps.setString(1, key);
                ps.setDouble(2, value);
                ps.execute();
            }
        }
    }
}