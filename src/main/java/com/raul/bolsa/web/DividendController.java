package com.raul.bolsa.web;

import com.raul.bolsa.security.CurrentUser;
import com.raul.bolsa.service.DividendService;
import com.raul.bolsa.web.dto.DividendForm;
import com.raul.bolsa.web.dto.DividendGroup;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

@Controller
@RequiredArgsConstructor
public class DividendController {

    private final DividendService dividendService;
    private final CurrentUser currentUser;

    @GetMapping("/dividends")
    public String list(Model model) {
        List<DividendGroup> groups = dividendService.groups(currentUser.id());
        model.addAttribute("groups", groups);
        model.addAttribute("totalGross", sum(groups, DividendGroup::gross));
        model.addAttribute("totalWithholding", sum(groups, DividendGroup::withholding));
        model.addAttribute("totalNet", sum(groups, DividendGroup::net));
        return "dividends/list";
    }

    @GetMapping("/dividends/new")
    public String newForm(Model model) {
        return form(model, new DividendForm(), null);
    }

    @PostMapping("/dividends")
    public String save(@Valid @ModelAttribute("form") DividendForm form, BindingResult result,
                       Model model, RedirectAttributes flash) {
        return store(form, result, model, flash, null);
    }

    @GetMapping("/dividends/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        return form(model, dividendService.toForm(dividendService.requireOwned(currentUser.id(), id)), id);
    }

    @PostMapping("/dividends/{id}/edit")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") DividendForm form,
                         BindingResult result, Model model, RedirectAttributes flash) {
        return store(form, result, model, flash, id);
    }

    @PostMapping("/dividends/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        dividendService.delete(currentUser.id(), id);
        flash.addFlashAttribute("success", "Dividendo eliminado.");
        return "redirect:/dividends";
    }

    private String store(DividendForm form, BindingResult result, Model model,
                         RedirectAttributes flash, Long editId) {
        if (!result.hasErrors()) {
            try {
                if (editId == null) dividendService.save(currentUser.id(), form);
                else dividendService.update(currentUser.id(), editId, form);
                flash.addFlashAttribute("success",
                        editId == null ? "Dividendo registrado." : "Dividendo actualizado.");
                return "redirect:/dividends";
            } catch (IllegalArgumentException e) {
                result.reject("dividend", e.getMessage());
            }
        }
        return form(model, form, editId);
    }

    private String form(Model model, DividendForm form, Long editId) {
        model.addAttribute("form", form);
        model.addAttribute("editId", editId);
        model.addAttribute("assets", dividendService.assets(currentUser.id()));
        return "dividends/form";
    }

    private static BigDecimal sum(List<DividendGroup> groups, Function<DividendGroup, BigDecimal> field) {
        return groups.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
