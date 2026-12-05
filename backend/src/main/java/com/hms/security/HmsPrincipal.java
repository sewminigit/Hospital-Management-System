package com.hms.security;
import com.hms.identity.entity.User; import java.util.UUID;
public record HmsPrincipal(User user, UUID familyId) {}
