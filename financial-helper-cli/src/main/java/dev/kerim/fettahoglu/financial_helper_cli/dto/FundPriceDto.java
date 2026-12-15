package dev.kerim.fettahoglu.financial_helper_cli.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Bir fonun belirli bir tarihteki fiyatı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FundPriceDto {

    private String fundCode;
    private LocalDate date;
    private BigDecimal price;
}
