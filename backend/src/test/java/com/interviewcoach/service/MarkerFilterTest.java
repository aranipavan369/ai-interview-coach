package com.interviewcoach.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MarkerFilterTest {

    @Test
    void passesPlainTextThrough() {
        MarkerFilter f = new MarkerFilter();
        String out = f.accept("Hello ") + f.accept("world") + f.flush();
        assertEquals("Hello world", out);
        assertFalse(f.isComplete());
    }

    @Test
    void removesMarkerSplitAcrossChunks() {
        MarkerFilter f = new MarkerFilter();
        String out = f.accept("Well done. [INTER") + f.accept("VIEW COMP") + f.accept("LETE]") + f.flush();
        assertEquals("Well done.", out.trim());
        assertTrue(f.isComplete());
    }

    @Test
    void keepsBracketsThatAreNotTheMarker() {
        MarkerFilter f = new MarkerFilter();
        String out = f.accept("Use arr[") + f.accept("0] here") + f.flush();
        assertEquals("Use arr[0] here", out);
        assertFalse(f.isComplete());
    }
}
