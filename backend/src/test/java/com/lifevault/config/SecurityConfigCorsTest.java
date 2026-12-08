package com.lifevault.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigCorsTest {

    @Test
    void liveServerCorsAllowsOnlyConfiguredLoopbackOriginsAndCredentials() {
        var source = new SecurityConfig().corsConfigurationSource(
                "http://localhost:5500,http://127.0.0.1:5500"
        );
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/auth/refresh");
        CorsConfiguration configuration = source.getCorsConfiguration(request);

        assertEquals(
                "http://localhost:5500",
                configuration.checkOrigin("http://localhost:5500")
        );
        assertEquals(
                "http://127.0.0.1:5500",
                configuration.checkOrigin("http://127.0.0.1:5500")
        );
        assertNull(configuration.checkOrigin("http://example.com"));
        assertTrue(configuration.getAllowCredentials());
        assertTrue(configuration.getAllowedMethods().contains("POST"));
    }
}
