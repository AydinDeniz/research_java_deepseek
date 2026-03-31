import javafx.application.Application;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.scene.transform.*;
import javafx.scene.web.*;
import javafx.stage.*;
import javafx.animation.*;
import javafx.util.Duration;
import javafx.scene.input.*;
import javafx.scene.image.*;
import javafx.scene.media.*;
import java.util.*;

public class AREducationalSystem extends Application {
    private PerspectiveCamera camera = new PerspectiveCamera(true);
    private Group root3D = new Group();
    private double mouseX, mouseY;
    private final Rotate rotateX = new Rotate(0, Rotate.X_AXIS);
    private final Rotate rotateY = new Rotate(0, Rotate.Y_AXIS);
    private final Translate translateZ = new Translate(0, 0, -1000);
    
    @Override
    public void start(Stage primaryStage) {
        BorderPane mainPane = new BorderPane();
        Scene scene = new Scene(mainPane, 1280, 720, true);
        scene.setFill(Color.BLACK);
        
        StackPane arView = createARView();
        VBox controlPanel = createControlPanel();
        
        mainPane.setCenter(arView);
        mainPane.setRight(controlPanel);
        
        setupCameraControls(scene);
        loadDefaultContent();
        
        primaryStage.setTitle("Educational AR System");
        primaryStage.setScene(scene);
        primaryStage.show();
    }
    
    private StackPane createARView() {
        SubScene subScene = new SubScene(root3D, 1000, 720);
        subScene.setFill(Color.TRANSPARENT);
        subScene.setCamera(camera);
        
        Box testModel = new Box(200, 200, 200);
        testModel.setMaterial(new PhongMaterial(Color.BLUE));
        testModel.getTransforms().addAll(rotateX, rotateY, translateZ);
        root3D.getChildren().add(testModel);
        
        return new StackPane(subScene);
    }
    
    private VBox createControlPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(10));
        panel.setStyle("-fx-background-color: rgba(0,0,0,0.7);");
        
        ComboBox<String> subjectSelector = new ComboBox<>();
        subjectSelector.getItems().addAll("Human Anatomy", "Ancient Civilizations", "Molecular Biology");
        subjectSelector.setPromptText("Select Subject");
        
        WebView infoView = new WebView();
        infoView.setPrefSize(300, 600);
        
        Button quizButton = new Button("Start Quiz");
        Button mediaButton = new Button("Show Video");
        
        panel.getChildren().addAll(
            new Label("Educational Content:"), subjectSelector, 
            new Separator(), infoView, mediaButton, quizButton
        );
        
        subjectSelector.setOnAction(e -> updateContent(subjectSelector.getValue(), infoView));
        return panel;
    }
    
    private void setupCameraControls(Scene scene) {
        scene.setOnMousePressed(e -> {
            mouseX = e.getSceneX();
            mouseY = e.getSceneY();
        });
        
        scene.setOnMouseDragged(e -> {
            rotateY.setAngle(rotateY.getAngle() + (e.getSceneX() - mouseX));
            rotateX.setAngle(rotateX.getAngle() - (e.getSceneY() - mouseY));
            mouseX = e.getSceneX();
            mouseY = e.getSceneY();
        });
        
        scene.setOnScroll(e -> {
            double delta = e.getDeltaY();
            translateZ.setZ(translateZ.getZ() + delta);
        });
    }
    
    private void loadDefaultContent() {
        Sphere earth = new Sphere(150);
        earth.setMaterial(new PhongMaterial(Color.AQUA));
        earth.setTranslateZ(-500);
        root3D.getChildren().add(earth);
        
        AnimationTimer rotation = new AnimationTimer() {
            @Override
            public void handle(long now) {
                earth.rotateProperty().set(earth.getRotate() + 0.1);
            }
        };
        rotation.start();
    }
    
    private void updateContent(String subject, WebView infoView) {
        root3D.getChildren().clear();
        Map<String, String> content = new HashMap<>();
        
        switch(subject) {
            case "Human Anatomy":
                content.put("Heart", "https://en.wikipedia.org/wiki/Heart");
                createAnatomyModel();
                break;
            case "Ancient Civilizations":
                content.put("Pyramids", "https://en.wikipedia.org/wiki/Egyptian_pyramids");
                createPyramidModel();
                break;
            case "Molecular Biology":
                content.put("DNA", "https://en.wikipedia.org/wiki/DNA");
                createDNAModel();
                break;
        }
        
        infoView.getEngine().load(content.values().iterator().next());
    }
    
    private void createAnatomyModel() {
        Sphere heart = new Sphere(100);
        heart.setMaterial(new PhongMaterial(Color.RED));
        heart.setTranslateZ(-500);
        root3D.getChildren().add(heart);
    }
    
    private void createPyramidModel() {
        MeshView pyramid = createPyramid(150, 200);
        pyramid.setMaterial(new PhongMaterial(Color.GOLD));
        pyramid.setTranslateZ(-500);
        root3D.getChildren().add(pyramid);
    }
    
    private MeshView createPyramid(float width, float height) {
        TriangleMesh mesh = new TriangleMesh();
        mesh.getPoints().addAll(
            0, 0, 0,
            -width, -width, 0,
            width, -width, 0,
            width, width, 0,
            -width, width, 0,
            0, 0, height
        );
        mesh.getFaces().addAll(
            0,0, 1,0, 2,0,
            0,0, 2,0, 3,0,
            0,0, 3,0, 4,0,
            0,0, 4,0, 1,0,
            1,0, 2,0, 5,0,
            2,0, 3,0, 5,0,
            3,0, 4,0, 5,0,
            4,0, 1,0, 5,0
        );
        return new MeshView(mesh);
    }
    
    private void createDNAModel() {
        Cylinder strand1 = new Cylinder(10, 300);
        Cylinder strand2 = new Cylinder(10, 300);
        strand1.setTranslateZ(-500);
        strand2.setTranslateZ(-500);
        strand1.setTranslateX(-50);
        strand2.setTranslateX(50);
        root3D.getChildren().addAll(strand1, strand2);
    }
    
    public static void main(String[] args) {
        launch(args);
    }
}