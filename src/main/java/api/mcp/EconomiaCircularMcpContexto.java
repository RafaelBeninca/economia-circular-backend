package api.mcp;

import java.util.List;

import org.springaicommunity.mcp.annotation.McpArg;
import org.springaicommunity.mcp.annotation.McpPrompt;
import org.springaicommunity.mcp.annotation.McpResource;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

@Component
public class EconomiaCircularMcpContexto {

    @McpResource(uri = "economia-circular://regras",
            name = "regras-de-negocio",
            title = "Regras de negócio da economia circular",
            description = "Regras de materiais e movimentações de resíduos que a API aplica",
            mimeType = "text/markdown")
    public String regras() {
        return """
                # Regras de negócio

                1. Material: nome, preço por unidade, unidade de medida e tipo de material são obrigatórios.
                2. O preço por unidade deve ser maior que zero.
                3. Não pode existir outro material com o mesmo nome e a mesma unidade de medida.
                4. Movimentação ENTRADA deve ter quantidade positiva.
                5. Movimentação SAIDA deve ter quantidade negativa.
                6. Uma SAIDA não pode deixar o saldo do material negativo.
                7. O saldo de um material é a soma das quantidades de todas as movimentações dele.
                8. A descrição da movimentação é obrigatória.
                """;
    }

    @McpPrompt(name = "planejar_coleta",
            title = "Planejar coleta",
            description = "Monta um plano de coleta a partir dos materiais e movimentações cadastrados")
    public GetPromptResult planejarColeta(
            @McpArg(name = "material",
                    description = "Nome ou id do material, se houver preferência",
                    required = false)
            String material) {

        String pedido = """
                Use as ferramentas do servidor "economia-circular" para montar um plano de coleta.
                Consulte os materiais com listar_materiais e as movimentações com listar_movimentacoes.
                %s
                Responda com uma tabela (material, saldo atual, sugestão de coleta) e uma frase de alerta
                se algum material estiver com saldo baixo ou negativo.
                Não registre nenhuma movimentação: este pedido é só de leitura.
                """.formatted(material == null || material.isBlank()
                ? "Considere todos os materiais."
                : "Priorize o material: " + material + ".");

        return new GetPromptResult("Plano de coleta",
                List.of(new PromptMessage(Role.USER, new TextContent(pedido))));
    }
}