package com.interviewcoach.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PromptFactoryTest {

    @Test
    void asksForClosingMarkerOnlyAfterLastAnswer() {
        assertFalse(PromptFactory.interviewerSystemPrompt("Java", "Easy", 2)
                .contains("end your message with the exact marker"));
        assertTrue(PromptFactory.interviewerSystemPrompt("Java", "Easy", 5)
                .contains("end your message with the exact marker"));
    }
}
