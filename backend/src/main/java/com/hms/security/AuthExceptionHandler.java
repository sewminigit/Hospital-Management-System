package com.hms.security;
import com.hms.auth.AuthFailureException; import org.springframework.http.*; import org.springframework.web.bind.annotation.*; import java.util.Map;
@RestControllerAdvice public class AuthExceptionHandler {
    @ExceptionHandler(AuthFailureException.class) ResponseEntity<Map<String, String>> authenticationFailed() { return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("code", "AUTHENTICATION_FAILED", "message", "Invalid email or password.")); }
}
