package com.example.monitoring.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.monitoring.service.TrapService;

/** Trap 一覧を Thymeleaf テンプレートへ渡す。 */
@Controller
public class TrapViewController {
    private final TrapService service;

    public TrapViewController(TrapService service) {
        this.service = service;
    }

    @GetMapping({"/", "/traps"})
    public String list(Model model) {
        model.addAttribute("traps", service.findAll());
        return "traps";
    }
}

