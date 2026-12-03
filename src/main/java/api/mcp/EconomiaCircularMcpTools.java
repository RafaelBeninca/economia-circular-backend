package api.mcp;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import api.dto.MaterialComSaldoResponseDTO;
import api.dto.MaterialRequestDTO;
import api.dto.MaterialResponseDTO;
import api.dto.MovimentacaoResiduoRequestDTO;
import api.dto.MovimentacaoResiduoResponseDTO;
import api.dto.TipoMaterialResponseDTO;
import api.enums.TipoMovimentacaoResiduo;
import api.enums.TipoUnidadeMedida;
import api.service.MaterialService;
import api.service.MovimentacaoResiduoService;
import api.service.TipoMaterialService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

@Component
public class EconomiaCircularMcpTools {

        private final MaterialService materialService;
        private final MovimentacaoResiduoService movimentacaoService;
        private final Validator validator;
        private final TipoMaterialService tipoMaterialService;

        public EconomiaCircularMcpTools(MaterialService materialService,
                        MovimentacaoResiduoService movimentacaoService,
                        TipoMaterialService tipoMaterialService,
                        Validator validator) {
                this.materialService = materialService;
                this.movimentacaoService = movimentacaoService;
                this.tipoMaterialService = tipoMaterialService;
                this.validator = validator;
        }

        @McpTool(name = "listar_tipos_materiais", description = "Lista os tipos de materiais cadastrados com id e nome. "
                        + "Use SEMPRE antes de criar ou atualizar um material para descobrir "
                        + "o tipoMaterialId correto. Nunca invente esse id.", annotations = @McpTool.McpAnnotations(title = "Listar tipos de materiais", readOnlyHint = true, destructiveHint = false, openWorldHint = false))
        public List<TipoMaterialResponseDTO> listarTiposMateriais() {
                return tipoMaterialService.listar();
        }

        @McpTool(name = "listar_materiais", description = "Lista todos os materiais cadastrados, com id, nome, unidade de medida, "
                        + "preço por unidade, tipo de material e saldo atual. Use quando o usuário perguntar quais "
                        + "materiais existem ou quando precisar descobrir o id de um material antes de "
                        + "registrar uma movimentação.", annotations = @McpTool.McpAnnotations(title = "Listar materiais", readOnlyHint = true, destructiveHint = false, openWorldHint = false))
        public List<MaterialComSaldoResponseDTO> listarMateriais() {
                return materialService.listar();
        }

        @McpTool(name = "listar_movimentacoes", description = "Lista todas as movimentações de resíduos, com id, material, tipo, "
                        + "quantidade e descrição. Use para consultar entradas e saídas já registradas. "
                        + "ENTRADA tem quantidade positiva e SAIDA tem quantidade negativa; o saldo de um "
                        + "material é a soma das quantidades das movimentações dele.", annotations = @McpTool.McpAnnotations(title = "Listar movimentações", readOnlyHint = true, destructiveHint = false, openWorldHint = false))
        public List<MovimentacaoResiduoResponseDTO> listarMovimentacoes() {
                return movimentacaoService.listar(null);
        }

        @McpTool(name = "registrar_movimentacao_residuo", description = "Registra uma entrada ou saída de resíduo no estoque e devolve a "
                        + "movimentação criada com o id. Use quando o usuário pedir para registrar coleta, "
                        + "entrada, saída, venda, perda ou baixa de um material. Antes de chamar, descubra "
                        + "o materialId com listar_materiais. O tipo deve ser ENTRADA ou SAIDA. A quantidade "
                        + "é positiva para ENTRADA e negativa para SAIDA; não pode ser zero. A descrição é "
                        + "obrigatória. Uma SAIDA não pode deixar o saldo do material negativo.", annotations = @McpTool.McpAnnotations(title = "Registrar movimentação de resíduo", readOnlyHint = false, destructiveHint = false, openWorldHint = false))
        public MovimentacaoResiduoResponseDTO registrarMovimentacaoResiduo(
                        @McpToolParam(description = "Id do material. Use listar_materiais para descobrir.", required = true) Long materialId,

                        @McpToolParam(description = "Tipo da movimentação: ENTRADA ou SAIDA", required = true) String tipo,

                        @McpToolParam(description = "Quantidade: positiva para ENTRADA, negativa para SAIDA. "
                                        + "Não pode ser zero.", required = true) Double quantidade,

                        @McpToolParam(description = "Descrição da movimentação, por exemplo 'Coleta inicial de metal'", required = true) String descricao) {

                TipoMovimentacaoResiduo tipoEnum = parseTipo(tipo);

                if (quantidade == null || quantidade == 0) {
                        throw new IllegalArgumentException("quantidade não pode ser nula nem zero.");
                }

                MovimentacaoResiduoRequestDTO dto = new MovimentacaoResiduoRequestDTO(materialId, tipoEnum, quantidade,
                                descricao);

                validar(dto);

                return movimentacaoService.criar(dto);
        }

