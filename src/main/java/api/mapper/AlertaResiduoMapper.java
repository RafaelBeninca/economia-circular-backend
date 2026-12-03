package api.mapper;

import api.dto.AlertaResiduoResponseDTO;
import api.model.AlertaResiduo;
import org.springframework.stereotype.Component;

import java.util.List;

// CAMADA: Mapper
// RESPONSABILIDADE: converter AlertaResiduo em AlertaResiduoResponseDTO. Não há o caminho
// inverso: alerta não é criado pela API, só pelo consumidor da fila.
// SITUAÇÃO: implementada
@Component
public class AlertaResiduoMapper {

    public AlertaResiduoResponseDTO toResponse(AlertaResiduo alerta) {
        return new AlertaResiduoResponseDTO(alerta.getId(), alerta.getTipo(), alerta.getMovimentacaoId(),
                alerta.getMaterialId(), alerta.getMaterialNome(), alerta.getSaldo(), alerta.getValorParado(),
                alerta.getMensagem(), alerta.getCriadoEm());
    }

    public List<AlertaResiduoResponseDTO> toResponseList(List<AlertaResiduo> alertas) {
        return alertas.stream().map(this::toResponse).toList();
    }
}
