package com.interviewcoach.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** One turn of the conversation. Clients may only send "user" or "assistant". */
public record ChatMessage(
        @NotBlank @Pattern(regexp = "user|assistant", message = "must be 'user' or 'assistant'") String role,
        @NotNull @Size(max = 8000) String content) {}
