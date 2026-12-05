package com.hms.auth.dto;
import jakarta.validation.constraints.*;
public record PasswordChangeRequest(@NotBlank @Size(min=12,max=128) String newPassword) {}
