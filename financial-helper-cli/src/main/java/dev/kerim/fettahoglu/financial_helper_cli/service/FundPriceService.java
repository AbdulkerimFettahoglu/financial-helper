package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.client.FonFiyatClient;
import dev.kerim.fettahoglu.financial_helper_cli.dto.FundPriceDto;
import dev.kerim.fettahoglu.financial_helper_cli.exception.FundNotFoundException;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class FundPriceService {

    private static final Locale TR = Locale.forLanguageTag("tr-TR");

    private final FonFiyatClient fonFiyatClient;

    /**
     * Fonun verilen tarihteki fiyatını getirir.
     *
     * @throws IllegalArgumentException tarih gelecekteyse
     * @throws FundNotFoundException    fon bulunamazsa (404)
     */
    public FundPriceDto getFundPrice(String fundCode, LocalDate date) {
        Objects.requireNonNull(fundCode, "fundCode boş olamaz");
        Objects.requireNonNull(date, "date boş olamaz");
        if (date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Gelecek tarih için fiyat sorgulanamaz: " + date);
        }

        String code = fundCode.trim().toUpperCase(TR);
        String raw;
        try {
            raw = fonFiyatClient.getPrice(code, date);
        } catch (FeignException.NotFound e) {
            throw new FundNotFoundException(code, e);
        }

        return FundPriceDto.builder()
                .fundCode(code)
                .date(date)
                .price(parsePrice(raw))
                .build();
    }

    /** "0,477236" gibi Türkçe formatlı değeri BigDecimal'e çevirir. */
    private BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("fonfiyat.com.tr boş yanıt döndü");
        }
        DecimalFormat format = new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(TR));
        format.setParseBigDecimal(true);
        try {
            return (BigDecimal) format.parse(raw.trim());
        } catch (ParseException e) {
            throw new IllegalStateException("Fiyat parse edilemedi: " + raw, e);
        }
    }
}
