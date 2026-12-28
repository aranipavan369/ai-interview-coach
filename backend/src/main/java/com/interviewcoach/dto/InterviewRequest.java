package com.interviewcoach.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InterviewRequest(
        @NotBlank @Size(max = 200) String topic,
        @NotBlank @Pattern(regexp = "Easy|Medium|Hard", message = "must be Easy, Medium or Hard") String difficulty,
        @NotNull @Size(max = 60) List<@Valid ChatMessage> conversationHistory,
        @Size(max = 36) String contextId) {

    public InterviewRequest(String topic, String difficulty, List<ChatMessage> conversationHistory) {
        this(topic, difficulty, conversationHistory, null);
    }
}
