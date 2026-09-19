package com.interviewcoach.web;

import com.interviewcoach.dto.InterviewRequest;
import com.interviewcoach.dto.InterviewResponse;
import com.interviewcoach.service.InterviewService;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/interview")
public class InterviewController {

    private static final Logger log = LoggerFactory.getLogger(InterviewController.class);

    private final InterviewService service;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public InterviewController(InterviewService service) {
        this.service = service;
    }

    /** Non-streaming endpoint, same contract as the original FastAPI backend. */
    @PostMapping("/next")
    public InterviewResponse next(@Valid @RequestBody InterviewRequest request) {
        return service.next(request);
    }

    /**
     * Server-Sent Events. Events: "token" {"t": "..."}, "done" {"is_complete": bool}, "error" {"message": "..."}.
     */
    @PostMapping("/stream")
    public SseEmitter stream(@Valid @RequestBody InterviewRequest request, HttpServletResponse response) {
        service.validate(request); // fail fast with a proper 400 before switching to SSE

        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no"); // stop proxies from buffering the stream

        SseEmitter emitter = new SseEmitter(120_000L);
        emitter.onTimeout(emitter::complete);

        executor.execute(() -> {
            long start = System.nanoTime();
            try {
                boolean complete = service.stream(request, token -> send(emitter, "token", Map.of("t", token)));
                send(emitter, "done", Map.of("is_complete", complete));
                emitter.complete();
                log.info("interview stream ok: topic={}, difficulty={}, answered={}, complete={}, {} ms",
                        request.topic(), request.difficulty(),
                        request.conversationHistory().stream().filter(m -> "user".equals(m.role())).count(),
                        complete, (System.nanoTime() - start) / 1_000_000);
            } catch (UncheckedIOException e) {
                log.debug("Client disconnected during stream");
                emitter.complete();
            } catch (Exception e) {
                log.warn("Interview stream failed: {}", e.toString());
                try {
                    send(emitter, "error", Map.of("message", "The AI service is unavailable right now. Please try again."));
                } catch (UncheckedIOException ignored) {
                    // client already gone
                }
                emitter.complete();
            }
        });
        return emitter;
    }

    private static void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
