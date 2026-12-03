package api.assistente;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import api.dto.AssistentePedidoDTO;
import api.dto.AssistenteRespostaDTO;
import api.dto.AssistenteStatusDTO;
import api.dto.PassoAssistenteDTO;

@Service
public class AssistenteService {

    private final ModeloClient modelos;
    private final ObjectMapper json;
    private final Environment ambiente;
    private final String urlMcp;
    private final int maxRodadas;

    public AssistenteService(ModeloClient modelos,
                             ObjectMapper json,
                             Environment ambiente,
                             @Value("${assistente.mcp-url:}") String urlMcp,
                             @Value("${assistente.max-rodadas:6}") int maxRodadas) {
        this.modelos = modelos;
        this.json = json;
        this.ambiente = ambiente;
        this.urlMcp = urlMcp;
        this.maxRodadas = maxRodadas;
    }

    public AssistenteStatusDTO status() {
        try {
            return new AssistenteStatusDTO(
                    true,
                    modelos.url(),
                    modelos.modeloPadrao(),
                    modelos.listarModelos(),
                    null);
        } catch (AssistenteIndisponivelException e) {
            return new AssistenteStatusDTO(
                    false,
                    modelos.url(),
                    modelos.modeloPadrao(),
                    List.of(),
                    e.getMessage());
        }
    }

    public AssistenteRespostaDTO conversar(AssistentePedidoDTO pedido) {
        String modelo = pedido.modelo() == null || pedido.modelo().isBlank()
                ? modelos.modeloPadrao()
                : pedido.modelo().trim();

        try (McpSyncClient mcp = conectar()) {

            List<ChatCompletions.Ferramenta> ferramentas = mcp.listTools().tools().stream()
                    .filter(t -> !pedido.somenteLeitura() || somenteLeitura(t))
                    .map(this::traduzir)
                    .toList();

            List<ChatCompletions.Mensagem> conversa = new ArrayList<>();
            conversa.add(ChatCompletions.Mensagem.sistema(
                    instrucoes(pedido.somenteLeitura(), mcp)));

            pedido.mensagens().forEach(m -> conversa.add(
                    "assistente".equals(m.papel())
                            ? ChatCompletions.Mensagem.assistente(m.texto())
                            : ChatCompletions.Mensagem.usuario(m.texto())));

            List<PassoAssistenteDTO> passos = new ArrayList<>();

            for (int rodada = 1; rodada <= maxRodadas; rodada++) {
                ChatCompletions.Resposta resposta =
                        modelos.conversar(modelo, conversa, ferramentas);

                ChatCompletions.Mensagem mensagem = resposta.choices().get(0).message();
                String quemRespondeu = resposta.model() != null ? resposta.model() : modelo;

                if (mensagem == null || !mensagem.pediuFerramentas()) {
                    String texto = mensagem == null
                            || mensagem.content() == null
                            || mensagem.content().isBlank()
                            ? "(o modelo não devolveu texto)"
                            : mensagem.content().trim();

                    return new AssistenteRespostaDTO(texto, quemRespondeu, passos);
                }

                conversa.add(mensagem);

                for (ChatCompletions.ChamadaFerramenta chamada : mensagem.toolCalls()) {
                    PassoAssistenteDTO passo = executar(mcp, chamada);
                    passos.add(passo);

                    conversa.add(ChatCompletions.Mensagem.resultadoDeFerramenta(
                            chamada.id(), passo.resultado()));
                }
            }

            throw new AssistenteIndisponivelException(
                    "O modelo pediu ferramentas " + maxRodadas
                            + " vezes seguidas sem responder. Tente reformular o pedido ou outro modelo.");
        }
    }

    private McpSyncClient conectar() {
        String base = urlMcp.isBlank()
                ? "http://localhost:" + ambiente.getProperty(
                        "local.server.port",
                        ambiente.getProperty("server.port", "8080"))
                : urlMcp;

        var transporte = HttpClientStreamableHttpTransport
                .builder(base)
                .endpoint("/mcp")
                .build();

        McpSyncClient cliente = McpClient.sync(transporte)
                .requestTimeout(Duration.ofSeconds(30))
                .build();

        cliente.initialize();
        return cliente;
    }

    private ChatCompletions.Ferramenta traduzir(Tool ferramenta) {
        Map<String, Object> parametros = json.convertValue(
                ferramenta.inputSchema(), new TypeReference<>() {});

        return new ChatCompletions.Ferramenta(
                "function",
                new ChatCompletions.DefinicaoFerramenta(
                        ferramenta.name(),
                        ferramenta.description(),
                        parametros));
    }

    private boolean somenteLeitura(Tool ferramenta) {
        return ferramenta.annotations() != null
                && Boolean.TRUE.equals(ferramenta.annotations().readOnlyHint());
    }

    private PassoAssistenteDTO executar(McpSyncClient mcp,
                                        ChatCompletions.ChamadaFerramenta chamada) {
        String nome = chamada.function().name();
        String argumentosTexto = chamada.function().arguments();

        Map<String, Object> argumentos;
        try {
            argumentos = argumentosTexto == null || argumentosTexto.isBlank()
                    ? Map.of()
                    : json.readValue(argumentosTexto, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            return new PassoAssistenteDTO(
                    nome,
                    argumentosTexto,
                    "Os argumentos não são um JSON válido: " + e.getOriginalMessage(),
                    true);
        }

        CallToolResult resultado = mcp.callTool(
                new CallToolRequest(nome, argumentos));

        String texto = resultado.content().stream()
                .filter(TextContent.class::isInstance)
                .map(c -> ((TextContent) c).text())
                .collect(Collectors.joining("\n"));

        return new PassoAssistenteDTO(
                nome,
                argumentosTexto == null || argumentosTexto.isBlank() ? "{}" : argumentosTexto,
                texto,
                Boolean.TRUE.equals(resultado.isError()));
    }

    private String instrucoes(boolean somenteLeitura, McpSyncClient mcp) {
        String doServidor = mcp.getServerInstructions() == null
                ? ""
                : mcp.getServerInstructions();

        return """
                Você é o assistente do sistema de economia circular.
                Responda sempre em português do Brasil, de forma curta e direta.
                Use as ferramentas para consultar materiais e movimentações e para registrar entradas e saídas.
                Nunca invente ids, materiais, quantidades ou saldos.
                Antes de registrar uma movimentação, use listar_materiais para descobrir o materialId correto.
                ENTRADA usa quantidade positiva; SAIDA usa quantidade negativa.
                Uma SAIDA não pode deixar o saldo do material negativo.
                Se uma ferramenta devolver erro, leia a mensagem, corrija os argumentos e tente de novo uma vez.
                %s
                Instruções do servidor: %s
                """.formatted(
                somenteLeitura
                        ? "Modo somente leitura: você só pode consultar. Se pedirem para alterar algo, explique que o modo está ligado."
                        : "",
                doServidor);
    }
}