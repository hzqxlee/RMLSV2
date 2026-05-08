package com.rms.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Slf4j
@Component
public class AiGatewayClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public AiGatewayClient(@Value("${ai.gateway.base-url:http://localhost:8000}") String baseUrl) {
        this.baseUrl = baseUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(90000);
        this.restTemplate = new RestTemplate(factory);
        log.info("AiGateway base: {}", baseUrl);
    }

    public Map<String, Object> intake(String text) {
        return postJson("/agent/intake", Map.of("text", text));
    }

    public Map<String, Object> diagnose(String brand, String model, String symptom) {
        return postJson("/agent/diagnose", Map.of("brand", brand, "model", model, "symptom", symptom));
    }

    public Map<String, Object> reportTask(String taskInfo) {
        return postJson("/agent/report/task", Map.of("taskInfo", taskInfo));
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> health() {
        return restTemplate.getForObject(baseUrl + "/health", Map.class);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> postJson(String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        return restTemplate.postForObject(baseUrl + path, entity, Map.class);
    }
}
