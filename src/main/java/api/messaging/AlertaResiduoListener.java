package api.messaging;

import api.config.RabbitConfig;
import api.dto.MovimentacaoResiduoEventoDTO;
import api.service.AlertaResiduoService;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

// CAMADA: Mensageria (CONSUMER)
// RESPONSABILIDADE: ler a fila residuos.alertas e entregar cada evento ao AlertaResiduoService.
// Roda nas threads do Spring AMQP, separadas das threads HTTP: a requisição que registrou a
// movimentação já respondeu 201 quando este método é chamado. Se o consumidor estiver lento
// ou parado, as mensagens esperam na fila (durável) e são processadas quando ele voltar.
// REGRAS: falha ao processar é retentada até 3 vezes (application.properties) e depois vai para
// a fila residuos.alertas.dlq. A métrica residuos.eventos.consumidos, comparada com
// residuos.eventos.publicados, mostra se a fila está acumulando.
// SITUAÇÃO: implementada
@Component
public class AlertaResiduoListener {

    private static final Logger log = LoggerFactory.getLogger(AlertaResiduoListener.class);

    private final AlertaResiduoService alertaResiduoService;
    private final MeterRegistry metricas;

    public AlertaResiduoListener(AlertaResiduoService alertaResiduoService, MeterRegistry metricas) {
        this.alertaResiduoService = alertaResiduoService;
        this.metricas = metricas;
    }

    @RabbitListener(queues = RabbitConfig.FILA_ALERTAS)
    public void receber(MovimentacaoResiduoEventoDTO evento) {
        log.info("Evento recebido: movimentação {} ({} de {} em \"{}\")",
                evento.movimentacaoId(), evento.tipoMovimentacao(), evento.quantidade(), evento.materialNome());

        var alertas = alertaResiduoService.processar(evento);

        metricas.counter("residuos.eventos.consumidos", "evento", "movimentacao.registrada").increment();
        log.info("Evento da movimentação {} processado: {} alerta(s) gerado(s).",
                evento.movimentacaoId(), alertas.size());
    }
}
