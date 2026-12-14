package dev.kerim.fettahoglu.financial_helper_cli.dto;

import dev.kerim.fettahoglu.financial_helper_cli.entity.AmountType;

import dev.kerim.fettahoglu.financial_helper_cli.entity.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SeedData(List<PersonSeed> persons, List<ProductSeed> products,
                       List<TransactionSeed> transactions) {

    public record PersonSeed(String name) {
    }

    public record ProductSeed(String name, String shortname, AmountType amountType,
                              BigDecimal priceTl, BigDecimal priceDollar) {
    }

    /** personName -> Person.name, productShortname -> Product.shortname */
    public record TransactionSeed(String personName, String productShortname, BigDecimal amount,
                                  BigDecimal priceTl, BigDecimal priceDollar, TransactionType type,
                                  LocalDate transactionDate, BigDecimal commission, String note) {
    }
}
