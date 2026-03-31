import javafx.application.Application;
import javafx.scene.*;
import javafx.scene.input.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.stage.*;
import javafx.scene.transform.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.geometry.*;
import java.io.*;

public class ModelViewer3D extends Application {
    private PerspectiveCamera camera;
    private Group root = new Group();
    private double mouseX, mouseY;
    private double rotateX = 0, rotateY = 0;
    private MeshView currentModel;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        BorderPane borderPane = new BorderPane();
        SubScene subScene = create3DScene();
        borderPane.setCenter(subScene);
        borderPane.setTop(createToolbar(primaryStage));

        primaryStage.setTitle("3D Model Viewer");
        primaryStage.setScene(new Scene(borderPane, 1280, 720));
        primaryStage.show();
    }

    private SubScene create3DScene() {
        SubScene subScene = new SubScene(root, 1280, 720, true, SceneAntialiasing.BALANCED);
        camera = new PerspectiveCamera(true);
        camera.setTranslateZ(-500);
        subScene.setCamera(camera);

        PointLight light = new PointLight(Color.WHITE);
        light.setTranslateZ(-100);
        root.getChildren().add(light);

        setupMouseControls(subScene);
        return subScene;
    }

    private void setupMouseControls(SubScene subScene) {
        subScene.setOnMousePressed(event -> {
            mouseX = event.getSceneX();
            mouseY = event.getSceneY();
        });

        subScene.setOnMouseDragged(event -> {
            if (event.isPrimaryButtonDown()) {
                rotateX += event.getSceneY() - mouseY;
                rotateY += event.getSceneX() - mouseX;
                updateModelRotation();
                mouseX = event.getSceneX();
                mouseY = event.getSceneY();
            }
        });

        subScene.setOnScroll(event -> {
            double delta = event.getDeltaY();
            camera.setTranslateZ(camera.getTranslateZ() + delta);
        });
    }

    private void updateModelRotation() {
        if (currentModel != null) {
            currentModel.getTransforms().clear();
            currentModel.getTransforms().addAll(
                new Rotate(rotateX, Rotate.X_AXIS),
                new Rotate(rotateY, Rotate.Y_AXIS)
            );
        }
    }

    private HBox createToolbar(Stage stage) {
        Button loadButton = new Button("Load Model");
        loadButton.setOnAction(e -> loadModel(stage));

        HBox toolbar = new HBox(10, loadButton);
        toolbar.setPadding(new Insets(10));
        toolbar.setAlignment(Pos.CENTER_LEFT);
        return toolbar;
    }

    private void loadModel(Stage stage) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("3D Models", "*.obj", "*.stl")
        );
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            try {
                MeshView model = OBJModelLoader.load(file.getAbsolutePath());
                model.setMaterial(new PhongMaterial(Color.SILVER));
                
                if (currentModel != null) root.getChildren().remove(currentModel);
                currentModel = model;
                root.getChildren().add(model);
                centerModel();
            } catch (IOException e) {
                showAlert("Error loading model: " + e.getMessage());
            }
        }
    }

    private void centerModel() {
        Bounds bounds = currentModel.getBoundsInLocal();
        currentModel.setTranslateX(-bounds.getWidth()/2);
        currentModel.setTranslateY(-bounds.getHeight()/2);
        currentModel.setTranslateZ(-bounds.getDepth()/2);
    }

    private void showAlert(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setContentText(message);
        alert.showAndWait();
    }
}

class OBJModelLoader {
    public static MeshView load(String path) throws IOException {
        TriangleMesh mesh = new TriangleMesh();
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length == 0) continue;
                
                switch (parts[0]) {
                    case "v":
                        mesh.getPoints().addAll(
                            Float.parseFloat(parts[1]),
                            Float.parseFloat(parts[2]),
                            Float.parseFloat(parts[3])
                        );
                        break;
                    case "f":
                        for (int i = 1; i < parts.length; i++) {
                            String[] indices = parts[i].split("/");
                            mesh.getFaces().addAll(
                                Integer.parseInt(indices[0]) - 1
                            );
                        }
                        break;
                }
            }
        }
        return new MeshView(mesh);
    }
}