package com.carmanual.carmanual.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.PlanoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

class MecanicoServiceTest {

    private final MecanicoRepository mechanicRepository = mock(MecanicoRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final MecanicoService service =
            new MecanicoService(mechanicRepository, mock(PlanoRepository.class), userRepository);

    @Test
    void atualizarRejectsAnotherUsersMechanicProfile() {
        Mecanico mechanic = new Mecanico();
        mechanic.setId(5L);
        mechanic.setEmail("owner@example.com");
        User user = new User();
        user.setUsername("other@example.com");
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(mechanicRepository.findById(5L)).thenReturn(Optional.of(mechanic));
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.atualizar(5L, new Mecanico(), authentication));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(mechanicRepository, never()).save(any(Mecanico.class));
    }

    @Test
    void atualizarDoesNotAllowTheOwnerToApproveTheirOwnCertificate() {
        Mecanico mechanic = new Mecanico();
        mechanic.setId(5L);
        mechanic.setEmail("owner@example.com");
        mechanic.setCertificadoStatus("pendente");
        User user = new User();
        user.setUsername(mechanic.getEmail());
        Mecanico request = new Mecanico();
        request.setNome("Nome atualizado");
        request.setCertificadoStatus("aprovado");
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(mechanicRepository.findById(5L)).thenReturn(Optional.of(mechanic));
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        when(mechanicRepository.save(any(Mecanico.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Mecanico updated = service.atualizar(5L, request, authentication);

        assertEquals("Nome atualizado", updated.getNome());
        assertEquals("pendente", updated.getCertificadoStatus());
    }
}
