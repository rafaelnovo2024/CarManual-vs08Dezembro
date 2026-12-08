package com.carmanual.carmanual.services;

import com.carmanual.carmanual.models.PortalData;
import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.PortalDataRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class PortalDataService {
    private static final Set<String> RESOURCES = Set.of(
            "agendamentos", "anuncios", "diagnosticos", "avaliacoes", "historico",
            "veiculos", "alertas", "certificados", "agendas", "manuais", "pagamentos");
    private static final Set<String> PUBLIC_RESOURCES = Set.of("anuncios", "agendas", "avaliacoes");

    private final PortalDataRepository portalDataRepository;
    private final ClienteRepository clienteRepository;
    private final UserRepository userRepository;
    private final MecanicoRepository mecanicoRepository;
    private final ObjectMapper objectMapper;

    public PortalDataService(
            PortalDataRepository portalDataRepository,
            ClienteRepository clienteRepository,
            UserRepository userRepository,
            MecanicoRepository mecanicoRepository,
            ObjectMapper objectMapper) {
        this.portalDataRepository = portalDataRepository;
        this.clienteRepository = clienteRepository;
        this.userRepository = userRepository;
        this.mecanicoRepository = mecanicoRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> perfil(Authentication authentication) {
        User user = currentUser(authentication);
        Optional<Mecanico> mechanic = mecanicoRepository.findByEmailIgnoreCase(user.getUsername());
        if (mechanic.isPresent()) {
            return Map.of("type", "mecanico", "profile", mechanic.get());
        }

        Cliente client = clienteRepository.findFirstByProprietarioId(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Perfil de cliente ou mecânico não encontrado."));
        return Map.of("type", "usuario", "profile", client);
    }

    @Transactional
    public Map<String, Object> atualizarPerfil(
            String name, String email, String phone, Authentication authentication) {
        User user = currentUser(authentication);
        if (isAdmin(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Administradores não possuem perfil de cliente ou mecânico.");
        }
        if (name == null || name.isBlank() || email == null
                || !user.getUsername().equalsIgnoreCase(email.trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Nome é obrigatório e o e-mail de acesso não pode ser alterado por este formulário.");
        }

        Optional<Mecanico> mechanic = mecanicoRepository.findByEmailIgnoreCase(user.getUsername());
        if (mechanic.isPresent()) {
            Mecanico profile = mechanic.get();
            profile.setNome(name.trim());
            profile.setTelefone(phone);
            mecanicoRepository.save(profile);
        } else {
            Cliente profile = clienteRepository.findFirstByProprietarioId(user.getId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Perfil de cliente ou mecânico não encontrado."));
            profile.setNome(name.trim());
            profile.setTelefone(phone);
            clienteRepository.save(profile);
        }
        return perfil(authentication);
    }

    @Transactional
    public void atualizarStatusCertificado(
            Long mechanicId, String status, Authentication authentication) {
        if (!isAdmin(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Somente administradores podem revisar certificados.");
        }
        if (!"aprovado".equals(status) && !"rejeitado".equals(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status de certificado inválido.");
        }
        Mecanico mechanic = mecanicoRepository.findById(mechanicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mecânico não encontrado."));
        mechanic.setCertificadoStatus(status);
        mecanicoRepository.save(mechanic);
        Long mechanicUserId = mechanic.getEmail() == null ? null
                : userRepository.findByUsername(mechanic.getEmail()).map(User::getId).orElse(null);
        if (mechanicUserId != null) {
            for (PortalData record : portalDataRepository.findByResourceTypeOrderByIdAsc("certificados")) {
                if (!record.getOwner().getId().equals(mechanicUserId)) {
                    continue;
                }
                ObjectNode payload = readPayload(record).deepCopy();
                payload.put("status", status);
                record.setPayload(writePayload(payload));
                portalDataRepository.save(record);
            }
        }
    }

    @Transactional
    public List<JsonNode> enviarCertificado(JsonNode submitted, Authentication authentication) {
        User user = currentUser(authentication);
        Mecanico mechanic = mecanicoRepository.findByEmailIgnoreCase(user.getUsername())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Somente mecânicos podem enviar certificados."));
        if (submitted == null || !submitted.isObject()
                || submitted.path("arquivoBase64").asText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie um arquivo de certificado válido.");
        }

        ObjectNode payload = ((ObjectNode) submitted).deepCopy();
        payload.remove("ownerUserId");
        payload.remove("createdAt");
        payload.remove("updatedAt");
        String key = recordKey(payload);
        payload.put("usuarioId", mechanic.getId());
        payload.put("usuarioNome", mechanic.getNome());
        payload.put("status", "pendente");

        portalDataRepository.deleteByResourceTypeAndOwnerId("certificados", user.getId());
        portalDataRepository.save(new PortalData("certificados", key, user, writePayload(payload)));
        mechanic.setCertificadoStatus("pendente");
        mecanicoRepository.save(mechanic);
        return listar("certificados", authentication);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listarMecanicosPublicos() {
        return mecanicoRepository.findAll().stream()
                .filter(mechanic -> "aprovado".equalsIgnoreCase(
                        mechanic.getCertificadoStatus() == null ? "" : mechanic.getCertificadoStatus()))
                .map(mechanic -> Map.<String, Object>of(
                        "id", mechanic.getId(),
                        "nome", mechanic.getNome(),
                        "email", mechanic.getEmail() == null ? "" : mechanic.getEmail(),
                        "especialidade", mechanic.getEspecialidade() == null ? "" : mechanic.getEspecialidade(),
                        "certificadoStatus", mechanic.getCertificadoStatus() == null
                                ? "pendente" : mechanic.getCertificadoStatus(),
                        "avaliacaoMedia", mechanic.getAvaliacaoMedia() == null ? 0.0 : mechanic.getAvaliacaoMedia(),
                        "pagamentoEmDia", mechanic.isPagamentoEmDia(),
                        "dataUltimoPagamento", mechanic.getDataUltimoPagamento() == null
                                ? "" : mechanic.getDataUltimoPagamento().toString()))
                .toList();
    }

    @Transactional
    public List<JsonNode> listar(String resource, Authentication authentication) {
        validarResource(resource);
        User user = currentUser(authentication);
        boolean admin = isAdmin(authentication);
        List<PortalData> records = portalDataRepository.findByResourceTypeOrderByIdAsc(resource);
        List<JsonNode> visible = new ArrayList<>();

        for (PortalData record : records) {
            JsonNode payload = readPayload(record);
            if ("agendamentos".equals(resource)
                    && "pendente".equalsIgnoreCase(payload.path("status").asText())) {
                ObjectNode confirmed = payload.deepCopy();
                confirmed.put("status", "confirmado");
                record.setPayload(writePayload(confirmed));
                portalDataRepository.save(record);
                payload = confirmed;
            }
            if (canRead(resource, record, payload, user, admin)) {
                visible.add(withMetadata(payload, record));
            }
        }
        return visible;
    }

    @Transactional(readOnly = true)
    public Map<String, List<JsonNode>> listarTudo(Authentication authentication) {
        Map<String, List<JsonNode>> result = new LinkedHashMap<>();
        for (String resource : RESOURCES) {
            result.put(resource, listar(resource, authentication));
        }
        return result;
    }

    @Transactional
    public List<JsonNode> sincronizar(
            String resource, List<JsonNode> items, Authentication authentication) {
        validarResource(resource);
        if (items == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma lista de registros.");
        }

        User user = currentUser(authentication);
        boolean admin = isAdmin(authentication);
        sincronizarResource(resource, items, user, admin);
        return listar(resource, authentication);
    }

    @Transactional
    public Map<String, List<JsonNode>> sincronizarTudo(
            Map<String, List<JsonNode>> resources, Authentication authentication) {
        if (resources == null || !resources.keySet().equals(RESOURCES)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Envie todos os recursos de dados da página.");
        }
        User user = currentUser(authentication);
        boolean admin = isAdmin(authentication);
        for (Map.Entry<String, List<JsonNode>> entry : resources.entrySet()) {
            validarResource(entry.getKey());
            if (entry.getValue() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A lista de registros não pode ser nula.");
            }
        }
        resources.forEach((resource, items) -> sincronizarResource(resource, items, user, admin));
        return listarTudo(authentication);
    }

    private void sincronizarResource(String resource, List<JsonNode> items, User user, boolean admin) {
        Set<String> submittedKeys = new HashSet<>();

        for (JsonNode item : items) {
            if (item == null || !item.isObject()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada registro deve ser um objeto JSON.");
            }

            ObjectNode payload = ((ObjectNode) item).deepCopy();
            payload.remove("ownerUserId");
            payload.remove("createdAt");
            payload.remove("updatedAt");

            String recordKey = recordKey(payload);
            submittedKeys.add(recordKey);
            List<PortalData> matches = portalDataRepository.findByResourceTypeAndRecordKey(resource, recordKey);
            PortalData existing = matches.stream()
                    .filter(record -> canEdit(resource, record, user, admin))
                    .findFirst()
                    .orElse(null);

            if (!admin && existing != null
                    && ("anuncios".equals(resource) || "manuais".equals(resource)
                            || "certificados".equals(resource))) {
                JsonNode savedStatus = readPayload(existing).get("status");
                if (savedStatus != null) {
                    payload.set("status", savedStatus);
                }
            }
            applyServerManagedFields(resource, payload, existing == null, admin);
            String json = writePayload(payload);

            if (existing != null) {
                existing.setPayload(json);
                portalDataRepository.save(existing);
            } else if (matches.isEmpty()) {
                portalDataRepository.save(new PortalData(resource, recordKey, user, json));
            }
        }

        if (!admin) {
            if (submittedKeys.isEmpty()) {
                portalDataRepository.deleteByResourceTypeAndOwnerId(resource, user.getId());
            } else {
                portalDataRepository.deleteByResourceTypeAndOwnerIdAndRecordKeyNotIn(
                        resource, user.getId(), new ArrayList<>(submittedKeys));
            }
        }
    }

    private boolean canRead(
            String resource, PortalData record, JsonNode payload, User user, boolean admin) {
        if (admin || record.getOwner().getId().equals(user.getId())) {
            return true;
        }
        if (PUBLIC_RESOURCES.contains(resource)) {
            return !"anuncios".equals(resource)
                    || "ativo".equalsIgnoreCase(payload.path("status").asText());
        }
        if ("manuais".equals(resource)) {
            return "aprovado".equalsIgnoreCase(payload.path("status").asText());
        }
        if ("agendamentos".equals(resource)) {
            return belongsToMechanic(payload, user);
        }
        return false;
    }

    private boolean canEdit(String resource, PortalData record, User user, boolean admin) {
        if (admin || record.getOwner().getId().equals(user.getId())) {
            return true;
        }
        if ("agendamentos".equals(resource)) {
            return belongsToMechanic(readPayload(record), user);
        }
        return false;
    }

    private boolean belongsToMechanic(JsonNode payload, User user) {
        long mechanicId = payload.path("mecanicoId").asLong(-1);
        if (mechanicId <= 0) {
            return false;
        }
        return mecanicoRepository.findAll().stream()
                .anyMatch(mechanic -> mechanic.getId() == mechanicId
                        && mechanic.getEmail() != null
                        && mechanic.getEmail().equalsIgnoreCase(user.getUsername()));
    }

    private void applyServerManagedFields(
            String resource, ObjectNode payload, boolean creating, boolean admin) {
        if ("agendamentos".equals(resource) && !admin
                && "pendente".equalsIgnoreCase(payload.path("status").asText())) {
            payload.put("status", "confirmado");
        } else if ("pagamentos".equals(resource)) {
            payload.put("status", "pendente");
            payload.put("processamentoDisponivel", false);
        } else if (!admin && creating && ("anuncios".equals(resource)
                || "manuais".equals(resource) || "certificados".equals(resource))) {
            payload.put("status", "pendente");
        }
    }

    private ObjectNode withMetadata(JsonNode payload, PortalData record) {
        ObjectNode result = payload.deepCopy();
        result.put("ownerUserId", record.getOwner().getId());
        result.put("createdAt", record.getCreatedAt().toString());
        result.put("updatedAt", record.getUpdatedAt().toString());
        return result;
    }

    private String recordKey(ObjectNode payload) {
        JsonNode id = payload.get("id");
        if (id == null || id.isNull() || id.asText().isBlank()) {
            String generated = UUID.randomUUID().toString();
            payload.put("id", generated);
            return generated;
        }
        return id.asText();
    }

    private JsonNode readPayload(PortalData record) {
        try {
            return objectMapper.readTree(record.getPayload());
        } catch (Exception exception) {
            throw new IllegalStateException("Registro persistido está em formato JSON inválido.", exception);
        }
    }

    private String writePayload(JsonNode payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Não foi possível serializar o registro.", exception);
        }
    }

    private User currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação necessária.");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado."));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())
                        || "ADMIN".equals(authority.getAuthority()));
    }

    private void validarResource(String resource) {
        if (!RESOURCES.contains(resource)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recurso da página não encontrado.");
        }
    }
}