        @McpTool(name = "criar_material", description = "Cria um novo material. Use quando o usuário pedir para cadastrar "
                        + "um material como Metal, Madeira ou Plástico. Antes de chamar, use "
                        + "listar_tipos_materiais para descobrir um tipoMaterialId válido. "
                        + "O nome não pode ser vazio, o preço deve ser maior que zero e a unidade "
                        + "deve ser UNIDADE, PECA, METRO ou QUILO.", annotations = @McpTool.McpAnnotations(title = "Criar material", readOnlyHint = false, destructiveHint = false, openWorldHint = false))
        public MaterialComSaldoResponseDTO criarMaterial(
                        @McpToolParam(description = "Nome do material", required = true) String nome,
                        @McpToolParam(description = "Preço por unidade, maior que zero", required = true) Double precoPorUnidade,
                        @McpToolParam(description = "Unidade: UNIDADE, PECA, METRO ou QUILO", required = true) String unidadeMedida,
                        @McpToolParam(description = "Id do tipo de material; use listar_tipos_materiais", required = true) Long tipoMaterialId) {

                var dto = new MaterialRequestDTO(
                                nome,
                                precoPorUnidade,
                                parseUnidade(unidadeMedida),
                                tipoMaterialId);

                validar(dto);
                return materialService.criar(dto);
        }

        @McpTool(name = "atualizar_material", description = "Atualiza um material existente. Use quando o usuário pedir para "
                        + "alterar nome, preço, unidade ou tipo de um material. Antes de chamar, "
                        + "use listar_materiais ou buscar_material_por_id para confirmar o materialId, "
                        + "e listar_tipos_materiais para confirmar o tipoMaterialId. "
                        + "Não permita duplicar nome + unidade de outro material.", annotations = @McpTool.McpAnnotations(title = "Atualizar material", readOnlyHint = false, destructiveHint = false, openWorldHint = false))
        public MaterialResponseDTO atualizarMaterial(
                        @McpToolParam(description = "Id do material a atualizar", required = true) Long materialId,
                        @McpToolParam(description = "Novo nome do material", required = true) String nome,
                        @McpToolParam(description = "Novo preço por unidade, maior que zero", required = true) Double precoPorUnidade,
                        @McpToolParam(description = "Nova unidade: UNIDADE, PECA, METRO ou QUILO", required = true) String unidadeMedida,
                        @McpToolParam(description = "Novo tipoMaterialId; use listar_tipos_materiais", required = true) Long tipoMaterialId) {

                var dto = new MaterialRequestDTO(
                                nome,
                                precoPorUnidade,
                                parseUnidade(unidadeMedida),
                                tipoMaterialId);

                validar(dto);
                return materialService.atualizar(materialId, dto);
        }

        @McpTool(name = "remover_material", description = "Remove um material existente. Use somente quando o usuário pedir "
                        + "explicitamente para excluir/apagar um material. Antes de chamar, use "
                        + "listar_materiais ou buscar_material_por_id para confirmar o id. "
                        + "A exclusão falha se o material ainda tiver movimentações associadas.", annotations = @McpTool.McpAnnotations(title = "Remover material", readOnlyHint = false, destructiveHint = true, openWorldHint = false))
        public String removerMaterial(
                        @McpToolParam(description = "Id do material a remover", required = true) Long materialId) {

                materialService.remover(materialId);
                return "Material " + materialId + " removido com sucesso.";
        }

        @McpTool(name = "buscar_material_por_id", description = "Busca um único material pelo id. Use quando o usuário citar um id "
                        + "específico ou antes de atualizar/excluir um material.", annotations = @McpTool.McpAnnotations(title = "Buscar material por id", readOnlyHint = true, destructiveHint = false, openWorldHint = false))
        public MaterialComSaldoResponseDTO buscarMaterialPorId(
                        @McpToolParam(description = "Id do material", required = true) Long materialId) {

                return materialService.listarPorId(materialId);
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

        private TipoUnidadeMedida parseUnidade(String valor) {
                if (valor == null || valor.isBlank()) {
                        throw new IllegalArgumentException(
                                        "unidadeMedida é obrigatório. Use UNIDADE, PECA, METRO ou QUILO.");
                }

                String normalizado = valor.trim()
                                .toUpperCase(Locale.ROOT)
                                .replace("Í", "I");

                return switch (normalizado) {
                        case "UNIDADE" -> TipoUnidadeMedida.UNIDADE;
                        case "PECA" -> TipoUnidadeMedida.PECA;
                        case "METRO" -> TipoUnidadeMedida.METRO;
                        case "QUILO" -> TipoUnidadeMedida.QUILO;
                        default -> throw new IllegalArgumentException(
                                        "unidadeMedida inválida: '" + valor
                                                        + "'. Use UNIDADE, PECA, METRO ou QUILO.");
                };
        }

        private <T> void validar(T dto) {
                Set<ConstraintViolation<T>> erros = validator.validate(dto);

                if (!erros.isEmpty()) {
                        String mensagem = erros.stream()
                                        .map(e -> e.getPropertyPath() + ": " + e.getMessage())
                                        .sorted()
                                        .collect(Collectors.joining("; "));

                        throw new IllegalArgumentException("Dados inválidos. " + mensagem);
                }
        }
}