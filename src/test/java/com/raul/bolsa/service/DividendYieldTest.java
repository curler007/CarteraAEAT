package com.raul.bolsa.service;

import com.raul.bolsa.domain.Dividend;
import com.raul.bolsa.service.PortfolioValuationService.PositionValue;
import com.raul.bolsa.web.dto.DividendGroup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** La cuenta del % de dividendos, sin base de datos ni precios. */
class DividendYieldTest {

    private static long nextId = 1;

    private static Dividend dividend(String isin, String date, String gross, String origin, String spain) {
        Dividend d = new Dividend();
        d.setId(nextId++);
        d.setIsin(isin);
        d.setTicker("NOMBRE " + isin);
        d.setDate(LocalDate.parse(date));
        d.setGross(new BigDecimal(gross));
        d.setWithholdingOrigin(new BigDecimal(origin));
        d.setWithholdingSpain(new BigDecimal(spain));
        return d;
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperaba " + expected + ", salió " + actual);
    }

    @Test
    @DisplayName("El % de un valor es la suma del de cada pago sobre lo que valía la posición el día anterior")
    void sumOfPaymentYields() {
        Dividend first = dividend("US0378331005", "2024-05-16", "20", "3", "3.23");
        Dividend second = dividend("US0378331005", "2024-08-15", "30", "4.5", "4.85");
        Map<Dividend, PositionValue> values = Map.of(
                first, new PositionValue(new BigDecimal("10"), new BigDecimal("2000")),   // 1 %
                second, new PositionValue(new BigDecimal("10"), new BigDecimal("1500")));  // 2 %

        DividendGroup g = DividendService.group(List.of(first, second), values::get).get(0);

        assertAmount("50", g.gross());
        assertAmount("15.58", g.withholding());
        assertAmount("34.42", g.net());
        assertAmount("3", g.grossPct());
        // 13.77 / 2000 + 20.65 / 1500 = 0.6885 % + 1.3767 %
        assertAmount("2.0652", g.netPct());
        assertEquals(0, g.unvalued());
        assertEquals(LocalDate.parse("2024-08-15"), g.payments().get(0).dividend().getDate(),
                "el pago más reciente va arriba");
    }

    @Test
    @DisplayName("Un pago sin valoración cuenta en euros pero no en el %, y queda señalado")
    void unvaluedPaymentIsFlagged() {
        Dividend valued = dividend("ES0144580Y14", "2024-01-10", "10", "0", "1.9");
        Dividend sold = dividend("ES0144580Y14", "2024-07-10", "12", "0", "2.28");
        Map<Dividend, PositionValue> values = Map.of(
                valued, new PositionValue(new BigDecimal("100"), new BigDecimal("1000")),
                // Vendido entre la fecha ex y la de pago: el día anterior ya no se tenía.
                sold, new PositionValue(BigDecimal.ZERO, null));

        DividendGroup g = DividendService.group(List.of(valued, sold), values::get).get(0);

        assertAmount("22", g.gross());
        assertAmount("1", g.grossPct());
        assertEquals(1, g.unvalued());
        assertNull(g.payments().get(0).grossPct());
    }

    @Test
    @DisplayName("Un valor por fila, primero el que más ha pagado")
    void oneRowPerAssetByGross() {
        Dividend small = dividend("A", "2024-01-10", "5", "0", "0");
        Dividend big1 = dividend("B", "2024-02-10", "8", "0", "0");
        Dividend big2 = dividend("B", "2024-03-10", "8", "0", "0");

        List<DividendGroup> groups = DividendService.group(List.of(small, big1, big2), d -> null);

        assertEquals(List.of("B", "A"), groups.stream().map(DividendGroup::isin).toList());
        assertEquals(2, groups.get(0).payments().size());
    }

    @Test
    @DisplayName("El resumen anual separa las dos retenciones, con el año más reciente primero")
    void yearlyTotals() {
        List<com.raul.bolsa.web.dto.DividendYear> years = DividendService.byYear(List.of(
                dividend("A", "2024-03-01", "10", "1.5", "1.62"),
                dividend("B", "2024-11-01", "20", "0", "3.80"),
                dividend("A", "2025-03-01", "12", "1.8", "1.94")));

        assertEquals(List.of(2025, 2024), years.stream().map(y -> y.year()).toList());
        var y2024 = years.get(1);
        assertEquals(2, y2024.payments());
        assertAmount("30", y2024.gross());
        assertAmount("1.5", y2024.withholdingOrigin());
        assertAmount("5.42", y2024.withholdingSpain());
        assertAmount("23.08", y2024.net());
    }
}
