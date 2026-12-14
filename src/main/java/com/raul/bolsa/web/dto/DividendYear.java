package com.raul.bolsa.web.dto;

import java.math.BigDecimal;

/**
 * Lo cobrado en un año, o en todos si {@code year} es null. Las retenciones van por separado
 * porque en la declaración van a sitios distintos: la española es pago a cuenta y la de origen
 * sirve para la deducción por doble imposición internacional.
 */
public record DividendYear(Integer year, int payments, BigDecimal gross,
                           BigDecimal withholdingOrigin, BigDecimal withholdingSpain, BigDecimal net) {
}
