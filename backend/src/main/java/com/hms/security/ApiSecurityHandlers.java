package com.hms.security;
import jakarta.servlet.http.*; import org.springframework.http.MediaType; import org.springframework.security.access.AccessDeniedException; import org.springframework.security.web.*; import org.springframework.security.web.access.AccessDeniedHandler; import org.springframework.stereotype.Component; import java.io.IOException;
@Component public class ApiSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {
    @Override public void commence(HttpServletRequest request, HttpServletResponse response, org.springframework.security.core.AuthenticationException exception) throws IOException { write(response, HttpServletResponse.SC_UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Authentication is required."); }
    @Override public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception) throws IOException { write(response, HttpServletResponse.SC_FORBIDDEN, "ACCESS_DENIED", "You do not have permission to perform this action."); }
    private void write(HttpServletResponse response, int status, String code, String message) throws IOException { response.setStatus(status); response.setContentType(MediaType.APPLICATION_JSON_VALUE); response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}"); }
}
