package com.interviewcoach.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interviewcoach.config.GroqProperties;
import com.interviewcoach.dto.ChatMessage;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Groq exposes an OpenAI-compatible API, so a plain JDK HttpClient is enough.
 * Every call goes through a circuit breaker + retry (Resilience4j) and is timed with Micrometer.
 */
@Component
public class GroqClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GroqClient.class);

    private final GroqProperties props;
    private final ObjectMapper mapper;
    private final MeterRegistry metrics;
    private final HttpClient http;
    private final CircuitBreaker breaker;
    private final Retry retry;

    public GroqClient(GroqProperties props, ObjectMapper mapper, MeterRegistry metrics) {
        this.props = props;
        this.mapper = mapper;
        this.metrics = metrics;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

        this.breaker = CircuitBreaker.of("groq", CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .recordException(GroqClient::isRetryable)
                .build());

        this.retry = Retry.of("groq", RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofMillis(400))
                .retryOnException(GroqClient::isRetryable)
                .build());
    }

    private static boolean isRetryable(Throwable t) {
        return t instanceof LlmException e && e.isRetryable();
    }

    // ------------------------------------------------------------------ blocking

    @Override
    public String complete(List<ChatMessage> messages, double temperature, int maxTokens, boolean jsonMode) {
        HttpRequest request = request(body(messages, temperature, maxTokens, jsonMode, false));
        return timed("complete", () -> resilient(() -> doComplete(request)));
    }

    private String doComplete(HttpRequest request) {
        try {
            HttpResponse<String> res = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw failure(res.statusCode(), res.body());
            }
            JsonNode root = mapper.readTree(res.body());
            JsonNode usage = root.path("usage");
            metrics.counter("llm.tokens", "type", "prompt").increment(usage.path("prompt_tokens").asDouble(0));
            metrics.counter("llm.tokens", "type", "completion").increment(usage.path("completion_tokens").asDouble(0));
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new LlmException("The AI provider returned an empty response", true);
            }
            return content;
        } catch (IOException e) {
            throw new LlmException("Could not reach the AI provider", true, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Request interrupted", false, e);
        }
    }

    // ------------------------------------------------------------------ streaming

    @Override
    public void stream(List<ChatMessage> messages, double temperature, int maxTokens, Consumer<String> onToken) {
        HttpRequest request = request(body(messages, temperature, maxTokens, false, true));
        timed("stream", () -> {
            // Retries/circuit breaker only guard opening the stream; once tokens flow we never replay.
            HttpResponse<Stream<String>> res = resilient(() -> openStream(request));
            try (Stream<String> lines = res.body()) {
                Iterator<String> it = lines.iterator();
                while (it.hasNext()) {
                    String line = it.next();
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if (data.equals("[DONE]")) {
                        break;
                    }
                    String token = mapper.readTree(data).path("choices").path(0)
                            .path("delta").path("content").asText("");
                    if (!token.isEmpty()) {
                        onToken.accept(token);
                    }
                }
            } catch (IOException e) {
                throw new LlmException("The AI stream was interrupted", false, e);
            }
            return null;
        });
    }

    private HttpResponse<Stream<String>> openStream(HttpRequest request) {
        try {
            HttpResponse<Stream<String>> res = http.send(request, HttpResponse.BodyHandlers.ofLines());
            if (res.statusCode() / 100 != 2) {
                String err;
                try (Stream<String> s = res.body()) {
                    err = s.collect(Collectors.joining("\n"));
                }
                throw failure(res.statusCode(), err);
            }
            return res;
        } catch (IOException e) {
            throw new LlmException("Could not reach the AI provider", true, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Request interrupted", false, e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private String body(List<ChatMessage> messages, double temperature, int maxTokens, boolean json, boolean stream) {
        ObjectNode root = mapper.createObjectNode();
        root.put("model", props.model());
        root.put("temperature", temperature);
        root.put("max_tokens", maxTokens);
        root.put("stream", stream);
        if (props.model().startsWith("openai/gpt-oss")) {
            root.put("reasoning_effort", "low"); // faster, and leaves token budget for the answer
        }
        if (json) {
            root.putObject("response_format").put("type", "json_object");
        }
        ArrayNode arr = root.putArray("messages");
        for (ChatMessage m : messages) {
            arr.addObject().put("role", m.role()).put("content", m.content());
        }
        return root.toString();
    }

    private HttpRequest request(String body) {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            throw new LlmNotConfiguredException("GROQ_API_KEY is not configured on the server");
        }
        return HttpRequest.newBuilder(URI.create(props.baseUrl() + "/chat/completions"))
                .timeout(props.timeout())
                .header("Authorization", "Bearer " + props.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    private LlmException failure(int status, String body) {
        boolean retryable = status == 429 || status >= 500;
        String snippet = body == null ? "" : body.substring(0, Math.min(body.length(), 300));
        log.warn("Groq returned HTTP {}: {}", status, snippet);
        return new LlmException("The AI provider returned HTTP " + status, retryable);
    }

    private <T> T resilient(Supplier<T> call) {
        return Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(breaker, call)).get();
    }

    private <T> T timed(String operation, Supplier<T> call) {
        Timer.Sample sample = Timer.start(metrics);
        String outcome = "success";
        try {
            return call.get();
        } catch (RuntimeException e) {
            outcome = "error";
            throw e;
        } finally {
            sample.stop(Timer.builder("llm.request.duration")
                    .description("Latency of calls to the LLM provider")
                    .tag("operation", operation)
                    .tag("outcome", outcome)
                    .register(metrics));
        }
    }
}
