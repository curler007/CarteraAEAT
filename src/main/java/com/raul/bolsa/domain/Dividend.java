package com.raul.bolsa.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un cobro de dividendos.
 *
 * <p>Vive aparte de {@link Operation} a propósito: no mueve títulos ni coste, así que no debe
 * pasar por el FIFO, la valoración ni los importadores, y todos ellos dan por hecho que una
 * operación que no reduce la posición la aumenta. En una tabla propia no hay forma de que se cuele.
 *
 * <p>Se guarda el bruto y las dos retenciones por separado, en euros, porque así lo pide la
 * declaración: el bruto va a rendimientos del capital mobiliario, la retención española es pago a
 * cuenta y la de origen sirve para la deducción por doble imposición internacional.
 */
@Entity
@Table(name = "dividends",
       indexes = @Index(name = "idx_dividends_user_isin", columnList = "user_id, isin"))
@Getter
@Setter
public class Dividend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Propietario. Nullable en el DDL por coherencia con el resto de tablas (ver {@link Operation}). */
    @Column(name = "user_id")
    private Long userId;

    /** Fecha de pago: la del cobro, que es la que cuenta para la Renta y para el %. */
    @Column(nullable = false)
    private LocalDate date;

    /** Nombre del valor, el mismo que {@link Operation#getTicker()}. */
    @Column(nullable = false)
    private String ticker;

    /** ISIN del valor, el mismo que {@link Operation#getAssetName()}: une el cobro a la posición. */
    @Column(nullable = false)
    private String isin;

    private String broker;

    @Column(nullable = false, precision = 20, scale = 6)
    private BigDecimal gross;

    @Column(nullable = false, precision = 20, scale = 6)
    private BigDecimal withholdingOrigin;

    @Column(nullable = false, precision = 20, scale = 6)
    private BigDecimal withholdingSpain;

    private String notes;

    public BigDecimal getWithholding() {
        return withholdingOrigin.add(withholdingSpain);
    }

    /** Lo que llegó a la cuenta. */
    public BigDecimal getNet() {
        return gross.subtract(getWithholding());
    }
}
