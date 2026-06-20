package com.example.enterprisedocumentstorageandsharingplatform.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SharePageController {

    @GetMapping("/share/{shareToken}")
    public String sharePage() {
        return "share/share";
    }
}
