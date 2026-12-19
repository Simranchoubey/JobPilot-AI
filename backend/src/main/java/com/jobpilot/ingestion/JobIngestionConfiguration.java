package com.jobpilot.ingestion;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableScheduling
public class JobIngestionConfiguration {

    @Bean
    @SuppressWarnings("unused")
    RestTemplate jobSourceRestTemplate(
            RestTemplateBuilder builder,
            @Value("${jobpilot.ingestion.connect-timeout:PT3S}") Duration connectTimeout,
            @Value("${jobpilot.ingestion.read-timeout:PT10S}") Duration readTimeout) {
        return builder
            .connectTimeout(connectTimeout)
            .readTimeout(readTimeout)
                .build();
    }
}