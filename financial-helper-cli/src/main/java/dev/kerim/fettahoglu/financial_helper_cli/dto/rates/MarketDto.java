package dev.kerim.fettahoglu.financial_helper_cli.dto.rates;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/** Serbest piyasa verileri (altın/gümüş ve dövizler). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class MarketDto {

    private String source;
    private String note;
    private OffsetDateTime updated;
    private OffsetDateTime checked;
    private String status;

    @JsonProperty("gold_silver")
    private List<MarketItemDto> goldSilver;

    private List<MarketItemDto> currencies;
}
