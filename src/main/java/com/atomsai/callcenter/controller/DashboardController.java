package com.atomsai.callcenter.controller;

import com.atomsai.callcenter.dto.DashboardResponseDTO;
import com.atomsai.callcenter.dto.ErrorResponseDTO;
import com.atomsai.callcenter.service.StatsService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {

    private final StatsService statsService;

    public DashboardController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/api/stats")
    public ResponseEntity<?> getStats(
            @RequestParam(name = "run_id", required = false) String runId) {
        if (runId == null || runId.isBlank()) {
            return invalidRunId();
        }
        return ResponseEntity.ok(statsService.getStats(runId.trim()));
    }

    @GetMapping("/api/dashboard")
    public ResponseEntity<?> getDashboard(
            @RequestParam(name = "run_id", required = false) String runId) {
        if (runId == null || runId.isBlank()) {
            return invalidRunId();
        }
        return ResponseEntity.ok(statsService.getDashboard(runId.trim()));
    }

    private static ResponseEntity<ErrorResponseDTO> invalidRunId() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponseDTO(
                        List.of(new ErrorResponseDTO.ValidationError(
                                "run_id",
                                "REQUIRED",
                                "run_id query parameter is required",
                                "missing")),
                        new ErrorResponseDTO.Context(null, null, null, null)));
    }
}
