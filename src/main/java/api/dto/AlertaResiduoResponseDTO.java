package api.dto;

import api.enums.TipoAlertaResiduo;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

// CAMADA: DTO
// RESPONSABILIDADE: o que a API devolve sobre um alerta gerado pelo consumidor da fila.
// SITUAÇÃO: implementada
@Schema(description = "Um alerta gerado a partir de uma movimentação de resíduo")
public record AlertaResiduoResponseDTO(

        @Schema(description = "Id do alerta", example = "1")
        Long id,

        @Schema(description = "ESGOTADO (a saída zerou o saldo) ou VALOR_PARADO (valor acumulado acima do limite)",
                example = "VALOR_PARADO")
        TipoAlertaResiduo tipo,

        @Schema(description = "A movimentação que gerou o alerta", example = "3")
        Long movimentacaoId,

        @Schema(description = "O material do alerta", example = "1")
        Long materialId,

        @Schema(description = "Nome do material quando o alerta foi gerado", example = "Sucata de alumínio")
        String materialNome,

        @Schema(description = "Saldo do material quando o alerta foi gerado", example = "150.0")
        Double saldo,

        @Schema(description = "Saldo x preço por unidade quando o alerta foi gerado", example = "1275.0")
        Double valorParado,

        @Schema(description = "Explicação do alerta para quem gerencia os resíduos")
        String mensagem,

        @Schema(description = "Quando o consumidor gerou o alerta", example = "2026-12-03T14:23:11")
        LocalDateTime criadoEm
) {
}
