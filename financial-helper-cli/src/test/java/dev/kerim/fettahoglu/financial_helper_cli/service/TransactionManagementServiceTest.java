package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryReportDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryRowDto;
import dev.kerim.fettahoglu.financial_helper_cli.entity.AmountType;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Person;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Product;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Stock;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Transaction;
import dev.kerim.fettahoglu.financial_helper_cli.entity.TransactionType;
import dev.kerim.fettahoglu.financial_helper_cli.repo.PersonRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.ProductRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.StockRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.TransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionManagementServiceTest {

    private static final long TEST_PERSON_ID = 999999L;

    @Mock
    private PersonRepository personRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private StockRepository stockRepository;

    private final HtmlReportBuilder htmlReportBuilder = new HtmlReportBuilder();\r\n    private TransactionManagementService service;
    private Path generatedReport;

    @BeforeEach
    void setUp() {
        service = new TransactionManagementService(
                personRepository, productRepository, transactionRepository, stockRepository, htmlReportBuilder);
        generatedReport = Path.of("src", "main", "resources", "reports", "person-" + TEST_PERSON_ID + ".html");
    }

    @AfterEach
    void tearDown() throws Exception {
        Files.deleteIfExists(generatedReport);
    }

    @Test
    void createSummaryIncludesClickableRowsAndBootstrapTransactionModals() throws Exception {
        Person person = Person.builder()
                .id(TEST_PERSON_ID)
                .name("Test Yatırımcı")
                .build();

        Product gold = Product.builder()
                .id(10L)
                .name("Gram Altın")
                .shortname("GAU")
                .amountType(AmountType.GRAM)
                .priceTl(new BigDecimal("3200.00"))
                .build();

        Product emptyTxProduct = Product.builder()
                .id(20L)
                .name("Gümüş")
                .shortname("XAG")
                .priceTl(new BigDecimal("40.00"))
                .build();

        Stock goldStock = Stock.builder()
                .id(1L)
                .person(person)
                .product(gold)
                .currentAmount(new BigDecimal("3.00"))
                .totalCostTl(new BigDecimal("9000.00"))
                .medianCostTl(new BigDecimal("3000.00"))
                .build();

        Stock silverStock = Stock.builder()
                .id(2L)
                .person(person)
                .product(emptyTxProduct)
                .currentAmount(new BigDecimal("5.00"))
                .totalCostTl(new BigDecimal("175.00"))
                .medianCostTl(new BigDecimal("35.00"))
                .build();

        Transaction buyTx = Transaction.builder()
                .id(101L)
                .person(person)
                .product(gold)
                .type(TransactionType.BUY)
                .amount(new BigDecimal("5.00"))
                .priceTl(new BigDecimal("3000.00"))
                .totalCostTl(new BigDecimal("15000.00"))
                .createDate(LocalDateTime.of(2026, 1, 10, 11, 30))
                .build();

        Transaction sellTx = Transaction.builder()
                .id(102L)
                .person(person)
                .product(gold)
                .type(TransactionType.SELL)
                .amount(new BigDecimal("2.00"))
                .priceTl(new BigDecimal("3300.00"))
                .totalCostTl(new BigDecimal("6600.00"))
                .createDate(LocalDateTime.of(2026, 2, 15, 16, 45))
                .build();

        when(stockRepository.findByPerson(person)).thenReturn(List.of(goldStock, silverStock));
        when(transactionRepository.findByPersonOrderByCreateDateAsc(person)).thenReturn(List.of(buyTx, sellTx));

        SummaryReportDto report = service.createSummary(person);

        assertEquals(2, report.getRows().size());
        SummaryRowDto goldRow = report.getRows().stream()
                .filter(r -> r.getProductId().equals(10L)).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("5.00").compareTo(goldRow.getBoughtAmount()));
        assertEquals(0, new BigDecimal("15000.00").compareTo(goldRow.getTotalBoughtTl()));
        assertEquals(0, new BigDecimal("2.00").compareTo(goldRow.getSoldAmount()));
        assertEquals(0, new BigDecimal("6600.00").compareTo(goldRow.getTotalSoldTl()));
        assertEquals(0, new BigDecimal("9600.00").compareTo(goldRow.getCurrentValueTl()));
        // 9600 + 6600 - 15000 = 1200 ; 1200 / 15000 = 8%
        assertEquals(0, new BigDecimal("1200.00").compareTo(goldRow.getProfitLossTl()));
        assertEquals(0, new BigDecimal("8.00").compareTo(goldRow.getProfitLossPercent()));
        assertEquals(2, goldRow.getTransactions().size());

        String html = htmlReportBuilder.build(report);
        assertTrue(html.contains("data-bs-target=\"#product-transactions-modal-10\""));
        assertTrue(html.contains("id=\"product-transactions-modal-10\""));
        assertTrue(html.contains("Güncel Değer (TL)"));
        assertTrue(html.contains("3,00"));
        assertTrue(html.contains("10.01.2026 11:30"));
        assertTrue(html.contains("15.000,00"));
        assertTrue(html.contains("Bu yatırım aracı için kayıtlı işlem bulunamadı."));    }
}
