package dev.kerim.fettahoglu.financial_helper_cli.dto;

import dev.kerim.fettahoglu.financial_helper_cli.entity.AmountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Rapordaki tek bir ürünün (varlığın) satırı. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SummaryRowDto {

    private Long productId;
    private String productName;
    private String productShortname;

    /** Güncel Fiyat (TL): Product.priceTl */
    private BigDecimal currentPriceTl;
    /** Güncel Değer (TL): mevcut stok x güncel fiyat */
    private BigDecimal currentValueTl;
    /** Alım: alım işlemlerindeki amount toplamı */
    private BigDecimal boughtAmount;
    /** Alım (TL): alım işlemlerindeki totalCostTl toplamı */
    private BigDecimal totalBoughtTl;
    /** Satış: satış işlemlerindeki amount toplamı */
    private BigDecimal soldAmount;
    /** Satış (TL): satış işlemlerindeki totalCostTl toplamı */
    private BigDecimal totalSoldTl;
    /** Mevcut Stok */
    private BigDecimal currentAmount;
    /** Stok Tipi */
    private AmountType amountType;
    /** Miktar Stok (TL): Stock.totalCostTl */
    private BigDecimal stockCostTl;
    /** Birim Maliyet (TL): Stock.medianCostTl */
    private BigDecimal unitCostTl;
    /** Kâr / Zarar (TL): Güncel Değer + Satış (TL) - Alım (TL) */
    private BigDecimal profitLossTl;
    /** Kâr / Zarar (%): Kâr-Zarar / Alım (TL); alım yoksa null */
    private BigDecimal profitLossPercent;

    @Builder.Default
    private List<SummaryTransactionDto> transactions = new ArrayList<>();
}
