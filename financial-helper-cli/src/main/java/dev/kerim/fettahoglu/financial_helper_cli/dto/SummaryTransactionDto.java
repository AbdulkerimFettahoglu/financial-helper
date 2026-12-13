package dev.kerim.fettahoglu.financial_helper_cli.dto;

import dev.kerim.fettahoglu.financial_helper_cli.entity.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Rapordaki işlem geçmişi satırı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SummaryTransactionDto {

    private TransactionType type;
    private LocalDateTime date;
    private BigDecimal amount;
    private BigDecimal priceTl;
    private BigDecimal totalTl;
    private BigDecimal commission;
    private String note;
}
