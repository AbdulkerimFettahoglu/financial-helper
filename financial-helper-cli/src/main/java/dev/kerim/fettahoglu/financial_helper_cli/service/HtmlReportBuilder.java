package dev.kerim.fettahoglu.financial_helper_cli.service;

import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryReportDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryRowDto;
import dev.kerim.fettahoglu.financial_helper_cli.dto.SummaryTransactionDto;
import dev.kerim.fettahoglu.financial_helper_cli.entity.AmountType;
import dev.kerim.fettahoglu.financial_helper_cli.entity.TransactionType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * {@link SummaryReportDto} verisinden tek dosyalık (Bootstrap + Google Charts) HTML raporu üretir.
 */
@Service
public class HtmlReportBuilder {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final int COLUMN_COUNT = 13;

    private static final String STYLE = """
            :root {
                --sinch-deep-navy: #0A273D; --sinch-navy: #1B3E65; --sinch-yellow: #FFBE3C;
                --sinch-teal: #059688; --sinch-deep-teal: #007171; --sinch-mint: #DCEDE1;
                --sinch-blue: #3AA7EA; --sinch-pale-blue: #DEF2FF; --sinch-deep-red: #D13D42;
                --bs-body-color: #0A273D; --bs-body-bg: #F8F8F8; --bs-heading-color: #0A273D;
                --bs-primary: #059688; --bs-primary-rgb: 5, 150, 136;
                --bs-info: #3AA7EA; --bs-info-rgb: 58, 167, 234;
                --bs-success: #007171; --bs-success-rgb: 0, 113, 113;
                --bs-danger: #D13D42; --bs-danger-rgb: 209, 61, 66;
                --bs-warning: #FFBE3C; --bs-warning-rgb: 255, 190, 60;
                --bs-border-color: #E0E0E0;
            }
            .report-hero { background: linear-gradient(135deg, var(--sinch-deep-navy) 0%, var(--sinch-navy) 100%); border-left: 5px solid var(--sinch-yellow); }
            .hero-meta-pill { background-color: rgba(255,255,255,.12); border: 1px solid rgba(255,255,255,.22); color: #FFF; }
            .kpi-card-navy { border-top-color: var(--sinch-navy) !important; }
            .tabular-nums { font-variant-numeric: tabular-nums; }
            .report-table { --bs-table-bg: #FFF; --bs-table-color: #0A273D; --bs-table-striped-bg: rgba(220,237,225,.45);
                --bs-table-hover-bg: var(--sinch-pale-blue); --bs-table-border-color: #E0E0E0; }
            .report-table thead th { background-color: var(--sinch-deep-navy); color: #FFF; border-bottom: 2px solid var(--sinch-teal); font-weight: 600; white-space: nowrap; }
            .report-table tfoot tr { --bs-table-bg: var(--sinch-mint); border-top: 2px solid var(--sinch-teal); }
            .product-ticker { background-color: var(--sinch-pale-blue); color: var(--sinch-deep-navy); font-weight: 600; }
            .product-row { cursor: pointer; }
            .product-row:focus-visible { outline: 2px solid var(--sinch-teal); outline-offset: -2px; }
            .tx-count-badge { background-color: var(--sinch-mint); color: var(--sinch-deep-navy); font-weight: 500; }
            .amount-type-badge { background-color: #FCECCB; color: var(--sinch-deep-navy); font-weight: 600; }
            .tx-modal-header { background: linear-gradient(135deg, var(--sinch-deep-navy) 0%, var(--sinch-navy) 100%); border-bottom: 3px solid var(--sinch-yellow); color: #FFF; }
            .tx-summary-tile { background-color: #F8F8F8; border: 1px solid #E0E0E0; border-top: 3px solid var(--sinch-teal); }
            .tx-type-badge { font-size: .8em; font-weight: 600; min-width: 4.75rem; }
            .tx-type-buy { background-color: var(--sinch-deep-teal); color: #FFF; }
            .tx-type-sell { background-color: var(--sinch-deep-red); color: #FFF; }
            .btn-sinch-close { --bs-btn-color: #FFF; --bs-btn-bg: var(--sinch-deep-navy); --bs-btn-border-color: var(--sinch-deep-navy);
                --bs-btn-hover-color: #FFF; --bs-btn-hover-bg: var(--sinch-navy); --bs-btn-hover-border-color: var(--sinch-navy); }
            .profit-loss-badge { font-size: .85em; font-weight: 600; min-width: 6.25rem; }
            .profit-loss-positive { background-color: var(--sinch-deep-teal); color: #FFF; }
            .profit-loss-negative { background-color: var(--sinch-deep-red); color: #FFF; }
            .profit-loss-neutral { background-color: #F2F2F2; color: var(--sinch-deep-navy); border: 1px solid #CCC; }
            .report-note { background-color: var(--sinch-pale-blue); border-left: 4px solid var(--sinch-blue); color: var(--sinch-deep-navy); }
            #portfolio-stock-chart { min-height: 340px; }
            """;

