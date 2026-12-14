package com.raul.bolsa.service;

import com.raul.bolsa.domain.Dividend;
import com.raul.bolsa.domain.Operation;
import com.raul.bolsa.repository.DividendRepository;
import com.raul.bolsa.repository.OperationRepository;
import com.raul.bolsa.service.PortfolioValuationService.PositionAt;
import com.raul.bolsa.service.PortfolioValuationService.PositionValue;
import com.raul.bolsa.web.dto.DividendForm;
import com.raul.bolsa.web.dto.DividendGroup;
import com.raul.bolsa.web.dto.DividendOverview;
import com.raul.bolsa.web.dto.DividendYear;
import com.raul.bolsa.web.dto.DividendPayment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dividendos cobrados. No toca el FIFO ni la cartera: solo lee la posición para saber cuánto
 * valía el día anterior a cada pago.
 */
@Service
@RequiredArgsConstructor
public class DividendService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final DividendRepository dividendRepo;
    private final OperationRepository operationRepo;
    private final PortfolioValuationService valuationService;

    /**
     * Lo cobrado año a año y, de {@code year} —o de todos si es null—, el total y el desglose por
     * valor. Solo se valoran los pagos del año pedido: son los únicos cuyo % se enseña.
     */
    public DividendOverview overview(Long userId, Integer year) {
        List<Dividend> all = dividendRepo.findByUserIdOrderByDateAscIdAsc(userId);
        List<Dividend> selected = year == null ? all
                : all.stream().filter(d -> d.getDate().getYear() == year).toList();
        Map<PositionAt, PositionValue> values = valuationService.valuesAt(userId,
                selected.stream().map(DividendService::dayBefore).distinct().toList());
        return new DividendOverview(byYear(all), total(year, selected),
                group(selected, d -> values.get(dayBefore(d))));
    }

    /** Un resumen por año con cobros, el más reciente primero. */
    static List<DividendYear> byYear(List<Dividend> dividends) {
        return dividends.stream()
                .collect(Collectors.groupingBy(d -> d.getDate().getYear(), TreeMap::new, Collectors.toList()))
                .descendingMap().entrySet().stream()
                .map(e -> total(e.getKey(), e.getValue()))
                .toList();
    }

    static DividendYear total(Integer year, List<Dividend> dividends) {
        return new DividendYear(year, dividends.size(),
                sum(dividends, Dividend::getGross),
                sum(dividends, Dividend::getWithholdingOrigin),
                sum(dividends, Dividend::getWithholdingSpain),
                sum(dividends, Dividend::getNet));
    }

    private static BigDecimal sum(List<Dividend> dividends, Function<Dividend, BigDecimal> field) {
        return dividends.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * La cuenta, sin base de datos ni precios: {@code valueOf} da la posición del día anterior a
     * cada cobro.
     */
    static List<DividendGroup> group(List<Dividend> dividends, Function<Dividend, PositionValue> valueOf) {
        Map<String, List<Dividend>> byIsin = dividends.stream()
                .collect(Collectors.groupingBy(Dividend::getIsin, LinkedHashMap::new, Collectors.toList()));
        List<DividendGroup> out = new ArrayList<>();
        byIsin.forEach((isin, list) -> {
            List<DividendPayment> payments = new ArrayList<>();
            BigDecimal gross = BigDecimal.ZERO, withholding = BigDecimal.ZERO, net = BigDecimal.ZERO;
            BigDecimal grossPct = BigDecimal.ZERO, netPct = BigDecimal.ZERO;
            int unvalued = 0;
            for (Dividend d : list) {
                PositionValue pv = valueOf.apply(d);
                BigDecimal valuation = pv == null || pv.value() == null || pv.value().signum() <= 0
                        ? null : pv.value();
                BigDecimal gp = valuation == null ? null : pct(d.getGross(), valuation);
                BigDecimal np = valuation == null ? null : pct(d.getNet(), valuation);
                payments.add(new DividendPayment(d, pv == null ? null : pv.quantity(), valuation, gp, np));
                gross = gross.add(d.getGross());
                withholding = withholding.add(d.getWithholding());
                net = net.add(d.getNet());
                if (valuation == null) unvalued++;
                else {
                    grossPct = grossPct.add(gp);
                    netPct = netPct.add(np);
                }
            }
            // El más reciente arriba, que es el que se suele buscar.
            payments.sort(Comparator.comparing((DividendPayment p) -> p.dividend().getDate()).reversed());
            Dividend last = list.get(list.size() - 1);
            out.add(new DividendGroup(last.getTicker(), isin, payments, gross, withholding, net,
                    grossPct, netPct, unvalued));
        });
        out.sort(Comparator.comparing(DividendGroup::gross).reversed());
        return out;
    }

    private static PositionAt dayBefore(Dividend d) {
        return new PositionAt(d.getIsin(), d.getDate().minusDays(1));
    }

    private static BigDecimal pct(BigDecimal amount, BigDecimal base) {
        return amount.multiply(HUNDRED).divide(base, 4, RoundingMode.HALF_UP);
    }

    /**
     * Los valores entre los que elegir al dar de alta un cobro, ISIN → nombre, ordenados por
     * nombre: los que tienen alguna operación y los que ya tienen dividendos aunque ya no quede
     * ninguna operación suya, para que editar un cobro antiguo no se quede sin opción.
     */
    public Map<String, String> assets(Long userId) {
        Map<String, String> byIsin = new TreeMap<>();
        for (Operation op : operationRepo.findByUserId(userId)) {
            byIsin.putIfAbsent(op.getAssetName(), op.getTicker());
        }
        for (Dividend d : dividendRepo.findByUserIdOrderByDateAscIdAsc(userId)) {
            byIsin.putIfAbsent(d.getIsin(), d.getTicker());
        }
        return byIsin.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }

    @Transactional
    public Dividend save(Long userId, DividendForm form) {
        Dividend d = new Dividend();
        d.setUserId(userId);
        return dividendRepo.save(fill(userId, d, form));
    }

    @Transactional
    public Dividend update(Long userId, Long id, DividendForm form) {
        return dividendRepo.save(fill(userId, requireOwned(userId, id), form));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        dividendRepo.delete(requireOwned(userId, id));
    }

    /** Carga el cobro comprobando el propietario: uno ajeno es indistinguible de uno inexistente. */
    public Dividend requireOwned(Long userId, Long id) {
        return dividendRepo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("Dividendo no encontrado: " + id));
    }

    public DividendForm toForm(Dividend d) {
        DividendForm f = new DividendForm();
        f.setDate(d.getDate());
        f.setIsin(d.getIsin());
        f.setGross(d.getGross());
        f.setWithholdingOrigin(d.getWithholdingOrigin());
        f.setWithholdingSpain(d.getWithholdingSpain());
        f.setBroker(d.getBroker());
        f.setNotes(d.getNotes());
        return f;
    }

    private Dividend fill(Long userId, Dividend d, DividendForm form) {
        String isin = form.getIsin().trim();
        String ticker = assets(userId).get(isin);
        if (ticker == null) {
            throw new IllegalArgumentException("No tienes ninguna operación del valor " + isin);
        }
        if (form.getWithholdingOrigin().add(form.getWithholdingSpain()).compareTo(form.getGross()) > 0) {
            throw new IllegalArgumentException("Las retenciones no pueden superar el bruto");
        }
        d.setDate(form.getDate());
        d.setIsin(isin);
        d.setTicker(ticker);
        d.setGross(form.getGross());
        d.setWithholdingOrigin(form.getWithholdingOrigin());
        d.setWithholdingSpain(form.getWithholdingSpain());
        d.setBroker(blankToNull(form.getBroker()));
        d.setNotes(blankToNull(form.getNotes()));
        return d;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
