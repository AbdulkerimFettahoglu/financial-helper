package dev.kerim.fettahoglu.financial_helper_cli;

import dev.kerim.fettahoglu.financial_helper_cli.dto.CreateTransactionDto;
import dev.kerim.fettahoglu.financial_helper_cli.entity.*;
import dev.kerim.fettahoglu.financial_helper_cli.repo.PersonRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.ProductRepository;
import dev.kerim.fettahoglu.financial_helper_cli.repo.TransactionRepository;
import dev.kerim.fettahoglu.financial_helper_cli.service.PersonService;
import dev.kerim.fettahoglu.financial_helper_cli.service.TransactionManagementService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@SpringBootApplication
@RequiredArgsConstructor
public class FinancialHelperCliApplication {

	public static void main(String[] args) {
		SpringApplication.run(FinancialHelperCliApplication.class, args);
	}

	private final PersonService personService;
	private final ProductRepository productRepository;
	private final TransactionManagementService transactionManagementService;

	@PostConstruct
	private void postConstruct() {
		Person hatice = new Person();
		hatice = personService.savePerson("Hatice");
		Product yzg = new Product();
		yzg.setName("YZG");
		yzg.setShortname("YZG");
		yzg.setAmountType(AmountType.STOCK);
		yzg.setPriceTl(new BigDecimal(9.581238));
		yzg.setPriceDollar(BigDecimal.ONE);
		yzg = productRepository.save(yzg);
		CreateTransactionDto tx11 = new CreateTransactionDto(hatice.getId(), yzg.getId(),
				new BigDecimal(1325), new BigDecimal(4.896717), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2024,10,17), BigDecimal.ONE, "");
		CreateTransactionDto tx12 = new CreateTransactionDto(hatice.getId(), yzg.getId(),
				new BigDecimal(1471), new BigDecimal(4.879576), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2024,11,11), BigDecimal.ONE, "");
		CreateTransactionDto tx13 = new CreateTransactionDto(hatice.getId(), yzg.getId(),
				new BigDecimal(2796), new BigDecimal(9.758658), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2025,11,28), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx11);
		transactionManagementService.addTransaction(tx12);
		transactionManagementService.addTransaction(tx13);

		Product aft = new Product();
		aft.setName("AFT");
		aft.setShortname("AFT");
		aft.setAmountType(AmountType.STOCK);
		aft.setPriceTl(new BigDecimal(0.778476));
		aft.setPriceDollar(BigDecimal.ONE);
		aft = productRepository.save(aft);
		CreateTransactionDto tx21 = new CreateTransactionDto(hatice.getId(), aft.getId(),
				new BigDecimal(23417), new BigDecimal(0.853935), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,1,21), BigDecimal.ONE, "");
		CreateTransactionDto tx22 = new CreateTransactionDto(hatice.getId(), aft.getId(),
				new BigDecimal(23417), new BigDecimal(0.996821), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,5,20), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx21);
		transactionManagementService.addTransaction(tx22);

		Product afa = new Product();
		afa.setName("AFA");
		afa.setShortname("AFA");
		afa.setAmountType(AmountType.STOCK);
		afa.setPriceTl(new BigDecimal(1.208615));
		afa.setPriceDollar(BigDecimal.ONE);
		afa = productRepository.save(afa);
		CreateTransactionDto tx31 = new CreateTransactionDto(hatice.getId(), aft.getId(),
				new BigDecimal(27978), new BigDecimal(1.005857), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,1,22), BigDecimal.ONE, "");
		CreateTransactionDto tx32 = new CreateTransactionDto(hatice.getId(), aft.getId(),
				new BigDecimal(27978), new BigDecimal(1.166541), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,5,20), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx31);
		transactionManagementService.addTransaction(tx32);

		Product xau = new Product();
		xau.setName("XAU");
		xau.setShortname("XAU");
		xau.setAmountType(AmountType.GRAM);
		xau.setPriceTl(new BigDecimal(6208.45));
		xau.setPriceDollar(BigDecimal.ONE);
		xau = productRepository.save(xau);
		CreateTransactionDto tx41 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(2.97), new BigDecimal(2518.97), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2024,6,24), BigDecimal.ONE, "");
		CreateTransactionDto tx42 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(2.89), new BigDecimal(3460.20), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2025,3,24), BigDecimal.ONE, "");
		CreateTransactionDto tx43 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(3.46), new BigDecimal(4335.26), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2025,8,11), BigDecimal.ONE, "");
		CreateTransactionDto tx44 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(1.78), new BigDecimal(5617.97), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2025,11,18), BigDecimal.ONE, "");
		CreateTransactionDto tx45 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(0.92), new BigDecimal(6521.73), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,03,23), BigDecimal.ONE, "");
		CreateTransactionDto tx46 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(7.98), new BigDecimal(6754.73), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,05,22), BigDecimal.ONE, "");
		CreateTransactionDto tx47 = new CreateTransactionDto(hatice.getId(), xau.getId(),
				new BigDecimal(2.23), new BigDecimal(6726.45), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,10,19), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx41);
		transactionManagementService.addTransaction(tx42);
		transactionManagementService.addTransaction(tx43);
		transactionManagementService.addTransaction(tx44);
		transactionManagementService.addTransaction(tx45);
		transactionManagementService.addTransaction(tx46);
		transactionManagementService.addTransaction(tx47);

		Product tmg = new Product();
		tmg.setName("TMG");
		tmg.setShortname("TMG");
		tmg.setAmountType(AmountType.STOCK);
		tmg.setPriceTl(new BigDecimal(1.4139));
		tmg.setPriceDollar(BigDecimal.ONE);
		tmg = productRepository.save(tmg);
		CreateTransactionDto tx51 = new CreateTransactionDto(hatice.getId(), tmg.getId(),
				new BigDecimal(1000), new BigDecimal(2), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,12,1), BigDecimal.ONE, "");
		CreateTransactionDto tx52 = new CreateTransactionDto(hatice.getId(), tmg.getId(),
				new BigDecimal(500), new BigDecimal(1), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,12,2), BigDecimal.ONE, "");
		CreateTransactionDto tx53 = new CreateTransactionDto(hatice.getId(), tmg.getId(),
				new BigDecimal(250), new BigDecimal(3), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,12,3), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx51);
		transactionManagementService.addTransaction(tx52);
		transactionManagementService.addTransaction(tx53);

		Product iog = new Product();
		iog.setName("IOG");
		iog.setShortname("IOG");
		iog.setAmountType(AmountType.STOCK);
		iog.setPriceTl(new BigDecimal(10.28));
		iog.setPriceDollar(BigDecimal.ONE);
		iog = productRepository.save(iog);
		CreateTransactionDto tx61 = new CreateTransactionDto(hatice.getId(), iog.getId(),
				new BigDecimal(1500), new BigDecimal(10), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,12,1), BigDecimal.ONE, "");
		CreateTransactionDto tx62 = new CreateTransactionDto(hatice.getId(), iog.getId(),
				new BigDecimal(500), new BigDecimal(20), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,12,2), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx61);
		transactionManagementService.addTransaction(tx62);

		Product btc = new Product();
		btc.setName("BTC");
		btc.setShortname("BTC");
		btc.setAmountType(AmountType.COIN);
		btc.setPriceTl(new BigDecimal(47782));
		btc.setPriceDollar(BigDecimal.ONE);
		btc = productRepository.save(btc);
		CreateTransactionDto tx71 = new CreateTransactionDto(hatice.getId(), btc.getId(),
				new BigDecimal(1), new BigDecimal(45000), BigDecimal.ONE,
				TransactionType.BUY, LocalDate.of(2026,12,1), BigDecimal.ONE, "");
		CreateTransactionDto tx72 = new CreateTransactionDto(hatice.getId(), btc.getId(),
				new BigDecimal(1), new BigDecimal(20000), BigDecimal.ONE,
				TransactionType.SELL, LocalDate.of(2026,12,2), BigDecimal.ONE, "");
		transactionManagementService.addTransaction(tx71);
		transactionManagementService.addTransaction(tx72);

		transactionManagementService.writeSummaryReport(hatice);

		/*Person must = new Person();
		must = personService.savePerson("Mustafa");
		Person nur = new Person();
		nur = personService.savePerson("Nurettin");
		Product dollar = new Product();
		dollar.setName("Dolar");
		dollar.setShortname("USD");
		dollar.setAmountType(AmountType.CURRENCY);
		dollar.setPriceTl(new BigDecimal(43.33));
		dollar.setPriceDollar(BigDecimal.ONE);
		dollar = productRepository.save(dollar);
		Product turkishLira = new Product();
		turkishLira.setName("Türk Lirası");
		turkishLira.setShortname("TRY");
		turkishLira.setAmountType(AmountType.CURRENCY);
		turkishLira.setPriceTl(BigDecimal.ONE);
		turkishLira.setPriceDollar(new BigDecimal(0.023));
		turkishLira = productRepository.save(turkishLira);
		Product gold = new Product();
		gold.setName("Gram Altın");
		gold.setShortname("XAU-GR");
		gold.setAmountType(AmountType.GRAM);
		gold.setPriceTl(new BigDecimal(5985.73));
		gold.setPriceDollar(new BigDecimal(138.142));
		gold = productRepository.save(gold);
		Product tmg = new Product();
		tmg.setName("Gümüş Fon");
		tmg.setShortname("TMG");
		tmg.setAmountType(AmountType.STOCK);
		tmg.setPriceTl(new BigDecimal(5985.73));
		tmg.setPriceDollar(new BigDecimal(138.142));
		tmg = productRepository.save(tmg);

		// 40853 adet, 30000 tl => 30000/40853 = 0.73476 USD
		// 25953 adet, 20000 tl => 20000/25953 = 0.77035 USD
		// 17325 adet, 15000 tl => 15000/17325 = 0.86600 USD
		// 35760 adet, 34322,94 tl => 34322.94/35760 = 0.95968 USD

		CreateTransactionDto tx1 = new CreateTransactionDto(nur.getId(), tmg.getId(), new BigDecimal(40853), new BigDecimal(0.73476), BigDecimal.ONE, TransactionType.BUY, LocalDate.now());
		CreateTransactionDto tx2 = new CreateTransactionDto(nur.getId(), tmg.getId(), new BigDecimal(25953), new BigDecimal(0.77035), BigDecimal.ONE, TransactionType.BUY, LocalDate.now());
		CreateTransactionDto tx3 = new CreateTransactionDto(nur.getId(), tmg.getId(), new BigDecimal(17325), new BigDecimal(0.86600), BigDecimal.ONE, TransactionType.BUY, LocalDate.now());
		CreateTransactionDto tx4 = new CreateTransactionDto(nur.getId(), tmg.getId(), new BigDecimal(35760), new BigDecimal(0.95968), BigDecimal.ONE, TransactionType.SELL, LocalDate.now());
		transactionManagementService.addTransaction(tx1);
		transactionManagementService.addTransaction(tx2);
		transactionManagementService.addTransaction(tx3);
		transactionManagementService.addTransaction(tx4);*/

	}

}
