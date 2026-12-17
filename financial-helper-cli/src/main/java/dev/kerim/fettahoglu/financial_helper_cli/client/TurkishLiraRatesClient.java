package dev.kerim.fettahoglu.financial_helper_cli.client;

import dev.kerim.fettahoglu.financial_helper_cli.dto.rates.RatesResponseDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * turkishlirarates.com kur servisi.
 * Örnek: GET https://turkishlirarates.com/data/v1/rates.json
 */
@FeignClient(name = "turkishLiraRatesClient", url = "${turkishlirarates.base-url}")
public interface TurkishLiraRatesClient {

    @GetMapping(value = "/data/v1/rates.json", produces = MediaType.APPLICATION_JSON_VALUE)
    RatesResponseDto getRates();
}
