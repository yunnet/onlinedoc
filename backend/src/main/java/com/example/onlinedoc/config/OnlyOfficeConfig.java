package com.example.onlinedoc.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "onlyoffice")
public class OnlyOfficeConfig {

    private String documentServerUrl;
    private String jwtSecret;
    private String callbackUrl;
    private String backendUrl;
    private String publicDocumentServerUrl;
    private String publicCallbackUrl;
}
