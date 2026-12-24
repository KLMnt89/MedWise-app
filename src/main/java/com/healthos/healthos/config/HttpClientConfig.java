package com.healthos.healthos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.time.Duration;

import tools.jackson.databind.json.JsonMapper;

@Configuration
public class HttpClientConfig {

    @Bean
    public RestClient geminiRestClient() {
        return RestClient.builder()
                .requestFactory(requestFactory())
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Bean
    public RestClient exaRestClient() {
        return RestClient.builder()
                .requestFactory(requestFactory())
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    /** Without these a stalled provider would hold the request open forever instead of using the local rules. */
    private static SimpleClientHttpRequestFactory requestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return factory;
    }

    @Bean
    @Primary
    public JsonMapper jsonMapper() {
        return JsonMapper.builder().build();
    }
}

