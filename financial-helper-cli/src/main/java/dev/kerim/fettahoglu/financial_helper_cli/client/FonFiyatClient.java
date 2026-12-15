package dev.kerim.fettahoglu.financial_helper_cli.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.LocalDate;

/**
 * fonfiyat.com.tr fiyat servisi.
 * Örnek: GET https://fonfiyat.com.tr/fiyat/AFT/2024-10-09 -> "0,477236" (text/plain)
 */
@FeignClient(name = "fonFiyatClient", url = "${fonfiyat.base-url}")
public interface FonFiyatClient {

    @GetMapping(value = "/fiyat/{fundCode}/{date}", produces = MediaType.TEXT_PLAIN_VALUE)
    String getPrice(@PathVariable("fundCode") String fundCode,
                    @PathVariable("date") @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date);
}
