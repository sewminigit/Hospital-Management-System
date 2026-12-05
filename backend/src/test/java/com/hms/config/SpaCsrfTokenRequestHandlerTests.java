package com.hms.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.DefaultCsrfToken;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaCsrfTokenRequestHandlerTests {
    @Test void materializesTheCookieTokenAndAcceptsItsRawHeaderValue() {
        var handler = new SpaCsrfTokenRequestHandler();
        var request = new MockHttpServletRequest();
        var token = new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "cookie-token");
        var materialized = new AtomicBoolean();

        handler.handle(request, new MockHttpServletResponse(), () -> { materialized.set(true); return token; });
        request.addHeader("X-XSRF-TOKEN", "cookie-token");

        assertTrue(materialized.get());
        assertEquals("cookie-token", handler.resolveCsrfTokenValue(request, token));
    }
}
