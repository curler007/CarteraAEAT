package com.raul.bolsa.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class DividendForm {

    @NotNull(message = "La fecha de pago es obligatoria")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    @NotBlank(message = "Elige el valor que pagó el dividendo")
    private String isin;

    @NotNull(message = "El importe bruto es obligatorio")
    @DecimalMin(value = "0.01", message = "El bruto debe ser mayor que 0")
    private BigDecimal gross;

    @NotNull(message = "Pon 0 si no hubo retención")
    @DecimalMin(value = "0", message = "La retención no puede ser negativa")
    private BigDecimal withholdingOrigin = BigDecimal.ZERO;

    @NotNull(message = "Pon 0 si no hubo retención")
    @DecimalMin(value = "0", message = "La retención no puede ser negativa")
    private BigDecimal withholdingSpain = BigDecimal.ZERO;

    private String broker;

    private String notes;
}
