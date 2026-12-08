package com.carmanual.carmanual.controllers;

import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.services.AvaliacaoService;
import com.carmanual.carmanual.services.ClienteService;
import com.carmanual.carmanual.services.DiagnosticoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cliente")
public class ClienteController {
    private final ClienteService service;
    private final DiagnosticoService diagnosticoService;
    private final AvaliacaoService avaliacaoService;

    public ClienteController(ClienteService service, DiagnosticoService diagnosticoService,
            AvaliacaoService avaliacaoService) {
        this.service = service;
        this.diagnosticoService = diagnosticoService;
        this.avaliacaoService = avaliacaoService;
    }

    @GetMapping
    public List<Cliente> listar(Authentication authentication) {
        return service.listar(authentication);
    }

    @GetMapping("/{id}")
    public Cliente buscar(@PathVariable Long id, Authentication authentication) {
        return service.buscar(id, authentication);
    }

    @PostMapping
    public ResponseEntity<Cliente> salvar(@Valid @RequestBody Cliente cliente,
            @RequestParam(required = false) Long idPlan, Authentication authentication) {
        Cliente salvo = service.salvar(cliente, idPlan, authentication);
        return ResponseEntity.ok(salvo);
    }

    @PutMapping("/{id}")
    public Cliente atualizar(@PathVariable Long id, @Valid @RequestBody Cliente cliente,
            Authentication authentication) {
        return service.atualizar(id, cliente, authentication);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> excluir(@PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean dryRun, Authentication authentication) {
        if (dryRun) {
            return ResponseEntity.ok(service.buscar(id, authentication));
        }
        service.excluir(id, authentication);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/diagnosticos")
    public Object diagnosticos(@PathVariable Long id, Authentication authentication) {
        service.buscar(id, authentication);
        return diagnosticoService.porCliente(id);
    }

    @GetMapping("/{id}/avaliacoes")
    public Object avaliacoes(@PathVariable Long id, Authentication authentication) {
        service.buscar(id, authentication);
        return avaliacaoService.porCliente(id);
    }
}
