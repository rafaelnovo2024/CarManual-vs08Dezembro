package com.carmanual.carmanual.repositories;
import com.carmanual.carmanual.models.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface ClienteRepository extends JpaRepository<Cliente, Long> {
    List<Cliente> findByPlanoId(Long planoId);
    java.util.Optional<Cliente> findByCpf(String cpf);
    List<Cliente> findByProprietarioId(Long proprietarioId);
    Optional<Cliente> findFirstByProprietarioId(Long proprietarioId);
    boolean existsByCpf(String cpf);
    boolean existsByCpfAndIdNot(String cpf, Long id);
}
