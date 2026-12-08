package com.carmanual.carmanual.repositories;
import com.carmanual.carmanual.models.Plano;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PlanoRepository extends JpaRepository<Plano, Long> {
    Optional<Plano> findFirstByNomeIgnoreCase(String nome);
}
