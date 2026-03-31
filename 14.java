import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;

public class TradingSimulator {
    static class MarketData {
        LocalDate date;
        double open, high, low, close, volume;
        
        public MarketData(String[] parts) {
            this.date = LocalDate.parse(parts[0]);
            this.open = Double.parseDouble(parts[1]);
            this.high = Double.parseDouble(parts[2]);
            this.low = Double.parseDouble(parts[3]);
            this.close = Double.parseDouble(parts[4]);
            this.volume = Double.parseDouble(parts[5]);
        }
    }

    static class Trade {
        LocalDate entryDate, exitDate;
        double entryPrice, exitPrice;
        int quantity;
    }

    public static void main(String[] args) throws IOException {
        List<MarketData> data = loadData(Paths.get(args[0]));
        List<Trade> trades = simulateStrategy(data);
        generateReport(data, trades, args[1]);
    }

    private static List<MarketData> loadData(Path path) throws IOException {
        return Files.lines(path)
            .skip(1)
            .map(line -> new MarketData(line.split(",")))
            .collect(Collectors.toList());
    }

    private static List<Trade> simulateStrategy(List<MarketData> data) {
        List<Trade> trades = new ArrayList<>();
        Trade currentTrade = null;
        double sma20 = 0, sma50 = 0;

        for (int i = 50; i < data.size(); i++) {
            sma20 = data.subList(i-20, i).stream().mapToDouble(d -> d.close).average().orElse(0);
            sma50 = data.subList(i-50, i).stream().mapToDouble(d -> d.close).average().orElse(0);

            if (currentTrade == null && sma20 > sma50) {
                currentTrade = new Trade();
                currentTrade.entryDate = data.get(i).date;
                currentTrade.entryPrice = data.get(i).close;
                currentTrade.quantity = 100;
            } else if (currentTrade != null && sma20 < sma50) {
                currentTrade.exitDate = data.get(i).date;
                currentTrade.exitPrice = data.get(i).close;
                trades.add(currentTrade);
                currentTrade = null;
            }
        }
        return trades;
    }

    private static void generateReport(List<MarketData> data, List<Trade> trades, String output) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(output))) {
            writer.write("<html><head><script src='https://cdn.jsdelivr.net/npm/chart.js'></script></head><body>");
            
            // Price chart
            writer.write("<canvas id='priceChart' width='800' height='400'></canvas>");
            writer.write("<script>const priceChart = new Chart(document.getElementById('priceChart'), {type: 'line', data: {labels: ["
                + data.stream().map(d -> "'" + d.date + "'").collect(Collectors.joining(",")) + "], datasets: [{label: 'Close Price', data: ["
                + data.stream().map(d -> String.valueOf(d.close)).collect(Collectors.joining(",")) + "]}]}});</script>");

            // Performance stats
            writer.write("<h2>Performance Summary</h2><ul>");
            writer.write("<li>Total Trades: " + trades.size() + "</li>");
            writer.write("<li>Profit: $" + String.format("%.2f", trades.stream().mapToDouble(t -> (t.exitPrice - t.entryPrice) * t.quantity).sum()) + "</li>");
            writer.write("<li>Win Rate: " + String.format("%.2f", trades.stream().filter(t -> t.exitPrice > t.entryPrice).count() * 100.0 / trades.size()) + "%</li>");
            writer.write("</ul></body></html>");
        }
    }
}