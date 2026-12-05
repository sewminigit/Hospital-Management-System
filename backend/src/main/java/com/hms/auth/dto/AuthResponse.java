package com.hms.auth.dto;
import java.util.*;
public record AuthResponse(String accessToken, long expiresIn, UserResponse user) { public record UserResponse(UUID id, String email, List<String> roles, boolean mustChangePassword) {} }
