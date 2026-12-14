package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.dto.CreateTransactionDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryReportDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryRowDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryTransactionDto;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
    private final HtmlReportBuilder htmlReportBuilder;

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
        transaction.setCreateDate(tx.getTransactionDate() != null
                ? tx.getTransactionDate().atStartOfDay()
                : LocalDateTime.now());
        transaction.setCommission(tx.getCommission());
        transaction.setNote(tx.getNote());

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

    /**
     * Kişinin tüm ürünleri için rapor verisini hazırlar (HTML üretmez).
     * Her ürün için:
     * - Alım / Alım (TL): BUY işlemlerinin amount / totalCostTl toplamı
     * - Satış / Satış (TL): SELL işlemlerinin amount / totalCostTl toplamı
     * - Mevcut stok, Miktar Stok (TL) ve Birim Maliyet: Stock kaydından
     * - Güncel Değer (TL): mevcut stok x Product.priceTl
     * - Kâr/Zarar (TL): Güncel Değer + Satış (TL) - Alım (TL); % = Kâr/Zarar / Alım (TL)
     */
    @Transactional
    public SummaryReportDto createSummary(Person person) {
        if (person == null || person.getId() == null) {
            throw new IllegalArgumentException("Rapor oluşturmak için kayıtlı bir kişi gereklidir.");
        }

        Map<Long, SummaryRowDto> rows = new LinkedHashMap<>();
        Map<Long, Stock> stocks = new HashMap<>();

        for (Stock stock : stockRepository.findByPerson(person)) {
            Product product = stock.getProduct();
            stocks.put(product.getId(), stock);
            rows.computeIfAbsent(product.getId(), id -> newRow(product));
        }

        for (Transaction tx : transactionRepository.findByPersonOrderByCreateDateAsc(person)) {
            Product product = tx.getProduct();
            SummaryRowDto row = rows.computeIfAbsent(product.getId(), id -> newRow(product));
            BigDecimal amount = zero(tx.getAmount());
            BigDecimal total = tx.getTotalCostTl() != null
                    ? tx.getTotalCostTl()
                    : amount.multiply(zero(tx.getPriceTl()));

            if (tx.getType() == TransactionType.BUY) {
                row.setBoughtAmount(row.getBoughtAmount().add(amount));
                row.setTotalBoughtTl(row.getTotalBoughtTl().add(total));
            } else if (tx.getType() == TransactionType.SELL) {
                row.setSoldAmount(row.getSoldAmount().add(amount));
                row.setTotalSoldTl(row.getTotalSoldTl().add(total));
            }
            row.getTransactions().add(SummaryTransactionDto.builder()
                    .type(tx.getType())
                    .date(tx.getCreateDate())
                    .amount(amount)
                    .priceTl(zero(tx.getPriceTl()))
                    .totalTl(total)
                    .commission(tx.getCommission())
                    .note(tx.getNote())
                    .build());
        }

        BigDecimal totalCurrentValue = BigDecimal.ZERO;
        BigDecimal totalBought = BigDecimal.ZERO;
        BigDecimal totalSold = BigDecimal.ZERO;
        BigDecimal totalStockCost = BigDecimal.ZERO;

        for (Map.Entry<Long, SummaryRowDto> entry : rows.entrySet()) {
            SummaryRowDto row = entry.getValue();
            Stock stock = stocks.get(entry.getKey());

            row.setCurrentAmount(stock != null
                    ? zero(stock.getCurrentAmount())
                    : row.getBoughtAmount().subtract(row.getSoldAmount()));
            row.setStockCostTl(stock != null ? zero(stock.getTotalCostTl()) : BigDecimal.ZERO);
            row.setUnitCostTl(stock != null ? zero(stock.getMedianCostTl()) : BigDecimal.ZERO);
            row.setCurrentValueTl(row.getCurrentAmount().multiply(row.getCurrentPriceTl()));

            BigDecimal profitLoss = row.getCurrentValueTl().add(row.getTotalSoldTl()).subtract(row.getTotalBoughtTl());
            row.setProfitLossTl(profitLoss);
            row.setProfitLossPercent(percentage(profitLoss, row.getTotalBoughtTl()));

            totalCurrentValue = totalCurrentValue.add(row.getCurrentValueTl());
            totalBought = totalBought.add(row.getTotalBoughtTl());
            totalSold = totalSold.add(row.getTotalSoldTl());
            totalStockCost = totalStockCost.add(row.getStockCostTl());
        }

        List<SummaryRowDto> sortedRows = new ArrayList<>(rows.values());
        sortedRows.sort(Comparator.comparing(
                r -> Objects.toString(r.getProductName(), ""), String.CASE_INSENSITIVE_ORDER));

        BigDecimal totalProfitLoss = totalCurrentValue.add(totalSold).subtract(totalBought);
        return SummaryReportDto.builder()
                .personId(person.getId())
                .personName(person.getName())
                .generatedAt(LocalDateTime.now())
                .rows(sortedRows)
                .totalCurrentValueTl(totalCurrentValue)
                .totalBoughtTl(totalBought)
                .totalSoldTl(totalSold)
                .totalStockCostTl(totalStockCost)
                .totalProfitLossTl(totalProfitLoss)
                .totalProfitLossPercent(percentage(totalProfitLoss, totalBought))
                .build();
    }

    /** Rapor verisini hazırlar, HTML'e çevirir ve src/main/resources/reports altına yazar. */
    @Transactional
    public Path writeSummaryReport(Person person) {
        String html = htmlReportBuilder.buildMainPage(createSummary(person));
        Path reportDirectory = Path.of("src", "main", "resources", "reports");
        Path reportFile = reportDirectory.resolve("person-" + person.getName() + ".html");
        try {
            Files.createDirectories(reportDirectory);
            Files.writeString(reportFile, html, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Özet raporu yazılamadı: " + reportFile.toAbsolutePath(), e);
        }
        return reportFile;
    }

    private SummaryRowDto newRow(Product product) {
        return SummaryRowDto.builder()
                .productId(product.getId())
                .productName(product.getName())
                .productShortname(product.getShortname())
                .amountType(product.getAmountType())
                .currentPriceTl(zero(product.getPriceTl()))
                .boughtAmount(BigDecimal.ZERO)
                .totalBoughtTl(BigDecimal.ZERO)
                .soldAmount(BigDecimal.ZERO)
                .totalSoldTl(BigDecimal.ZERO)
                .build();
    }

    private BigDecimal percentage(BigDecimal value, BigDecimal base) {
        if (base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return value.multiply(BigDecimal.valueOf(100)).divide(base, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
