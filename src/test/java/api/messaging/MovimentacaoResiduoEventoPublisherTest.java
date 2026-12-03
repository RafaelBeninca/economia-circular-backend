package api.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import api.config.RabbitConfig;
import api.dto.MovimentacaoResiduoEventoDTO;
import api.enums.TipoMovimentacaoResiduo;
import api.enums.TipoUnidadeMedida;
import api.model.Material;
import api.model.MovimentacaoResiduo;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MovimentacaoResiduoEventoPublisherTest {

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    // Nos testes o envio roda na hora (Runnable::run), em vez de ir para o pool de threads.
    private final MovimentacaoResiduoEventoPublisher publisher =
            new MovimentacaoResiduoEventoPublisher(rabbitTemplate, metricas, Runnable::run);

    @AfterEach
    void limparTransacaoSimulada() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static MovimentacaoResiduo movimentacao() {
        var material = new Material("Sucata de alumínio", TipoUnidadeMedida.QUILO, 8.5);
        material.setId(1L);
        var movimentacao = new MovimentacaoResiduo(TipoMovimentacaoResiduo.SAIDA, -15.0, "Venda");
        movimentacao.setId(10L);
        movimentacao.setMaterial(material);
        return movimentacao;
    }

    private double contador(String resultado) {
        return metricas.counter("residuos.eventos.publicados",
                "evento", "movimentacao.registrada", "resultado", resultado).count();
    }

    @Test
    @DisplayName("publica na exchange residuos.eventos, routing key movimentacao.registrada, com o evento preenchido")
    void publicaNaExchange() {
        publisher.publicarRegistrada(movimentacao());

        var corpo = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE),
                eq(RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA), corpo.capture());
        var evento = (MovimentacaoResiduoEventoDTO) corpo.getValue();
        assertThat(evento.tipo()).isEqualTo("REGISTRADA");
        assertThat(evento.movimentacaoId()).isEqualTo(10L);
        assertThat(evento.materialId()).isEqualTo(1L);
        assertThat(evento.materialNome()).isEqualTo("Sucata de alumínio");
        assertThat(evento.tipoMovimentacao()).isEqualTo(TipoMovimentacaoResiduo.SAIDA);
        assertThat(evento.quantidade()).isEqualTo(-15.0);
        assertThat(evento.ocorridoEm()).isNotNull();
        assertThat(contador("ok")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("a routing key casa com a ligação movimentacao.* da fila de alertas")
    void routingKeyCasaComBinding() {
        assertThat(RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA).matches("movimentacao\\.[^.]+");
        assertThat(RabbitConfig.ROUTING_KEY_MOVIMENTACOES).isEqualTo("movimentacao.*");
    }

    @Test
    @DisplayName("RabbitMQ fora do ar não propaga erro (a movimentação já foi gravada) e conta como falha")
    void brokerForaDoAr() {
        doThrow(new AmqpConnectException(new RuntimeException("conexão recusada")))
                .when(rabbitTemplate).convertAndSend(any(String.class), any(String.class), any(Object.class));

        assertThatCode(() -> publisher.publicarRegistrada(movimentacao())).doesNotThrowAnyException();
        assertThat(contador("falha")).isEqualTo(1.0);
        assertThat(contador("ok")).isZero();
    }

    @Test
    @DisplayName("dentro de uma transação, só publica depois do commit")
    void esperaOCommit() {
        TransactionSynchronizationManager.initSynchronization();

        publisher.publicarRegistrada(movimentacao());
        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));

        // Simula o commit: o Spring chama afterCommit() de cada sincronização registrada.
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE),
                eq(RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA), any(Object.class));
    }

    @Test
    @DisplayName("a requisição não espera o RabbitMQ: o envio só acontece quando o pool o executa")
    void naoEsperaOEnvio() {
        List<Runnable> agendados = new ArrayList<>();
        var publisherComPool = new MovimentacaoResiduoEventoPublisher(rabbitTemplate, metricas, agendados::add);

        publisherComPool.publicarRegistrada(movimentacao());
        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
        assertThat(agendados).hasSize(1);

        agendados.getFirst().run(); // o pool de envio executa
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE),
                eq(RabbitConfig.ROUTING_KEY_MOVIMENTACAO_REGISTRADA), any(Object.class));
    }

    @Test
    @DisplayName("pool de envio lotado (broker travado num pico): descarta sem lançar e conta como descartado")
    void poolLotadoDescarta() {
        var publisherLotado = new MovimentacaoResiduoEventoPublisher(rabbitTemplate, metricas, tarefa -> {
            throw new RejectedExecutionException("fila cheia");
        });

        assertThatCode(() -> publisherLotado.publicarRegistrada(movimentacao())).doesNotThrowAnyException();
        assertThat(contador("descartado")).isEqualTo(1.0);
        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }
}
