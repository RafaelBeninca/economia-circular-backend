package api.messaging;

import api.config.RabbitConfig;
import api.dto.MovimentacaoResiduoEventoDTO;
import api.model.MovimentacaoResiduo;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// CAMADA: Mensageria (PRODUCER)
// RESPONSABILIDADE: publicar no RabbitMQ o evento "movimentação registrada". O Service avisa
// "isto aconteceu" e segue a vida, sem saber quem escuta e sem esperar o processamento.
// REGRAS:
//   - Publica só DEPOIS de a movimentação estar gravada: se houver transação aberta, espera o
//     commit; assim o consumidor nunca lê do banco um dado que ainda não existe (ou que sofreu
//     rollback).
//   - O envio pela rede acontece FORA da thread da requisição HTTP, num pool próprio e pequeno.
//     Medido: com o RabbitMQ travado (docker compose pause), reconectar dentro da requisição
//     segurava o POST por 10 a 50 s. Fora dela, a requisição responde na hora.
//     Isto NÃO substitui o broker: a fila de verdade continua sendo a do RabbitMQ; o pool só
//     tira a espera de rede do caminho da resposta.
//   - RabbitMQ fora do ar, lento ou pool lotado NÃO derruba a requisição: a movimentação já foi
//     gravada. A falha vira log WARN e a métrica residuos.eventos.publicados com
//     resultado=falha (o broker recusou) ou resultado=descartado (pool lotado).
// SITUAÇÃO: implementada
@Component
public class MovimentacaoResiduoEventoPublisher {

    private static final Logger log = LoggerFactory.getLogger(MovimentacaoResiduoEventoPublisher.class);

    static final String METRICA_PUBLICADOS = "residuos.eventos.publicados";

    // Quantos envios podem esperar o broker ao mesmo tempo. Passou disso (broker travado durante
    // um pico), o evento é descartado com aviso, em vez de acumular memória sem limite.
    private static final int ENVIOS_PENDENTES_MAXIMOS = 1000;

    private final RabbitTemplate rabbitTemplate;
    private final MeterRegistry metricas;
    private final Executor envios;

    @Autowired
    public MovimentacaoResiduoEventoPublisher(RabbitTemplate rabbitTemplate, MeterRegistry metricas) {
        this(rabbitTemplate, metricas, criarPoolDeEnvio());
    }

    // Usado pelos testes, que passam um Executor que roda na hora (ou que recusa).
    MovimentacaoResiduoEventoPublisher(RabbitTemplate rabbitTemplate, MeterRegistry metricas, Executor envios) {
        this.rabbitTemplate = rabbitTemplate;
        this.metricas = metricas;
        this.envios = envios;
    }

    // 2 threads ("publica-evento-1", "publica-evento-2") e fila limitada. A política padrão
    // (AbortPolicy) lança RejectedExecutionException quando a fila enche: tratada em agendarEnvio.
    private static ExecutorService criarPoolDeEnvio() {
        var contador = new AtomicInteger();
        return new ThreadPoolExecutor(2, 2, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(ENVIOS_PENDENTES_MAXIMOS),
                tarefa -> {
                    var thread = new Thread(tarefa, "publica-evento-" + contador.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                });
    }

    @PreDestroy
    void encerrar() {
        if (envios instanceof ExecutorService pool) {
            pool.shutdown();
        }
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
                    agendarEnvio(evento);
                }
            });
        } else {
            // Sem transação aberta, o save() do Repository já confirmou a gravação.
            agendarEnvio(evento);
        }
    }

    // Entrega o envio ao pool e volta na hora: a requisição HTTP não espera o RabbitMQ.
    private void agendarEnvio(MovimentacaoResiduoEventoDTO evento) {
        String routingKey = RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA;
        try {
            envios.execute(() -> enviar(evento));
        } catch (RejectedExecutionException e) {
            metricas.counter(METRICA_PUBLICADOS, "evento", routingKey, "resultado", "descartado").increment();
            log.warn("Evento {} da movimentação {} descartado: {} envios já esperam o RabbitMQ. "
                    + "A movimentação continua gravada.", routingKey, evento.movimentacaoId(), ENVIOS_PENDENTES_MAXIMOS);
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
