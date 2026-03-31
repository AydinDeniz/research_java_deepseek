// FeedbackApplication.java
@SpringBootApplication
public class FeedbackApplication {
    public static void main(String[] args) {
        SpringApplication.run(FeedbackApplication.class, args);
    }
}

// Feedback.java (Entity)
@Entity
public class Feedback {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @NotBlank
    private String name;
    
    @Email
    @NotBlank
    private String email;
    
    @NotBlank
    @Column(length = 1000)
    private String comment;
    
    private int sentimentScore;
    
    @CreationTimestamp
    private LocalDateTime createdAt;

    // Getters and setters
}

// FeedbackRepository.java
public interface FeedbackRepository extends JpaRepository<Feedback, Long> {
}

// SentimentAnalyzer.java
@Service
public class SentimentAnalyzer {
    private final StanfordCoreNLP pipeline;

    public SentimentAnalyzer() {
        Properties props = new Properties();
        props.setProperty("annotators", "tokenize, ssplit, parse, sentiment");
        this.pipeline = new StanfordCoreNLP(props);
    }

    public int analyzeSentiment(String text) {
        int mainSentiment = 0;
        int longest = 0;
        
        Annotation annotation = pipeline.process(text);
        for (CoreMap sentence : annotation.get(CoreAnnotations.SentencesAnnotation.class)) {
            Tree tree = sentence.get(SentimentCoreAnnotations.SentimentAnnotatedTree.class);
            int sentiment = RNNCoreAnnotations.getPredictedClass(tree);
            String partText = sentence.toString();
            
            if (partText.length() > longest) {
                mainSentiment = sentiment;
                longest = partText.length();
            }
        }
        return mainSentiment;
    }
}

// FeedbackController.java
@Controller
@RequiredArgsConstructor
public class FeedbackController {
    private final FeedbackRepository feedbackRepository;
    private final SentimentAnalyzer sentimentAnalyzer;

    @GetMapping("/")
    public String showForm(Model model) {
        model.addAttribute("feedback", new Feedback());
        return "form";
    }

    @PostMapping("/submit")
    public String submitFeedback(
        @Valid @ModelAttribute Feedback feedback,
        BindingResult result,
        Model model
    ) {
        if (result.hasErrors()) {
            return "form";
        }
        
        int sentiment = sentimentAnalyzer.analyzeSentiment(feedback.getComment());
        feedback.setSentimentScore(sentiment);
        feedbackRepository.save(feedback);
        
        return "redirect:/results";
    }

    @GetMapping("/results")
    public String showResults(Model model) {
        model.addAttribute("feedbacks", feedbackRepository.findAll());
        return "results";
    }
}