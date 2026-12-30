package com.garage.oto.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CloudHealthStressController {

  @GetMapping("/healthz")
  public ResponseEntity<Map<String, Object>> healthz() {
    return ResponseEntity.ok(Map.of("status", "ok"));
  }

  @GetMapping("/api/stress")
  public ResponseEntity<Map<String, Object>> stress(
      @RequestParam(name = "ms", defaultValue = "250") long ms) {
    long boundedMs = Math.max(1L, Math.min(ms, 5000L));
    long durationNanos = boundedMs * 1_000_000L;
    long startNanos = System.nanoTime();
    double accumulator = 0.0;
    long iterations = 0L;

    while ((System.nanoTime() - startNanos) < durationNanos) {
      for (int i = 1; i <= 250; i++) {
        accumulator += Math.sin(i + iterations * 0.0001) * Math.cos(i * 0.5);
      }
      iterations++;
    }

    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", "ok");
    body.put("requestedMs", boundedMs);
    body.put("elapsedMs", elapsedMs);
    body.put("iterations", iterations);
    body.put("checksum", Math.round(accumulator * 1000.0) / 1000.0);
    return ResponseEntity.ok(body);
  }
}
