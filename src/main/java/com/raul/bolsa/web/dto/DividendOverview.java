package com.raul.bolsa.web.dto;

import java.util.List;

/**
 * La pestaña entera: la evolución año a año, el total de lo que se está mirando —un año o todos—
 * y el desglose por valor de eso mismo.
 */
public record DividendOverview(List<DividendYear> years, DividendYear selected, List<DividendGroup> groups) {
}
