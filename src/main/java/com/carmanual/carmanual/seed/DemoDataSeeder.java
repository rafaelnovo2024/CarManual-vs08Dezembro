package com.carmanual.carmanual.seed;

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
import java.util.List;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.seed.demo-data", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    static final String ADMIN_USERNAME = "admin@carmanual.local";
    static final String PLAN_NAME = "Plano Mensal CarManual";
    static final double PLAN_PRICE = 49.90;

    private static final List<ClientSeed> CLIENTS = List.of(
            new ClientSeed("Ana Costa", "00000000001", "cliente1@example.com", "(11) 90000-0001"),
            new ClientSeed("Bruno Lima", "00000000002", "cliente2@example.com", "(11) 90000-0002"),
            new ClientSeed("Carla Souza", "00000000003", "cliente3@example.com", "(11) 90000-0003"),
            new ClientSeed("Diego Alves", "00000000004", "cliente4@example.com", "(11) 90000-0004"),
            new ClientSeed("Eva Martins", "00000000005", "cliente5@example.com", "(11) 90000-0005"));

    private static final List<MechanicSeed> MECHANICS = List.of(
            new MechanicSeed("Rafael Oficina", "mecanico1@carmanual.local",
                    "Mecânica geral", "(11) 91111-0001"),
            new MechanicSeed("Marina Auto Center", "mecanico2@carmanual.local",
                    "Elétrica automotiva", "(11) 92222-0002"));

    private static final List<Integer> FIRST_MECHANIC_RATINGS = List.of(5, 4, 5, 5, 4);
    private static final List<Integer> SECOND_MECHANIC_RATINGS = List.of(4, 5, 4, 5, 5);

    private final UserRepository userRepository;
    private final ClienteRepository clienteRepository;
    private final MecanicoRepository mecanicoRepository;
    private final PlanoRepository planoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;

    public DemoDataSeeder(
            UserRepository userRepository,
            ClienteRepository clienteRepository,
            MecanicoRepository mecanicoRepository,
            PlanoRepository planoRepository,
            AvaliacaoRepository avaliacaoRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.admin-password:${ADMIN_PASSWORD:}}") String adminPassword) {
        this.userRepository = userRepository;
        this.clienteRepository = clienteRepository;
        this.mecanicoRepository = mecanicoRepository;
        this.planoRepository = planoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        ensureAdministrator();
        Plano plan = ensurePlan();
        List<Cliente> clients = ensureClients();
        List<Mecanico> mechanics = ensureMechanics(plan);

        for (int i = 0; i < mechanics.size(); i++) {
            List<Integer> ratings = i == 0 ? FIRST_MECHANIC_RATINGS : SECOND_MECHANIC_RATINGS;
            seedRatings(clients, mechanics.get(i), ratings);
        }
    }

    private void ensureAdministrator() {
        userRepository.findByUsername(ADMIN_USERNAME).ifPresentOrElse(user -> {
            String role = user.getRole();
            if (!"ADMIN".equalsIgnoreCase(role) && !"ROLE_ADMIN".equalsIgnoreCase(role)) {
                throw new IllegalStateException(
                        "A conta " + ADMIN_USERNAME + " já existe, mas não possui o papel ADMIN.");
            }
            if (adminPassword == null || adminPassword.isBlank()) {
                throw new IllegalStateException(
                        "Defina ADMIN_PASSWORD para configurar a senha da conta administrativa.");
            }
            user.setPassword(passwordEncoder.encode(adminPassword));
            userRepository.save(user);
        }, () -> {
            if (adminPassword == null || adminPassword.isBlank()) {
                throw new IllegalStateException(
                        "Defina a variável de ambiente ADMIN_PASSWORD para criar a conta administrativa.");
            }
            User admin = new User();
            admin.setUsername(ADMIN_USERNAME);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole("ADMIN");
            userRepository.save(admin);
        });
    }

    private Plano ensurePlan() {
        Plano plan = planoRepository.findFirstByNomeIgnoreCase(PLAN_NAME).orElseGet(Plano::new);
        plan.setNome(PLAN_NAME);
        plan.setPreco(PLAN_PRICE);
        return planoRepository.save(plan);
    }

    private List<Cliente> ensureClients() {
        List<Cliente> clients = new ArrayList<>();
        for (ClientSeed seed : CLIENTS) {
            Cliente client = clienteRepository.findByCpf(seed.cpf()).orElseGet(() -> {
                Cliente newClient = new Cliente();
                newClient.setNome(seed.name());
                newClient.setCpf(seed.cpf());
                newClient.setEmail(seed.email());
                newClient.setTelefone(seed.phone());
                return clienteRepository.save(newClient);
            });
            clients.add(client);
        }
        return clients;
    }

    private List<Mecanico> ensureMechanics(Plano plan) {
        List<Mecanico> mechanics = new ArrayList<>();
        for (MechanicSeed seed : MECHANICS) {
            Mecanico mechanic = mecanicoRepository.findByEmailIgnoreCase(seed.email()).orElseGet(() -> {
                Mecanico newMechanic = new Mecanico();
                newMechanic.setNome(seed.name());
                newMechanic.setEmail(seed.email());
                newMechanic.setEspecialidade(seed.specialty());
                newMechanic.setTelefone(seed.phone());
                newMechanic.setCertificadoStatus("aprovado");
                return newMechanic;
            });
            mechanic.setPlano(plan);
            if (mechanic.getDataUltimoPagamento() == null) {
                mechanic.setPagamentoEmDia(true);
                mechanic.setDataUltimoPagamento(Instant.now());
            }
            mechanics.add(mecanicoRepository.save(mechanic));
        }
        return mechanics;
    }

    private void seedRatings(List<Cliente> clients, Mecanico mechanic, List<Integer> ratings) {
        for (int i = 0; i < clients.size(); i++) {
            Cliente client = clients.get(i);
            if (avaliacaoRepository.existsByClienteIdAndMecanicoId(client.getId(), mechanic.getId())) {
                continue;
            }
            Avaliacao rating = new Avaliacao();
            rating.setCliente(client);
            rating.setMecanico(mechanic);
            rating.setNota(ratings.get(i));
            rating.setComentario("Avaliação demonstrativa " + (i + 1) + " para " + mechanic.getNome());
            avaliacaoRepository.save(rating);
        }

        double average = avaliacaoRepository.findByMecanicoId(mechanic.getId()).stream()
                .map(Avaliacao::getNota)
                .filter(rating -> rating != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0.0);
        mechanic.setAvaliacaoMedia(average);
        mecanicoRepository.save(mechanic);
    }

    private record ClientSeed(String name, String cpf, String email, String phone) {}

    private record MechanicSeed(String name, String email, String specialty, String phone) {}
}
