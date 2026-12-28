package com.interviewcoach.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.interviewcoach.dto.ChatMessage;
import com.interviewcoach.dto.InterviewRequest;
import com.interviewcoach.dto.InterviewResponse;
import com.interviewcoach.llm.LlmClient;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class InterviewServiceTest {

    private final LlmClient llm = mock(LlmClient.class);
    private final InterviewService service = new InterviewService(llm, mock(RagClient.class));

    private static InterviewRequest request(int answered) {
        List<ChatMessage> history = new ArrayList<>();
        for (int i = 0; i < answered; i++) {
            history.add(new ChatMessage("assistant", "Question " + (i + 1)));
            history.add(new ChatMessage("user", "Answer " + (i + 1)));
        }
        return new InterviewRequest("Java & Spring Boot", "Medium", history);
    }

    @Test
    void nextStripsMarkerAndFlagsCompletion() {
        when(llm.complete(anyList(), anyDouble(), anyInt(), eq(false)))
                .thenReturn("Great session. [INTERVIEW COMPLETE]");

        InterviewResponse res = service.next(request(5));

        assertEquals("Great session.", res.response());
        assertTrue(res.complete());
    }

    @Test
    void nextIsNotCompleteMidInterview() {
        when(llm.complete(anyList(), anyDouble(), anyInt(), eq(false))).thenReturn("Next question?");

        InterviewResponse res = service.next(request(2));

        assertEquals("Next question?", res.response());
        assertFalse(res.complete());
    }

    @Test
    void streamHidesMarkerSplitAcrossTokens() {
        doAnswer(inv -> {
            Consumer<String> sink = inv.getArgument(3);
            sink.accept("Nice work. [INTERV");
            sink.accept("IEW COMPLETE]");
            return null;
        }).when(llm).stream(anyList(), anyDouble(), anyInt(), any());

        StringBuilder shown = new StringBuilder();
        boolean complete = service.stream(request(5), shown::append);

        assertEquals("Nice work.", shown.toString().trim());
        assertTrue(complete);
    }

    @Test
    void rejectsHistoryEndingWithAssistantMessage() {
        InterviewRequest bad = new InterviewRequest("Java", "Easy",
                List.of(new ChatMessage("assistant", "Q1")));
        assertThrows(IllegalArgumentException.class, () -> service.next(bad));
    }

    @Test
    void firstTurnSendsBeginPrompt() {
        when(llm.complete(anyList(), anyDouble(), anyInt(), eq(false))).thenReturn("Welcome! Question 1: ...");
        InterviewResponse res = service.next(request(0));
        assertFalse(res.complete());
        assertEquals("Welcome! Question 1: ...", res.response());
    }
}
