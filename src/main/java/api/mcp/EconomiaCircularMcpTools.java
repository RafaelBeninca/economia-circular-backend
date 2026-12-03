package api.mcp;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import api.dto.MaterialResponseDTO;
import api.dto.MovimentacaoResiduoRequestDTO;
import api.dto.MovimentacaoResiduoResponseDTO;
import api.enums.TipoMovimentacaoResiduo;
import api.service.MaterialService;
import api.service.MovimentacaoResiduoService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

@Component
public class EconomiaCircularMcpTools {

    private final MaterialService materialService;
    private final MovimentacaoResiduoService movimentacaoService;
    private final Validator validator;

    public EconomiaCircularMcpTools(MaterialService materialService,
                                    MovimentacaoResiduoService movimentacaoService,
                                    Validator validator) {
        this.materialService = materialService;
        this.movimentacaoService = movimentacaoService;
        this.validator = validator;
    }

    @McpTool(name = "listar_materiais",
            description = "Lista todos os materiais cadastrados, com id, nome, unidade de medida, "
                    + "preço por unidade e tipo de material. Use quando o usuário perguntar quais "
                    + "materiais existem ou quando precisar descobrir o id de um material antes de "
                    + "registrar uma movimentação.",
            annotations = @McpTool.McpAnnotations(
                    title = "Listar materiais",
                    readOnlyHint = true,
                    destructiveHint = false,
                    openWorldHint = false))
    public List<MaterialResponseDTO> listarMateriais() {
        return materialService.listar();
    }

    @McpTool(name = "listar_movimentacoes",
            description = "Lista todas as movimentações de resíduos, com id, material, tipo, "
                    + "quantidade e descrição. Use para consultar entradas e saídas já registradas. "
                    + "ENTRADA tem quantidade positiva e SAIDA tem quantidade negativa; o saldo de um "
                    + "material é a soma das quantidades das movimentações dele.",
            annotations = @McpTool.McpAnnotations(
                    title = "Listar movimentações",
                    readOnlyHint = true,
                    destructiveHint = false,
                    openWorldHint = false))
    public List<MovimentacaoResiduoResponseDTO> listarMovimentacoes() {
        return movimentacaoService.listar();
    }

    @McpTool(name = "registrar_movimentacao_residuo",
            description = "Registra uma entrada ou saída de resíduo no estoque e devolve a "
                    + "movimentação criada com o id. Use quando o usuário pedir para registrar coleta, "
                    + "entrada, saída, venda, perda ou baixa de um material. Antes de chamar, descubra "
                    + "o materialId com listar_materiais. O tipo deve ser ENTRADA ou SAIDA. A quantidade "
                    + "é positiva para ENTRADA e negativa para SAIDA; não pode ser zero. A descrição é "
                    + "obrigatória. Uma SAIDA não pode deixar o saldo do material negativo.",
            annotations = @McpTool.McpAnnotations(
                    title = "Registrar movimentação de resíduo",
                    readOnlyHint = false,
                    destructiveHint = false,
                    openWorldHint = false))
    public MovimentacaoResiduoResponseDTO registrarMovimentacaoResiduo(
            @McpToolParam(description = "Id do material. Use listar_materiais para descobrir.",
                    required = true)
            Long materialId,

            @McpToolParam(description = "Tipo da movimentação: ENTRADA ou SAIDA",
                    required = true)
            String tipo,

            @McpToolParam(description = "Quantidade: positiva para ENTRADA, negativa para SAIDA. "
                    + "Não pode ser zero.", required = true)
            Double quantidade,

            @McpToolParam(description = "Descrição da movimentação, por exemplo 'Coleta inicial de metal'",
                    required = true)
            String descricao) {

        TipoMovimentacaoResiduo tipoEnum = parseTipo(tipo);

        if (quantidade == null || quantidade == 0) {
            throw new IllegalArgumentException("quantidade não pode ser nula nem zero.");
        }

        MovimentacaoResiduoRequestDTO dto =
                new MovimentacaoResiduoRequestDTO(materialId, tipoEnum, quantidade, descricao);

        validar(dto);

        return movimentacaoService.criar(dto);
    }

    private TipoMovimentacaoResiduo parseTipo(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            throw new IllegalArgumentException("tipo é obrigatório. Use ENTRADA ou SAIDA.");
        }

        String normalizado = tipo.trim()
                .toUpperCase(Locale.ROOT)
                .replace("Í", "I");

        return switch (normalizado) {
            case "ENTRADA" -> TipoMovimentacaoResiduo.ENTRADA;
            case "SAIDA" -> TipoMovimentacaoResiduo.SAIDA;
            default -> throw new IllegalArgumentException(
                    "tipo inválido: '" + tipo + "'. Use ENTRADA ou SAIDA.");
        };
    }

    private void validar(MovimentacaoResiduoRequestDTO dto) {
        Set<ConstraintViolation<MovimentacaoResiduoRequestDTO>> erros = validator.validate(dto);

        if (!erros.isEmpty()) {
            String mensagem = erros.stream()
                    .map(e -> e.getPropertyPath() + ": " + e.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));

            throw new IllegalArgumentException("Dados inválidos. " + mensagem);
        }
    }
}