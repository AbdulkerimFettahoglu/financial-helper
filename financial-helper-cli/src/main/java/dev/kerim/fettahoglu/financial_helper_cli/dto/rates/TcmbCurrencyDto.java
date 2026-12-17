package dev.kerim.fettahoglu.financial_helper_cli.dto.rates;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** tcmb.currencies[] elemanı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class TcmbCurrencyDto {

    private String code;
    private LocalizedNameDto name;

    @JsonProperty("forex_buy")
    private BigDecimal forexBuy;

    @JsonProperty("forex_sell")
    private BigDecimal forexSell;
}
