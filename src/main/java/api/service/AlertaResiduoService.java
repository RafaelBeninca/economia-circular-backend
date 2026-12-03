package api.service;

import api.dto.AlertaResiduoResponseDTO;
import api.dto.MovimentacaoResiduoEventoDTO;
import api.enums.TipoAlertaResiduo;
import api.enums.TipoMovimentacaoResiduo;
import api.mapper.AlertaResiduoMapper;
import api.model.AlertaResiduo;
import api.model.Material;
import api.repository.AlertaResiduoRepository;
import api.repository.MaterialRepository;
import api.repository.MovimentacaoResiduoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// CAMADA: Service
// RESPONSABILIDADE: o "trabalho pesado" disparado pelo evento movimentacao.registrada. Chamado
// pelo AlertaResiduoListener (consumidor da fila), fora da requisição HTTP que registrou a
// movimentação. Também lista os alertas para GET /alertasResiduos.
// REGRAS:
//   A1 (ESGOTADO): uma SAIDA que deixa o saldo do material em zero gera um alerta.
//   A2 (VALOR_PARADO): uma ENTRADA que deixa o valor parado (saldo x preço por unidade) igual
//       ou acima de alertas.valor-limite gera um alerta: vale vender ou reaproveitar.
//   Idempotência: o mesmo evento entregue duas vezes não gera o mesmo alerta duas vezes
//       (checagem aqui e restrição UNIQUE na migration V7).
//   Saldo e valor são calculados na hora do processamento, a partir do banco.
// ROTAS ATENDIDAS: GET /alertasResiduos
// SITUAÇÃO: implementada
@Service
public class AlertaResiduoService {

    private static final Logger log = LoggerFactory.getLogger(AlertaResiduoService.class);

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private final AlertaResiduoRepository alertaResiduoRepository;
    private final MaterialRepository materialRepository;
    private final MovimentacaoResiduoRepository movimentacaoResiduoRepository;
    private final AlertaResiduoMapper alertaResiduoMapper;
    private final double valorLimite;

    public AlertaResiduoService(AlertaResiduoRepository alertaResiduoRepository,
                                MaterialRepository materialRepository,
                                MovimentacaoResiduoRepository movimentacaoResiduoRepository,
                                AlertaResiduoMapper alertaResiduoMapper,
                                @Value("${alertas.valor-limite:1000}") double valorLimite) {
        this.alertaResiduoRepository = alertaResiduoRepository;
        this.materialRepository = materialRepository;
        this.movimentacaoResiduoRepository = movimentacaoResiduoRepository;
        this.alertaResiduoMapper = alertaResiduoMapper;
        this.valorLimite = valorLimite;
    }

    public List<AlertaResiduoResponseDTO> listar() {
        return alertaResiduoMapper.toResponseList(alertaResiduoRepository.findAllByOrderByCriadoEmDesc());
    }

    // Devolve os alertas gerados por este evento (vazio se nenhuma regra disparou).
    @Transactional
    public List<AlertaResiduo> processar(MovimentacaoResiduoEventoDTO evento) {
        Material material = materialRepository.findById(evento.materialId()).orElse(null);
        if (material == null) {
            // O material foi removido entre a publicação e o consumo: não há o que avaliar.
            // Não é erro do consumidor, então não lança (lançar faria a mensagem ir para a DLQ).
            log.warn("Evento da movimentação {} ignorado: material {} não existe mais.",
                    evento.movimentacaoId(), evento.materialId());
            return List.of();
        }

        double saldo = movimentacaoResiduoRepository.somarQuantidadePorMaterial(material.getId());
        double valorParado = saldo * material.getPrecoPorUnidade();
        String unidade = material.getUnidadeMedida().getValorBanco();

        List<AlertaResiduo> gerados = new ArrayList<>();

        // A1: saída que esgotou o material.
        if (evento.tipoMovimentacao() == TipoMovimentacaoResiduo.SAIDA && saldo <= 0) {
            String mensagem = String.format(PT_BR,
                    "O material \"%s\" esgotou: a saída de %,.2f %s zerou o saldo.",
                    material.getNome(), Math.abs(evento.quantidade()), unidade);
            gerar(TipoAlertaResiduo.ESGOTADO, evento, material, saldo, valorParado, mensagem, gerados);
        }

        // A2: entrada que acumulou valor demais parado.
        if (evento.tipoMovimentacao() == TipoMovimentacaoResiduo.ENTRADA && valorParado >= valorLimite) {
            String mensagem = String.format(PT_BR,
                    "Há R$ %,.2f parados em \"%s\" (saldo de %,.2f %s), chegou ao limite de R$ %,.2f: "
                            + "vale vender ou reaproveitar.",
                    valorParado, material.getNome(), saldo, unidade, valorLimite);
            gerar(TipoAlertaResiduo.VALOR_PARADO, evento, material, saldo, valorParado, mensagem, gerados);
        }

        return gerados;
    }

    private void gerar(TipoAlertaResiduo tipo, MovimentacaoResiduoEventoDTO evento, Material material,
                       double saldo, double valorParado, String mensagem, List<AlertaResiduo> gerados) {
        if (alertaResiduoRepository.existsByMovimentacaoIdAndTipo(evento.movimentacaoId(), tipo)) {
            log.info("Alerta {} da movimentação {} já existe: evento repetido ignorado.",
                    tipo, evento.movimentacaoId());
            return;
        }

        var alerta = new AlertaResiduo(tipo, evento.movimentacaoId(), material.getId(), material.getNome(),
                saldo, valorParado, mensagem);
        gerados.add(alertaResiduoRepository.save(alerta));
        log.info("[ALERTA {}] {}", tipo, mensagem);
    }
}
