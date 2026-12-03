package api.dto;

import api.enums.TipoMovimentacaoResiduo;

import java.time.Instant;

// CAMADA: DTO / mensageria
// RESPONSABILIDADE: o evento que vai para o RabbitMQ: "uma movimentação de resíduo foi registrada".
// É um fato já ocorrido (por isso o nome no passado), e não uma ordem: quem publica não sabe
// nem precisa saber quem vai consumir. Contrato do evento: campo novo entra sempre como opcional,
// para não quebrar consumidores que ainda não o conhecem.
// SITUAÇÃO: implementada
public record MovimentacaoResiduoEventoDTO(

        // O que aconteceu. Hoje só REGISTRADA; a routing key é "movimentacao.registrada".
        String tipo,

        // A movimentação que gerou o evento. O consumidor usa este id para não processar o
        // mesmo evento duas vezes (idempotência).
        Long movimentacaoId,

        // O material movimentado.
        Long materialId,

        // O nome do material, para o log e o alerta não precisarem de outra consulta só para isso.
        String materialNome,

        // ENTRADA ou SAIDA.
        TipoMovimentacaoResiduo tipoMovimentacao,

        // Positiva na entrada, negativa na saída (R2).
        Double quantidade,

        // Quando o evento foi gerado.
        Instant ocorridoEm

) {
}
