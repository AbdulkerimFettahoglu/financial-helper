package dev.kerim.fettahoglu.financial_helper_cli.dto.rates;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** turkishlirarates.com /data/v1/rates.json kök yanıtı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RatesResponseDto {

    private String api;
    private String docs;
    private AttributionDto attribution;
    private OffsetDateTime generated;
    private MarketDto market;
    private TcmbDto tcmb;
}
