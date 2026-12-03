package api.repository;

import api.enums.TipoAlertaResiduo;
import api.model.AlertaResiduo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

// CAMADA: Repository
// RESPONSABILIDADE: ler e gravar alertas na tabela alertas_residuos.
// SITUAÇÃO: implementada
@Repository
public interface AlertaResiduoRepository extends JpaRepository<AlertaResiduo, Long> {

    // Idempotência do consumidor: este evento já gerou este alerta?
    boolean existsByMovimentacaoIdAndTipo(Long movimentacaoId, TipoAlertaResiduo tipo);

    // Do alerta mais recente para o mais antigo.
    List<AlertaResiduo> findAllByOrderByCriadoEmDesc();
}