    public String build(SummaryReportDto report) {
        List<SummaryRowDto> rows = report.getRows();
        long activeCount = rows.stream().filter(r -> r.getCurrentAmount().signum() > 0).count();
        boolean hasCurrentStock = report.getTotalCurrentValueTl().signum() > 0;
        String name = escapeHtml(report.getPersonName());

        StringBuilder html = new StringBuilder(32_768);
        appendHead(html, name);
        html.append("<body class=\"bg-light\">\n    <main class=\"container-fluid px-3 px-lg-4 py-4\">\n");
        appendHero(html, report, name, rows.size(), activeCount);
        appendKpiCards(html, report, activeCount);
        appendChartSection(html, report, hasCurrentStock);
        appendProductsTable(html, report);
        html.append("""
                        <aside class="report-note rounded-3 p-3 small" aria-label="Hesaplama notları">
                            <span class="badge bg-info text-dark fw-semibold me-2">Bilgi</span>
                            Güncel değer = mevcut stok × güncel fiyat. Kâr/zarar = güncel değer + toplam satış − toplam alım;
                            yüzdesi bu tutarın toplam alıma oranıdır. Miktar stok ve birim maliyet Stock kaydından alınır.
                            Tüm parasal değerler TL cinsindendir.
                        </aside>
                    </main>
                """);
        appendTransactionModals(html, rows);
        html.append("    <script src=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js\" ")
                .append("integrity=\"sha384-YvpcrYf0tY3lHB60NNkmXc5s9fDVZLESaAA55NDzOxhy9GkcIdslK1eN7N6jIeHz\" crossorigin=\"anonymous\"></script>\n")
                .append("""
                            <script>
                                document.querySelectorAll('.product-row').forEach(function (row) {
                                    row.addEventListener('keydown', function (event) {
                                        if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); row.click(); }
                                    });
                                });
                            </script>
                        """);
        if (hasCurrentStock) {
            appendChartScript(html, rows);
        }
        return html.append("</body>\n</html>\n").toString();
    }

    private void appendHead(StringBuilder html, String escapedName) {
        html.append("<!doctype html>\n<html lang=\"tr\">\n<head>\n")
                .append("    <meta charset=\"UTF-8\">\n")
                .append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("    <title>").append(escapedName).append(" - Finansal Özet Raporu</title>\n")
                .append("    <link href=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css\" rel=\"stylesheet\" ")
                .append("integrity=\"sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH\" crossorigin=\"anonymous\">\n")
                .append("    <script src=\"https://www.gstatic.com/charts/loader.js\"></script>\n")
                .append("    <style>\n").append(STYLE).append("    </style>\n</head>\n");
    }

    private void appendHero(StringBuilder html, SummaryReportDto report, String name, int productCount, long activeCount) {
        html.append("        <header class=\"report-hero text-white rounded-3 p-4 p-lg-5 mb-4 shadow-sm\">\n")
                .append("            <div class=\"d-flex flex-column flex-lg-row justify-content-between align-items-lg-end gap-3\">\n")
                .append("                <div>\n")
                .append("                    <span class=\"badge rounded-pill bg-warning text-dark fw-semibold mb-2\">Portföy Özeti</span>\n")
                .append("                    <h1 class=\"h2 text-white mb-1\">").append(name).append(" için finansal özet</h1>\n")
                .append("                    <p class=\"text-white-50 mb-0\">Stok pozisyonları, maliyet dağılımı ve kâr/zarar raporu</p>\n")
                .append("                </div>\n")
                .append("                <div class=\"d-flex flex-wrap gap-2\">\n")
                .append("                    <span class=\"badge rounded-pill hero-meta-pill fw-normal px-3 py-2\">Oluşturulma: ")
                .append(report.getGeneratedAt().format(DATE_FORMAT)).append("</span>\n")
                .append("                    <span class=\"badge rounded-pill hero-meta-pill fw-normal px-3 py-2\">")
                .append(productCount).append(" ürün · ").append(activeCount).append(" aktif stok</span>\n")
                .append("                </div>\n            </div>\n        </header>\n");
    }

    private void appendKpiCards(StringBuilder html, SummaryReportDto report, long activeCount) {
        html.append("        <section class=\"row row-cols-1 row-cols-sm-2 row-cols-xl-5 g-3 mb-4\" aria-label=\"Portföy özeti\">\n");
        appendCard(html, "Toplam alış", formatCurrency(report.getTotalBoughtTl()), "border-primary", "Tüm alış işlemlerinin toplamı");
        appendCard(html, "Toplam satış", formatCurrency(report.getTotalSoldTl()), "border-info", "Tüm satış işlemlerinin toplamı");
        appendCard(html, "Güncel değer", formatCurrency(report.getTotalCurrentValueTl()), "kpi-card-navy", activeCount + " aktif yatırım aracında");
        appendCard(html, "Stok maliyeti", formatCurrency(report.getTotalStockCostTl()), "border-warning", "Kayıtlı stokların maliyet toplamı");
        html.append("            <div class=\"col\">\n")
                .append("                <div class=\"card h-100 shadow-sm border-0 border-top border-4 border-success\">\n")
                .append("                    <div class=\"card-body\">\n")
                .append("                        <h2 class=\"h6 card-title text-secondary mb-2\">Toplam kâr / zarar</h2>\n")
                .append("                        <p class=\"fs-4 fw-bold tabular-nums mb-1\">").append(formatSignedAmount(report.getTotalProfitLossTl())).append(" TL</p>\n")
                .append("                        <p class=\"small mb-0\">").append(formatPercentBadge(report.getTotalProfitLossPercent())).append("</p>\n")
                .append("                    </div>\n                </div>\n            </div>\n")
                .append("        </section>\n");
    }

    private void appendChartSection(StringBuilder html, SummaryReportDto report, boolean hasCurrentStock) {
        html.append("        <section class=\"card rounded-3 shadow-sm border mb-4\" aria-labelledby=\"portfolio-chart-heading\">\n")
                .append("            <div class=\"card-header bg-white border-bottom py-3 d-flex flex-wrap justify-content-between align-items-center gap-2\">\n")
                .append("                <h2 id=\"portfolio-chart-heading\" class=\"h5 mb-0\">Ürün bazında güncel değer (TL)</h2>\n")
                .append("                <span class=\"badge rounded-pill product-ticker px-3 py-2 tabular-nums\">Güncel değer: ")
                .append(formatCurrency(report.getTotalCurrentValueTl())).append("</span>\n")
                .append("            </div>\n            <div class=\"card-body\">\n");
        if (hasCurrentStock) {
            html.append("                <div id=\"portfolio-stock-chart\" role=\"img\" aria-label=\"Ürünlere göre güncel değerleri gösteren halka grafik\"></div>\n");
        } else {
            html.append("                <p class=\"text-secondary mb-0\">Grafikte gösterilecek güncel değer bulunmuyor.</p>\n");
        }
        html.append("            </div>\n        </section>\n");
    }

