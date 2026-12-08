package com.carmanual.carmanual.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.carmanual.carmanual.exceptions.AuthorizationException;
import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.PlanoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

class ClienteServiceAuthorizationTest {

    private final ClienteRepository clienteRepository = mock(ClienteRepository.class);
    private final PlanoRepository planoRepository = mock(PlanoRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ClienteService service =
            new ClienteService(clienteRepository, planoRepository, userRepository);

    @Test
    void regularUserOnlyListsOwnedClients() {
        User owner = user(7L, "owner");
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));

        service.listar(authentication("owner", "ROLE_USER"));

        verify(clienteRepository).findByProprietarioId(7L);
    }

    @Test
    void adminCanListAllClientsWithoutOwnerFiltering() {
        service.listar(authentication("admin", "ROLE_ADMIN"));

        verify(clienteRepository).findAll();
        verifyNoInteractions(userRepository);
    }

    @Test
    void regularUserCannotReadAnotherUsersClient() {
        Cliente cliente = new Cliente();
        cliente.setProprietario(user(8L, "other"));
        when(clienteRepository.findById(3L)).thenReturn(Optional.of(cliente));
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(user(7L, "owner")));

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> service.buscar(3L, authentication("owner", "ROLE_USER")));

        assertEquals("Acesso negado", exception.getMessage());
    }

    @Test
    void adminCanReadAnotherUsersClient() {
        Cliente cliente = new Cliente();
        cliente.setProprietario(user(8L, "other"));
        when(clienteRepository.findById(3L)).thenReturn(Optional.of(cliente));

        assertSame(cliente, service.buscar(3L, authentication("admin", "ROLE_ADMIN")));
        verifyNoInteractions(userRepository);
    }

    @Test
    void createNormalizesCpfAndAssignsAuthenticatedOwner() {
        User owner = user(7L, "owner");
        Cliente cliente = new Cliente();
        cliente.setNome("Cliente teste");
        cliente.setCpf("123.456.789-01");
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(clienteRepository.existsByCpf("12345678901")).thenReturn(false);
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Cliente saved = service.salvar(cliente, null, authentication("owner", "ROLE_USER"));

        assertEquals("12345678901", saved.getCpf());
        assertSame(owner, saved.getProprietario());
        verify(clienteRepository).save(cliente);
    }

    @Test
    void createRejectsDuplicateCpfWithConflict() {
        Cliente cliente = new Cliente();
        cliente.setCpf("12345678901");
        when(clienteRepository.existsByCpf("12345678901")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.salvar(cliente, null, authentication("owner", "ROLE_USER")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void updatePreservesExistingOwner() {
        User owner = user(7L, "owner");
        Cliente existing = new Cliente();
        existing.setId(3L);
        existing.setCpf("12345678901");
        existing.setProprietario(owner);
        Cliente update = new Cliente();
        update.setCpf("123.456.789-02");
        update.setProprietario(user(8L, "attacker"));
        when(clienteRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(clienteRepository.existsByCpfAndIdNot("12345678902", 3L)).thenReturn(false);
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Cliente saved = service.atualizar(3L, update, authentication("owner", "ROLE_USER"));

        assertSame(owner, saved.getProprietario());
        assertEquals(3L, saved.getId());
    }

    private User user(Long id, String username) {
        return new User(id, username, "encoded-password", "USER");
    }

    private Authentication authentication(String username, String role) {
        return UsernamePasswordAuthenticationToken.authenticated(
                username, null, List.of(new SimpleGrantedAuthority(role)));
    }
}
