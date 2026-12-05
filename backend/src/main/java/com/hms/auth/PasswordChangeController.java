package com.hms.auth;

import com.hms.auth.dto.PasswordChangeRequest;
import com.hms.identity.IdentitySecurityService;
import com.hms.security.HmsPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
public class PasswordChangeController {
    private final IdentitySecurityService identities;

    public PasswordChangeController(IdentitySecurityService identities) {
        this.identities = identities;
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> change(
            @Valid @RequestBody PasswordChangeRequest request,
            @AuthenticationPrincipal HmsPrincipal principal) {
        identities.changePassword(principal.user().getId(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
