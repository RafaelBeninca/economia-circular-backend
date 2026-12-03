-- Alertas gerados pelo consumidor da fila residuos.alertas (AlertaResiduoListener).
-- tipo é VARCHAR, e não um tipo enum do PostgreSQL, de propósito: evita o descompasso entre
-- os nomes do Java (maiúsculos) e os valores do banco que os enums das V2/V4 exigem.
-- material_id e movimentacao_id não têm chave estrangeira: o alerta é um registro histórico e
-- continua existindo mesmo que a movimentação ou o material sejam removidos depois.
-- Tipos escolhidos para bater com a entidade AlertaResiduo (Long -> BIGINT, Double -> DOUBLE
-- PRECISION), para esta tabela passar no ddl-auto=validate.
CREATE TABLE alertas_residuos (
  id BIGSERIAL NOT NULL PRIMARY KEY,
  tipo VARCHAR(30) NOT NULL,
  movimentacao_id BIGINT NOT NULL,
  material_id BIGINT NOT NULL,
  material_nome VARCHAR(255) NOT NULL,
  saldo DOUBLE PRECISION NOT NULL,
  valor_parado DOUBLE PRECISION NOT NULL,
  mensagem VARCHAR(500) NOT NULL,
  criado_em TIMESTAMP NOT NULL DEFAULT NOW(),

  -- Idempotência: o mesmo evento entregue duas vezes não gera o mesmo alerta duas vezes.
  CONSTRAINT uq_alertas_residuos_movimentacao_tipo UNIQUE (movimentacao_id, tipo)
);
