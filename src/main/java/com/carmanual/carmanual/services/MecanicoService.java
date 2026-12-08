package com.carmanual.carmanual.services;
import jakarta.persistence.EntityNotFoundException;
import com.carmanual.carmanual.models.Mecanico;
import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.MecanicoRepository;
import com.carmanual.carmanual.repositories.PlanoRepository;
import com.carmanual.carmanual.repositories.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
@Service
public class MecanicoService {
    private final MecanicoRepository repo; private final PlanoRepository planoRepo;
    private final UserRepository userRepo;
    public MecanicoService(MecanicoRepository repo, PlanoRepository planoRepo, UserRepository userRepo){
        this.repo=repo;this.planoRepo=planoRepo;this.userRepo=userRepo;
    }
    public List<Mecanico> listar(){return repo.findAll();}
    public Mecanico buscar(Long id){return repo.findById(id).orElseThrow(() -> naoEncontrado("Mecânico", id));}
    public Mecanico salvar(Mecanico m, Long idPlan){
        if(idPlan != null) m.setPlano(planoRepo.findById(idPlan).orElseThrow(() -> naoEncontrado("Plano", idPlan)));
        return repo.save(m);
    }
    public Mecanico atualizar(Long id, Mecanico request, Authentication authentication) {
        Mecanico mechanic = buscar(id);
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())
                        || "ADMIN".equals(authority.getAuthority()));
        User user = authentication == null ? null
                : userRepo.findByUsername(authentication.getName()).orElse(null);
        boolean owner = user != null && mechanic.getEmail() != null
                && mechanic.getEmail().equalsIgnoreCase(user.getUsername());
        if (!admin && !owner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado.");
        }
        if (request.getNome() == null || request.getNome().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome é obrigatório.");
        }
        mechanic.setNome(request.getNome().trim());
        mechanic.setEspecialidade(request.getEspecialidade());
        mechanic.setCnpj(request.getCnpj());
        mechanic.setTelefone(request.getTelefone());
        mechanic.setEndereco(request.getEndereco());
        return repo.save(mechanic);
    }
    public void excluir(Long id){buscar(id);repo.deleteById(id);}
    public List<Mecanico> porPlano(Long id){return repo.findByPlanoId(id);}
    private EntityNotFoundException naoEncontrado(String entidade, Long id){return new EntityNotFoundException(entidade + " não encontrado com ID: " + id);}
}
