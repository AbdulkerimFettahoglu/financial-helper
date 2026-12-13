package dev.kerim.fettahoglu.financial_helper_cli.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Bir kişiye ait rapor verisi: ürün satırları ve genel toplamlar. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SummaryReportDto {

    private Long personId;
    private String personName;
    private LocalDateTime generatedAt;

    @Builder.Default
    private List<SummaryRowDto> rows = new ArrayList<>();

    private BigDecimal totalCurrentValueTl;
    private BigDecimal totalBoughtTl;
    private BigDecimal totalSoldTl;
    private BigDecimal totalStockCostTl;
    private BigDecimal totalProfitLossTl;
    /** Toplam kâr/zarar / toplam alım; alım yoksa null */
    private BigDecimal totalProfitLossPercent;
}
