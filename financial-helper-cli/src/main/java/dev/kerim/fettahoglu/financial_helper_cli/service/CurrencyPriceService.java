package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.client.TurkishLiraRatesClient;
import dev.kerim.fettahoglu.financial_helper_cli.dto.rates.MarketItemDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.rates.RatesResponseDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.rates.TcmbCurrencyDto;
import dev.kerim.fettahoglu.financial_helper_cli.entity.Product;
import dev.kerim.fettahoglu.financial_helper_cli.repo.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * turkishlirarates.com'dan gram altın, USD ve EUR fiyatlarını çekip
 * ilgili Product kayıtlarının priceTl alanını günceller.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurrencyPriceService {

    /** API'deki gram altın kodu (market.gold_silver[].code). */
    private static final String API_GOLD_GRAM_CODE = "XAU_GRAM";
    /** Sistemdeki gram altın Product shortname'i. */
    private static final String PRODUCT_GOLD_SHORTNAME = "XAU";

    private static final String USD = "USD";
    private static final String EUR = "EUR";

    private final TurkishLiraRatesClient turkishLiraRatesClient;
    private final ProductRepository productRepository;

    @Transactional
    public void updatePrices() {
        RatesResponseDto rates = turkishLiraRatesClient.getRates();
        if (rates == null) {
            throw new IllegalStateException("turkishlirarates.com boş yanıt döndü");
        }

        findGoldBuy(rates, API_GOLD_GRAM_CODE)
                .ifPresentOrElse(price -> updateProductPrice(PRODUCT_GOLD_SHORTNAME, price),
                        () -> log.warn("API yanıtında {} bulunamadı", API_GOLD_GRAM_CODE));

        for (String code : List.of(USD, EUR)) {
            findTcmbForexBuy(rates, code)
                    .ifPresentOrElse(price -> updateProductPrice(code, price),
                            () -> log.warn("API yanıtında TCMB {} kuru bulunamadı", code));
        }
    }

    private Optional<BigDecimal> findGoldBuy(RatesResponseDto rates, String code) {
        if (rates.getMarket() == null || rates.getMarket().getGoldSilver() == null) {
            return Optional.empty();
        }
        return rates.getMarket().getGoldSilver().stream()
                .filter(item -> code.equals(item.getCode()))
                .map(MarketItemDto::getBuy)
                .filter(java.util.Objects::nonNull)
                .findFirst();
    }

    private Optional<BigDecimal> findTcmbForexBuy(RatesResponseDto rates, String code) {
        if (rates.getTcmb() == null || rates.getTcmb().getCurrencies() == null) {
            return Optional.empty();
        }
        return rates.getTcmb().getCurrencies().stream()
                .filter(item -> code.equals(item.getCode()))
                .map(TcmbCurrencyDto::getForexBuy)
                .filter(java.util.Objects::nonNull)
                .findFirst();
    }

    private void updateProductPrice(String shortname, BigDecimal priceTl) {
        productRepository.findByShortname(shortname).ifPresentOrElse(product -> {
            product.setPriceTl(priceTl);
            productRepository.save(product);
            log.info("{} fiyatı güncellendi: {} TL", shortname, priceTl);
        }, () -> log.warn("Product bulunamadı: {}", shortname));
    }
}