    private void appendProductsTable(StringBuilder html, SummaryReportDto report) {
        html.append("        <section class=\"card rounded-3 shadow-sm border mb-4\" aria-labelledby=\"products-heading\">\n")
                .append("            <div class=\"card-header bg-white border-bottom py-3 d-flex flex-wrap justify-content-between align-items-center gap-2\">\n")
                .append("                <h2 id=\"products-heading\" class=\"h5 mb-0\">Yatırım varlıklarım (").append(report.getRows().size()).append(")</h2>\n")
                .append("                <span class=\"small text-secondary\">İşlem geçmişi için bir satıra tıklayın · Tüm parasal değerler TL cinsindendir</span>\n")
                .append("            </div>\n            <div class=\"card-body p-0\">\n                <div class=\"table-responsive\">\n")
                .append("                    <table class=\"table table-striped table-hover align-middle report-table mb-0\">\n")
                .append("                        <thead>\n                            <tr>\n");
        appendTh(html, "Varlık", "ps-3");
        for (String title : new String[]{"Güncel Fiyat (TL)", "Güncel Değer (TL)", "Alım", "Alım (TL)", "Satış", "Satış (TL)", "Mevcut Stok"}) {
            appendTh(html, title, "text-end");
        }
        appendTh(html, "Stok Tipi", "");
        for (String title : new String[]{"Miktar Stok (TL)", "Birim Maliyet (TL)", "Kâr / Zarar (TL)"}) {
            appendTh(html, title, "text-end");
        }
        appendTh(html, "Kâr / Zarar (%)", "text-end pe-3");
        html.append("                            </tr>\n                        </thead>\n                        <tbody>\n");

        if (report.getRows().isEmpty()) {
            html.append("                            <tr><td colspan=\"").append(COLUMN_COUNT)
                    .append("\" class=\"text-center text-secondary py-4\">Bu kişi için ürün veya işlem kaydı bulunamadı.</td></tr>\n");
        }
        List<SummaryRowDto> rows = report.getRows();
        for (int i = 0; i < rows.size(); i++) {
            appendProductRow(html, rows.get(i), modalId(rows.get(i), i));
        }

        html.append("                        </tbody>\n                        <tfoot>\n                            <tr>\n")
                .append("                                <th colspan=\"").append(COLUMN_COUNT - 2)
                .append("\" scope=\"row\" class=\"ps-3 py-3\">Toplam kâr/zarar (güncel değer + satış − alım, TL)</th>\n")
                .append("                                <td class=\"text-end fw-semibold tabular-nums py-3\">").append(formatSignedAmount(report.getTotalProfitLossTl())).append("</td>\n")
                .append("                                <td class=\"text-end pe-3 tabular-nums py-3\">").append(formatPercentBadge(report.getTotalProfitLossPercent())).append("</td>\n")
                .append("                            </tr>\n                        </tfoot>\n                    </table>\n")
                .append("                </div>\n            </div>\n        </section>\n");
    }

    private void appendProductRow(StringBuilder html, SummaryRowDto row, String modalId) {
        html.append("                            <tr class=\"product-row\" role=\"button\" tabindex=\"0\" data-bs-toggle=\"modal\" data-bs-target=\"#")
                .append(modalId).append("\" aria-label=\"").append(escapeHtml(row.getProductName())).append(" işlem geçmişini görüntüle\">\n")
                .append("                                <th scope=\"row\" class=\"ps-3\">\n")
                .append("                                    <span class=\"fw-semibold\">").append(escapeHtml(row.getProductName())).append("</span>\n")
                .append("                                    <span class=\"badge rounded-pill product-ticker ms-1\">").append(escapeHtml(row.getProductShortname())).append("</span>\n")
                .append("                                    <span class=\"badge rounded-pill tx-count-badge ms-1\">").append(row.getTransactions().size()).append(" işlem</span>\n")
                .append("                                </th>\n");
        appendTd(html, format(row.getCurrentPriceTl()), "");
        appendTd(html, format(row.getCurrentValueTl()), "fw-medium");
        appendTd(html, format(row.getBoughtAmount()), "");
        appendTd(html, format(row.getTotalBoughtTl()), "");
        appendTd(html, format(row.getSoldAmount()), "");
        appendTd(html, format(row.getTotalSoldTl()), "");
        appendTd(html, format(row.getCurrentAmount()), "fw-medium");
        html.append("                                <td class=\"text-nowrap\">").append(formatAmountTypeBadge(row.getAmountType())).append("</td>\n");
        appendTd(html, format(row.getStockCostTl()), "");
        appendTd(html, format(row.getUnitCostTl()), "");
        appendTd(html, formatSignedAmount(row.getProfitLossTl()), "");
        html.append("                                <td class=\"text-end pe-3 tabular-nums\">").append(formatPercentBadge(row.getProfitLossPercent())).append("</td>\n")
                .append("                            </tr>\n");
    }

