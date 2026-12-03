package api.messaging;

import api.config.RabbitConfig;
import api.dto.MovimentacaoResiduoEventoDTO;
import api.model.MovimentacaoResiduo;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

// CAMADA: Mensageria (PRODUCER)
// RESPONSABILIDADE: publicar no RabbitMQ o evento "movimentação registrada". O Service avisa
// "isto aconteceu" e segue a vida, sem saber quem escuta e sem esperar o processamento.
// REGRAS:
//   - Publica só DEPOIS de a movimentação estar gravada: se houver transação aberta, espera o
//     commit; assim o consumidor nunca lê do banco um dado que ainda não existe (ou que sofreu
//     rollback).
//   - RabbitMQ fora do ar ou lento NÃO derruba a requisição: a movimentação já foi gravada.
//     A falha vira log WARN e a métrica residuos.eventos.publicados{resultado=falha}.
// SITUAÇÃO: implementada
@Component
public class MovimentacaoResiduoEventoPublisher {

    private static final Logger log = LoggerFactory.getLogger(MovimentacaoResiduoEventoPublisher.class);

    static final String METRICA_PUBLICADOS = "residuos.eventos.publicados";

    private final RabbitTemplate rabbitTemplate;
    private final MeterRegistry metricas;

    public MovimentacaoResiduoEventoPublisher(RabbitTemplate rabbitTemplate, MeterRegistry metricas) {
        this.rabbitTemplate = rabbitTemplate;
        this.metricas = metricas;
    }

    public void publicarRegistrada(MovimentacaoResiduo movimentacao) {
        var material = movimentacao.getMaterial();
        var evento = new MovimentacaoResiduoEventoDTO(
                "REGISTRADA",
                movimentacao.getId(),
                material.getId(),
                material.getNome(),
                movimentacao.getMovimentacaoResiduo(),
                movimentacao.getQuantidade(),
                Instant.now());

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            // Dentro de uma transação: só publica quando ela for confirmada.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enviar(evento);
                }
            });
        } else {
            // Sem transação aberta, o save() do Repository já confirmou a gravação.
            enviar(evento);
        }
    }

    private void enviar(MovimentacaoResiduoEventoDTO evento) {
        String routingKey = RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA;
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, evento);
            metricas.counter(METRICA_PUBLICADOS, "evento", routingKey, "resultado", "ok").increment();
            log.info("Evento publicado: {} (movimentação {}, material {})",
                    routingKey, evento.movimentacaoId(), evento.materialId());
        } catch (AmqpException e) {
            metricas.counter(METRICA_PUBLICADOS, "evento", routingKey, "resultado", "falha").increment();
            log.warn("Não foi possível publicar {} (movimentação {}): {}. A movimentação continua gravada.",
                    routingKey, evento.movimentacaoId(), e.getMessage());
        }
    }
}
