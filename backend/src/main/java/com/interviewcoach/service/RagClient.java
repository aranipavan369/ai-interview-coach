package com.interviewcoach.service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls the Python RAG service. Retrieval failures never stop an interview. */
@Component
public class RagClient {

    private static final Logger log = LoggerFactory.getLogger(RagClient.class);

    private final RestClient http;

    public RagClient(@Value("${rag.url:}") String url) {
        if (url.isBlank()) {
            http = null;
            return;
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(30));
        http = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    record Chunk(String source, String content) {}

    record Retrieved(List<Chunk> chunks) {}

    public Map<?, ?> upload(Map<String, String> documents) {
        if (http == null) {
            throw new IllegalArgumentException("Resume and job description support is not enabled on this server");
        }
        return http.post().uri("/documents").contentType(MediaType.APPLICATION_JSON)
                .body(documents).retrieve().body(Map.class);
    }

    public List<String> retrieve(String contextId, String query) {
        if (http == null || contextId == null || contextId.isBlank()) {
            return List.of();
        }
        try {
            String q = query.length() > 8000 ? query.substring(query.length() - 8000) : query;
            Retrieved res = http.post().uri("/retrieve").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("context_id", contextId, "query", q))
                    .retrieve().body(Retrieved.class);
            return res == null ? List.of()
                    : res.chunks().stream().map(c -> "[" + c.source() + "] " + c.content()).toList();
        } catch (RestClientException e) {
            log.warn("Retrieval failed, continuing without context: {}", e.toString());
            return List.of();
        }
    }
}
