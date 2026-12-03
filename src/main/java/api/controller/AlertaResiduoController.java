package api.controller;

import api.dto.AlertaResiduoResponseDTO;
import api.service.AlertaResiduoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// CAMADA: Controller
// RESPONSABILIDADE: receber as requisições de /alertasResiduos. Só leitura: quem cria alerta é
// o consumidor da fila (AlertaResiduoListener), nunca uma requisição HTTP.
// REGRAS: Não se aplicam aqui (as regras A1 e A2 estão no AlertaResiduoService)
// ROTAS ATENDIDAS: GET /alertasResiduos
// SITUAÇÃO: implementada
@RestController
@RequestMapping("/alertasResiduos")
@Tag(name = "Alertas de Resíduos", description = "Alertas gerados de forma assíncrona pelo consumidor da fila residuos.alertas")
public class AlertaResiduoController {

    private final AlertaResiduoService alertaResiduoService;

    public AlertaResiduoController(AlertaResiduoService alertaResiduoService) {
        this.alertaResiduoService = alertaResiduoService;
    }

    @Operation(summary = "Lista os alertas gerados pelo consumidor da fila",
            description = "Do mais recente para o mais antigo. Um alerta aparece alguns instantes depois "
                    + "da movimentação que o gerou, porque é processado de forma assíncrona.")
    @ApiResponse(responseCode = "200", description = "Lista de alertas (pode vir vazia)")
    @GetMapping
    public List<AlertaResiduoResponseDTO> listar() {
        return this.alertaResiduoService.listar();
    }
}
