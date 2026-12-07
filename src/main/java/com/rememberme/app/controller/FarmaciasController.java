package com.rememberme.app.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FarmaciasController {

    @GetMapping("/farmacias")
    public String mostrarFarmacias(Model model) {
        model.addAttribute("activeMenu", "farmacias");
        return "farmacias";
    }
}