package com.interviewcoach.llm;

import com.interviewcoach.dto.ChatMessage;
import java.util.List;
import java.util.function.Consumer;

/** Thin abstraction over the chat-completion provider so services can be tested with a mock. */
public interface LlmClient {

    /** Blocking call. When {@code jsonMode} is true the model is asked for a JSON object. */
    String complete(List<ChatMessage> messages, double temperature, int maxTokens, boolean jsonMode);

    /** Streams content deltas to {@code onToken} as they arrive. */
    void stream(List<ChatMessage> messages, double temperature, int maxTokens, Consumer<String> onToken);
}
