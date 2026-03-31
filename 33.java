import org.opencv.core.*;
import org.opencv.videoio.VideoCapture;
import org.opencv.dnn.*;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.CascadeClassifier;

import java.util.*;
import java.util.concurrent.*;

public class FacialAccessSystem {
    private static final int FRAME_WIDTH = 640;
    private static final int FRAME_HEIGHT = 480;
    private static final double SIMILARITY_THRESHOLD = 0.7;
    private static final int MAX_RETRY = 3;
    
    private final Net faceEmbeddingModel;
    private final CascadeClassifier faceDetector;
    private final Map<String, Mat> authorizedEmbeddings = new ConcurrentHashMap<>();
    private final ExecutorService processingPool = Executors.newFixedThreadPool(4);
    
    public FacialAccessSystem() {
        System.loadLibrary(Core.NATIVE_LIBRARY_NAME);
        faceEmbeddingModel = Dnn.readNetFromTorch("nn4.small2.v1.t7");
        faceDetector = new CascadeClassifier("haarcascade_frontalface_alt.xml");
    }
    
    public void startMonitoring() {
        VideoCapture camera = new VideoCapture(0);
        camera.set(Videoio.CAP_PROP_FRAME_WIDTH, FRAME_WIDTH);
        camera.set(Videoio.CAP_PROP_FRAME_HEIGHT, FRAME_HEIGHT);
        
        Mat frame = new Mat();
        while (true) {
            if (camera.read(frame)) {
                processingPool.submit(() -> processFrame(frame.clone()));
            }
        }
    }
    
    private void processFrame(Mat frame) {
        MatOfRect faceDetections = new MatOfRect();
        faceDetector.detectMultiScale(frame, faceDetections);
        
        for (Rect rect : faceDetections.toArray()) {
            Mat face = preprocessFace(frame.submat(rect));
            Mat embedding = getFaceEmbedding(face);
            
            Optional<String> match = findBestMatch(embedding);
            if (match.isPresent()) {
                grantAccess(match.get());
                logAccess(match.get(), true);
            } else {
                logAccess("Unknown", false);
            }
        }
    }
    
    private Mat preprocessFace(Mat face) {
        Mat processed = new Mat();
        Imgproc.cvtColor(face, processed, Imgproc.COLOR_BGR2GRAY);
        Imgproc.resize(processed, processed, new Size(96, 96));
        Core.normalize(processed, processed, 0, 1, Core.NORM_MINMAX);
        return processed;
    }
    
    private Mat getFaceEmbedding(Mat face) {
        Mat blob = Dnn.blobFromImage(face, 1.0/255, new Size(96, 96), 
            new Scalar(0, 0, 0), false, false);
        faceEmbeddingModel.setInput(blob);
        return faceEmbeddingModel.forward();
    }
    
    private Optional<String> findBestMatch(Mat probeEmbedding) {
        return authorizedEmbeddings.entrySet().parallelStream()
            .map(entry -> new AbstractMap.SimpleEntry<>(
                entry.getKey(), 
                computeSimilarity(probeEmbedding, entry.getValue())
            ))
            .filter(entry -> entry.getValue() > SIMILARITY_THRESHOLD)
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey);
    }
    
    private double computeSimilarity(Mat emb1, Mat emb2) {
        return Core.norm(emb1, emb2, Core.NORM_L2);
    }
    
    private void grantAccess(String userId) {
        // Integrate with access control hardware
        System.out.println("Access granted for: " + userId);
        AccessController.unlockDoor(userId);
    }
    
    private void logAccess(String userId, boolean granted) {
        AccessLogger.logEvent(userId, granted ? "GRANTED" : "DENIED");
    }
    
    public void enrollUser(String userId, Mat... faceSamples) {
        Mat avgEmbedding = new Mat();
        Arrays.stream(faceSamples)
            .map(this::getFaceEmbedding)
            .reduce((m1, m2) -> {
                Core.add(m1, m2, avgEmbedding);
                return avgEmbedding;
            })
            .ifPresent(m -> {
                Core.divide(m, new Scalar(faceSamples.length), avgEmbedding);
                authorizedEmbeddings.put(userId, avgEmbedding);
            });
    }
    
    public static void main(String[] args) {
        FacialAccessSystem system = new FacialAccessSystem();
        
        // Load authorized users
        system.enrollUser("john", loadSampleImages("john"));
        system.enrollUser("sarah", loadSampleImages("sarah"));
        
        system.startMonitoring();
    }
}
public class FaceDetector {
    private final CascadeClassifier classifier;
    
    public List<Rect> detectFaces(Mat frame) {
        MatOfRect detections = new MatOfRect();
        classifier.detectMultiScale(frame, detections);
        return Arrays.asList(detections.toArray());
    }
}
public class FaceRecognizer {
    private final Net model;
    
    public Mat getEmbedding(Mat face) {
        Mat blob = Dnn.blobFromImage(face, 1.0/255, new Size(96, 96), 
            new Scalar(0, 0, 0), false, false);
        model.setInput(blob);
        return model.forward();
    }
}
public class AccessController {
    public static void unlockDoor(String userId) {
        // Integration with hardware
        GPIOController.unlock();
        logUnlockEvent(userId);
    }
}
public class FrameProcessor implements Runnable {
    private final Mat frame;
    private final FacialAccessSystem system;
    
    public void run() {
        system.processFrame(frame);
    }
}
public class BatchRecognizer {
    public Map<String, List<Mat>> processBatch(List<Mat> frames) {
        return frames.parallelStream()
            .collect(Collectors.groupingByConcurrent(
                frame -> system.identifyFace(frame)
            ));
    }
}
public class BatchRecognizer {
    public Map<String, List<Mat>> processBatch(List<Mat> frames) {
        return frames.parallelStream()
            .collect(Collectors.groupingByConcurrent(
                frame -> system.identifyFace(frame)
            ));
    }
}