package com.example.demo;

import org.springframework.web.service.annotation.GetExchange;

public interface DemoClient {

    @GetExchange("/secure-data")  // Relative to baseUrl in RestClient
    String getSecureData();
}
