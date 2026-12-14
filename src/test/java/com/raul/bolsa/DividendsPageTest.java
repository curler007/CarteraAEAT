package com.raul.bolsa;

import com.raul.bolsa.domain.AeatGroup;
import com.raul.bolsa.domain.AppUser;
import com.raul.bolsa.domain.Dividend;
import com.raul.bolsa.domain.OperationType;
import com.raul.bolsa.repository.AppUserRepository;
import com.raul.bolsa.repository.DividendRepository;
import com.raul.bolsa.repository.FifoLotRepository;
import com.raul.bolsa.repository.OperationRepository;
import com.raul.bolsa.security.AppUserPrincipal;
import com.raul.bolsa.service.OperationService;
import com.raul.bolsa.service.PortfolioValuationService;
import com.raul.bolsa.service.PortfolioValuationService.PositionAt;
import com.raul.bolsa.service.PortfolioValuationService.PositionValue;
import com.raul.bolsa.web.dto.OperationForm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * La pestaña de dividendos de punta a punta: alta por la web, la tabla y que un cobro no toque
 * la cartera. La valoración se simula para no depender de Yahoo.
 */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class DividendsPageTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) throws IOException {
        Path db = Files.createTempDirectory("bolsa-dividends-").resolve("test.db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + db.toAbsolutePath());
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create");
        registry.add("app.security.username", () -> "dividends");
        registry.add("app.security.password", () -> "dividends");
    }

    private static final String ISIN = "US0378331005";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository userRepo;
    @Autowired OperationRepository operationRepo;
    @Autowired FifoLotRepository fifoLotRepo;
    @Autowired DividendRepository dividendRepo;
    @Autowired OperationService operationService;
    @MockBean PortfolioValuationService valuationService;

    private Long uid;

    @BeforeEach
    void setUp(TestInfo info) {
        AppUser user = TestUsers.create(userRepo, "div-" + info.getTestMethod().orElseThrow().getName());
        uid = user.getId();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AppUserPrincipal(user), null, List.of()));
        OperationForm f = new OperationForm();
        f.setDate(LocalDate.parse("2024-01-10"));
        f.setType(OperationType.BUY);
        f.setTicker("APPLE");
        f.setAssetName(ISIN);
        f.setBroker("Trade Republic");
        f.setQuantity(new BigDecimal("10"));
        f.setTotal(new BigDecimal("1800"));
        f.setCommission(BigDecimal.ONE);
        f.setAeatGroup(AeatGroup.GROUP_3);
        operationService.save(uid, f);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder req) {
        // Con los filtros apagados nadie pone el token, y la barra de navegación lo necesita.
        CsrfToken csrf = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token-de-prueba");
        return req.requestAttr(CsrfToken.class.getName(), csrf).requestAttr("_csrf", csrf);
    }

    @Test
    @DisplayName("Se da de alta por la web, sale en la tabla con su % y no toca la cartera")
    void registerAndList() throws Exception {
        when(valuationService.valuesAt(anyLong(), any())).thenReturn(Map.of(
                new PositionAt(ISIN, LocalDate.parse("2024-05-15")),
                new PositionValue(new BigDecimal("10"), new BigDecimal("2000"))));
        long operations = operationRepo.count();
        long lots = fifoLotRepo.count();

        mvc.perform(withCsrf(get("/dividends/new")))
                .andExpect(status().isOk())
                .andExpect(view().name("dividends/form"));

        mvc.perform(withCsrf(post("/dividends"))
                        .param("date", "2024-05-16")
                        .param("isin", ISIN)
                        .param("gross", "20")
                        .param("withholdingOrigin", "3")
                        .param("withholdingSpain", "3.23")
                        .param("broker", "Trade Republic"))
                .andExpect(redirectedUrl("/dividends?year=2024"));

        assertEquals(operations, operationRepo.count(), "un dividendo no es una operación");
        assertEquals(lots, fifoLotRepo.count(), "ni crea lotes");
        Dividend saved = dividendRepo.findByUserIdOrderByDateAscIdAsc(uid).get(0);
        assertEquals("APPLE", saved.getTicker(), "el nombre sale de las operaciones del valor");

        String html = mvc.perform(withCsrf(get("/dividends")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("APPLE"), html);
        assertTrue(html.contains("13,77") || html.contains("13.77"), "el neto: " + html);
        assertTrue(html.contains("1,00 %") || html.contains("1.00 %"), "el % bruto: " + html);
    }

    @Test
    @DisplayName("Con un año elegido, los totales y el desglose son solo de ese año")
    void filterByYear() throws Exception {
        when(valuationService.valuesAt(anyLong(), any())).thenReturn(Map.of());
        dividendRepo.save(dividend("2023-05-16", "11.11"));
        dividendRepo.save(dividend("2024-05-16", "22.22"));

        String html = mvc.perform(withCsrf(get("/dividends").param("year", "2024")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Ejercicio 2024"), html);
        // La tabla de años los enseña todos; los totales y el desglose, solo el elegido.
        assertTrue(html.contains("11,11") || html.contains("11.11"), "2023 sigue en la evolución");
        String below = html.substring(html.indexOf("Ejercicio 2024"));
        assertTrue(below.contains("22,22") || below.contains("22.22"), below);
        assertTrue(!below.contains("11,11") && !below.contains("11.11"), "2023 no entra en el ejercicio 2024: " + below);
    }

    private Dividend dividend(String date, String gross) {
        Dividend d = new Dividend();
        d.setUserId(uid);
        d.setDate(LocalDate.parse(date));
        d.setTicker("APPLE");
        d.setIsin(ISIN);
        d.setGross(new BigDecimal(gross));
        d.setWithholdingOrigin(BigDecimal.ZERO);
        d.setWithholdingSpain(BigDecimal.ZERO);
        return d;
    }

    @Test
    @DisplayName("Retenciones por encima del bruto vuelven al formulario con el error")
    void withholdingAboveGrossIsRejected() throws Exception {
        String html = mvc.perform(withCsrf(post("/dividends"))
                        .param("date", "2024-05-16")
                        .param("isin", ISIN)
                        .param("gross", "10")
                        .param("withholdingOrigin", "8")
                        .param("withholdingSpain", "5"))
                .andExpect(status().isOk())
                .andExpect(view().name("dividends/form"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("no pueden superar el bruto"), html);
        assertTrue(dividendRepo.findByUserIdOrderByDateAscIdAsc(uid).isEmpty());
    }

    @Test
    @DisplayName("El cobro de otro usuario no se puede editar ni borrar")
    void otherUsersDividendIsInvisible() {
        Dividend d = new Dividend();
        d.setUserId(uid + 1000);
        d.setDate(LocalDate.parse("2024-05-16"));
        d.setTicker("APPLE");
        d.setIsin(ISIN);
        d.setGross(BigDecimal.TEN);
        d.setWithholdingOrigin(BigDecimal.ZERO);
        d.setWithholdingSpain(BigDecimal.ZERO);
        Long foreign = dividendRepo.save(d).getId();

        Exception e = assertThrows(Exception.class,
                () -> mvc.perform(withCsrf(post("/dividends/" + foreign + "/delete"))));
        assertTrue(e.getCause() instanceof IllegalArgumentException, String.valueOf(e));
        assertTrue(dividendRepo.findById(foreign).isPresent());
    }
}
