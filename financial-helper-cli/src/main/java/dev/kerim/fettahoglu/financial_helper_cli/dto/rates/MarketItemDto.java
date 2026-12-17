package dev.kerim.fettahoglu.financial_helper_cli.dto.rates;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** market.gold_silver[] ve market.currencies[] elemanı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class MarketItemDto {

    private String code;
    private LocalizedNameDto name;
    private String unit;
    private String currency;
    private BigDecimal buy;
    private BigDecimal sell;

    @JsonProperty("change_24h")
    private BigDecimal change24h;

    private OffsetDateTime time;
    private Boolean fresh;
    private Integer sources;
}
