package com.interviewcoach.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.dto.ReportResponse;
import com.interviewcoach.llm.LlmClient;
import com.interviewcoach.llm.LlmException;
import org.junit.jupiter.api.Test;

class ReportServiceTest {

    private final ReportService service = new ReportService(mock(LlmClient.class), new ObjectMapper());

    @Test
    void parsesJsonWrappedInCodeFence() {
        String raw = """
                ```json
                {"score": 78, "strengths": "Clear", "weaknesses": "Shallow",
                 "revision_areas": ["JVM", "Kafka"], "verdict": "Solid", "recommendation": "pass"}
                ```
                """;
        ReportResponse r = service.parse(raw);
        assertEquals(78, r.score());
        assertEquals("JVM, Kafka", r.revisionAreas());
        assertEquals("Pass", r.recommendation());
    }

    @Test
    void clampsScoreAndDerivesRecommendation() {
        ReportResponse r = service.parse("{\"score\": 250, \"strengths\": \"a\", \"weaknesses\": \"b\"}");
        assertEquals(100, r.score());
        assertEquals("Pass", r.recommendation());
    }

    @Test
    void invalidOutputRaisesLlmException() {
        assertThrows(LlmException.class, () -> service.parse("sorry, I cannot do that"));
    }
}
