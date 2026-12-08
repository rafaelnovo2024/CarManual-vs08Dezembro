package com.carmanual.carmanual.services;

import com.carmanual.carmanual.config.security.util.JWTUtil;
import com.carmanual.carmanual.controllers.AuthController.AuthResponse;
import com.carmanual.carmanual.controllers.AuthController.UserResponse;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.models.Cliente;
import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.repositories.ClienteRepository;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import com.carmanual.carmanual.controllers.AuthController.RegisterRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JWTUtil jwtUtil;
    private final ClienteRepository clienteRepository;
    private final MecanicoRepository mecanicoRepository;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JWTUtil jwtUtil,
            ClienteRepository clienteRepository,
            MecanicoRepository mecanicoRepository) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.clienteRepository = clienteRepository;
        this.mecanicoRepository = mecanicoRepository;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String username = request.username().trim();
        if (userRepository.findByUsername(username).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nome de usuário já cadastrado.");
        }

        String type = request.tipo() == null ? "" : request.tipo().trim().toLowerCase();
        if ("admin".equals(type)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Contas administrativas devem ser provisionadas pelo administrador do sistema.");
        }
        if (!type.isEmpty() && !"usuario".equals(type) && !"mecanico".equals(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de conta inválido.");
        }
        String normalizedCpf = null;
        if ("usuario".equals(type)) {
            if (request.nome() == null || request.nome().isBlank()
                    || request.cpf() == null || request.cpf().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Nome e CPF são obrigatórios para cadastrar um cliente.");
            }
            normalizedCpf = request.cpf().replaceAll("\\D", "");
            if (normalizedCpf.length() != 11) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CPF deve conter 11 dígitos.");
            }
            if (clienteRepository.existsByCpf(normalizedCpf)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "CPF já cadastrado.");
            }
        } else if ("mecanico".equals(type)
                && (request.nome() == null || request.nome().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome é obrigatório.");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        User savedUser = userRepository.save(user);

        if ("usuario".equals(type)) {
            Cliente cliente = new Cliente();
            cliente.setNome(request.nome().trim());
            cliente.setCpf(normalizedCpf);
            cliente.setEmail(username);
            cliente.setTelefone(request.telefone());
            cliente.setProprietario(savedUser);
            clienteRepository.save(cliente);
        } else if ("mecanico".equals(type)) {
            Mecanico mecanico = new Mecanico();
            mecanico.setNome(request.nome().trim());
            mecanico.setEmail(username);
            mecanico.setCnpj(request.cnpj());
            mecanico.setTelefone(request.telefone());
            mecanico.setEndereco(request.endereco());
            mecanico.setEspecialidade(request.especialidades());
            mecanico.setCertificadoStatus("pendente");
            mecanicoRepository.save(mecanico);
        }
        return new UserResponse(savedUser.getId(), savedUser.getUsername());
    }

    public AuthResponse login(String username, String password) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password));
        } catch (AuthenticationException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
        }

        return new AuthResponse(jwtUtil.generateToken(username), "Bearer");
    }
}
