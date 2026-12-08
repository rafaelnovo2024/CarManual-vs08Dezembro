package com.carmanual.carmanual.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.models.PortalData;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.PortalDataRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import java.time.Instant;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

class PortalDataServiceTest {

    private final PortalDataRepository portalDataRepository = mock(PortalDataRepository.class);
    private final ClienteRepository clienteRepository = mock(ClienteRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final MecanicoRepository mecanicoRepository = mock(MecanicoRepository.class);
    private final PortalDataService service = new PortalDataService(
            portalDataRepository, clienteRepository, userRepository, mecanicoRepository, new ObjectMapper());

    @Test
    void atualizarPerfilPersistsOnlyTheAuthenticatedClientsEditableFields() {
        User user = new User();
        user.setId(9L);
        user.setUsername("cliente@example.com");
        Cliente client = new Cliente();
        client.setId(12L);
        client.setNome("Nome antigo");
        client.setEmail("cliente@example.com");

        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        when(mecanicoRepository.findByEmailIgnoreCase(user.getUsername())).thenReturn(Optional.empty());
        when(clienteRepository.findFirstByProprietarioId(user.getId())).thenReturn(Optional.of(client));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.atualizarPerfil(
                "Nome novo", user.getUsername(), "41999990000", authentication);

        assertEquals("Nome novo", client.getNome());
        assertEquals("41999990000", client.getTelefone());
        assertEquals(user.getUsername(), client.getEmail());
        assertEquals("usuario", result.get("type"));
        verify(clienteRepository).save(client);
    }

    @Test
    void atualizarPerfilRejectsChangingTheLoginEmail() {
        User user = new User();
        user.setId(9L);
        user.setUsername("cliente@example.com");
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.atualizarPerfil(
                        "Nome", "novo@example.com", "41999990000", authentication));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void atualizarStatusCertificadoRequiresAdministratorRole() {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "cliente@example.com", null, List.of(new SimpleGrantedAuthority("ROLE_USER")));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.atualizarStatusCertificado(7L, "aprovado", authentication));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    void atualizarStatusCertificadoUpdatesTheMechanicProfile() {
        Mecanico mechanic = new Mecanico();
        mechanic.setId(7L);
        mechanic.setEmail("mecanico@example.com");
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "admin@example.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        when(mecanicoRepository.findById(7L)).thenReturn(Optional.of(mechanic));
        when(userRepository.findByUsername(mechanic.getEmail())).thenReturn(Optional.empty());

        service.atualizarStatusCertificado(7L, "aprovado", authentication);

        assertEquals("aprovado", mechanic.getCertificadoStatus());
        verify(mecanicoRepository).save(mechanic);
    }

    @Test
    void listarMecanicosPublicosReturnsOnlyApprovedMechanics() {
        Mecanico approved = new Mecanico();
        approved.setId(1L);
        approved.setNome("Oficina Aprovada");
        approved.setEmail("aprovado@example.com");
        approved.setEspecialidade("Motor");
        approved.setCertificadoStatus("aprovado");
        approved.setPagamentoEmDia(true);
        approved.setDataUltimoPagamento(Instant.parse("2026-12-08T12:00:00Z"));

        Mecanico pending = new Mecanico();
        pending.setId(2L);
        pending.setNome("Oficina Pendente");
        pending.setCertificadoStatus("pendente");

        when(mecanicoRepository.findAll()).thenReturn(List.of(approved, pending));

        var result = service.listarMecanicosPublicos();

        assertEquals(1, result.size());
        assertEquals("Oficina Aprovada", result.get(0).get("nome"));
        assertEquals("aprovado", result.get(0).get("certificadoStatus"));
        assertEquals(true, result.get(0).get("pagamentoEmDia"));
        assertEquals("2026-12-08T12:00:00Z", result.get(0).get("dataUltimoPagamento"));
    }

    @Test
    void newClientAppointmentsArePersistedAsConfirmed() throws Exception {
        User client = new User();
        client.setId(9L);
        client.setUsername("aline@example.com");
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                client.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(userRepository.findByUsername(client.getUsername())).thenReturn(Optional.of(client));
        when(portalDataRepository.findByResourceTypeAndRecordKey("agendamentos", "88"))
                .thenReturn(List.of());
        when(portalDataRepository.findByResourceTypeOrderByIdAsc("agendamentos")).thenReturn(List.of());

        service.sincronizar("agendamentos", List.of(new ObjectMapper().readTree("""
                {
                  "id": 88,
                  "mecanicoId": 7,
                  "clienteId": 9,
                  "clienteNome": "Aline",
                  "data": "2026-12-10",
                  "hora": "10:00",
                  "descricao": "Revisão",
                  "status": "pendente"
                }
                """)), authentication);

        ArgumentCaptor<PortalData> saved = ArgumentCaptor.forClass(PortalData.class);
        verify(portalDataRepository).save(saved.capture());
        assertEquals("confirmado",
                new ObjectMapper().readTree(saved.getValue().getPayload()).path("status").asText());
    }

    @Test
    void mechanicCanReadConfirmedAppointmentsCreatedByAClient() {
        User mechanicUser = new User();
        mechanicUser.setId(20L);
        mechanicUser.setUsername("mecanico@example.com");
        User client = new User();
        client.setId(9L);
        Mecanico mechanic = new Mecanico();
        mechanic.setId(7L);
        mechanic.setEmail(mechanicUser.getUsername());
        PortalData appointment = new PortalData("agendamentos", "88", client,
                "{\"id\":88,\"mecanicoId\":7,\"clienteId\":9,\"status\":\"pendente\"}");

        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                mechanicUser.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(userRepository.findByUsername(mechanicUser.getUsername())).thenReturn(Optional.of(mechanicUser));
        when(portalDataRepository.findByResourceTypeOrderByIdAsc("agendamentos"))
                .thenReturn(List.of(appointment));
        when(mecanicoRepository.findAll()).thenReturn(List.of(mechanic));

        var result = service.listar("agendamentos", authentication);

        assertEquals(1, result.size());
        assertEquals("confirmado", result.get(0).path("status").asText());
        verify(portalDataRepository).save(appointment);
    }
}
