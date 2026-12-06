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
        html.append("<!doctype html><html lang=\"tr\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(escapeHtml(person.getName())).append(" - Özet Rapor</title>")
                .append("<style>body{font:15px Arial,sans-serif;margin:32px;color:#222}h1{margin-bottom:6px}")
                .append(".muted{color:#666}.totals{display:flex;gap:12px;flex-wrap:wrap;margin:24px 0}")
                .append(".card{background:#f3f5f7;padding:14px 18px;border-radius:8px;min-width:170px}")
                .append(".label{display:block;color:#666;font-size:12px;margin-bottom:8px}table{border-collapse:collapse;width:100%}")
                .append("th,td{padding:10px;border-bottom:1px solid #ddd;text-align:right}th:first-child,td:first-child{text-align:left}")
                .append("th{background:#f3f5f7}</style></head><body>")
                .append("<h1>").append(escapeHtml(person.getName())).append(" için finansal özet</h1>")
                .append("<p class=\"muted\">Oluşturulma: ")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                .append("</p><div class=\"totals\">");
        appendCard(html, "Toplam alış (TL)", totalBoughtTl);
        appendCard(html, "Toplam satış (TL)", totalSoldTl);
        appendCard(html, "Mevcut stok miktarı", totalCurrentAmount);
        appendCard(html, "Stok toplam maliyeti (TL)", totalStockCostTl);
        html.append("</div><table><thead><tr><th>Ürün</th><th>Alınan miktar</th>")
                .append("<th>Toplam alış (TL)</th><th>Satılan miktar</th><th>Toplam satış (TL)</th>")
                .append("<th>Mevcut stok</th><th>Stok maliyeti (TL)</th><th>Birim maliyet (TL)</th>")
                .append("<th>Stok yokken kâr/zarar (TL)</th>")
                .append("</tr></thead><tbody>");

        if (summaries.isEmpty()) {
            html.append("<tr><td colspan=\"9\">Bu kişi için ürün veya işlem kaydı bulunamadı.</td></tr>");
        } else {
            for (ProductSummary summary : summaries) {
                boolean hasNoStock = summary.currentAmount().compareTo(BigDecimal.ZERO) == 0;
                BigDecimal productProfitLoss = hasNoStock
                        ? summary.totalSoldTl.subtract(summary.totalBoughtTl)
                        : null;
                html.append("<tr><td>").append(escapeHtml(summary.product.getName())).append(" (")
                        .append(escapeHtml(summary.product.getShortname())).append(")</td><td>")
                        .append(format(summary.boughtAmount)).append("</td><td>")
                        .append(format(summary.totalBoughtTl)).append("</td><td>")
                        .append(format(summary.soldAmount)).append("</td><td>")
                        .append(format(summary.totalSoldTl)).append("</td><td>")
                        .append(format(summary.currentAmount())).append("</td><td>")
                        .append(format(summary.stockCostTl())).append("</td><td>")
                        .append(format(summary.unitCostTl())).append("</td><td>")
                        .append(productProfitLoss == null ? "—" : format(productProfitLoss))
                        .append("</td></tr>");
            }
        }
        html.append("</tbody><tfoot><tr><th colspan=\"8\">Stoksuz yatırım araçları toplam kâr/zararı (TL)</th><th>")
                .append(format(profitLossWithoutStockTl)).append("</th></tr></tfoot></table>");
        return html.append("<p class=\"muted\">Stok yokken kâr/zarar, mevcut stoku sıfır olan ürünlerde toplam satıştan toplam alışın çıkarılmasıyla hesaplanır. ")
                .append("Birim maliyet, Stock kaydındaki medianCostTl alanından alınır.")
                .append(" Rapor para değerlerini TL olarak gösterir.</p></body></html>").toString();
    }

    private void appendCard(StringBuilder html, String label, BigDecimal value) {
        html.append("<div class=\"card\"><span class=\"label\">").append(label)
                .append("</span><strong>").append(format(value)).append("</strong></div>");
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
