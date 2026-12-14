package com.raul.bolsa.web.dto;

import com.raul.bolsa.domain.Dividend;

import java.math.BigDecimal;

/**
 * Un cobro con la posición de la que salió: los títulos y su valor al cierre del día anterior al
 * pago. Los tres últimos son null cuando no se sabe cuánto valía la posición, porque falta el precio
 * o porque ese día ya no se tenía (se vendió entre la fecha ex y la de pago).
 */
public record DividendPayment(Dividend dividend, BigDecimal quantity, BigDecimal valuation,
                              BigDecimal grossPct, BigDecimal netPct) {

    public boolean isValued() {
        return valuation != null;
    }
}
