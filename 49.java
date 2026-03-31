// Core News Aggregator
public class NewsAggregator {
    private final NewsFetcher fetcher;
    private final PreferenceAnalyzer analyzer;
    private final PersonalizationEngine engine;
    private final NotificationService notifier;

    public NewsAggregator() {
        this.fetcher = new MultiSourceFetcher();
        this.analyzer = new MLPreferenceAnalyzer();
        this.engine = new FeedRanker();
        this.notifier = new AlertManager();
    }

    public void runDailyUpdate(User user) {
        List<Article> rawArticles = fetcher.fetchLatest();
        UserProfile profile = analyzer.analyze(user);
        List<Article> personalized = engine.rankArticles(rawArticles, profile);
        user.setFeed(personalized);
        notifier.checkForAlerts(user);
    }
}

// News Collection (Multiple Sources)
public class MultiSourceFetcher {
    private final List<NewsSource> sources = Arrays.asList(
        new NewsApiSource(),
        new RedditSource(),
        new RssSource()
    );

    public List<Article> fetchLatest() {
        return sources.parallelStream()
            .map(NewsSource::fetchArticles)
            .flatMap(List::stream)
            .collect(Collectors.toList());
    }
}

// Machine Learning Preference Analysis (Deeplearning4j)
public class MLPreferenceAnalyzer {
    private final ComputationGraph model;
    private final TextVectorizer vectorizer;

    public UserProfile analyze(User user) {
        List<Article> history = user.getReadingHistory();
        INDArray features = vectorizer.vectorize(history);
        INDArray predictions = model.output(features)[0];
        return new UserProfile(predictions);
    }
}

// Personalization Engine
public class FeedRanker {
    public List<Article> rankArticles(List<Article> articles, UserProfile profile) {
        return articles.stream()
            .filter(article -> !isFiltered(article, profile))
            .sorted(Comparator.comparingDouble(
                article -> calculateRelevanceScore(article, profile))
            )
            .limit(100)
            .collect(Collectors.toList());
    }

    private double calculateRelevanceScore(Article article, UserProfile profile) {
        return profile.getTopicWeights().entrySet().stream()
            .mapToDouble(e -> article.getTopicScore(e.getKey()) * e.getValue())
            .sum();
    }
}

// Notification System
public class AlertManager {
    public void checkForAlerts(User user) {
        user.getFeed().forEach(article -> {
            if (matchesAlertCriteria(article, user.getAlerts())) {
                sendNotification(user, article);
            }
        });
    }

    private boolean matchesAlertCriteria(Article article, List<Alert> alerts) {
        return alerts.stream().anyMatch(alert ->
            article.containsKeyword(alert.getKeyword()) &&
            article.getPublishedAt().isAfter(alert.getLastChecked())
        );
    }
}

// Content Filtering System
public class ContentFilter {
    private final Set<String> blockedTerms;
    private final Set<String> sensitiveTopics;

    public boolean isAllowed(Article article, UserPreferences prefs) {
        return !containsBlockedTerms(article) &&
               !matchesSensitiveTopics(article, prefs);
    }

    private boolean containsBlockedTerms(Article content) {
        return blockedTerms.stream()
            .anyMatch(term -> content.containsIgnoreCase(term));
    }
}

// User Preference Management
public class UserProfile {
    private Map<String, Double> topicWeights;
    private LocalDateTime lastUpdated;
    private List<String> blockedSources;

    public void updateWeights(ArticleInteraction interaction) {
        interaction.getTopics().forEach(topic ->
            topicWeights.merge(topic, interaction.getWeight(), Double::sum)
        );
        normalizeWeights();
    }
}
public class ArticleProcessor {
    public Article processRawArticle(RawArticle raw) {
        return new Article(
            cleanText(raw.getContent()),
            detectLanguage(raw),
            extractEntities(raw),
            categorizeArticle(raw)
        );
    }

    private List<String> extractEntities(Article article) {
        return NLPUtil.extractNamedEntities(article.getContent());
    }
}
public class ModelTrainer {
    public void trainModel(List<UserHistory> histories) {
        DataSet trainingData = prepareTrainingData(histories);
        model.fit(trainingData);
        saveModel();
    }

    private DataSet prepareTrainingData(List<UserHistory> histories) {
        return histories.stream()
            .map(this::convertToDataSet)
            .reduce(DataSet::merge)
            .orElseThrow();
    }
}
public class RealtimeUpdater {
    public void updateProfileOnInteraction(User user, ArticleInteraction interaction) {
        user.getProfile().updateWeights(interaction);
        model.onlineUpdate(user, interaction);
    }
}
public class NewsDashboard extends Application {
    private final ObservableList<Article> feedItems = FXCollections.observableArrayList();
    
    public void start(Stage stage) {
        TableView<Article> table = new TableView<>();
        TableColumn<Article, String> titleCol = new TableColumn<>("Title");
        titleCol.setCellValueFactory(new PropertyValueFactory<>("title"));
        
        table.setItems(feedItems);
        stage.setScene(new Scene(table));
        stage.show();
    }

    public void updateFeed(List<Article> articles) {
        Platform.runLater(() -> feedItems.setAll(articles));
    }
}
public class NewsApiSource implements NewsSource {
    public List<Article> fetchArticles() {
        return webClient.get()
            .uri("https://newsapi.org/v2/top-headlines?country=us")
            .header("X-Api-Key", API_KEY)
            .retrieve()
            .bodyToMono(NewsApiResponse.class)
            .block()
            .getArticles();
    }
}
public class PreferenceModel {
    private Map<String, Double> topicPreferences; // e.g., "politics": 0.85
    private Map<String, Double> sourceTrustScores;
    private Map<String, Double> authorPreferences;
    private Map<String, Double> sentimentWeights;
    private double noveltyFactor; // 0-1 for new vs familiar content
}
public class ArticleCache {
    private final LoadingCache<String, List<Article>> cache;

    public ArticleCache() {
        cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(1, TimeUnit.HOURS)
            .build(this::loadFreshArticles);
    }
}
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    protected void configure(HttpSecurity http) throws Exception {
        http
            .authorizeRequests()
            .antMatchers("/api/**").authenticated()
            .and()
            .oauth2ResourceServer()
            .jwt()
            .decoder(jwtDecoder());
    }
}