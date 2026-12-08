package com.carmanual.carmanual.controllers;

import com.carmanual.carmanual.services.PortalDataService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/index3")
public class PortalDataController {
    private final PortalDataService service;

    public PortalDataController(PortalDataService service) {
        this.service = service;
    }

    @GetMapping("/profile")
    public Map<String, Object> perfil(Authentication authentication) {
        return service.perfil(authentication);
    }

    @PutMapping("/profile")
    public Map<String, Object> atualizarPerfil(
            @RequestBody ProfileUpdateRequest request, Authentication authentication) {
        return service.atualizarPerfil(request.nome(), request.email(), request.telefone(), authentication);
    }

    @PutMapping("/mechanics/{id}/certificate-status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizarStatusCertificado(
            @PathVariable Long id,
            @RequestBody CertificateStatusRequest request,
            Authentication authentication) {
        service.atualizarStatusCertificado(id, request.status(), authentication);
    }

    @PutMapping("/profile/certificate")
    public List<JsonNode> enviarCertificado(
            @RequestBody JsonNode certificate, Authentication authentication) {
        return service.enviarCertificado(certificate, authentication);
    }

    @GetMapping("/mechanics")
    public List<Map<String, Object>> listarMecanicosPublicos() {
        return service.listarMecanicosPublicos();
    }

    @GetMapping
    public Map<String, List<JsonNode>> listarTudo(Authentication authentication) {
        return service.listarTudo(authentication);
    }

    @GetMapping("/{resource}")
    public List<JsonNode> listar(@PathVariable String resource, Authentication authentication) {
        return service.listar(resource, authentication);
    }

    @PutMapping("/{resource}")
    public List<JsonNode> sincronizar(
            @PathVariable String resource,
            @RequestBody List<JsonNode> items,
            Authentication authentication) {
        return service.sincronizar(resource, items, authentication);
    }

    @PutMapping
    public Map<String, List<JsonNode>> sincronizarTudo(
            @RequestBody Map<String, List<JsonNode>> resources,
            Authentication authentication) {
        return service.sincronizarTudo(resources, authentication);
    }

    public record ProfileUpdateRequest(String nome, String email, String telefone) {}

    public record CertificateStatusRequest(String status) {}
}
