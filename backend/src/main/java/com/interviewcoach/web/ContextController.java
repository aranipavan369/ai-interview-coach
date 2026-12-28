package com.interviewcoach.web;

import com.interviewcoach.service.RagClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ContextController {

    public record Documents(
            @NotNull @Size(max = 20000) String resume,
            @NotNull @Size(max = 20000) String jobDescription) {}

    private final RagClient rag;

    public ContextController(RagClient rag) {
        this.rag = rag;
    }

    @PostMapping("/api/context")
    public Map<?, ?> upload(@Valid @RequestBody Documents d) {
        return rag.upload(Map.of("resume", d.resume(), "job_description", d.jobDescription()));
    }
}
