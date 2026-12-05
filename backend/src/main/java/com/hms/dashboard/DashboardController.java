package com.hms.dashboard;
import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.web.bind.annotation.*; import java.util.Map;
@RestController @RequestMapping("/v1/dashboard") public class DashboardController {
    @GetMapping public Map<String, String> dashboard() { return Map.of("message", "Authenticated HMS dashboard placeholder."); }
    @GetMapping("/admin") @PreAuthorize("hasRole('ADMIN')") public Map<String, String> adminOnly() { return Map.of("message", "Administrator-only placeholder."); }
}
