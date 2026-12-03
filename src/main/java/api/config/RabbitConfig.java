package api.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// CAMADA: Config / mensageria
// RESPONSABILIDADE: declarar a topologia do RabbitMQ: exchange, fila de alertas, fila de
// mensagens mortas (DLQ) e as ligações entre elas. O Spring cria tudo no broker na primeira
// conexão, se ainda não existir. O mesmo desenho está em carga/definitions.json, que o
// RabbitMQ carrega ao subir: os dois precisam ficar iguais, senão o broker recusa a declaração.
//
//   MovimentacaoResiduoService
//        │ publica "movimentacao.registrada"
//        ▼
//   [exchange residuos.eventos] ──(movimentacao.*)──> [fila residuos.alertas] ──> AlertaResiduoListener
//                                                            │ falhou 3 vezes
//                                                            ▼
//                                                    [fila residuos.alertas.dlq]
// SITUAÇÃO: implementada
@Configuration
public class RabbitConfig {

    // Quem publica manda para a exchange, nunca direto para a fila.
    public static final String EXCHANGE = "residuos.eventos";

    // Fila lida pelo AlertaResiduoListener.
    public static final String FILA_ALERTAS = "residuos.alertas";

    // Fila de mensagens mortas: o que falhou depois das retentativas fica aqui para análise,
    // em vez de travar a fila principal ou sumir.
    public static final String FILA_ALERTAS_DLQ = "residuos.alertas.dlq";

    // Routing key do evento publicado hoje. O padrão "<entidade>.<evento>" deixa espaço para
    // outros eventos da mesma entidade (ex.: movimentacao.removida) sem mudar a ligação.
    public static final String ROUTING_KEY_MOVIMENTACAO_REGISTRADA = "movimentacao.registrada";

    // Todo evento de movimentação casa com "movimentacao.*".
    public static final String ROUTING_KEY_MOVIMENTACOES = "movimentacao.*";

    // Exchange do tipo topic: roteia pela routing key, aceitando curingas (* e #). Durável.
    @Bean
    public TopicExchange residuosExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    // Fila durável (sobrevive a um restart do broker). Mensagem rejeitada vai para a DLQ pela
    // exchange padrão (""), que entrega direto na fila cujo nome é a routing key.
    @Bean
    public Queue alertasQueue() {
        return QueueBuilder.durable(FILA_ALERTAS)
                .deadLetterExchange("")
                .deadLetterRoutingKey(FILA_ALERTAS_DLQ)
                .build();
    }

    @Bean
    public Queue alertasDlq() {
        return QueueBuilder.durable(FILA_ALERTAS_DLQ).build();
    }

    // "Toda mensagem movimentacao.* que chegar na exchange vai para a fila de alertas."
    @Bean
    public Binding alertasBinding(Queue alertasQueue, TopicExchange residuosExchange) {
        return BindingBuilder.bind(alertasQueue).to(residuosExchange).with(ROUTING_KEY_MOVIMENTACOES);
    }

    // Mensagens em JSON (o padrão seria serialização Java, ilegível no painel do RabbitMQ).
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
