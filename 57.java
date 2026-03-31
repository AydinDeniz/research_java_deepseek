// Core System Architecture
@SpringBootApplication
@EnableCaching
@EnableScheduling
public class PortfolioManager {
    public static void main(String[] args) {
        SpringApplication.run(PortfolioManager.class, args);
    }
}

// Portfolio Optimization Engine
@Service
public class PortfolioOptimizer {
    private final MarketDataService marketData;
    private final RiskCalculator riskCalculator;
    
    @Autowired
    public PortfolioOptimizer(MarketDataService marketData, RiskCalculator riskCalculator) {
        this.marketData = marketData;
        this.riskCalculator = riskCalculator;
    }

    public OptimizedPortfolio optimize(Portfolio portfolio, OptimizationStrategy strategy) {
        List<Asset> universe = marketData.getAvailableAssets();
        Map<Asset, Double> currentAllocation = portfolio.getAssetWeights();
        
        return switch (strategy.getType()) {
            case MEAN_VARIANCE -> meanVarianceOptimization(universe, strategy);
            case BLACK_LITTERMAN -> blackLittermanOptimization(universe, strategy);
            case RISK_PARITY -> riskParityOptimization(universe, strategy);
            default -> throw new IllegalArgumentException("Unsupported strategy");
        };
    }

    private OptimizedPortfolio meanVarianceOptimization(List<Asset> assets, OptimizationStrategy strategy) {
        Matrix expectedReturns = calculateExpectedReturns(assets);
        Matrix covarianceMatrix = riskCalculator.calculateCovarianceMatrix(assets);
        
        QuadraticOptimizer optimizer = new QuadraticOptimizer.Builder()
            .withReturns(expectedReturns)
            .withCovariance(covarianceMatrix)
            .withConstraints(strategy.getConstraints())
            .build();
            
        return optimizer.optimize();
    }
    
    // Other optimization methods implemented similarly
}

// Real-Time Data Integration
@Service
public class MarketDataService {
    private final WebClient webClient;
    private final RedisTemplate<String, AssetData> redisTemplate;
    
    @Scheduled(fixedRate = 60_000)
    public void refreshMarketData() {
        List<Asset> assets = assetRepository.findAll();
        assets.parallelStream().forEach(this::updateAssetData);
    }
    
    private void updateAssetData(Asset asset) {
        AssetData data = webClient.get()
            .uri("/quotes/{symbol}", asset.getSymbol())
            .retrieve()
            .bodyToMono(AssetData.class)
            .block();
            
        redisTemplate.opsForValue().set(asset.getSymbol(), data, 65, TimeUnit.SECONDS);
    }
}

// Risk Management Module
@Service
public class RiskCalculator {
    private final ValueAtRiskCalculator varCalculator;
    private final ScenarioAnalyzer scenarioAnalyzer;
    
    public RiskReport calculateRisk(Portfolio portfolio) {
        RiskReport report = new RiskReport();
        report.setVar95(varCalculator.calculateHistoricalVar(portfolio, 0.95));
        report.setStressScenarios(scenarioAnalyzer.runScenarios(portfolio));
        report.setLiquidityRisk(calculateLiquidityRisk(portfolio));
        return report;
    }
    
    private double calculateLiquidityRisk(Portfolio portfolio) {
        return portfolio.getAssets().stream()
            .mapToDouble(a -> a.getLiquidityFactor() * a.getWeight())
            .sum();
    }
}

// Portfolio Model
@Entity
public class Portfolio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @OneToMany(cascade = CascadeType.ALL)
    private List<Position> positions;
    
    @Embedded
    private PerformanceMetrics performance;
    
    public Map<Asset, Double> getAssetWeights() {
        double total = getTotalValue();
        return positions.stream()
            .collect(Collectors.toMap(
                Position::getAsset, 
                p -> p.getCurrentValue() / total
            ));
    }
}

// Reporting Engine
@Service
public class ReportGenerator {
    public void generatePortfolioReport(Portfolio portfolio, ReportType type) {
        switch (type) {
            case PDF -> generatePdfReport(portfolio);
            case EXCEL -> generateExcelReport(portfolio);
            case HTML -> generateInteractiveReport(portfolio);
        }
    }
    
    private void generateExcelReport(Portfolio portfolio) {
        Workbook workbook = new XSSFWorkbook();
        // Add performance charts, allocation pie charts, risk metrics
    }
}

// Trading Execution Module
@Service
@Transactional
public class TradingService {
    @Autowired
    private BrokerageIntegration brokerage;
    
    public void rebalancePortfolio(Portfolio portfolio, OptimizedPortfolio target) {
        Map<Asset, Double> current = portfolio.getAssetWeights();
        Map<Asset, Double> targetWeights = target.getWeights();
        
        targetWeights.forEach((asset, targetWeight) -> {
            double currentWeight = current.getOrDefault(asset, 0.0);
            double delta = targetWeight - currentWeight;
            
            if (Math.abs(delta) > 0.001) { // Threshold for trading
                executeTrade(portfolio, asset, delta);
            }
        });
    }
    
    private void executeTrade(Portfolio portfolio, Asset asset, double delta) {
        Order order = createOrder(portfolio, asset, delta);
        brokerage.executeOrder(order);
        updatePortfolioPositions(portfolio, order);
    }
}

// API Layer
@RestController
@RequestMapping("/api/portfolios")
public class PortfolioController {
    @PostMapping("/{id}/optimize")
    public ResponseEntity<OptimizedPortfolio> optimizePortfolio(
        @PathVariable Long id, 
        @RequestBody OptimizationStrategy strategy
    ) {
        Portfolio portfolio = portfolioService.getPortfolio(id);
        return ResponseEntity.ok(optimizer.optimize(portfolio, strategy));
    }
    
    @GetMapping("/{id}/risk-report")
    public RiskReport getRiskReport(@PathVariable Long id) {
        return riskCalculator.calculateRisk(portfolioService.getPortfolio(id));
    }
}