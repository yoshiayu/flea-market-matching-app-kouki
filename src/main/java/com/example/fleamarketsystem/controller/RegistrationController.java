package com.example.fleamarketsystem.controller;
import com.example.fleamarketsystem.dto.RegistrationForm;
import com.example.fleamarketsystem.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@Controller
public class RegistrationController {
    private final RegistrationService service;
    public RegistrationController(RegistrationService service) { this.service = service; }
    @GetMapping("/register")
    public String form(Model model) {
        model.addAttribute("form", new RegistrationForm());
        return "register";
    }
    @PostMapping("/register")
    public String submit(@Valid @ModelAttribute("form") RegistrationForm form, BindingResult errors) {
        if (errors.hasErrors()) return "register";
        try { service.register(form); }
        catch (IllegalArgumentException | DataIntegrityViolationException e) {
            errors.reject("registration", "登録できません。メール・パスワードを確認してください。");
            return "register";
        }
        return "redirect:/login?registered";
    }
}
