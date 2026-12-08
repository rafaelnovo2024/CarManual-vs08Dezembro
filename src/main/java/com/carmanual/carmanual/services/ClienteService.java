package com.carmanual.carmanual.services;

import com.carmanual.carmanual.exceptions.AuthorizationException;
import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.Plano;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.PlanoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClienteService {
    private final ClienteRepository repo;
    private final PlanoRepository planoRepo;
    private final UserRepository userRepo;

    public ClienteService(ClienteRepository repo, PlanoRepository planoRepo, UserRepository userRepo) {
        this.repo = repo;
        this.planoRepo = planoRepo;
        this.userRepo = userRepo;
    }

    public List<Cliente> listar(Authentication authentication) {
        if (isAdmin(authentication)) {
            return repo.findAll();
        }
        return repo.findByProprietarioId(currentUser(authentication).getId());
    }

    public Cliente buscar(Long id, Authentication authentication) {
        Cliente cliente = repo.findById(id).orElseThrow(() -> naoEncontrado("Cliente", id));
        verificarProprietario(cliente, authentication);
        return cliente;
    }

    public Cliente salvar(Cliente cliente, Long idPlan, Authentication authentication) {
        cliente.setCpf(normalizarCpf(cliente.getCpf()));
        if (repo.existsByCpf(cliente.getCpf())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "CPF já cadastrado.");
        }
        if (idPlan != null) {
            Plano plano = planoRepo.findById(idPlan)
                    .orElseThrow(() -> naoEncontrado("Plano", idPlan));
            cliente.setPlano(plano);
        }
        if (authentication != null && authentication.isAuthenticated()) {
            cliente.setProprietario(currentUser(authentication));
        } else {
            cliente.setProprietario(null);
        }
        return repo.save(cliente);
    }

    public Cliente atualizar(Long id, Cliente cliente, Authentication authentication) {
        Cliente existente = buscar(id, authentication);
        cliente.setCpf(normalizarCpf(cliente.getCpf()));
        if (repo.existsByCpfAndIdNot(cliente.getCpf(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "CPF já cadastrado.");
        }
        cliente.setId(id);
        cliente.setProprietario(existente.getProprietario());
        return repo.save(cliente);
    }

    public void excluir(Long id, Authentication authentication) {
        buscar(id, authentication);
        repo.deleteById(id);
    }

    public List<Cliente> porPlano(Long id) {
        return repo.findByPlanoId(id);
    }

    private void verificarProprietario(Cliente cliente, Authentication authentication) {
        if (isAdmin(authentication)) {
            return;
        }
        User usuario = currentUser(authentication);
        if (cliente.getProprietario() == null
                || !cliente.getProprietario().getId().equals(usuario.getId())) {
            throw new AuthorizationException("Acesso negado");
        }
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())
                        || "ADMIN".equals(authority.getAuthority()));
    }

    private User currentUser(Authentication authentication) {
        return userRepo.findByUsername(authentication.getName())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Usuário não encontrado: " + authentication.getName()));
    }

    private String normalizarCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CPF é obrigatório.");
        }
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() != 11) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CPF deve conter 11 dígitos.");
        }
        return digits;
    }

    private EntityNotFoundException naoEncontrado(String entidade, Long id) {
        return new EntityNotFoundException(entidade + " não encontrado com ID: " + id);
    }
}
