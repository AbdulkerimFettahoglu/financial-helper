package dev.kerim.fettahoglu.financial_helper_cli.dto.rates;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/** TCMB gösterge niteliğindeki döviz kurları. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class TcmbDto {

    private String source;
    private OffsetDateTime bulletin;
    private List<TcmbCurrencyDto> currencies;
}
