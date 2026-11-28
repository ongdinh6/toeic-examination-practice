package com.toeicpractice.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * In the production image the React build is served by Spring Boot from {@code classpath:/static}. Client-side
 * routes (opened directly or reloaded) must return the app's index.html so React Router can take over.
 * In development the Vite dev server handles these routes instead.
 */
@Controller
public class SpaController {

    @GetMapping({"/library", "/library/**", "/exams/**"})
    public String index() {
        return "forward:/index.html";
    }
}
