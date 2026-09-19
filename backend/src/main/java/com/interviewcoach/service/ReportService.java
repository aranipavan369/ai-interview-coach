package com.interviewcoach.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.dto.InterviewRequest;
import com.interviewcoach.dto.ReportResponse;
import com.interviewcoach.llm.LlmClient;
import com.interviewcoach.llm.LlmException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

    private final LlmClient llm;
    private final ObjectMapper mapper;

    public ReportService(LlmClient llm, ObjectMapper mapper) {
        this.llm = llm;
        this.mapper = mapper;
    }

    public ReportResponse generate(InterviewRequest r) {
        if (PromptFactory.answered(r) == 0) {
            throw new IllegalArgumentException("Answer at least one question before requesting a report");
        }
        String raw = llm.complete(PromptFactory.reportMessages(r), 0.2, 2000, true);
        return parse(raw);
    }

    ReportResponse parse(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new LlmException("The model did not return a valid report", false);
        }
        JsonNode n;
        try {
            n = mapper.readTree(raw.substring(start, end + 1));
        } catch (JsonProcessingException e) {
            throw new LlmException("The model did not return a valid report", false, e);
        }

        int score = Math.max(0, Math.min(100, n.path("score").asInt(0)));
        String rec = text(n.get("recommendation"));
        String recommendation = rec.isBlank()
                ? (score >= 60 ? "Pass" : "Fail")
                : (rec.trim().equalsIgnoreCase("pass") ? "Pass" : "Fail");

        return new ReportResponse(
                score,
                text(n.get("strengths")),
                text(n.get("weaknesses")),
                text(n.get("revision_areas")),
                text(n.get("verdict")),
                recommendation);
    }

    /** Accepts either a string or an array of strings (models sometimes return lists). */
    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return "";
        }
        if (node.isArray()) {
            List<String> parts = new ArrayList<>();
            node.forEach(x -> parts.add(x.asText()));
            return String.join(", ", parts);
        }
        return node.asText("");
    }
}
