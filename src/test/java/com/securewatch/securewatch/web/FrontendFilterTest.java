package com.securewatch.securewatch.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrontendFilterTest {

    @Test
    void shouldForwardAngularDeepLinksToIndex() {
        assertTrue(FrontendFilter.estRouteSpa("GET", "/incidents/42"));
        assertTrue(FrontendFilter.estRouteSpa("GET", "/tableau-de-bord"));
        assertTrue(FrontendFilter.estRouteSpa("HEAD", "/login"));
    }

    @Test
    void shouldNeverRewriteApiCalls() {
        assertFalse(FrontendFilter.estRouteSpa("GET", "/api"));
        assertFalse(FrontendFilter.estRouteSpa("GET", "/api/incidents/42"));
        assertFalse(FrontendFilter.estRouteSpa("GET", "/api/auth/me"));
    }

    @Test
    void shouldServeStaticFilesAndRootAsIs() {
        assertFalse(FrontendFilter.estRouteSpa("GET", "/"));
        assertFalse(FrontendFilter.estRouteSpa("GET", ""));
        assertFalse(FrontendFilter.estRouteSpa("GET", "/index.html"));
        assertFalse(FrontendFilter.estRouteSpa("GET", "/main-7ZLMFRYB.js"));
        assertFalse(FrontendFilter.estRouteSpa("GET", "/media/roboto-latin-400-normal.woff2"));
    }

    @Test
    void shouldIgnoreNonReadMethods() {
        assertFalse(FrontendFilter.estRouteSpa("POST", "/incidents/42"));
        assertFalse(FrontendFilter.estRouteSpa("DELETE", "/regles"));
    }

    @Test
    void contentSecurityPolicyShouldForbidInlineScriptsAndFraming() {
        assertTrue(FrontendFilter.CONTENT_SECURITY_POLICY.contains("script-src 'self'"));
        assertFalse(FrontendFilter.CONTENT_SECURITY_POLICY.contains("script-src 'self' 'unsafe-inline'"));
        assertTrue(FrontendFilter.CONTENT_SECURITY_POLICY.contains("frame-ancestors 'none'"));
    }
}
