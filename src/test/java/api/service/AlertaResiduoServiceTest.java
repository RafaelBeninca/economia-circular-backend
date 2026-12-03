package api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.dto.MovimentacaoResiduoEventoDTO;
import api.enums.TipoAlertaResiduo;
import api.enums.TipoMovimentacaoResiduo;
import api.enums.TipoUnidadeMedida;
import api.mapper.AlertaResiduoMapper;
import api.model.AlertaResiduo;
import api.model.Material;
import api.repository.AlertaResiduoRepository;
import api.repository.MaterialRepository;
import api.repository.MovimentacaoResiduoRepository;

class AlertaResiduoServiceTest {

    private static final double LIMITE = 1000.0;

    private final AlertaResiduoRepository alertas = mock(AlertaResiduoRepository.class);
    private final MaterialRepository materiais = mock(MaterialRepository.class);
    private final MovimentacaoResiduoRepository movimentacoes = mock(MovimentacaoResiduoRepository.class);
    private final AlertaResiduoService service =
            new AlertaResiduoService(alertas, materiais, movimentacoes, new AlertaResiduoMapper(), LIMITE);

    @BeforeEach
    void prepararMaterial() {
        // Sucata de alumínio a R$ 10,00 o quilo.
        var material = new Material("Sucata de alumínio", TipoUnidadeMedida.QUILO, 10.0);
        material.setId(1L);
        when(materiais.findById(1L)).thenReturn(Optional.of(material));
        when(alertas.save(any(AlertaResiduo.class))).thenAnswer(chamada -> chamada.getArgument(0));
    }

    private static MovimentacaoResiduoEventoDTO evento(TipoMovimentacaoResiduo tipo, double quantidade) {
        return new MovimentacaoResiduoEventoDTO("REGISTRADA", 7L, 1L, "Sucata de alumínio", tipo, quantidade,
                Instant.now());
    }

    private void saldoAtual(double saldo) {
        when(movimentacoes.somarQuantidadePorMaterial(1L)).thenReturn(saldo);
    }

    @Test
    @DisplayName("A1: saída que zera o saldo gera alerta ESGOTADO")
    void saidaQueZeraGeraEsgotado() {
        saldoAtual(0.0);

        var gerados = service.processar(evento(TipoMovimentacaoResiduo.SAIDA, -15.0));

        assertThat(gerados).hasSize(1);
        assertThat(gerados.getFirst().getTipo()).isEqualTo(TipoAlertaResiduo.ESGOTADO);
        assertThat(gerados.getFirst().getMovimentacaoId()).isEqualTo(7L);
        assertThat(gerados.getFirst().getMensagem()).contains("Sucata de alumínio", "esgotou");
    }

    @Test
    @DisplayName("A1: saída que deixa saldo positivo não gera alerta")
    void saidaComSaldoRestanteNaoGera() {
        saldoAtual(5.0);

        assertThat(service.processar(evento(TipoMovimentacaoResiduo.SAIDA, -15.0))).isEmpty();
        verify(alertas, never()).save(any());
    }

    @Test
    @DisplayName("A2: entrada que leva o valor parado exatamente ao limite gera VALOR_PARADO")
    void entradaNoLimiteGeraValorParado() {
        saldoAtual(100.0); // 100 kg x R$ 10,00 = R$ 1.000,00 = limite

        var gerados = service.processar(evento(TipoMovimentacaoResiduo.ENTRADA, 40.0));

        assertThat(gerados).hasSize(1);
        assertThat(gerados.getFirst().getTipo()).isEqualTo(TipoAlertaResiduo.VALOR_PARADO);
        assertThat(gerados.getFirst().getValorParado()).isEqualTo(1000.0);
        assertThat(gerados.getFirst().getMensagem()).contains("R$ 1.000,00", "vale vender ou reaproveitar");
    }

    @Test
    @DisplayName("A2: entrada com valor parado abaixo do limite não gera alerta")
    void entradaAbaixoDoLimiteNaoGera() {
        saldoAtual(99.0); // R$ 990,00

        assertThat(service.processar(evento(TipoMovimentacaoResiduo.ENTRADA, 10.0))).isEmpty();
    }

    @Test
    @DisplayName("entrada não gera ESGOTADO nem saída gera VALOR_PARADO")
    void cadaRegraSoNoSeuTipo() {
        saldoAtual(0.0);
        assertThat(service.processar(evento(TipoMovimentacaoResiduo.ENTRADA, 1.0))).isEmpty();

        saldoAtual(500.0); // R$ 5.000,00 parados, mas o evento é uma saída
        assertThat(service.processar(evento(TipoMovimentacaoResiduo.SAIDA, -1.0))).isEmpty();
    }

    @Test
    @DisplayName("idempotência: o mesmo evento entregue de novo não gera o alerta duas vezes")
    void eventoRepetidoNaoDuplica() {
        saldoAtual(0.0);
        when(alertas.existsByMovimentacaoIdAndTipo(7L, TipoAlertaResiduo.ESGOTADO)).thenReturn(true);

        assertThat(service.processar(evento(TipoMovimentacaoResiduo.SAIDA, -15.0))).isEmpty();
        verify(alertas, never()).save(any());
    }

    @Test
    @DisplayName("material removido antes do consumo: ignora o evento sem lançar (não vai para a DLQ)")
    void materialRemovidoIgnora() {
        when(materiais.findById(1L)).thenReturn(Optional.empty());

        assertThat(service.processar(evento(TipoMovimentacaoResiduo.SAIDA, -15.0))).isEmpty();
        verify(alertas, never()).save(any());
    }
}
