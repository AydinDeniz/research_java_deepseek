import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class AdaptiveLMS {
    private final Map<String, Student> students = new ConcurrentHashMap<>();
    private final AIAnalyzer aiAnalyzer = new AIAnalyzer();
    private final ContentGenerator contentGenerator = new ContentGenerator();
    private final GamificationEngine gamification = new GamificationEngine();

    class Student {
        String id;
        double progress;
        double engagement;
        LearningStyle style;
        List<String> completedContent = new ArrayList<>();

        Student(String id) {
            this.id = id;
            this.style = LearningStyle.values()[new Random().nextInt(LearningStyle.values().length)];
        }
    }

    enum LearningStyle { VISUAL, AUDITORY, KINESTHETIC, READING_WRITING }

    class AIAnalyzer {
        void analyzeStudent(Student student) {
            double performance = student.progress * (1 + student.engagement);
            adjustLearningPath(student, performance);
        }

        void adjustLearningPath(Student s, double performance) {
            if(s.engagement < 0.5) {
                contentGenerator.generateRemedialContent(s);
            }
            contentGenerator.setContentIntensity(s, performance);
        }
    }

    class ContentGenerator {
        private final Map<LearningStyle, List<String>> contentBank = new EnumMap<>(LearningStyle.class);

        ContentGenerator() {
            Arrays.stream(LearningStyle.values()).forEach(style ->
                contentBank.put(style, List.of("Interactive Quiz", "Video Lecture", "Hands-on Lab", "Case Study")));
        }

        String generateContent(Student s) {
            String baseContent = contentBank.get(s.style).get(new Random().nextInt(3));
            return enhanceWithGamification(baseContent, s);
        }

        void generateRemedialContent(Student s) {
            s.completedContent.add("Remedial Module: " + contentBank.get(s.style).get(0));
        }

        void setContentIntensity(Student s, double intensity) {
            s.completedContent.add("Intensity-" + Math.round(intensity) + " Content");
        }

        String enhanceWithGamification(String base, Student s) {
            return gamification.addGameElements(base, s);
        }
    }

    class GamificationEngine {
        private final Map<String, Integer> points = new ConcurrentHashMap<>();
        private final Map<String, Set<String>> badges = new ConcurrentHashMap<>();

        String addGameElements(String content, Student s) {
            points.put(s.id, points.getOrDefault(s.id, 0) + 10);
            checkBadgeUnlocks(s);
            return content + " | Points: +10 | " + getUnlockedBadges(s.id);
        }

        void checkBadgeUnlock(Student s, String badge) {
            badges.computeIfAbsent(s.id, k -> new HashSet<>()).add(badge);
        }

        String getUnlockedBadges(String id) {
            return "Badges: " + String.join(", ", badges.getOrDefault(id, Set.of()));
        }

        void checkBadgeUnlocks(Student s) {
            if(s.completedContent.size() >= 5) checkBadgeUnlock(s, "Fast Learner");
            if(s.engagement > 0.8) checkBadgeUnlock(s, "Focused Scholar");
        }
    }

    public void deliverContent(String studentId) {
        Student s = students.computeIfAbsent(studentId, Student::new);
        s.progress += 0.1 * (1 + s.engagement);
        s.engagement = Math.min(1.0, s.engagement + 0.15);
        
        String content = contentGenerator.generateContent(s);
        s.completedContent.add(content);
        aiAnalyzer.analyzeStudent(s);
        
        System.out.println("Delivered to " + studentId + ": " + content);
    }

    public static void main(String[] args) {
        AdaptiveLMS lms = new AdaptiveLMS();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        
        scheduler.scheduleAtFixedRate(() -> {
            IntStream.range(1, 6).forEach(i -> {
                String studentId = "S" + i;
                lms.deliverContent(studentId);
            });
        }, 0, 5, TimeUnit.SECONDS);
    }
}