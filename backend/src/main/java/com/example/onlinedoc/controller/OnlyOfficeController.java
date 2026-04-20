package com.example.onlinedoc.controller;

import com.example.onlinedoc.service.OnlyOfficeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/onlyoffice")
@RequiredArgsConstructor
public class OnlyOfficeController {

    private final OnlyOfficeService onlyOfficeService;

    @PostMapping("/callback")
    public Map<String, Integer> callback(
            @RequestParam("documentId") String documentId,
            @RequestBody Map<String, Object> body
    ) {
        try {
            log.info("OnlyOffice callback received - documentId: {}, body: {}", documentId, body);
            onlyOfficeService.handleCallback(documentId, body);

            // Return {"error": 0} to acknowledge the callback
            return Map.of("error", 0);
        } catch (Exception e) {
            log.error("OnlyOffice callback error", e);
            return Map.of("error", 1);
        }
    }
}
