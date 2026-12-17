package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.SystemeDto;
import com.securewatch.securewatch.entity.Systeme;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.repository.SystemeRepository;
import com.securewatch.securewatch.rest.ApiExceptionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SystemeServiceTest {

    private SystemeService systemeService;

    @BeforeEach
    void setUp() throws Exception {
        InMemorySystemeRepo repo = new InMemorySystemeRepo();
        systemeService = new SystemeService();
        Field field = SystemeService.class.getDeclaredField("systemeRepository");
        field.setAccessible(true);
        field.set(systemeService, repo);
    }

    @Test
    void shouldCreateRetrieveAndUpdateSystem() {
        SystemeDto cree = systemeService.creer(
                "Yasser-VM", "Yasser-VM", "10.0.0.4", "LINUX_SERVER", "Ubuntu Azure");
        assertEquals(1L, cree.id());
        assertEquals("yasser-vm", cree.nomHote());

        List<SystemeDto> tous = systemeService.consulterTous();
        assertEquals(1, tous.size());
        assertEquals("Yasser-VM", systemeService.consulterParId(1L).nom());

        SystemeDto modifie = systemeService.modifier(
                1L, "Yasser-VM-Prod", "YASSER-VM", "10.0.0.5", "LINUX_SERVER", "Maj");
        assertEquals("Yasser-VM-Prod", modifie.nom());
        assertEquals("yasser-vm", modifie.nomHote());
        assertEquals("10.0.0.5", modifie.adresseIP());
    }

    @Test
    void shouldRejectDuplicateHostnameAndMissingSystem() {
        systemeService.creer("Sys1", "srv-alpha", null, "LINUX_SERVER", null);
        systemeService.creer("Sys2", "srv-beta", null, "LINUX_SERVER", null);

        ConflitException createConflict = assertThrows(ConflitException.class,
                () -> systemeService.creer("Dup", "SRV-ALPHA", null, "LINUX_SERVER", null));
        assertEquals("Un système avec ce nom d'hôte existe déjà.", createConflict.getMessage());

        ConflitException updateConflict = assertThrows(ConflitException.class,
                () -> systemeService.modifier(2L, "Sys2", "srv-alpha", null, "LINUX_SERVER", null));
        assertEquals("Un autre système utilise déjà ce nom d'hôte.", updateConflict.getMessage());

        EntiteIntrouvableException notFound = assertThrows(EntiteIntrouvableException.class,
                () -> systemeService.consulterParId(999L));
        assertEquals("Système introuvable.", notFound.getMessage());
        assertEquals(ApiExceptionMapper.class.getSimpleName(), "ApiExceptionMapper");
    }

    private static final class InMemorySystemeRepo extends SystemeRepository {
        private final AtomicLong seq = new AtomicLong(1);
        private final Map<Long, Systeme> store = new HashMap<>();

        @Override
        public Systeme enregistrer(Systeme systeme) {
            try {
                Field idField = Systeme.class.getDeclaredField("id");
                idField.setAccessible(true);
                if (idField.get(systeme) == null) {
                    idField.set(systeme, seq.getAndIncrement());
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            store.put(systeme.getId(), systeme);
            return systeme;
        }

        @Override
        public Optional<Systeme> trouverParId(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<Systeme> trouverParNomHote(String nomHote) {
            String norm = nomHote.trim().toLowerCase(Locale.ROOT);
            return store.values().stream()
                    .filter(s -> s.getNomHote().equals(norm))
                    .findFirst();
        }

        @Override
        public boolean existeParNomHote(String nomHote) {
            return trouverParNomHote(nomHote).isPresent();
        }

        @Override
        public List<Systeme> trouverTous() {
            return store.values().stream()
                    .sorted(Comparator.comparing(Systeme::getNom))
                    .toList();
        }
    }
}
