package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.dto.CreateTransactionDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SeedData;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Person;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Product;
import dev.kerim.fettahoglu.financial_helper_cli.repo.PersonRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.ProductRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Uygulama başlangıcında JSON dosyasından Person ve Product kayıtlarını yükler.
 * Kayıt varsa (Person: name, Product: shortname) günceller, yoksa ekler.
 */
@Component
@Order(0)
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements ApplicationRunner {

    private final PersonRepository personRepository;
    private final ProductRepository productRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionManagementService transactionManagementService;

    @Value("${app.seed.file:classpath:seed-data.json}")
    private Resource seedFile;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        if (!seedFile.exists()) {
            log.warn("Seed dosyası bulunamadı: {}", seedFile);
            return;
        }
        SeedData data;
        try (InputStream in = seedFile.getInputStream()) {
            data = JsonMapper.builder().build().readValue(in, SeedData.class);
        }
        seedPersons(data.persons() == null ? List.of() : data.persons());
        seedProducts(data.products() == null ? List.of() : data.products());
        seedTransactions(data.transactions() == null ? List.of() : data.transactions());
    }

    private void seedPersons(List<SeedData.PersonSeed> persons) {
        int added = 0;
        for (SeedData.PersonSeed p : persons) {
            if (p.name() == null || p.name().isBlank()) {
                log.warn("name boş olan person atlandı");
                continue;
            }
            if (personRepository.findByName(p.name()).isEmpty()) {
                personRepository.save(Person.builder().name(p.name()).build());
                added++;
            }
        }
        log.info("Seed: {} person eklendi ({} kayıt okundu)", added, persons.size());
    }

    private void seedProducts(List<SeedData.ProductSeed> products) {
        int added = 0, updated = 0;
        for (SeedData.ProductSeed s : products) {
            if (s.shortname() == null || s.shortname().isBlank()) {
                log.warn("shortname boş olan product atlandı: {}", s.name());
                continue;
            }
            Product product = productRepository.findByShortname(s.shortname()).orElse(null);
            if (product == null) {
                product = new Product();
                added++;
            } else {
                updated++;
            }
            product.setName(s.name());
            product.setShortname(s.shortname());
            product.setAmountType(s.amountType());
            product.setPriceTl(s.priceTl());
            product.setPriceDollar(s.priceDollar());
            productRepository.save(product);
        }
        log.info("Seed: {} product eklendi, {} güncellendi", added, updated);
    }

    /**
     * Transaction'lar tekrar eklenmesin diye sadece tablo boşsa yüklenir.
     * personName / productShortname, id'ye çevrilip addTransaction'a verilir (stok da güncellenir).
     */
    private void seedTransactions(List<SeedData.TransactionSeed> transactions) {
        if (transactions.isEmpty()) {
            return;
        }
        if (transactionRepository.count() > 0) {
            log.info("Seed: transaction tablosu boş değil, transaction seed atlandı");
            return;
        }
        for (SeedData.TransactionSeed s : transactions) {
            Person person = personRepository.findByName(s.personName())
                    .orElseThrow(() -> new IllegalStateException("Seed: person bulunamadı: " + s.personName()));
            Product product = productRepository.findByShortname(s.productShortname())
                    .orElseThrow(() -> new IllegalStateException("Seed: product bulunamadı: " + s.productShortname()));
            transactionManagementService.addTransaction(new CreateTransactionDto(
                    person.getId(), product.getId(), s.amount(), s.priceTl(), s.priceDollar(),
                    s.type(), s.transactionDate(), s.commission(), s.note()));
        }
        log.info("Seed: {} transaction eklendi", transactions.size());
    }
}
