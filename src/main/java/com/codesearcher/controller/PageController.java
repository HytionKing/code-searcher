package com.codesearcher.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping("/")
    public String index() { return "redirect:/repos"; }

    @GetMapping("/login")
    public String login() { return "login"; }

    @GetMapping("/repos")
    public String repos() { return "repos"; }

    @GetMapping("/launch")
    public String launch() { return "launch"; }

    @GetMapping("/tasks")
    public String tasks() { return "tasks"; }

    @GetMapping("/tasks/detail")
    public String taskDetail() { return "task-detail"; }
}
