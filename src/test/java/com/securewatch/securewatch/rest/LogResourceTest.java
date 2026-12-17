package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.integration.GraylogClient;
import com.securewatch.securewatch.integration.GraylogConfiguration;
import com.securewatch.securewatch.integration.GraylogSearchPage;
import com.securewatch.securewatch.service.LogIntegrationService;
import jakarta.ws.rs.DefaultValue;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LogResourceTest {

    @Test
    void shouldDeclareDefaultLimitOf50() throws NoSuchMethodException {
        Method method = LogResource.class.getMethod(
                "rechercherEvenementsSecurite",
                String.class, String.class, String.class, int.class, int.class);
        DefaultValue defaultLimit = method.getParameters()[4].getAnnotation(DefaultValue.class);
        assertNotNull(defaultLimit);
        assertEquals("50", defaultLimit.value());
    }

    @Test
    void shouldAcceptValidLimitAndBoundary500() throws Exception {
        AtomicInteger capturedLimit = new AtomicInteger();
        LogResource resource = creerResource(capturedLimit);

        GraylogSearchPage page50 = resource.rechercherEvenementsSecurite("*", null, null, 0, 50);
        assertEquals(50, capturedLimit.get());
        assertEquals(50, page50.limit());

        GraylogSearchPage page500 = resource.rechercherEvenementsSecurite("*", null, null, 0, 500);
        assertEquals(500, capturedLimit.get());
        assertEquals(500, page500.limit());
    }

    @Test
    void shouldRejectZeroNegativeAndOversizedLimits() throws Exception {
        AtomicInteger capturedLimit = new AtomicInteger();
        LogResource resource = creerResource(capturedLimit);

        assertThrows(IllegalArgumentException.class,
                () -> resource.rechercherEvenementsSecurite("*", null, null, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> resource.rechercherEvenementsSecurite("*", null, null, 0, -5));
        assertThrows(IllegalArgumentException.class,
                () -> resource.rechercherEvenementsSecurite("*", null, null, 0, 501));
    }

    private static LogResource creerResource(AtomicInteger capturedLimit) throws ReflectiveOperationException {
        GraylogConfiguration config = new GraylogConfiguration(
                "http://127.0.0.1:9000", "token", "stream-1", 100, 60, 5000, 10000, 5, false);
        GraylogClient stubClient = new GraylogClient(config);
        LogIntegrationService stubService = new LogIntegrationService(stubClient, config) {
            @Override
            public GraylogSearchPage rechercherPageEvenementsSecurite(
                    String requete, LocalDateTime debut, LocalDateTime fin, int offset, int limit) {
                capturedLimit.set(limit);
                return new GraylogSearchPage(List.of(), 0, offset, limit);
            }
        };

        LogResource resource = new LogResource();
        Field field = LogResource.class.getDeclaredField("logIntegrationService");
        field.setAccessible(true);
        field.set(resource, stubService);
        return resource;
    }
}
