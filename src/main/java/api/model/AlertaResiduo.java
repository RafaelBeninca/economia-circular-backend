package api.model;

import api.enums.TipoAlertaResiduo;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// CAMADA: Model
// RESPONSABILIDADE: um alerta gerado pelo consumidor da fila a partir de uma movimentação,
// gravado na tabela alertas_residuos (migration V7). É um retrato do momento: guarda o nome,
// o saldo e o valor do material quando o alerta foi gerado, e não aponta por chave estrangeira
// para a movimentação nem para o material.
// SITUAÇÃO: implementada
@Entity
@Table(name = "alertas_residuos")
public class AlertaResiduo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // EnumType.STRING sobre VARCHAR: o banco guarda "ESGOTADO" / "VALOR_PARADO".
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoAlertaResiduo tipo;

    @Column(name = "movimentacao_id", nullable = false)
    private Long movimentacaoId;

    @Column(name = "material_id", nullable = false)
    private Long materialId;

    @Column(name = "material_nome", nullable = false)
    private String materialNome;

    @Column(nullable = false)
    private Double saldo;

    @Column(name = "valor_parado", nullable = false)
    private Double valorParado;

    @Column(nullable = false, length = 500)
    private String mensagem;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    protected AlertaResiduo() {}

    public AlertaResiduo(TipoAlertaResiduo tipo, Long movimentacaoId, Long materialId, String materialNome,
                         Double saldo, Double valorParado, String mensagem) {
        this.tipo = tipo;
        this.movimentacaoId = movimentacaoId;
        this.materialId = materialId;
        this.materialNome = materialNome;
        this.saldo = saldo;
        this.valorParado = valorParado;
        this.mensagem = mensagem;
    }

    public Long getId() {
        return id;
    }

    public TipoAlertaResiduo getTipo() {
        return tipo;
    }

    public Long getMovimentacaoId() {
        return movimentacaoId;
    }

    public Long getMaterialId() {
        return materialId;
    }

    public String getMaterialNome() {
        return materialNome;
    }

    public Double getSaldo() {
        return saldo;
    }

    public Double getValorParado() {
        return valorParado;
    }

    public String getMensagem() {
        return mensagem;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }
}
