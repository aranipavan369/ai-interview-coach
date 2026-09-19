package com.interviewcoach.web;

import com.interviewcoach.dto.InterviewRequest;
import com.interviewcoach.dto.ReportResponse;
import com.interviewcoach.service.ReportService;
import jakarta.validation.Valid;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/report")
public class ReportController {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger(ReportController.class);
    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    public ReportResponse generate(@Valid @RequestBody InterviewRequest request) {
        long start = System.nanoTime();
        ReportResponse report = service.generate(request);
        log.info("report generated: topic={}, score={}, recommendation={}, {} ms",
                request.topic(), report.score(), report.recommendation(), (System.nanoTime() - start) / 1_000_000);
        return report;
    }
}