    private void appendTransactionModals(StringBuilder html, List<SummaryRowDto> rows) {
        for (int i = 0; i < rows.size(); i++) {
            SummaryRowDto row = rows.get(i);
            String modalId = modalId(row, i);
            String titleId = modalId + "-label";
            html.append("    <div class=\"modal fade\" id=\"").append(modalId).append("\" tabindex=\"-1\" aria-labelledby=\"")
                    .append(titleId).append("\" aria-hidden=\"true\">\n")
                    .append("        <div class=\"modal-dialog modal-xl modal-dialog-centered modal-dialog-scrollable\">\n")
                    .append("            <div class=\"modal-content border-0 shadow\">\n")
                    .append("                <div class=\"modal-header tx-modal-header\">\n                    <div>\n")
                    .append("                        <span class=\"badge rounded-pill bg-warning text-dark fw-semibold mb-1\">İşlem Geçmişi</span>\n")
                    .append("                        <h3 class=\"modal-title h5 text-white mb-0\" id=\"").append(titleId).append("\">")
                    .append(escapeHtml(row.getProductName()))
                    .append(" <span class=\"badge rounded-pill hero-meta-pill fw-normal ms-1\">").append(escapeHtml(row.getProductShortname())).append("</span></h3>\n")
                    .append("                    </div>\n")
                    .append("                    <button type=\"button\" class=\"btn-close btn-close-white\" data-bs-dismiss=\"modal\" aria-label=\"Kapat\"></button>\n")
                    .append("                </div>\n                <div class=\"modal-body\">\n")
                    .append("                    <div class=\"row row-cols-2 row-cols-md-4 g-2 mb-3\">\n");
            appendTile(html, "Toplam alış", formatCurrency(row.getTotalBoughtTl()));
            appendTile(html, "Toplam satış", formatCurrency(row.getTotalSoldTl()));
            appendTile(html, "Mevcut stok", format(row.getCurrentAmount())
                    + (row.getAmountType() == null ? "" : " " + row.getAmountType().name()));
            appendTile(html, "Birim maliyet", formatCurrency(row.getUnitCostTl()));
            html.append("                    </div>\n");

            if (row.getTransactions().isEmpty()) {
                html.append("                    <p class=\"text-secondary text-center py-4 mb-0\">Bu yatırım aracı için kayıtlı işlem bulunamadı.</p>\n");
            } else {
                html.append("                    <div class=\"table-responsive\">\n")
                        .append("                        <table class=\"table table-striped table-hover align-middle report-table mb-0\">\n")
                        .append("                            <thead>\n                                <tr>\n");
                appendTh(html, "Tarih", "ps-3");
                appendTh(html, "İşlem", "");
                appendTh(html, "Miktar", "text-end");
                appendTh(html, "Birim fiyat (TL)", "text-end");
                appendTh(html, "Toplam tutar (TL)", "text-end");
                appendTh(html, "Komisyon", "text-end");
                appendTh(html, "Not", "pe-3");
                html.append("                                </tr>\n                            </thead>\n                            <tbody>\n");
                for (SummaryTransactionDto tx : row.getTransactions()) {
                    html.append("                                <tr>\n")
                            .append("                                    <td class=\"ps-3 tabular-nums text-nowrap\">")
                            .append(tx.getDate() == null ? "—" : tx.getDate().format(DATE_FORMAT)).append("</td>\n")
                            .append("                                    <td>").append(formatTypeBadge(tx.getType())).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums\">").append(format(tx.getAmount())).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums\">").append(format(tx.getPriceTl())).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums fw-medium\">").append(format(tx.getTotalTl())).append("</td>\n")
                            .append("                                    <td class=\"text-end tabular-nums\">").append(tx.getCommission() == null ? "—" : format(tx.getCommission())).append("</td>\n")
                            .append("                                    <td class=\"pe-3\">").append(tx.getNote() == null || tx.getNote().isBlank() ? "—" : escapeHtml(tx.getNote())).append("</td>\n")
                            .append("                                </tr>\n");
                }
                html.append("                            </tbody>\n                        </table>\n                    </div>\n");
            }
            html.append("                </div>\n")
                    .append("                <div class=\"modal-footer bg-light d-flex justify-content-between align-items-center\">\n")
                    .append("                    <span class=\"small text-secondary\">Toplam ").append(row.getTransactions().size()).append(" işlem listeleniyor</span>\n")
                    .append("                    <button type=\"button\" class=\"btn btn-sinch-close btn-sm px-3\" data-bs-dismiss=\"modal\">Kapat</button>\n")
                    .append("                </div>\n            </div>\n        </div>\n    </div>\n");
        }
    }

    private void appendChartScript(StringBuilder html, List<SummaryRowDto> rows) {
        html.append("    <script>\n")
                .append("        google.charts.load('current', { packages: ['corechart'] });\n")
                .append("        google.charts.setOnLoadCallback(drawPortfolioStockChart);\n")
                .append("        function drawPortfolioStockChart() {\n")
                .append("            const data = google.visualization.arrayToDataTable([\n")
                .append("                ['Ürün', 'Güncel değer (TL)']");
        for (SummaryRowDto row : rows) {
            if (row.getCurrentValueTl().signum() <= 0) {
                continue;
            }
            String label = Objects.toString(row.getProductName(), "") + " (" + Objects.toString(row.getProductShortname(), "") + ")";
            html.append(",\n                ['").append(escapeJavaScript(label)).append("', ")
                    .append(row.getCurrentValueTl().toPlainString()).append("]");
        }
        html.append("""

                    ]);
                    const chart = new google.visualization.PieChart(document.getElementById('portfolio-stock-chart'));
                    chart.draw(data, {
                        pieHole: 0.45, backgroundColor: 'transparent', pieSliceBorderColor: '#FFFFFF',
                        chartArea: { left: 16, top: 16, width: '94%', height: '86%' },
                        legend: { position: 'right', textStyle: { color: '#0A273D', fontSize: 13 } },
                        tooltip: { text: 'both' },
                        colors: ['#059688', '#1B3E65', '#3AA7EA', '#FFBE3C', '#007171', '#63B9A4', '#6EBBEE', '#FFCF6E', '#A7D5C2', '#B2DDF8']
                    });
                }
                window.addEventListener('resize', drawPortfolioStockChart);
            </script>
        """);
    }

    // ---- mainPage.html görünümlü rapor ----

    private static final String[] COIN_COLORS = {
            "#f7931a", "#3b82f6", "#8b5cf6", "#eab308", "#06b6d4", "#10b981", "#f97316", "#ef4444", "#64748b", "#ec4899"};

    private static final String MAIN_PAGE_EXTRA_STYLE = """
            body { align-items: flex-start; }
            .app-header .person-chip { font-size: 13px; font-weight: 600; color: var(--text-muted); background: #f1f5f9;
                border: 1px solid var(--border-color); padding: 6px 12px; border-radius: 999px; }
            .badge-red { display: inline-flex; align-items: center; font-size: 12px; font-weight: 600; color: #dc2626;
                background-color: #fef2f2; padding: 2px 8px; border-radius: 6px; width: fit-content; }
            .badge-neutral { display: inline-flex; align-items: center; font-size: 12px; font-weight: 600; color: var(--text-muted);
                background-color: #f1f5f9; padding: 2px 8px; border-radius: 6px; width: fit-content; }
            .num { white-space: nowrap; font-variant-numeric: tabular-nums; }
            .muted { color: var(--text-muted); }
            .empty-row td { text-align: center; color: var(--text-muted); padding: 32px; }
            tfoot td, tfoot th { background-color: #f8fafc; font-weight: 700; border-top: 2px solid var(--border-color); }
            tfoot th { text-transform: none; font-size: 13px; color: var(--text-main); }
            .history-empty { text-align: center; color: var(--text-muted); padding: 24px; }
            .footnote { font-size: 12px; color: var(--text-muted); }
            @media (max-width: 1100px) { .summary-row { grid-template-columns: repeat(2, 1fr); } }
            """;

    private static String mainPageCss;

    /**
     * {@code aiFolder/mainPage.html} arayüzünün aynısı görünümde, tek dosyalık (harici JS/CSS kütüphanesi gerektirmeyen)
     * HTML raporu üretir. Stil {@code report/main-page.css} kaynağından yüklenir; işlem geçmişi "Detaylar" modalında gösterilir.
     */
    public String buildMainPage(SummaryReportDto report) {
        List<SummaryRowDto> rows = report.getRows();
        String name = escapeHtml(report.getPersonName());
        long activeCount = rows.stream().filter(r -> r.getCurrentAmount().signum() > 0).count();

        StringBuilder html = new StringBuilder(32_768);
        html.append("<!DOCTYPE html>\n<html lang=\"tr\">\n<head>\n")
                .append("    <meta charset=\"UTF-8\">\n")
                .append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n")
                .append("    <title>").append(name).append(" - Yatırım Portföyü Raporu</title>\n")
                .append("    <link href=\"https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap\" rel=\"stylesheet\">\n")
                .append("    <style>\n").append(loadMainPageCss()).append("\n").append(MAIN_PAGE_EXTRA_STYLE).append("    </style>\n</head>\n<body>\n")
                .append("    <div class=\"desktop-window\">\n")
                .append("        <div class=\"app-header\">\n")
                .append("            <div class=\"brand\">\n                <div class=\"logo-icon\">~</div>\n")
                .append("                <span class=\"brand-name\">Financial Helper</span>\n            </div>\n")
                .append("            <div class=\"header-actions\">\n")
                .append("                <span class=\"person-chip\">").append(name).append("</span>\n")
                .append("                <span class=\"person-chip\">Oluşturulma: ").append(report.getGeneratedAt().format(DATE_FORMAT)).append("</span>\n")
                .append("            </div>\n        </div>\n")
                .append("        <div class=\"app-content\">\n");

        appendMainSummaryCards(html, report, activeCount);

        html.append("            <div class=\"table-toolbar\">\n")
                .append("                <h2 class=\"section-title\">Yatırım Varlıklarım (").append(rows.size()).append(")</h2>\n")
                .append("                <span class=\"footnote\">Tüm parasal değerler TL cinsindendir</span>\n")
                .append("            </div>\n")
                .append("            <div class=\"table-container\">\n                <table>\n                    <thead>\n                        <tr>\n");
        for (String title : new String[]{"Varlık", "Güncel Fiyat (TL)", "Güncel Değer (TL)", "Alım", "Alım (TL)", "Satış", "Satış (TL)",
                "Mevcut Stok", "Stok Tipi", "Miktar Stok (TL)", "Birim Maliyet (TL)", "Kâr / Zarar (TL)", "Kâr / Zarar (%)", "İşlemler"}) {
            html.append("                            <th>").append(title).append("</th>\n");
        }
        html.append("                        </tr>\n                    </thead>\n                    <tbody>\n");
        if (rows.isEmpty()) {
            html.append("                        <tr class=\"empty-row\"><td colspan=\"14\">Bu kişi için ürün veya işlem kaydı bulunamadı.</td></tr>\n");
        }
        for (int i = 0; i < rows.size(); i++) {
            appendMainRow(html, rows.get(i), modalId(rows.get(i), i));
        }
        html.append("                    </tbody>\n                    <tfoot>\n                        <tr>\n")
                .append("                            <th colspan=\"3\">Toplam</th>\n")
                .append("                            <td></td>\n")
                .append("                            <td class=\"num\">").append(format(report.getTotalBoughtTl())).append("</td>\n")
                .append("                            <td></td>\n")
                .append("                            <td class=\"num\">").append(format(report.getTotalSoldTl())).append("</td>\n")
                .append("                            <td colspan=\"2\"></td>\n")
                .append("                            <td class=\"num\">").append(format(report.getTotalStockCostTl())).append("</td>\n")
                .append("                            <td></td>\n")
                .append("                            <td class=\"num ").append(trendClass(report.getTotalProfitLossTl())).append("\">")
                .append(signedText(report.getTotalProfitLossTl())).append("</td>\n")
                .append("                            <td class=\"num ").append(trendClass(report.getTotalProfitLossPercent())).append("\">")
                .append(signedPercentText(report.getTotalProfitLossPercent())).append("</td>\n")
                .append("                            <td></td>\n")
                .append("                        </tr>\n                    </tfoot>\n")
                .append("                </table>\n            </div>\n")
                .append("            <p class=\"footnote\">Güncel değer = mevcut stok × güncel fiyat · Kâr/zarar = güncel değer + toplam satış − toplam alım · ")
                .append("Yüzde, kâr/zararın toplam alıma oranıdır.</p>\n")
                .append("        </div>\n    </div>\n\n");

        appendMainDetailsModal(html);
        appendMainScript(html, rows);
        return html.append("</body>\n</html>\n").toString();
    }

    private void appendMainSummaryCards(StringBuilder html, SummaryReportDto report, long activeCount) {
        html.append("            <div class=\"summary-row\">\n");
        appendMainCard(html, "Toplam Alış", formatCurrency(report.getTotalBoughtTl()), "Tüm alış işlemlerinin toplamı");
        appendMainCard(html, "Toplam Satış", formatCurrency(report.getTotalSoldTl()), "Tüm satış işlemlerinin toplamı");

        html.append("                <div class=\"summary-card\">\n")
                .append("                    <span class=\"card-label\">Güncel Değer</span>\n")
                .append("                    <span class=\"card-value\">").append(formatCurrency(report.getTotalCurrentValueTl())).append("</span>\n")
                .append("                    <div class=\"distribution-bar\">");
        BigDecimal total = report.getTotalCurrentValueTl();
        StringBuilder legend = new StringBuilder();
        List<SummaryRowDto> rows = report.getRows();
        for (int i = 0; i < rows.size(); i++) {
            SummaryRowDto row = rows.get(i);
            if (total.signum() <= 0 || row.getCurrentValueTl().signum() <= 0) {
                continue;
            }
            BigDecimal share = row.getCurrentValueTl().multiply(BigDecimal.valueOf(100)).divide(total, 1, RoundingMode.HALF_UP);
            String color = coinColor(row);
            html.append("<div style=\"width:").append(share.toPlainString()).append("%; background-color:").append(color).append("\"></div>");
            legend.append("<span style=\"color:").append(color).append("\">●</span> ")
                    .append(escapeHtml(row.getProductShortname())).append(' ').append(share.toPlainString()).append("%&nbsp; ");
        }
        html.append("</div>\n                    <span class=\"dist-legend\">").append(legend.length() == 0 ? "Aktif stok yok" : legend.toString()).append("</span>\n")
                .append("                </div>\n");

        appendMainCard(html, "Stok Maliyeti", formatCurrency(report.getTotalStockCostTl()), activeCount + " aktif yatırım aracı");

        BigDecimal pl = report.getTotalProfitLossTl();
        String badge = pl.signum() > 0 ? "badge-green" : pl.signum() < 0 ? "badge-red" : "badge-neutral";
        html.append("                <div class=\"summary-card\">\n")
                .append("                    <span class=\"card-label\">Toplam Kâr / Zarar</span>\n")
                .append("                    <span class=\"card-value ").append(trendClass(pl)).append("\">").append(signedText(pl)).append(" TL</span>\n")
                .append("                    <span class=\"").append(badge).append("\">").append(signedPercentText(report.getTotalProfitLossPercent())).append("</span>\n")
                .append("                </div>\n            </div>\n");
    }

    private void appendMainCard(StringBuilder html, String label, String value, String subInfo) {
        html.append("                <div class=\"summary-card\">\n")
                .append("                    <span class=\"card-label\">").append(escapeHtml(label)).append("</span>\n")
                .append("                    <span class=\"card-value\">").append(escapeHtml(value)).append("</span>\n")
                .append("                    <span class=\"sub-info\">").append(escapeHtml(subInfo)).append("</span>\n")
                .append("                </div>\n");
    }

    private void appendMainRow(StringBuilder html, SummaryRowDto row, String modalId) {
        String symbol = escapeHtml(row.getProductShortname());
        String initials = escapeHtml(Objects.toString(row.getProductShortname(), "?").substring(0,
                Math.min(2, Objects.toString(row.getProductShortname(), "?").length())));
        html.append("                        <tr>\n")
                .append("                            <td>\n                                <div class=\"asset-cell\">\n")
                .append("                                    <div class=\"coin-icon\" style=\"background-color: ").append(coinColor(row)).append(";\">").append(initials).append("</div>\n")
                .append("                                    <div class=\"coin-name\">\n")
                .append("                                        <span class=\"coin-symbol\">").append(symbol).append("</span>\n")
                .append("                                        <span class=\"coin-full-name\">").append(escapeHtml(row.getProductName())).append("</span>\n")
                .append("                                    </div>\n                                </div>\n                            </td>\n");
        appendMainTd(html, format(row.getCurrentPriceTl()), "");
        appendMainTd(html, format(row.getCurrentValueTl()), "");
        appendMainTd(html, format(row.getBoughtAmount()) + " " + symbol, "");
        appendMainTd(html, format(row.getTotalBoughtTl()), "");
        appendMainTd(html, format(row.getSoldAmount()) + " " + symbol, "");
        appendMainTd(html, format(row.getTotalSoldTl()), "");
        appendMainTd(html, format(row.getCurrentAmount()) + " " + symbol, "");
        appendMainTd(html, row.getAmountType() == null ? "—" : escapeHtml(row.getAmountType().name()), "");
        appendMainTd(html, format(row.getStockCostTl()), "");
        appendMainTd(html, format(row.getUnitCostTl()), "");
        appendMainTd(html, signedText(row.getProfitLossTl()), trendClass(row.getProfitLossTl()));
        appendMainTd(html, signedPercentText(row.getProfitLossPercent()), trendClass(row.getProfitLossPercent()));
        html.append("                            <td class=\"actions-cell\">\n")
                .append("                                <button class=\"btn-table btn-details\" onclick=\"openDetailsModal('").append(modalId).append("')\">Detaylar (")
                .append(row.getTransactions().size()).append(")</button>\n")
                .append("                            </td>\n                        </tr>\n");
    }

    private void appendMainTd(StringBuilder html, String content, String cssClass) {
        html.append("                            <td class=\"num").append(cssClass.isEmpty() ? "" : " " + cssClass).append("\">")
                .append(content).append("</td>\n");
    }

    private void appendMainDetailsModal(StringBuilder html) {
        html.append("""
                    <!-- DETAILS MODAL -->
                    <div class="modal-overlay" id="detailsModalOverlay">
                        <div class="modal">
                            <div class="modal-header">
                                <div class="modal-title-wrapper">
                                    <h3 class="modal-title">
                                        <span id="detCoinIcon" class="coin-icon" style="width:24px; height:24px; font-size:11px;"></span>
                                        <span id="detAssetName"></span>
                                    </h3>
                                </div>
                                <button class="modal-close" onclick="closeDetailsModal()">✕</button>
                            </div>
                            <div class="modal-body">
                                <div class="history-header">
                                    <span class="history-title" id="detHistoryTitle"></span>
                                </div>
                                <div class="history-table-container">
                                    <table class="history-table">
                                        <thead>
                                            <tr>
                                                <th>Tür</th><th>Tarih ve Saat</th><th>Miktar</th><th>Birim Fiyat (TL)</th>
                                                <th>Toplam (TL)</th><th>Komisyon</th><th>Not</th>
                                            </tr>
                                        </thead>
                                        <tbody id="detHistoryBody"></tbody>
                                    </table>
                                </div>
                            </div>
                            <div class="modal-footer">
                                <button class="btn btn-outline" onclick="closeDetailsModal()" style="font-size: 12px; padding: 6px 14px;">Kapat</button>
                            </div>
                        </div>
                    </div>

                """);
    }

    private void appendMainScript(StringBuilder html, List<SummaryRowDto> rows) {
        html.append("    <script>\n        const assetHistoryData = {");
        for (int i = 0; i < rows.size(); i++) {
            SummaryRowDto row = rows.get(i);
            String symbol = Objects.toString(row.getProductShortname(), "");
            html.append(i == 0 ? "\n" : ",\n")
                    .append("            ").append(jsonString(modalId(row, i))).append(": {\n")
                    .append("                symbol: ").append(jsonString(symbol)).append(",\n")
                    .append("                fullName: ").append(jsonString(Objects.toString(row.getProductName(), ""))).append(",\n")
                    .append("                icon: ").append(jsonString(symbol.substring(0, Math.min(2, symbol.length())))).append(",\n")
                    .append("                color: ").append(jsonString(coinColor(row))).append(",\n")
                    .append("                history: [");
            List<SummaryTransactionDto> txs = row.getTransactions();
            // Mock sayfadaki gibi en yeni işlem üstte
            for (int j = txs.size() - 1; j >= 0; j--) {
                SummaryTransactionDto tx = txs.get(j);
                boolean buy = tx.getType() == TransactionType.BUY;
                html.append(j == txs.size() - 1 ? "\n" : ",\n")
                        .append("                    { type: ").append(jsonString(tx.getType() == null ? "" : tx.getType().name()))
                        .append(", date: ").append(jsonString(tx.getDate() == null ? "—" : tx.getDate().format(DATE_FORMAT)))
                        .append(", amount: ").append(jsonString((buy ? "+" : "-") + format(tx.getAmount()) + " " + symbol))
                        .append(", price: ").append(jsonString(format(tx.getPriceTl())))
                        .append(", total: ").append(jsonString(format(tx.getTotalTl())))
                        .append(", fee: ").append(jsonString(tx.getCommission() == null ? "—" : format(tx.getCommission())))
                        .append(", note: ").append(jsonString(tx.getNote() == null || tx.getNote().isBlank() ? "—" : tx.getNote()))
                        .append(" }");
            }
            html.append(txs.isEmpty() ? "" : "\n                ").append("]\n            }");
        }
        html.append("\n        };\n").append("""

                        function esc(s) {
                            return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
                                .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
                        }

                        function openDetailsModal(assetId) {
                            const data = assetHistoryData[assetId];
                            if (!data) return;
                            const icon = document.getElementById('detCoinIcon');
                            icon.textContent = data.icon;
                            icon.style.backgroundColor = data.color;
                            document.getElementById('detAssetName').textContent = `${data.fullName} (${data.symbol}) Detayları`;
                            document.getElementById('detHistoryTitle').textContent = `İşlem Geçmişi (${data.history.length})`;
                            const body = document.getElementById('detHistoryBody');
                            if (data.history.length === 0) {
                                body.innerHTML = '<tr><td colspan="7" class="history-empty">Bu yatırım aracı için kayıtlı işlem bulunamadı.</td></tr>';
                            } else {
                                body.innerHTML = data.history.map(item => {
                                    const buy = item.type === 'BUY';
                                    return `
                                        <tr>
                                            <td><span class="badge-type ${buy ? 'badge-buy' : 'badge-sell'}">${buy ? 'Alış' : 'Satış'}</span></td>
                                            <td style="color: #64748b;">${esc(item.date)}</td>
                                            <td style="font-weight: 600; color: ${buy ? '#059669' : '#dc2626'}">${esc(item.amount)}</td>
                                            <td>${esc(item.price)}</td>
                                            <td style="font-weight: 600;">${esc(item.total)}</td>
                                            <td style="color: #64748b;">${esc(item.fee)}</td>
                                            <td style="color: #64748b;">${esc(item.note)}</td>
                                        </tr>`;
                                }).join('');
                            }
                            document.getElementById('detailsModalOverlay').classList.add('active');
                        }

                        function closeDetailsModal() {
                            document.getElementById('detailsModalOverlay').classList.remove('active');
                        }

                        document.getElementById('detailsModalOverlay').addEventListener('click', (e) => {
                            if (e.target === e.currentTarget) closeDetailsModal();
                        });
                        document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeDetailsModal(); });
                    </script>
                """);
    }

    private static synchronized String loadMainPageCss() {
        if (mainPageCss == null) {
            try (var in = new ClassPathResource("report/main-page.css").getInputStream()) {
                mainPageCss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException("Rapor stil dosyası okunamadı: report/main-page.css", e);
            }
        }
        return mainPageCss;
    }

    private String coinColor(SummaryRowDto row) {
        int hash = Objects.toString(row.getProductShortname(), Objects.toString(row.getProductName(), "")).hashCode();
        return COIN_COLORS[Math.floorMod(hash, COIN_COLORS.length)];
    }

    private String trendClass(BigDecimal value) {
        if (value == null || value.signum() == 0) {
            return "";
        }
        return value.signum() > 0 ? "price-up" : "price-down";
    }

    private String signedText(BigDecimal value) {
        if (value == null) {
            return "—";
        }
        return (value.signum() > 0 ? "+" : "") + format(value);
    }

    private String signedPercentText(BigDecimal value) {
        return value == null ? "—" : signedText(value) + "%";
    }

    private String jsonString(String value) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '<', '>', '&', '\u2028', '\u2029' -> sb.append(String.format("\\u%04x", (int) c));
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    // ---- küçük HTML parçaları ----

    private void appendCard(StringBuilder html, String label, String value, String accentClass, String subtitle) {
        html.append("            <div class=\"col\">\n")
                .append("                <div class=\"card h-100 shadow-sm border-0 border-top border-4 ").append(accentClass).append("\">\n")
                .append("                    <div class=\"card-body\">\n")
                .append("                        <h2 class=\"h6 card-title text-secondary mb-2\">").append(escapeHtml(label)).append("</h2>\n")
                .append("                        <p class=\"fs-4 fw-bold text-dark tabular-nums mb-1\">").append(escapeHtml(value)).append("</p>\n")
                .append("                        <p class=\"small text-secondary mb-0\">").append(escapeHtml(subtitle)).append("</p>\n")
                .append("                    </div>\n                </div>\n            </div>\n");
    }

    private void appendTile(StringBuilder html, String label, String value) {
        html.append("                        <div class=\"col\">\n")
                .append("                            <div class=\"tx-summary-tile rounded-2 p-2 h-100\">\n")
                .append("                                <div class=\"small text-secondary\">").append(escapeHtml(label)).append("</div>\n")
                .append("                                <div class=\"fw-semibold tabular-nums\">").append(escapeHtml(value)).append("</div>\n")
                .append("                            </div>\n                        </div>\n");
    }

    private void appendTh(StringBuilder html, String title, String cssClass) {
        html.append("                                <th scope=\"col\"")
                .append(cssClass.isEmpty() ? "" : " class=\"" + cssClass + "\"").append(">")
                .append(title).append("</th>\n");
    }

    private void appendTd(StringBuilder html, String content, String extraClass) {
        html.append("                                <td class=\"text-end tabular-nums")
                .append(extraClass.isEmpty() ? "" : " " + extraClass).append("\">").append(content).append("</td>\n");
    }

    private String modalId(SummaryRowDto row, int index) {
        return "product-transactions-modal-" + (row.getProductId() != null ? row.getProductId() : index);
    }

    private String formatAmountTypeBadge(AmountType type) {
        return type == null
                ? "<span class=\"text-secondary\">—</span>"
                : "<span class=\"badge rounded-pill amount-type-badge\">" + escapeHtml(type.name()) + "</span>";
    }

    private String formatTypeBadge(TransactionType type) {
        if (type == TransactionType.BUY) {
            return "<span class=\"badge rounded-pill tx-type-badge tx-type-buy\">▲ Alış</span>";
        }
        if (type == TransactionType.SELL) {
            return "<span class=\"badge rounded-pill tx-type-badge tx-type-sell\">▼ Satış</span>";
        }
        return "<span class=\"badge rounded-pill tx-type-badge profit-loss-neutral\">—</span>";
    }

    private String formatSignedAmount(BigDecimal amount) {
        if (amount == null) {
            return "<span class=\"text-secondary\">—</span>";
        }
        int cmp = amount.compareTo(BigDecimal.ZERO);
        if (cmp > 0) {
            return "<span class=\"text-success fw-semibold\">+" + format(amount) + "</span>";
        }
        if (cmp < 0) {
            return "<span class=\"text-danger fw-semibold\">" + format(amount) + "</span>";
        }
        return "<span class=\"text-secondary\">" + format(amount) + "</span>";
    }

    private String formatPercentBadge(BigDecimal percentage) {
        if (percentage == null) {
            return "<span class=\"text-secondary\">—</span>";
        }
        int cmp = percentage.compareTo(BigDecimal.ZERO);
        if (cmp < 0) {
            return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-negative\" aria-label=\"Zarar\">▼ " + format(percentage) + "%</span>";
        }
        if (cmp > 0) {
            return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-positive\" aria-label=\"Kâr\">▲ +" + format(percentage) + "%</span>";
        }
        return "<span class=\"badge rounded-pill profit-loss-badge profit-loss-neutral\" aria-label=\"Nötr\">" + format(percentage) + "%</span>";
    }

    private String formatCurrency(BigDecimal value) {
        return format(value) + " TL";
    }

    private String format(BigDecimal value) {
        DecimalFormat formatter = new DecimalFormat("#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr-TR")));
        formatter.setRoundingMode(RoundingMode.HALF_UP);
        return formatter.format(value == null ? BigDecimal.ZERO : value);
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String escapeJavaScript(String value) {
        return value.replace("\\", "\\\\").replace("'", "\\'")
                .replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
                .replace("<", "\\x3C").replace(">", "\\x3E").replace("&", "\\x26");
    }
}
