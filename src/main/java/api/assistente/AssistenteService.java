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
import com.fasterxml.jackson.databind.JsonNode;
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

import java.util.UUID;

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

                        List<api.dto.MensagemAssistenteDTO> mensagens = pedido.mensagens();

                        if (mensagens.size() > 1) {
                        String historico = mensagens.subList(0, mensagens.size() - 1).stream()
                                .map(m -> ("assistente".equals(m.papel()) ? "Assistente: " : "Usuário: ")
                                        + m.texto())
                                .collect(Collectors.joining("\n"));

                        conversa.add(ChatCompletions.Mensagem.sistema(
                                "Histórico da conversa (operações já executadas; não repita):\n"
                                        + historico
                                        + "\nO pedido atual ainda NÃO foi executado."));
                        }

                        var ultima = mensagens.get(mensagens.size() - 1);
                        conversa.add(ChatCompletions.Mensagem.usuario(ultima.texto()));
                        List<PassoAssistenteDTO> passos = new ArrayList<>();

                        for (int rodada = 1; rodada <= maxRodadas; rodada++) {
                                ChatCompletions.Resposta resposta = modelos.conversar(modelo, conversa, ferramentas);

                                ChatCompletions.Mensagem mensagem = resposta.choices().get(0).message();
                                String quemRespondeu = resposta.model() != null ? resposta.model() : modelo;

                                List<ChatCompletions.ChamadaFerramenta> chamadas = mensagem != null
                                                && mensagem.pediuFerramentas()
                                                                ? mensagem.toolCalls()
                                                                : extrairChamadasDeTexto(
                                                                                mensagem == null ? null
                                                                                                : mensagem.content(),
                                                                                ferramentas);

                                if (chamadas.isEmpty()) {
                                        String texto = mensagem == null
                                                        || mensagem.content() == null
                                                        || mensagem.content().isBlank()
                                                                        ? "(o modelo não devolveu texto)"
                                                                        : mensagem.content().trim();

                                        return new AssistenteRespostaDTO(texto, quemRespondeu, passos);
                                }

                                conversa.add(new ChatCompletions.Mensagem("assistant", null, chamadas, null));

                                for (ChatCompletions.ChamadaFerramenta chamada : chamadas) {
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

        private List<ChatCompletions.ChamadaFerramenta> extrairChamadasDeTexto(
                        String texto,
                        List<ChatCompletions.Ferramenta> ferramentas) {

                if (texto == null || texto.isBlank()) {
                        return List.of();
                }

                String limpo = texto
                                .replace("<tool_call>", "")
                                .replace("</tool_call>", "")
                                .replace("<tools>", "")
                                .replace("</tools>", "")
                                .trim();

                int inicio = limpo.indexOf('{');
                int fim = limpo.lastIndexOf('}');

                if (inicio < 0 || fim <= inicio) {
                        return List.of();
                }

                try {
                        JsonNode no = json.readTree(limpo.substring(inicio, fim + 1));

                        if (!no.isObject() || !no.hasNonNull("name") || !no.has("arguments")) {
                                return List.of();
                        }

                        String nome = no.get("name").asText();

                        boolean ferramentaExiste = ferramentas.stream()
                                        .anyMatch(f -> f.function().name().equals(nome));

                        if (!ferramentaExiste) {
                                return List.of();
                        }

                        String argumentos = no.get("arguments").isTextual()
                                        ? no.get("arguments").asText()
                                        : json.writeValueAsString(no.get("arguments"));

                        return List.of(new ChatCompletions.ChamadaFerramenta(
                                        "raw-" + UUID.randomUUID(),
                                        "function",
                                        new ChatCompletions.Funcao(nome, argumentos)));

                } catch (Exception e) {
                        return List.of();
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
                                ferramenta.inputSchema(), new TypeReference<>() {
                                });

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
                                        : json.readValue(argumentosTexto, new TypeReference<>() {
                                        });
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
                                Para criar ou atualizar material, use listar_tipos_materiais para descobrir o tipoMaterialId.
                                Antes de atualizar ou remover material, use listar_materiais ou buscar_material_por_id.
                                Nunca invente ids.
                                Para excluir um material, primeiro chame listar_materiais e use o id EXATO
                                retornado pela ferramenta. NUNCA invente ou reutilize um id de outro material.
                                Se não chamou a ferramenta, não diga que criou, alterou ou removeu nada.
                                Só remova um material quando o usuário pedir explicitamente para excluí-lo.
                                %s
                                Instruções do servidor: %s
                                """
                                .formatted(
                                                somenteLeitura
                                                                ? "Modo somente leitura: você só pode consultar. Se pedirem para alterar algo, explique que o modo está ligado."
                                                                : "",
                                                doServidor);
        }
}