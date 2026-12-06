package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.dto.CreateTransactionDto;
import dev.kerim.fettahoglu.financial_helper_cli.entity.*;
import dev.kerim.fettahoglu.financial_helper_cli.repo.PersonRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.ProductRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.StockRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.TransactionRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class TransactionManagementService {

    private final PersonRepository personRepository;
    private final ProductRepository productRepository;
    private final TransactionRepository transactionRepository;
    private final StockRepository stockRepository;

    /**
     * TRANSACTION tablosuna yeni bir kayıt ekler.
     * İşleyiş:
     * - Gönderilen {@code CreateTransactionDto tx} içindeki verilerle yeni bir {@code Transaction} oluşturulur.
     * - İlgili {@code Person} ve {@code Product} varlıkları veritabanından alınır ve Transaction ile ilişkilendirilir.
     * - Transaction veritabanına kaydedilir.
     * - Transaction kaydı oluşturulduktan sonra, aynı kişi ve ürün için {@code Stock} kaydı güncellenir; ilgili kayıt yoksa yeni bir {@code Stock} oluşturulur.
     * - {@code Stock} içindeki {@code totalCostTl}, {@code totalCostDollar}, {@code medianCostTl}, {@code medianCostDollar}
     *   alanları işlem türüne (alım / satım) göre yeniden hesaplanır:
     *   - Alım (buy) işlemlerinde stok miktarı artırılır, toplam maliyet ve medyan maliyet güncellenir.
     *   - Satım (sell) işlemlerinde stok miktarı düşürülür ve maliyetler gereken şekilde düzeltilir.
     * Tutarlılık ve hata yönetimi:
     * - Metodun atomik olması beklenir (ör. çağıran servis {@code @Transactional} ile işaretlenmelidir) böylece Transaction ve Stock güncellemeleri birlikte ya başarılı olur ya da geri alınır.
     * - Eş zamanlı güncellemeler için uygun kilitleme veya optimistic locking mekanizmaları uygulanmalıdır.
     *
     * @param tx oluşturulacak transaction için gerekli alanları içeren DTO; {@code null} olamaz ve miktar/fiyat gibi zorunlu alanların doğruluğu kontrol edilmelidir
     */
    @Transactional
    public void addTransaction(CreateTransactionDto tx) {
        final BigDecimal ZERO = new BigDecimal(0);
        // 1. Person ve Product çekilir
        Person person = personRepository.findById(tx.getPersonId())
                .orElseThrow(() -> new RuntimeException("Person not found"));

        Product product = productRepository.findById(tx.getProductId())
                .orElseThrow(() -> new RuntimeException("Product not found"));

        // 2. Transaction oluşturulur
        Transaction transaction = new Transaction();
        transaction.setPerson(person);
        transaction.setProduct(product);
        transaction.setAmount(tx.getAmount());
        transaction.setPriceTl(tx.getPriceTl());
        transaction.setTotalCostTl(new BigDecimal(tx.getPriceTl().doubleValue() * tx.getAmount().doubleValue()));
        transaction.setPriceDollar(tx.getPriceDollar());
        transaction.setTotalCostDollar(new BigDecimal(tx.getPriceDollar().doubleValue() * tx.getAmount().doubleValue()));
        transaction.setType(tx.getType()); // BUY / SELL
        transaction.setCreateDate(LocalDateTime.now());

        transactionRepository.save(transaction);

        // 3. Stock bulunur veya oluşturulur
        Stock stock = stockRepository
                .findByPersonAndProduct(person, product)
                .orElseGet(() -> {
                    Stock s = new Stock();
                    s.setPerson(person);
                    s.setProduct(product);
                    s.setCurrentAmount(ZERO);
                    s.setTotalCostTl(ZERO);
                    //s.setTotalCostDollar(ZERO);
                    s.setMedianCostTl(ZERO);
                    //s.setMedianCostDollar(ZERO);
                    s.setSoldAmount(ZERO);
                    s.setTotalSoldTl(ZERO);
                    //s.setTotalSoldDollar(ZERO);
                    s.setMedianSoldTl(ZERO);
                    //s.setMedianSellDollar(ZERO);
                    s.setActive(true);
                    s.setCreateDate(LocalDateTime.now());
                    return s;
                });
        stock.setUpdateDate(LocalDateTime.now());
        double quantity = tx.getAmount().doubleValue();

        // 4. BUY / SELL mantığı
        if (tx.getType() == TransactionType.BUY) {
            double addedCostTl = quantity * tx.getPriceTl().doubleValue();
            //double addedCostDollar = quantity * tx.getPriceDollar().doubleValue();

            stock.setCurrentAmount(new BigDecimal(stock.getCurrentAmount().doubleValue() + quantity));
            stock.setTotalCostTl(new BigDecimal(stock.getTotalCostTl().doubleValue() + addedCostTl));
            //stock.setTotalCostDollar(new BigDecimal(stock.getTotalCostDollar().doubleValue() + addedCostDollar));
            stock.setMedianCostTl(new BigDecimal(stock.getTotalCostTl().doubleValue() / stock.getCurrentAmount().doubleValue()));

        } else if (tx.getType() == TransactionType.SELL) {

            if (stock.getCurrentAmount().doubleValue() < quantity) {
                throw new RuntimeException("Insufficient stock for sell transaction");
            }
            stock.setCurrentAmount(new BigDecimal(stock.getCurrentAmount().doubleValue() - quantity));

            double soldPriceTl = tx.getPriceTl().doubleValue();
            double totalSoldPriceTl = quantity * soldPriceTl;
            stock.setSoldAmount(new BigDecimal(stock.getSoldAmount().doubleValue() + quantity));
            stock.setTotalSoldTl(new BigDecimal(stock.getTotalSoldTl().doubleValue() + totalSoldPriceTl));
            stock.setMedianSoldTl(new BigDecimal(stock.getTotalSoldTl().doubleValue() / stock.getSoldAmount().doubleValue()));

        }

        stockRepository.save(stock);
    }

    @Transactional
    public void createSummary(Person person) {
        if (person == null || person.getId() == null) {
            throw new IllegalArgumentException("Rapor oluşturmak için kayıtlı bir kişi gereklidir.");
        }

        Map<Long, ProductSummary> summaries = new LinkedHashMap<>();

        for (Stock stock : stockRepository.findByPerson(person)) {
            ProductSummary summary = summaries.computeIfAbsent(
                    stock.getProduct().getId(), id -> new ProductSummary(stock.getProduct()));
            summary.stock = stock;
        }

        for (Transaction transaction : transactionRepository.findByPersonOrderByCreateDateAsc(person)) {
            Product product = transaction.getProduct();
            ProductSummary summary = summaries.computeIfAbsent(
                    product.getId(), id -> new ProductSummary(product));
            BigDecimal amount = valueOrZero(transaction.getAmount());
            BigDecimal unitPrice = valueOrZero(transaction.getPriceTl());
            BigDecimal transactionTotal = transaction.getTotalCostTl() == null
                    ? amount.multiply(unitPrice)
                    : transaction.getTotalCostTl();

            if (transaction.getType() == TransactionType.BUY) {
                summary.boughtAmount = summary.boughtAmount.add(amount);
                summary.totalBoughtTl = summary.totalBoughtTl.add(transactionTotal);
            } else if (transaction.getType() == TransactionType.SELL) {
                summary.soldAmount = summary.soldAmount.add(amount);
                summary.totalSoldTl = summary.totalSoldTl.add(transactionTotal);
            }
        }

        List<ProductSummary> productSummaries = new ArrayList<>(summaries.values());
        productSummaries.sort(Comparator.comparing(
                row -> Objects.toString(row.product.getName(), ""), String.CASE_INSENSITIVE_ORDER));

        BigDecimal totalBoughtTl = BigDecimal.ZERO;
        BigDecimal totalSoldTl = BigDecimal.ZERO;
        BigDecimal totalCurrentAmount = BigDecimal.ZERO;
        BigDecimal totalStockCostTl = BigDecimal.ZERO;
        BigDecimal profitLossWithoutStockTl = BigDecimal.ZERO;
        for (ProductSummary summary : productSummaries) {
            totalBoughtTl = totalBoughtTl.add(summary.totalBoughtTl);
            totalSoldTl = totalSoldTl.add(summary.totalSoldTl);
            totalCurrentAmount = totalCurrentAmount.add(summary.currentAmount());
            totalStockCostTl = totalStockCostTl.add(summary.stockCostTl());
            if (summary.currentAmount().compareTo(BigDecimal.ZERO) == 0) {
                profitLossWithoutStockTl = profitLossWithoutStockTl
                        .add(summary.totalSoldTl.subtract(summary.totalBoughtTl));
            }
        }

        String html = buildSummaryHtml(person, productSummaries, totalBoughtTl, totalSoldTl,
                totalCurrentAmount, totalStockCostTl, profitLossWithoutStockTl);
        Path reportDirectory = Path.of("src", "main", "resources", "reports");
        Path reportFile = reportDirectory.resolve("person-" + person.getId() + ".html");
        try {
            Files.createDirectories(reportDirectory);
            Files.writeString(reportFile, html, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Özet raporu yazılamadı: " + reportFile.toAbsolutePath(), e);
        }
    }

    private String buildSummaryHtml(Person person, List<ProductSummary> summaries,
                                    BigDecimal totalBoughtTl, BigDecimal totalSoldTl,
                                    BigDecimal totalCurrentAmount, BigDecimal totalStockCostTl,
                                    BigDecimal profitLossWithoutStockTl) {
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n")
                .append("<html lang=\"tr\">\n<head>\n")
                .append("    <meta charset=\"UTF-8\">\n")
                .append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("    <title>").append(escapeHtml(person.getName())).append(" - Özet Rapor</title>\n")
                .append("    <link href=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css\" ")
                .append("rel=\"stylesheet\" integrity=\"sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH\" crossorigin=\"anonymous\">\n")
                .append("    <script src=\"https://www.gstatic.com/charts/loader.js\"></script>\n")
                .append("    <style>\n")
                .append("        :root {\n")
                .append("            --bs-body-color: #0A273D;\n")
                .append("            --bs-body-bg: #F8F8F8;\n")
                .append("            --bs-primary: #059688;\n")
                .append("            --bs-primary-rgb: 5, 150, 136;\n")
                .append("            --bs-secondary: #595959;\n")
                .append("            --bs-secondary-rgb: 89, 89, 89;\n")
                .append("            --bs-secondary-color: #595959;\n")
                .append("            --bs-dark: #0A273D;\n")
                .append("            --bs-dark-rgb: 10, 39, 61;\n")
                .append("            --bs-warning: #FFBE3C;\n")
                .append("            --bs-warning-rgb: 255, 190, 60;\n")
                .append("            --bs-success: #059688;\n")
                .append("            --bs-success-rgb: 5, 150, 136;\n")
                .append("            --bs-light: #F8F8F8;\n")
                .append("            --bs-light-rgb: 248, 248, 248;\n")
                .append("            --bs-border-color: #E0E0E0;\n")
                .append("        }\n")
                .append("        .table-striped { --bs-table-striped-bg: #DCEDE1; }\n")
                .append("        #portfolio-stock-chart { min-height: 340px; }\n")
                .append("    </style>\n")
                .append("</head>\n<body class=\"bg-light\">\n")
                .append("    <main class=\"container py-4 py-lg-5\">\n")
                .append("        <header class=\"bg-dark text-white rounded-3 border-start border-4 border-warning p-4 mb-4 shadow-sm\">\n")
                .append("            <h1 class=\"h2 mb-1\">").append(escapeHtml(person.getName())).append(" için finansal özet</h1>\n")
                .append("            <p class=\"text-white-50 mb-0\">Oluşturulma: ")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                .append("</p>\n        </header>\n")
                .append("        <section class=\"row row-cols-1 row-cols-sm-2 row-cols-xl-4 g-3 mb-4\" aria-label=\"Portföy özeti\">\n");
        appendCard(html, "Toplam alış (TL)", totalBoughtTl);
        appendCard(html, "Toplam satış (TL)", totalSoldTl);
        appendCard(html, "Mevcut stok miktarı", totalCurrentAmount);
        appendCard(html, "Stok toplam maliyeti (TL)", totalStockCostTl);
        html.append("        </section>\n")
                .append("        <section class=\"card rounded-3 shadow-sm border-0 mb-4\" aria-labelledby=\"portfolio-chart-heading\">\n")
                .append("            <div class=\"card-body\">\n")
                .append("                <h2 id=\"portfolio-chart-heading\" class=\"h5 card-title mb-3\">Ürün bazında mevcut stok değeri (TL)</h2>\n");
        boolean hasCurrentStock = summaries.stream()
                .anyMatch(summary -> summary.currentAmountTl().compareTo(BigDecimal.ZERO) > 0);
        if (hasCurrentStock) {
            html.append("                <div id=\"portfolio-stock-chart\" role=\"img\" aria-label=\"Ürünlere göre mevcut stok değerlerini TL cinsinden gösteren pasta grafik\"></div>\n");
        } else {
            html.append("                <p class=\"text-secondary mb-0\">Grafikte gösterilecek mevcut stok değeri bulunmuyor.</p>\n");
        }
        html.append("            </div>\n        </section>\n")
                .append("        <section class=\"card rounded-3 shadow-sm border-0 mb-4\" aria-labelledby=\"products-heading\">\n")
                .append("            <div class=\"card-body\">\n")
                .append("                <h2 id=\"products-heading\" class=\"h5 card-title mb-3\">Ürün detayları</h2>\n")
                .append("                <div class=\"table-responsive\">\n")
                .append("                    <table class=\"table table-striped table-hover align-middle mb-0\">\n")
                .append("                        <thead class=\"table-dark\">\n                            <tr>\n")
                .append("                                <th scope=\"col\">Ürün</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Alınan miktar</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Toplam alış (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Satılan miktar</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Toplam satış (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Mevcut stok</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Stok maliyeti (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Birim maliyet (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Stok yokken kâr/zarar (TL)</th>\n")
                .append("                            </tr>\n                        </thead>\n                        <tbody>\n");

        if (summaries.isEmpty()) {
            html.append("                            <tr><td colspan=\"9\" class=\"text-center text-secondary py-4\">Bu kişi için ürün veya işlem kaydı bulunamadı.</td></tr>\n");
        } else {
            for (ProductSummary summary : summaries) {
                boolean hasNoStock = summary.currentAmount().compareTo(BigDecimal.ZERO) == 0;
                BigDecimal productProfitLoss = hasNoStock
                        ? summary.totalSoldTl.subtract(summary.totalBoughtTl)
                        : null;
                html.append("                            <tr>\n                                <th scope=\"row\">")
                        .append(escapeHtml(summary.product.getName())).append(" (")
                        .append(escapeHtml(summary.product.getShortname())).append(")</th>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.boughtAmount)).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.totalBoughtTl)).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.soldAmount)).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.totalSoldTl)).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.currentAmount())).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.stockCostTl())).append("</td>\n")
                        .append("                                <td class=\"text-end\">").append(format(summary.unitCostTl())).append("</td>\n")
                        .append("                                <td class=\"text-end\">")
                        .append(productProfitLoss == null ? "—" : format(productProfitLoss))
                        .append("</td>\n                            </tr>\n");
            }
        }
        html.append("                        </tbody>\n                        <tfoot>\n")
                .append("                            <tr class=\"table-success\">\n")
                .append("                                <th colspan=\"8\" scope=\"row\">Stoksuz yatırım araçları toplam kâr/zararı (TL)</th>\n")
                .append("                                <td class=\"text-end fw-semibold\">").append(format(profitLossWithoutStockTl)).append("</td>\n")
                .append("                            </tr>\n                        </tfoot>\n                    </table>\n")
                .append("                </div>\n            </div>\n        </section>\n")
                .append("        <p class=\"small text-secondary\">Stok yokken kâr/zarar, mevcut stoku sıfır olan ürünlerde toplam satıştan toplam alışın çıkarılmasıyla hesaplanır. ")
                .append("Birim maliyet, Stock kaydındaki medianCostTl alanından alınır. Rapor para değerlerini TL olarak gösterir.</p>\n")
                .append("    </main>\n");
        if (hasCurrentStock) {
            appendStockChartScript(html, summaries);
        }
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private void appendStockChartScript(StringBuilder html, List<ProductSummary> summaries) {
        html.append("    <script>\n")
                .append("        google.charts.load('current', { packages: ['corechart'] });\n")
                .append("        google.charts.setOnLoadCallback(drawPortfolioStockChart);\n")
                .append("        function drawPortfolioStockChart() {\n")
                .append("            const data = google.visualization.arrayToDataTable([\n")
                .append("                ['Ürün', 'Mevcut stok değeri (TL)']");
        for (ProductSummary summary : summaries) {
            BigDecimal amountTl = summary.currentAmountTl();
            if (amountTl.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            String productLabel = Objects.toString(summary.product.getName(), "")
                    + " (" + Objects.toString(summary.product.getShortname(), "") + ")";
            html.append(",\n                ['").append(escapeJavaScript(productLabel)).append("', ")
                    .append(amountTl.toPlainString()).append("]");
        }
        html.append("\n            ]);\n")
                .append("            const chart = new google.visualization.PieChart(document.getElementById('portfolio-stock-chart'));\n")
                .append("            chart.draw(data, {\n")
                .append("                chartArea: { left: 12, top: 12, width: '96%', height: '88%' },\n")
                .append("                legend: { position: 'right', textStyle: { color: '#0A273D' } },\n")
                .append("                tooltip: { text: 'both' },\n")
                .append("                colors: ['#059688', '#3AA7EA', '#FFBE3C', '#1B3E65', '#63B9A4', '#6EBBEE', '#FFCF6E', '#007171', '#A7D5C2', '#B2DDF8']\n")
                .append("            });\n")
                .append("        }\n")
                .append("        window.addEventListener('resize', drawPortfolioStockChart);\n")
                .append("    </script>\n");
    }

    private String escapeJavaScript(String value) {
        return value.replace("\\", "\\\\").replace("'", "\\'")
                .replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
                .replace("<", "\\x3C").replace(">", "\\x3E").replace("&", "\\x26");
    }
    private void appendCard(StringBuilder html, String label, BigDecimal value) {
        html.append("            <div class=\"col\">\n")
                .append("                <div class=\"card h-100 shadow-sm border-0 border-top border-4 border-primary\">\n")
                .append("                    <div class=\"card-body\">\n")
                .append("                        <h2 class=\"h6 card-title text-secondary\">").append(escapeHtml(label)).append("</h2>\n")
                .append("                        <p class=\"fs-4 fw-semibold text-primary mb-0\">").append(format(value)).append("</p>\n")
                .append("                    </div>\n                </div>\n            </div>\n");
    }

    private String format(BigDecimal value) {
        return valueOrZero(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private BigDecimal valueOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static class ProductSummary {
        private final Product product;
        private Stock stock;
        private BigDecimal boughtAmount = BigDecimal.ZERO;
        private BigDecimal totalBoughtTl = BigDecimal.ZERO;
        private BigDecimal soldAmount = BigDecimal.ZERO;
        private BigDecimal totalSoldTl = BigDecimal.ZERO;

        private ProductSummary(Product product) {
            this.product = product;
        }

        private BigDecimal currentAmount() {
            return stock == null ? boughtAmount.subtract(soldAmount) : zero(stock.getCurrentAmount());
        }

        private BigDecimal currentAmountTl() {
            return currentAmount().multiply(zero(product.getPriceTl()));
        }

        private BigDecimal stockCostTl() {
            return stock == null ? BigDecimal.ZERO : zero(stock.getTotalCostTl());
        }

        private BigDecimal unitCostTl() {
            return stock == null ? BigDecimal.ZERO : zero(stock.getMedianCostTl());
        }

        private static BigDecimal zero(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }
}
