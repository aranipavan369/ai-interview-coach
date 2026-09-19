package com.interviewcoach.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record InterviewResponse(String response, @JsonProperty("is_complete") boolean complete) {}
