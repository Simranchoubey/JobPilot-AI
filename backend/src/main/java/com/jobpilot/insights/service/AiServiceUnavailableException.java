package com.jobpilot.insights.service;

import com.jobpilot.common.error.ApiException;
import org.springframework.http.HttpStatus;

public class AiServiceUnavailableException extends ApiException {

    public AiServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "AI analysis unavailable", message);
    }
}
