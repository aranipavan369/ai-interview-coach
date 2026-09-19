package com.interviewcoach.service;

/**
 * Removes the [INTERVIEW COMPLETE] marker from a token stream, even when the marker
 * is split across several chunks, and remembers whether it was seen.
 */
final class MarkerFilter {

    private static final String MARKER = PromptFactory.COMPLETE_MARKER;

    private final StringBuilder pending = new StringBuilder();
    private boolean complete;

    /** Returns the text that is safe to show to the candidate right now. */
    String accept(String token) {
        if (complete) {
            return "";
        }
        pending.append(token);

        int idx = pending.indexOf(MARKER);
        if (idx >= 0) {
            complete = true;
            String out = pending.substring(0, idx).stripTrailing();
            pending.setLength(0);
            return out;
        }

        // Hold back a trailing fragment that could still turn into the marker.
        int keep = 0;
        int max = Math.min(pending.length(), MARKER.length() - 1);
        for (int k = max; k > 0; k--) {
            if (MARKER.startsWith(pending.substring(pending.length() - k))) {
                keep = k;
                break;
            }
        }
        String out = pending.substring(0, pending.length() - keep);
        pending.delete(0, pending.length() - keep);
        return out;
    }

    /** Call once the stream ends to release any held-back text. */
    String flush() {
        if (complete) {
            return "";
        }
        String out = pending.toString();
        pending.setLength(0);
        return out;
    }

    boolean isComplete() {
        return complete;
    }
}
