package com.raul.bolsa.web.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Todo lo cobrado de un valor desde el principio.
 *
 * <p>Los % son la suma de los de cada pago: lo que ha rentado en dividendos cada euro que había
 * invertido en el valor, sin contar la revalorización. Los pagos sin valoración no suman, y
 * {@code unvalued} dice cuántos son para no hacer pasar el % por completo.
 */
public record DividendGroup(String ticker, String isin, List<DividendPayment> payments,
                            BigDecimal gross, BigDecimal withholding, BigDecimal net,
                            BigDecimal grossPct, BigDecimal netPct, int unvalued) {
}
