package com.carmanual.carmanual.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carmanual.carmanual.models.Avaliacao;
import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.models.Plano;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.AvaliacaoRepository;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.PlanoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class DemoDataSeederTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final ClienteRepository clienteRepository = mock(ClienteRepository.class);
    private final MecanicoRepository mecanicoRepository = mock(MecanicoRepository.class);
    private final PlanoRepository planoRepository = mock(PlanoRepository.class);
    private final AvaliacaoRepository avaliacaoRepository = mock(AvaliacaoRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    @Test
    void runSeedsDemoRecordsAndFiveRatingsForEachMechanic() {
        when(userRepository.findByUsername(DemoDataSeeder.ADMIN_USERNAME)).thenReturn(Optional.empty());
        when(planoRepository.findFirstByNomeIgnoreCase(DemoDataSeeder.PLAN_NAME)).thenReturn(Optional.empty());
        when(clienteRepository.findByCpf(anyString())).thenReturn(Optional.empty());
        when(mecanicoRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(avaliacaoRepository.existsByClienteIdAndMecanicoId(anyLong(), anyLong())).thenReturn(false);
        when(avaliacaoRepository.findByMecanicoId(anyLong())).thenReturn(List.of());
        when(passwordEncoder.encode("seed-password")).thenReturn("encoded-password");

        AtomicLong clientIds = new AtomicLong();
        AtomicLong mechanicIds = new AtomicLong();
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(planoRepository.save(any(Plano.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente client = invocation.getArgument(0);
            client.setId(clientIds.incrementAndGet());
            return client;
        });
        when(mecanicoRepository.save(any(Mecanico.class))).thenAnswer(invocation -> {
            Mecanico mechanic = invocation.getArgument(0);
            if (mechanic.getId() == null) {
                mechanic.setId(mechanicIds.incrementAndGet());
            }
            return mechanic;
        });
        when(avaliacaoRepository.save(any(Avaliacao.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, clienteRepository, mecanicoRepository, planoRepository,
                avaliacaoRepository, passwordEncoder, "seed-password");

        seeder.run();

        ArgumentCaptor<User> adminCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(adminCaptor.capture());
        assertEquals("ADMIN", adminCaptor.getValue().getRole());
        assertEquals("encoded-password", adminCaptor.getValue().getPassword());
        verify(planoRepository).save(any(Plano.class));
        verify(clienteRepository, times(5)).save(any(Cliente.class));
        verify(mecanicoRepository, times(4)).save(any(Mecanico.class));
        ArgumentCaptor<Mecanico> mechanicsCaptor = ArgumentCaptor.forClass(Mecanico.class);
        verify(mecanicoRepository, times(4)).save(mechanicsCaptor.capture());
        assertEquals(4, mechanicsCaptor.getAllValues().stream()
                .filter(Mecanico::isPagamentoEmDia)
                .filter(mechanic -> mechanic.getDataUltimoPagamento() != null)
                .count());

        ArgumentCaptor<Avaliacao> ratingsCaptor = ArgumentCaptor.forClass(Avaliacao.class);
        verify(avaliacaoRepository, times(10)).save(ratingsCaptor.capture());
        assertEquals(2, ratingsCaptor.getAllValues().stream()
                .map(rating -> rating.getMecanico().getId())
                .distinct()
                .count());
        assertEquals(5, ratingsCaptor.getAllValues().stream()
                .filter(rating -> rating.getMecanico().getId().equals(1L))
                .count());
        assertEquals(5, ratingsCaptor.getAllValues().stream()
                .filter(rating -> rating.getMecanico().getId().equals(2L))
                .count());
        assertEquals(49.90, ratingsCaptor.getAllValues().get(0).getMecanico().getPlano().getPreco());
    }

    @Test
    void runRequiresAdminPasswordBeforeWritingSeedData() {
        when(userRepository.findByUsername(DemoDataSeeder.ADMIN_USERNAME)).thenReturn(Optional.empty());
        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, clienteRepository, mecanicoRepository, planoRepository,
                avaliacaoRepository, passwordEncoder, " ");

        assertThrows(IllegalStateException.class, seeder::run);
        verify(planoRepository, times(0)).save(any(Plano.class));
        verify(clienteRepository, times(0)).save(any(Cliente.class));
    }

    @Test
    void repeatedRunsDoNotDuplicateSeedClientsMechanicsOrRatings() {
        Map<String, User> users = new HashMap<>();
        Map<String, Plano> plans = new HashMap<>();
        Map<String, Cliente> clients = new HashMap<>();
        Map<String, Mecanico> mechanics = new HashMap<>();
        Set<String> ratingKeys = new HashSet<>();
        List<Avaliacao> ratings = new ArrayList<>();
        AtomicLong clientIds = new AtomicLong();
        AtomicLong mechanicIds = new AtomicLong();

        when(userRepository.findByUsername(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(users.get(invocation.getArgument(0))));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            users.put(user.getUsername(), user);
            return user;
        });
        when(planoRepository.findFirstByNomeIgnoreCase(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(
                        plans.get(((String) invocation.getArgument(0)).toLowerCase())));
        when(planoRepository.save(any(Plano.class))).thenAnswer(invocation -> {
            Plano plan = invocation.getArgument(0);
            plan.setId(1L);
            plans.put(plan.getNome().toLowerCase(), plan);
            return plan;
        });
        when(clienteRepository.findByCpf(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(clients.get(invocation.getArgument(0))));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente client = invocation.getArgument(0);
            client.setId(clientIds.incrementAndGet());
            clients.put(client.getCpf(), client);
            return client;
        });
        when(mecanicoRepository.findByEmailIgnoreCase(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(
                        mechanics.get(((String) invocation.getArgument(0)).toLowerCase())));
        when(mecanicoRepository.save(any(Mecanico.class))).thenAnswer(invocation -> {
            Mecanico mechanic = invocation.getArgument(0);
            if (mechanic.getId() == null) {
                mechanic.setId(mechanicIds.incrementAndGet());
            }
            mechanics.put(mechanic.getEmail().toLowerCase(), mechanic);
            return mechanic;
        });
        when(avaliacaoRepository.existsByClienteIdAndMecanicoId(anyLong(), anyLong()))
                .thenAnswer(invocation -> ratingKeys.contains(
                        invocation.getArgument(0) + ":" + invocation.getArgument(1)));
        when(avaliacaoRepository.save(any(Avaliacao.class))).thenAnswer(invocation -> {
            Avaliacao rating = invocation.getArgument(0);
            ratings.add(rating);
            ratingKeys.add(rating.getCliente().getId() + ":" + rating.getMecanico().getId());
            return rating;
        });
        when(avaliacaoRepository.findByMecanicoId(anyLong()))
                .thenAnswer(invocation -> ratings.stream()
                        .filter(rating -> rating.getMecanico().getId().equals(invocation.getArgument(0)))
                        .toList());
        when(passwordEncoder.encode("seed-password")).thenReturn("encoded-password");

        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, clienteRepository, mecanicoRepository, planoRepository,
                avaliacaoRepository, passwordEncoder, "seed-password");

        seeder.run();
        Map<String, Instant> initialPaymentDates = new HashMap<>();
        mechanics.forEach((email, mechanic) -> initialPaymentDates.put(email, mechanic.getDataUltimoPagamento()));
        seeder.run();

        verify(userRepository, times(2)).save(any(User.class));
        verify(planoRepository, times(2)).save(any(Plano.class));
        verify(clienteRepository, times(5)).save(any(Cliente.class));
        verify(mecanicoRepository, times(8)).save(any(Mecanico.class));
        verify(avaliacaoRepository, times(10)).save(any(Avaliacao.class));
        mechanics.forEach((email, mechanic) -> {
            assertTrue(mechanic.isPagamentoEmDia());
            assertEquals(initialPaymentDates.get(email), mechanic.getDataUltimoPagamento());
        });
    }
}
