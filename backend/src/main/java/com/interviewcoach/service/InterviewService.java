package com.interviewcoach.service;

import static com.interviewcoach.service.PromptFactory.COMPLETE_MARKER;
import static com.interviewcoach.service.PromptFactory.MAX_QUESTIONS;

import com.interviewcoach.dto.ChatMessage;
import com.interviewcoach.dto.InterviewRequest;
import com.interviewcoach.dto.InterviewResponse;
import com.interviewcoach.llm.LlmClient;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

@Service
public class InterviewService {

    private static final double TEMPERATURE = 0.7;
    private static final int MAX_TOKENS = 1500;

    private final LlmClient llm;

    private final RagClient rag;

    public InterviewService(LlmClient llm, RagClient rag) {
        this.llm = llm;
        this.rag = rag;
    }

    private List<ChatMessage> messages(InterviewRequest r) {
        List<ChatMessage> h = r.conversationHistory();
        StringBuilder query = new StringBuilder(r.topic());
        h.subList(Math.max(0, h.size() - 2), h.size()).forEach(m -> query.append('\n').append(m.content()));
        return PromptFactory.interviewMessages(r, rag.retrieve(r.contextId(), query.toString()));
    }

    /** A non-empty history must end with the candidate's answer. */
    public void validate(InterviewRequest r) {
        List<ChatMessage> h = r.conversationHistory();
        if (!h.isEmpty() && !"user".equals(h.get(h.size() - 1).role())) {
            throw new IllegalArgumentException("conversation_history must end with a candidate answer");
        }
    }

    public InterviewResponse next(InterviewRequest r) {
        validate(r);
        String raw = llm.complete(messages(r), TEMPERATURE, MAX_TOKENS, false);
        boolean complete = raw.contains(COMPLETE_MARKER) || PromptFactory.answered(r) >= MAX_QUESTIONS;
        return new InterviewResponse(raw.replace(COMPLETE_MARKER, "").trim(), complete);
    }

    /** Streams the reply to {@code onToken}; returns true when the interview is over. */
    public boolean stream(InterviewRequest r, Consumer<String> onToken) {
        validate(r);
        MarkerFilter filter = new MarkerFilter();
        llm.stream(messages(r), TEMPERATURE, MAX_TOKENS, token -> {
            String out = filter.accept(token);
            if (!out.isEmpty()) {
                onToken.accept(out);
            }
        });
        String rest = filter.flush();
        if (!rest.isEmpty()) {
            onToken.accept(rest);
        }
        return filter.isComplete() || PromptFactory.answered(r) >= MAX_QUESTIONS;
    }
}
