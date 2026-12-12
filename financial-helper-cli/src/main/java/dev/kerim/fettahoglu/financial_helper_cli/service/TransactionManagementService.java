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
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
            summary.transactions.add(transaction);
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
        BigDecimal totalBoughtWithoutStockTl = BigDecimal.ZERO;
        BigDecimal profitLossWithoutStockTl = BigDecimal.ZERO;
        for (ProductSummary summary : productSummaries) {
            totalBoughtTl = totalBoughtTl.add(summary.totalBoughtTl);
            totalSoldTl = totalSoldTl.add(summary.totalSoldTl);
            totalCurrentAmount = totalCurrentAmount.add(summary.currentAmount());
            totalStockCostTl = totalStockCostTl.add(summary.stockCostTl());
            if (summary.currentAmount().compareTo(BigDecimal.ZERO) == 0) {
                totalBoughtWithoutStockTl = totalBoughtWithoutStockTl.add(summary.totalBoughtTl);
                profitLossWithoutStockTl = profitLossWithoutStockTl
                        .add(summary.totalSoldTl.subtract(summary.totalBoughtTl));
            }
        }

        String html = buildSummaryHtml(person, productSummaries, totalBoughtTl, totalSoldTl,
                totalCurrentAmount, totalStockCostTl, totalBoughtWithoutStockTl, profitLossWithoutStockTl);
        Path reportDirectory = Path.of("src", "main", "resources", "reports");
        Path reportFile = reportDirectory.resolve("person-" + person.getName() + ".html");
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
                                    BigDecimal totalBoughtWithoutStockTl, BigDecimal profitLossWithoutStockTl) {
        BigDecimal totalCurrentStockValueTl = summaries.stream()
                .map(ProductSummary::currentAmountTl)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long activeProductCount = summaries.stream()
                .filter(summary -> summary.currentAmount().compareTo(BigDecimal.ZERO) > 0)
                .count();
        boolean hasCurrentStock = totalCurrentStockValueTl.compareTo(BigDecimal.ZERO) > 0;
        String generatedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));

        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n")
                .append("<html lang=\"tr\">\n<head>\n")
                .append("    <meta charset=\"UTF-8\">\n")
                .append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("    <title>").append(escapeHtml(person.getName())).append(" - Finansal Özet Raporu</title>\n")
                .append("    <link href=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css\" ")
                .append("rel=\"stylesheet\" integrity=\"sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH\" crossorigin=\"anonymous\">\n")
                .append("    <script src=\"https://www.gstatic.com/charts/loader.js\"></script>\n")
                .append("    <style>\n")
                .append("        :root {\n")
                .append("            --sinch-deep-navy: #0A273D;\n")
                .append("            --sinch-navy: #1B3E65;\n")
                .append("            --sinch-yellow: #FFBE3C;\n")
                .append("            --sinch-teal: #059688;\n")
                .append("            --sinch-deep-teal: #007171;\n")
                .append("            --sinch-mint: #DCEDE1;\n")
                .append("            --sinch-blue: #3AA7EA;\n")
                .append("            --sinch-pale-blue: #DEF2FF;\n")
                .append("            --sinch-deep-red: #D13D42;\n")
                .append("            --bs-body-color: #0A273D;\n")
                .append("            --bs-body-bg: #F8F8F8;\n")
                .append("            --bs-heading-color: #0A273D;\n")
                .append("            --bs-emphasis-color: #0A273D;\n")
                .append("            --bs-primary: #059688;\n")
                .append("            --bs-primary-rgb: 5, 150, 136;\n")
                .append("            --bs-secondary: #595959;\n")
                .append("            --bs-secondary-rgb: 89, 89, 89;\n")
                .append("            --bs-secondary-color: #595959;\n")
                .append("            --bs-dark: #0A273D;\n")
                .append("            --bs-dark-rgb: 10, 39, 61;\n")
                .append("            --bs-warning: #FFBE3C;\n")
                .append("            --bs-warning-rgb: 255, 190, 60;\n")
                .append("            --bs-info: #3AA7EA;\n")
                .append("            --bs-info-rgb: 58, 167, 234;\n")
                .append("            --bs-info-bg-subtle: #DEF2FF;\n")
                .append("            --bs-info-border-subtle: #B2DDF8;\n")
                .append("            --bs-info-text-emphasis: #0A273D;\n")
                .append("            --bs-success: #007171;\n")
                .append("            --bs-success-rgb: 0, 113, 113;\n")
                .append("            --bs-danger: #D13D42;\n")
                .append("            --bs-danger-rgb: 209, 61, 66;\n")
                .append("            --bs-light: #F8F8F8;\n")
                .append("            --bs-light-rgb: 248, 248, 248;\n")
                .append("            --bs-border-color: #E0E0E0;\n")
                .append("        }\n")
                .append("        .report-hero {\n")
                .append("            background: linear-gradient(135deg, var(--sinch-deep-navy) 0%, var(--sinch-navy) 100%);\n")
                .append("            border-left: 5px solid var(--sinch-yellow);\n")
                .append("        }\n")
                .append("        .hero-meta-pill {\n")
                .append("            background-color: rgba(255, 255, 255, 0.12);\n")
                .append("            border: 1px solid rgba(255, 255, 255, 0.22);\n")
                .append("            color: #FFFFFF;\n")
                .append("        }\n")
                .append("        .kpi-card-navy { border-top-color: var(--sinch-navy) !important; }\n")
                .append("        .tabular-nums { font-variant-numeric: tabular-nums; }\n")
                .append("        .report-table {\n")
                .append("            --bs-table-bg: #FFFFFF;\n")
                .append("            --bs-table-color: #0A273D;\n")
                .append("            --bs-table-striped-bg: rgba(220, 237, 225, 0.45);\n")
                .append("            --bs-table-striped-color: #0A273D;\n")
                .append("            --bs-table-hover-bg: var(--sinch-pale-blue);\n")
                .append("            --bs-table-hover-color: #0A273D;\n")
                .append("            --bs-table-border-color: #E0E0E0;\n")
                .append("        }\n")
                .append("        .report-table thead th {\n")
                .append("            background-color: var(--sinch-deep-navy);\n")
                .append("            color: #FFFFFF;\n")
                .append("            border-bottom: 2px solid var(--sinch-teal);\n")
                .append("            font-weight: 600;\n")
                .append("            white-space: nowrap;\n")
                .append("        }\n")
                .append("        .report-table tfoot tr {\n")
                .append("            --bs-table-bg: var(--sinch-mint);\n")
                .append("            --bs-table-color: var(--sinch-deep-navy);\n")
                .append("            border-top: 2px solid var(--sinch-teal);\n")
                .append("        }\n")
                .append("        .product-ticker {\n")
                .append("            background-color: var(--sinch-pale-blue);\n")
                .append("            color: var(--sinch-deep-navy);\n")
                .append("            font-weight: 600;\n")
                .append("        }\n")
                .append("        .product-row { cursor: pointer; }\n")
                .append("        .product-row:focus-visible {\n")
                .append("            outline: 2px solid var(--sinch-teal);\n")
                .append("            outline-offset: -2px;\n")
                .append("        }\n")
                .append("        .tx-count-badge {\n")
                .append("            background-color: var(--sinch-mint);\n")
                .append("            color: var(--sinch-deep-navy);\n")
                .append("            font-weight: 500;\n")
                .append("        }\n")
                .append("        .amount-type-badge {\n")
                .append("            background-color: #FCECCB;\n")
                .append("            color: var(--sinch-deep-navy);\n")
                .append("            font-weight: 600;\n")
                .append("        }\n")
                .append("        .tx-modal-header {\n")
                .append("            background: linear-gradient(135deg, var(--sinch-deep-navy) 0%, var(--sinch-navy) 100%);\n")
                .append("            border-bottom: 3px solid var(--sinch-yellow);\n")
                .append("            color: #FFFFFF;\n")
                .append("        }\n")
                .append("        .tx-summary-tile {\n")
                .append("            background-color: #F8F8F8;\n")
                .append("            border: 1px solid #E0E0E0;\n")
                .append("            border-top: 3px solid var(--sinch-teal);\n")
                .append("        }\n")
                .append("        .tx-type-badge { font-size: 0.8em; font-weight: 600; min-width: 4.75rem; }\n")
                .append("        .tx-type-buy { background-color: var(--sinch-deep-teal); color: #FFFFFF; }\n")
                .append("        .tx-type-sell { background-color: var(--sinch-deep-red); color: #FFFFFF; }\n")
                .append("        .btn-sinch-close {\n")
                .append("            --bs-btn-color: #FFFFFF;\n")
                .append("            --bs-btn-bg: var(--sinch-deep-navy);\n")
                .append("            --bs-btn-border-color: var(--sinch-deep-navy);\n")
                .append("            --bs-btn-hover-color: #FFFFFF;\n")
                .append("            --bs-btn-hover-bg: var(--sinch-navy);\n")
                .append("            --bs-btn-hover-border-color: var(--sinch-navy);\n")
                .append("            --bs-btn-active-color: #FFFFFF;\n")
                .append("            --bs-btn-active-bg: var(--sinch-deep-teal);\n")
                .append("            --bs-btn-active-border-color: var(--sinch-deep-teal);\n")
                .append("        }\n")
                .append("        .profit-loss-badge { font-size: 0.85em; font-weight: 600; min-width: 6.25rem; }\n")
                .append("        .profit-loss-positive { background-color: var(--sinch-deep-teal); color: #FFFFFF; }\n")
                .append("        .profit-loss-negative { background-color: var(--sinch-deep-red); color: #FFFFFF; }\n")
                .append("        .profit-loss-neutral { background-color: #F2F2F2; color: var(--sinch-deep-navy); border: 1px solid #CCCCCC; }\n")
                .append("        .report-note {\n")
                .append("            background-color: var(--sinch-pale-blue);\n")
                .append("            border-left: 4px solid var(--sinch-blue);\n")
                .append("            color: var(--sinch-deep-navy);\n")
                .append("        }\n")
                .append("        #portfolio-stock-chart { min-height: 340px; }\n")
                .append("    </style>\n")
                .append("</head>\n<body class=\"bg-light\">\n")
                .append("    <main class=\"container py-4 py-lg-5\">\n")
                .append("        <header class=\"report-hero text-white rounded-3 p-4 p-lg-5 mb-4 shadow-sm\">\n")
                .append("            <div class=\"d-flex flex-column flex-lg-row justify-content-between align-items-lg-end gap-3\">\n")
                .append("                <div>\n")
                .append("                    <span class=\"badge rounded-pill bg-warning text-dark fw-semibold mb-2\">Portföy Özeti</span>\n")
                .append("                    <h1 class=\"h2 text-white mb-1\">").append(escapeHtml(person.getName())).append(" için finansal özet</h1>\n")
                .append("                    <p class=\"text-white-50 mb-0\">Stok pozisyonları, maliyet dağılımı ve gerçekleşen kâr/zarar raporu</p>\n")
                .append("                </div>\n")
                .append("                <div class=\"d-flex flex-wrap gap-2\">\n")
                .append("                    <span class=\"badge rounded-pill hero-meta-pill fw-normal px-3 py-2\">Oluşturulma: ")
                .append(generatedAt).append("</span>\n")
                .append("                    <span class=\"badge rounded-pill hero-meta-pill fw-normal px-3 py-2\">")
                .append(summaries.size()).append(" ürün · ").append(activeProductCount).append(" aktif stok</span>\n")
                .append("                </div>\n")
                .append("            </div>\n")
                .append("        </header>\n")
                .append("        <section class=\"row row-cols-1 row-cols-sm-2 row-cols-xl-4 g-3 mb-4\" aria-label=\"Portföy özeti\">\n");
        appendCard(html, "Toplam alış", formatCurrency(totalBoughtTl), "border-primary", "Tüm alış işlemlerinin toplamı");
        appendCard(html, "Toplam satış", formatCurrency(totalSoldTl), "border-info", "Tüm satış işlemlerinin toplamı");
        appendCard(html, "Mevcut stok miktarı", format(totalCurrentAmount), "kpi-card-navy", activeProductCount + " aktif yatırım aracında");
        appendCard(html, "Stok toplam maliyeti", formatCurrency(totalStockCostTl), "border-warning", "Kayıtlı stokların maliyet toplamı");
        html.append("        </section>\n")
                .append("        <section class=\"card rounded-3 shadow-sm border mb-4\" aria-labelledby=\"portfolio-chart-heading\">\n")
                .append("            <div class=\"card-header bg-white border-bottom py-3 d-flex flex-wrap justify-content-between align-items-center gap-2\">\n")
                .append("                <h2 id=\"portfolio-chart-heading\" class=\"h5 mb-0\">Ürün bazında mevcut stok değeri (TL)</h2>\n")
                .append("                <span class=\"badge rounded-pill product-ticker px-3 py-2 tabular-nums\">Güncel stok değeri: ")
                .append(formatCurrency(totalCurrentStockValueTl)).append("</span>\n")
                .append("            </div>\n")
                .append("            <div class=\"card-body\">\n");
        if (hasCurrentStock) {
            html.append("                <div id=\"portfolio-stock-chart\" role=\"img\" aria-label=\"Ürünlere göre mevcut stok değerlerini TL cinsinden gösteren halka grafik\"></div>\n");
        } else {
            html.append("                <p class=\"text-secondary mb-0\">Grafikte gösterilecek mevcut stok değeri bulunmuyor.</p>\n");
        }
        html.append("            </div>\n        </section>\n")
                .append("        <section class=\"card rounded-3 shadow-sm border mb-4\" aria-labelledby=\"products-heading\">\n")
                .append("            <div class=\"card-header bg-white border-bottom py-3 d-flex flex-wrap justify-content-between align-items-center gap-2\">\n")
                .append("                <h2 id=\"products-heading\" class=\"h5 mb-0\">Ürün detayları</h2>\n")
                .append("                <span class=\"small text-secondary\">İşlem geçmişi için bir satıra tıklayın · Tüm parasal değerler TL cinsindendir</span>\n")
                .append("            </div>\n")
                .append("            <div class=\"card-body p-0\">\n")
                .append("                <div class=\"table-responsive\">\n")
                .append("                    <table class=\"table table-striped table-hover align-middle report-table mb-0\">\n")
                .append("                        <thead>\n                            <tr>\n")
                .append("                                <th scope=\"col\" class=\"ps-3\">Ürün</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">İşlem sayısı</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Alınan miktar</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Toplam alış (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Satılan miktar</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Toplam satış (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Mevcut stok</th>\n")
                .append("                                <th scope=\"col\">Stok tipi</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Stok maliyeti (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Birim maliyet (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end\">Kâr/zarar (TL)</th>\n")
                .append("                                <th scope=\"col\" class=\"text-end pe-3\">Kâr/zarar (%)</th>\n")
                .append("                            </tr>\n                        </thead>\n                        <tbody>\n");

        if (summaries.isEmpty()) {
            html.append("                            <tr><td colspan=\"12\" class=\"text-center text-secondary py-4\">Bu kişi için ürün veya işlem kaydı bulunamadı.</td></tr>\n");
        } else {
            for (int i = 0; i < summaries.size(); i++) {
                ProductSummary summary = summaries.get(i);
                String modalId = productModalId(summary, i);
                boolean hasNoStock = summary.currentAmount().compareTo(BigDecimal.ZERO) == 0;
                BigDecimal productProfitLoss = hasNoStock
                        ? summary.totalSoldTl.subtract(summary.totalBoughtTl)
                        : null;
                BigDecimal productProfitLossPercent = calculateProfitLossPercentage(
                        productProfitLoss, summary.totalBoughtTl);
                html.append("                            <tr class=\"product-row\" role=\"button\" tabindex=\"0\" ")
                        .append("data-bs-toggle=\"modal\" data-bs-target=\"#").append(modalId).append("\" ")
                        .append("aria-label=\"").append(escapeHtml(summary.product.getName())).append(" işlem geçmişini görüntüle\">\n")
                        .append("                                <th scope=\"row\" class=\"ps-3\">\n")
                        .append("                                    <span class=\"fw-semibold\">").append(escapeHtml(summary.product.getName())).append("</span>\n")
                        .append("                                    <span class=\"badge rounded-pill product-ticker ms-1\">")
                        .append(escapeHtml(summary.product.getShortname())).append("</span>\n")
                        .append("                                </th>\n")
                        .append("                                <td class=\"text-end tabular-nums\"><span class=\"badge rounded-pill tx-count-badge\">")
                        .append(summary.transactions.size()).append("</span></td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.boughtAmount)).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.totalBoughtTl)).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.soldAmount)).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.totalSoldTl)).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums fw-medium\">").append(format(summary.currentAmount())).append("</td>\n")
                        .append("                                <td class=\"text-nowrap\">").append(formatAmountTypeBadge(summary.product.getAmountType())).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.stockCostTl())).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">").append(format(summary.unitCostTl())).append("</td>\n")
                        .append("                                <td class=\"text-end tabular-nums\">")
                        .append(formatSignedAmount(productProfitLoss))
                        .append("</td>\n")
                        .append("                                <td class=\"text-end pe-3 tabular-nums\">")
                        .append(formatProfitLossPercentBadge(productProfitLossPercent))
                        .append("</td>\n                            </tr>\n");
            }
        }
        BigDecimal totalProfitLossPercent = calculateProfitLossPercentage(
                profitLossWithoutStockTl, totalBoughtWithoutStockTl);
        html.append("                        </tbody>\n                        <tfoot>\n")
                .append("                            <tr>\n")
                .append("                                <th colspan=\"10\" scope=\"row\" class=\"ps-3 py-3\">Stoksuz yatırım araçları toplam kâr/zararı (TL)</th>\n")
                .append("                                <td class=\"text-end fw-semibold tabular-nums py-3\">").append(formatSignedAmount(profitLossWithoutStockTl)).append("</td>\n")
                .append("                                <td class=\"text-end pe-3 tabular-nums py-3\">").append(formatProfitLossPercentBadge(totalProfitLossPercent)).append("</td>\n")
                .append("                            </tr>\n                        </tfoot>\n                    </table>\n")
                .append("                </div>\n            </div>\n        </section>\n")
                .append("        <aside class=\"report-note rounded-3 p-3 small\" aria-label=\"Hesaplama notları\">\n")
                .append("            <span class=\"badge bg-info text-dark fw-semibold me-2\">Bilgi</span>\n")
                .append("            Stok yokken kâr/zarar, mevcut stoku sıfır olan ürünlerde toplam satıştan toplam alışın çıkarılmasıyla; ")
                .append("kâr/zarar yüzdesi ise bu tutarın toplam alışa oranlanmasıyla hesaplanır. ")
                .append("Birim maliyet, Stock kaydındaki medianCostTl alanından alınır. Rapor para değerlerini TL olarak gösterir.\n")
                .append("        </aside>\n")
                .append("    </main>\n");
        appendTransactionModals(html, summaries);
        html.append("    <script src=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js\" ")
                .append("integrity=\"sha384-YvpcrYf0tY3lHB60NNkmXc5s9fDVZLESaAA55NDzOxhy9GkcIdslK1eN7N6jIeHz\" crossorigin=\"anonymous\"></script>\n")
                .append("    <script>\n")
                .append("        document.querySelectorAll('.product-row').forEach(function (row) {\n")
                .append("            row.addEventListener('keydown', function (event) {\n")
                .append("                if (event.key === 'Enter' || event.key === ' ') {\n")
                .append("                    event.preventDefault();\n")
                .append("                    row.click();\n")
                .append("                }\n")
                .append("            });\n")
                .append("        });\n")
                .append("    </script>\n");
        if (hasCurrentStock) {
            appendStockChartScript(html, summaries);
        }
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private void appendTransactionModals(StringBuilder html, List<ProductSummary> summaries) {
        DateTimeFormatter txDateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        for (int i = 0; i < summaries.size(); i++) {
            ProductSummary summary = summaries.get(i);
            String modalId = productModalId(summary, i);
            String titleId = modalId + "-label";
            html.append("    <div class=\"modal fade\" id=\"").append(modalId)
                    .append("\" tabindex=\"-1\" aria-labelledby=\"").append(titleId).append("\" aria-hidden=\"true\">\n")
                    .append("        <div class=\"modal-dialog modal-lg modal-dialog-centered modal-dialog-scrollable\">\n")
                    .append("            <div class=\"modal-content border-0 shadow\">\n")
                    .append("                <div class=\"modal-header tx-modal-header\">\n")
                    .append("                    <div>\n")
                    .append("                        <span class=\"badge rounded-pill bg-warning text-dark fw-semibold mb-1\">İşlem Geçmişi</span>\n")
                    .append("                        <h3 class=\"modal-title h5 text-white mb-0\" id=\"").append(titleId).append("\">")
                    .append(escapeHtml(summary.product.getName()))
                    .append(" <span class=\"badge rounded-pill hero-meta-pill fw-normal ms-1\">")
                    .append(escapeHtml(summary.product.getShortname())).append("</span></h3>\n")
                    .append("                    </div>\n")
                    .append("                    <button type=\"button\" class=\"btn-close btn-close-white\" data-bs-dismiss=\"modal\" aria-label=\"Kapat\"></button>\n")
                    .append("                </div>\n")
                    .append("                <div class=\"modal-body\">\n")
                    .append("                    <div class=\"row row-cols-2 row-cols-md-4 g-2 mb-3\">\n");
            appendModalSummaryTile(html, "Toplam alış", formatCurrency(summary.totalBoughtTl));
            appendModalSummaryTile(html, "Toplam satış", formatCurrency(summary.totalSoldTl));
            appendModalSummaryTile(html, "Mevcut stok", formatCurrentStockWithType(summary));
            appendModalSummaryTile(html, "Birim maliyet", formatCurrency(summary.unitCostTl()));
            html.append("                    </div>\n");
            if (summary.transactions.isEmpty()) {
                html.append("                    <p class=\"text-secondary text-center py-4 mb-0\">Bu yatırım aracı için kayıtlı işlem bulunamadı.</p>\n");
            } else {
                html.append("                    <div class=\"table-responsive\">\n")
                        .append("                        <table class=\"table table-striped table-hover align-middle report-table mb-0\">\n")
                        .append("                            <thead>\n                                <tr>\n")
                        .append("                                    <th scope=\"col\" class=\"ps-3\">Tarih</th>\n")
                        .append("                                    <th scope=\"col\">İşlem</th>\n")
                        .append("                                    <th scope=\"col\" class=\"text-end\">Miktar</th>\n")
                        .append("                                    <th scope=\"col\" class=\"text-end\">Birim fiyat (TL)</th>\n")
                        .append("                                    <th scope=\"col\" class=\"text-end pe-3\">Toplam tutar (TL)</th>\n")
                        .append("                                </tr>\n                            </thead>\n                            <tbody>\n");
                for (Transaction tx : summary.transactions) {
                    BigDecimal amount = valueOrZero(tx.getAmount());
                    BigDecimal unitPrice = valueOrZero(tx.getPriceTl());
                    BigDecimal totalTl = tx.getTotalCostTl() == null
                            ? amount.multiply(unitPrice)
                            : tx.getTotalCostTl();
                    String formattedDate = tx.getCreateDate() == null
                            ? "—"
                            : tx.getCreateDate().format(txDateFormatter);
                    html.append("                                <tr>\n")
                            .append("                                    <td class=\"ps-3 tabular-nums text-nowrap\">").append(formattedDate).append("</td>\n")
                            .append("                                    <td>").append(formatTransactionTypeBadge(tx.getType())).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums\">").append(format(amount)).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums\">").append(format(unitPrice)).append("</td>\n")
                            .append("                                    <td class=\"text-end pe-3 tabular-nums fw-medium\">").append(format(totalTl)).append("</td>\n")
                            .append("                                </tr>\n");
                }
                html.append("                            </tbody>\n                        </table>\n")
                        .append("                    </div>\n");
            }
            html.append("                </div>\n")
                    .append("                <div class=\"modal-footer bg-light d-flex justify-content-between align-items-center\">\n")
                    .append("                    <span class=\"small text-secondary\">Toplam ").append(summary.transactions.size()).append(" işlem listeleniyor</span>\n")
                    .append("                    <button type=\"button\" class=\"btn btn-sinch-close btn-sm px-3\" data-bs-dismiss=\"modal\">Kapat</button>\n")
                    .append("                </div>\n")
                    .append("            </div>\n")
                    .append("        </div>\n")
                    .append("    </div>\n");
        }
    }

    private void appendModalSummaryTile(StringBuilder html, String label, String valueText) {
        html.append("                        <div class=\"col\">\n")
                .append("                            <div class=\"tx-summary-tile rounded-2 p-2 h-100\">\n")
                .append("                                <div class=\"small text-secondary\">").append(escapeHtml(label)).append("</div>\n")
                .append("                                <div class=\"fw-semibold tabular-nums\">").append(escapeHtml(valueText)).append("</div>\n")
                .append("                            </div>\n")
                .append("                        </div>\n");
    }

    private String productModalId(ProductSummary summary, int index) {
        Long productId = summary.product.getId();
        return "product-transactions-modal-" + (productId != null ? productId : index);
    }

    private String formatCurrentStockWithType(ProductSummary summary) {
        String amountText = format(summary.currentAmount());
        AmountType amountType = summary.product.getAmountType();
        return amountType == null ? amountText : amountText + " " + amountType.name();
    }

    private String formatAmountTypeBadge(AmountType amountType) {
        if (amountType == null) {
            return "<span class=\"text-secondary\">—</span>";
        }
        return "<span class=\"badge rounded-pill amount-type-badge\">" + escapeHtml(amountType.name()) + "</span>";
    }

    private String formatTransactionTypeBadge(TransactionType type) {
        if (type == TransactionType.BUY) {
            return "<span class=\"badge rounded-pill tx-type-badge tx-type-buy\">▲ Alış</span>";
        }
        if (type == TransactionType.SELL) {
            return "<span class=\"badge rounded-pill tx-type-badge tx-type-sell\">▼ Satış</span>";
        }
        return "<span class=\"badge rounded-pill tx-type-badge profit-loss-neutral\">—</span>";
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
                .append("                pieHole: 0.45,\n")
                .append("                backgroundColor: 'transparent',\n")
                .append("                pieSliceBorderColor: '#FFFFFF',\n")
                .append("                chartArea: { left: 16, top: 16, width: '94%', height: '86%' },\n")
                .append("                legend: { position: 'right', textStyle: { color: '#0A273D', fontSize: 13 } },\n")
                .append("                tooltip: { text: 'both' },\n")
                .append("                colors: ['#059688', '#1B3E65', '#3AA7EA', '#FFBE3C', '#007171', '#63B9A4', '#6EBBEE', '#FFCF6E', '#A7D5C2', '#B2DDF8']\n")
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

    private void appendCard(StringBuilder html, String label, String valueText, String accentClass, String subtitle) {
        html.append("            <div class=\"col\">\n")
                .append("                <div class=\"card h-100 shadow-sm border-0 border-top border-4 ").append(accentClass).append("\">\n")
                .append("                    <div class=\"card-body\">\n")
                .append("                        <h2 class=\"h6 card-title text-secondary mb-2\">").append(escapeHtml(label)).append("</h2>\n")
                .append("                        <p class=\"fs-4 fw-bold text-dark tabular-nums mb-1\">").append(escapeHtml(valueText)).append("</p>\n")
                .append("                        <p class=\"small text-secondary mb-0\">").append(escapeHtml(subtitle)).append("</p>\n")
                .append("                    </div>\n                </div>\n            </div>\n");
    }

    private BigDecimal calculateProfitLossPercentage(BigDecimal profitLoss, BigDecimal totalBoughtTl) {
        if (profitLoss == null || totalBoughtTl == null || totalBoughtTl.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return profitLoss.multiply(BigDecimal.valueOf(100))
                .divide(totalBoughtTl, 2, RoundingMode.HALF_UP);
    }

    private String formatSignedAmount(BigDecimal amount) {
        if (amount == null) {
            return "<span class=\"text-secondary\">—</span>";
        }
        int cmp = amount.compareTo(BigDecimal.ZERO);
        if (cmp > 0) {
            return "<span class=\"text-success fw-semibold\">+" + format(amount) + "</span>";
        }
        if (cmp < 0) {
            return "<span class=\"text-danger fw-semibold\">" + format(amount) + "</span>";
        }
        return "<span class=\"text-secondary\">" + format(amount) + "</span>";
    }

    private String formatProfitLossPercentBadge(BigDecimal percentage) {
        if (percentage == null) {
            return "<span class=\"text-secondary\">—</span>";
        }
        int cmp = percentage.compareTo(BigDecimal.ZERO);
        if (cmp < 0) {
            return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-negative\" aria-label=\"Zarar\">▼ "
                    + format(percentage) + "%</span>";
        }
        if (cmp > 0) {
            return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-positive\" aria-label=\"Kâr\">▲ +"
                    + format(percentage) + "%</span>";
        }
        return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-neutral\" aria-label=\"Nötr\">"
                + format(percentage) + "%</span>";
    }

    private String formatCurrency(BigDecimal value) {
        return format(value) + " TL";
    }

    private String format(BigDecimal value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr-TR"));
        DecimalFormat formatter = new DecimalFormat("#,##0.00", symbols);
        formatter.setRoundingMode(RoundingMode.HALF_UP);
        return formatter.format(valueOrZero(value));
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
        private final List<Transaction> transactions = new ArrayList<>();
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
