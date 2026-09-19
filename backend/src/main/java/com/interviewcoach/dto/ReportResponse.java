package com.interviewcoach.dto;

/** Serialized as snake_case (revision_areas) via the global Jackson naming strategy. */
public record ReportResponse(
        int score,
        String strengths,
        String weaknesses,
        String revisionAreas,
        String verdict,
        String recommendation) {}
