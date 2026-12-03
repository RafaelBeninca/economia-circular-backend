package api.enums;

// CAMADA: Enum
// RESPONSABILIDADE: os tipos de alerta que o consumidor da fila residuos.alertas gera.
// Gravado como texto (VARCHAR) na tabela alertas_residuos (migration V7).
// SITUAÇÃO: implementada
public enum TipoAlertaResiduo {

    // A saída zerou o saldo: não sobrou nada daquele resíduo.
    ESGOTADO,

    // A entrada fez o valor parado (saldo x preço por unidade) passar do limite configurado
    // em alertas.valor-limite: há dinheiro acumulado em resíduo que vale vender ou reaproveitar.
    VALOR_PARADO
}
