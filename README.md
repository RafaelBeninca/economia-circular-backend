# API de Economia Circular

Versão hospedada: https://economia-circular-iota.vercel.app/

API para controlar os resíduos gerados na produção: registra os materiais, seus tipos e as entradas e saídas de cada um, mantendo o saldo e o preço agregado, para quem gerencia os resíduos da produção.

Projeto Final da disciplina de Backend (Engenharia de Software, SATC). **Etapa 1: arquitetura do backend.**

## Índice

- [Integrantes](#integrantes)
- [O problema](#o-problema)
- [Tecnologias](#tecnologias)
- [Arquitetura](#arquitetura)
- [Entidades](#entidades)
- [Rotas](#rotas)
- [Como executar](#como-executar)
- [MCP (assistente de IA)](#mcp-assistente-de-ia)
- [Mensageria (carta bônus C★)](#mensageria-carta-bônus-c)
- [Situação do projeto](#situação-do-projeto)
- [Documentação](#documentação)

## Integrantes

| Nome | GitHub |
|---|---|
| Gustavo de Rezende Biava | [@GustavoBiava](https://github.com/GustavoBiava) e [@GustavoBiavaProcer](https://github.com/GustavoBiavaProcer) |
| Lucas Siqueira Sosa | [@LucasSosa](https://github.com/lucassosa) |
| Rafael Avila Benincá | [@RafaelBeninca](https://github.com/RafaelBeninca) |

## O problema

**Tema sorteado:** Sustentabilidade e Meio Ambiente

Os resíduos gerados na produção não têm gestão, onde ninguém sabe ao certo a quantidade que sobra de cada material, o valor que esse resíduo carrega nem para onde ele vai. Sem esse controle, o que poderia ser reaproveitado ou vendido se perde. O sistema registra cada material com sua unidade de medida e seu preço, e cada entrada e saída de resíduo, mantendo o saldo de cada material confiável e rastreável.

**Quem usa o sistema:**

| Quem | O que faz no sistema |
|---|---|
| Operador de produção | Cadastra tipos de materiais e materiais, e registra as entradas e saídas de resíduos |

**Regras de negócio.** O que o sistema precisa garantir ou impedir. O que só confere formato (campo obrigatório, número positivo) é validação do DTO, não regra de negócio.

| # | Regra | Onde está no código | Rota que usa |
|---|---|---|---|
| R1 | A saída de um material não pode ser maior que o saldo dele (a soma de todas as suas movimentações) | `MovimentacaoResiduoService` | `POST /movimentacoesResiduos` |
| R2 | Uma movimentação de saída precisa ter quantidade negativa e uma de entrada, quantidade positiva | `MovimentacaoResiduoService` | `POST /movimentacoesResiduos` |
| R3 | Não pode existir mais de um material com o mesmo nome e a mesma unidade de medida | `MaterialService` | `POST /materiais` e `PUT /materiais/{id}` |

**Fora do escopo:** logística de transporte de resíduos e gerenciamento de destinos homologados.

## Tecnologias

| O quê | Qual |
|---|---|
| Linguagem | Java 25 |
| Framework | Spring Boot 3.5 (Web, Validation, Data JPA) |
| Banco de dados | PostgreSQL 16, em Docker |
| Migrations | Flyway |
| Documentação da API | springdoc-openapi (Swagger UI) |
| Mensageria | RabbitMQ 3.13, em Docker, com Spring AMQP ([detalhes](#mensageria-carta-bônus-c)) |
| CORS | Liberado para `http://localhost:5173` e `http://127.0.0.1:5173`, os endereços do front em desenvolvimento |

## Arquitetura

A API é organizada em camadas. Uma requisição entra pelo Controller, passa pelo Service, que aplica as regras de negócio, e chega ao banco pelo Repository; a resposta faz o caminho de volta. O Mapper converte DTO em entidade e entidade em DTO.

**Mapa da estrutura.** Uma linha por entidade. Em cada célula, a classe e a situação.

| Entidade | Migration | Model | Repository | DTOs | Mapper | Service | Controller |
|---|---|---|---|---|---|---|---|
| TipoMaterial | `V1__criar_tipos_materiais.sql`, pronta | `TipoMaterial`, pronta | `TipoMaterialRepository`, pronto | `TipoMaterialRequestDTO`, `TipoMaterialResponseDTO`, `TipoMaterialUpdateRequestDTO`, prontos | `TipoMaterialMapper`, implementado | `TipoMaterialService`, implementado | `TipoMaterialController`, implementado |
| Material | `V3__criar_materiais.sql`, pronta (enum em `V2__criar_tipos_unidades_medidas.sql`) | `Material`, pronta | `MaterialRepository`, pronto | `MaterialRequestDTO`, `MaterialResponseDTO`, `MaterialComSaldoResponseDTO`, `MaterialUpdateRequestDTO`, prontos | `MaterialMapper`, implementado | `MaterialService`, implementado | `MaterialController`, implementado |
| MovimentacaoResiduo | `V5__criar_movimentacoes_residuos.sql` e `V6__adicionar_criado_em_movimentacoes_residuos.sql`, prontas (enum em `V4__criar_tipos_movimentacoes_residuos.sql`) | `MovimentacaoResiduo`, pronta | `MovimentacaoResiduoRepository`, pronto | `MovimentacaoResiduoRequestDTO`, `MovimentacaoResiduoResponseDTO`, prontos | `MovimentacaoResiduoMapper`, implementado | `MovimentacaoResiduoService`, implementado | `MovimentacaoResiduoController`, implementado |

## Entidades

| Entidade | O que representa | Como se relaciona |
|---|---|---|
| TipoMaterial | A categoria de um material (por exemplo, Metal ou Biológico) | Classifica vários materiais |
| Material | Um resíduo controlado, com unidade de medida e preço por unidade | Pertence a um tipo de material e aparece em várias movimentações |
| MovimentacaoResiduo | Uma entrada ou saída de um material, com a data em que foi registrada | Pertence a um material |

Atributos, tipos e o diagrama das tabelas estão em [docs/modelo-de-dominio.md](docs/modelo-de-dominio.md).

## Rotas

### As que já funcionam

| Verbo | Caminho | O que faz | Regra | Sucesso | Erros |
|---|---|---|---|---------|---|
| `GET` | `/tiposMateriais` | Lista os tipos de materiais | Nenhuma | `200`   | Nenhum |
| `GET` | `/tiposMateriais/{id}` | Busca um tipo de material | Nenhuma | `200`   | `404` |
| `POST` | `/tiposMateriais` | Cadastra um tipo de material | Nenhuma | `201`   | `400` |
| `PUT` | `/tiposMateriais/{id}` | Edita o nome de um tipo de material | Nenhuma | `200`   | `400`, `404` |
| `DELETE` | `/tiposMateriais/{id}` | Remove um tipo de material | Nenhuma | `204` | `400`, `404` |
| `GET` | `/materiais` | Lista os materiais, cada um com o saldo atual | Nenhuma | `200`   | Nenhum |
| `GET` | `/materiais/{id}` | Busca um material, com o saldo atual | Nenhuma | `200`   | `404` |
| `POST` | `/materiais` | Cadastra um material | R3 | `201`   | `400`, `404` |
| `PUT` | `/materiais/{id}` | Edita o nome e o preço por unidade de um material | R3 | `200`   | `400`, `404` |
| `DELETE` | `/materiais/{id}` | Remove um material | Nenhuma | `204` | `400`, `404` |
| `GET` | `/movimentacoesResiduos` | Lista as movimentações, da mais recente para a mais antiga. Com `?materialId=` devolve o extrato de um material | Nenhuma | `200`   | `400` (filtro inválido) |
| `GET` | `/movimentacoesResiduos/{id}` | Busca uma movimentação | Nenhuma | `200`   | `404` |
| `POST` | `/movimentacoesResiduos` | Registra uma entrada ou saída de resíduo | R1 e R2 | `201`   | `400`, `404` |
| `DELETE` | `/movimentacoesResiduos/{id}` | Remove uma movimentação | Nenhuma | `204` | `404` |
| `GET` | `/alertasResiduos` | Lista os alertas gerados pelo consumidor da fila, do mais recente para o mais antigo ([Mensageria](#mensageria-carta-bônus-c)) | A1 e A2 | `200`   | Nenhum |

Exemplo de requisição:

```http
POST /movimentacoesResiduos
Content-Type: application/json

{
  "materialId": 1,
  "movimentacaoResiduo": "SAIDA",
  "quantidade": -15,
  "descricao": "Saída referente à venda do material para terceiros"
}
```

Resposta, `201 Created`:

```json
{
  "id": 2,
  "material": {
    "id": 1,
    "nome": "Sucata de alumínio",
    "unidadeMedida": "QUILO",
    "precoPorUnidade": 8.5,
    "tipoMaterial": {
      "id": 1,
      "nome": "Metal"
    }
  },
  "tipoMovimentacaoResiduo": "SAIDA",
  "quantidade": -15,
  "descricao": "Saída referente à venda do material para terceiros",
  "criadoEm": "2026-10-15T14:23:11"
}
```

### Erros

Todo erro sai no mesmo formato. Este é o `400` de uma regra de negócio violada (R1):

```json
{
  "status": 400,
  "erro": "Bad Request",
  "mensagem": "Saída de 15.0 excede o saldo disponível de 10.0 do material!",
  "caminho": "/movimentacoesResiduos",
  "timestamp": "2026-10-14T19:30:00",
  "campos": []
}
```

Um campo inválido também devolve `400`, com a lista `campos` dizendo qual campo corrigir. Um id que não existe devolve `404`.

### As planejadas

Estão previstas, mas ainda não respondem.

| Recurso | O que vai fazer |
|---|---|
| Não há | Não há rotas pendentes: `PUT` e `DELETE` já respondem |

O contrato completo, com todas as rotas e os DTOs, está em [docs/contrato-da-api.md](docs/contrato-da-api.md).

## Como executar

Pré-requisitos: JDK 25, Docker Desktop aberto e Git.

```bash
git clone https://github.com/RafaelBeninca/economia-circular-backend.git
cd economia-circular-backend

docker compose up -d          # sobe o PostgreSQL (porta 5437) e o RabbitMQ (5677, painel em 15677)
./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
```

Com a API no ar:

| Endereço | O que é |
|---|---|
| <http://localhost:8080/swagger-ui.html> | Swagger UI: as rotas, com **Try it out** para enviar requisições |
| <http://localhost:8080/v3/api-docs> | O contrato OpenAPI em JSON |

Para testar as rotas, use o Swagger UI ou o **Postman**. No Postman, importe todas as rotas de uma vez: **Import** → **Link** → `http://localhost:8080/v3/api-docs`.

Para parar: `Ctrl+C` na API e `docker compose stop` no banco e no RabbitMQ. Para apagar o banco e rodar as migrations do zero: `docker compose down -v` e suba de novo.

## Frontend

A interface fica em [`frontend/`](frontend/README.md), com React, Vite e TypeScript. O painel de saldos e o extrato consultam a fonte configurada: **demonstração**, padrão sem HTTP, ou **API**, por `VITE_MODO_DADOS=api` e `VITE_API_URL`. A origem aparece na interface; erros de rede não ativam exemplos. Os bastidores mostram as requisições reais. No modo API, os formulários registram entradas e saídas e consultam novamente saldo e extrato; no modo demo, permitem explorar sem gravar. O cadastro de materiais/tipos fica no painel; o laboratório R1/R2/R3 fica recolhido no detalhe do material e só envia tentativas por ação explícita. No modo demo, essas funções permitem explorar sem gravar nem simular respostas HTTP.

```bash
cd frontend
npm ci
npm run dev
```

Abra `http://127.0.0.1:5173`. Para verificar os tipos e gerar a versão de produção: `npm run build`.

O frontend é independente do backend: executar os comandos Maven descritos acima continua sem exigir Node.js nem o build da interface.

## MCP (assistente de IA)

A própria API expõe um servidor MCP em `http://localhost:8080/mcp` (HTTP *streamable*). Com ele, um cliente de IA como o Claude consulta e altera o estoque conversando, usando as mesmas regras (R1, R2, R3) das rotas REST. O MCP só existe enquanto a API está no ar, e `localhost` é a máquina onde ela roda: para conectar, suba o projeto como em [Como executar](#como-executar).

| Tool | O que faz |
|---|---|
| `listar_tipos_materiais` | Lista os tipos de materiais |
| `listar_materiais` | Lista os materiais, com o saldo |
| `buscar_material_por_id` | Busca um material, com o saldo |
| `criar_material` | Cadastra um material |
| `atualizar_material` | Edita um material |
| `remover_material` | Remove um material |
| `listar_movimentacoes` | Lista as entradas e saídas |
| `registrar_movimentacao_residuo` | Registra uma entrada ou saída e publica o evento na [mensageria](#mensageria-carta-bônus-c) |

Também expõe o recurso `economia-circular://regras`, com as regras de negócio, e o prompt `planejar_coleta`.

**Conectar no Claude Code**, com a API no ar:

```bash
claude mcp add --transport http economia-circular http://localhost:8080/mcp
claude mcp get economia-circular    # deve mostrar "Connected"
```

Abra uma sessão nova do Claude Code para as tools aparecerem.

**Conectar no Claude Desktop:** em *Settings* → *Developer* → *Edit Config*, acrescente ao `claude_desktop_config.json` e reinicie o aplicativo (exige Node.js, porque o `mcp-remote` faz a ponte para o endereço HTTP):

```json
{
  "mcpServers": {
    "economia-circular": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://localhost:8080/mcp"]
    }
  }
}
```

**Sem cliente de IA**, para ver e chamar as tools uma a uma: `npx @modelcontextprotocol/inspector`, com *Transport* `Streamable HTTP` e URL `http://localhost:8080/mcp`.

**Para testar**, peça ao Claude, por exemplo:

> Liste os materiais com o saldo. Depois cadastre "Papelão", unidade QUILO, R$ 0,80 por quilo, e registre uma ENTRADA de 300 kg de Papelão com a descrição "Coleta da cooperativa".

A entrada aparece em `GET /movimentacoesResiduos` e, pela fila, pode gerar um alerta em `GET /alertasResiduos`.

> O MCP não tem autenticação e as tools alteram dados. Use só local; não publique a API com o `/mcp` aberto.

## Mensageria (carta bônus C★)

**Broker:** RabbitMQ 3.13, em Docker (serviço `rabbitmq` do `docker-compose.yml`), com Spring AMQP (`spring-boot-starter-amqp`). O padrão segue o exemplo das Aulas 12 a 14.

**Por quê:** registrar uma movimentação é rápido; avaliar o que ela significa para o material (esgotou? acumulou dinheiro parado?) é trabalho extra que não precisa atrasar a resposta. A API grava, publica um evento e responde `201`. O consumidor faz a avaliação depois, no próprio ritmo. Num pico de acessos, os eventos se acumulam na fila, que é durável, em vez de segurar as requisições.

```text
POST /movimentacoesResiduos  (ou a tool MCP registrar_movimentacao_residuo)
  └─ MovimentacaoResiduoService: valida R1/R2, grava no banco
       └─ MovimentacaoResiduoEventoPublisher ──"movimentacao.registrada"──> [exchange residuos.eventos]
  <── 201 Created (não espera o consumidor)                                   │ movimentacao.*
                                                                              ▼
                                                                      [fila residuos.alertas] ──falhou 3x──> [residuos.alertas.dlq]
                                                                              │
                                                AlertaResiduoListener ◄───────┘  (outra thread, assíncrono)
                                                  └─ AlertaResiduoService: recalcula saldo e valor parado,
                                                     grava alertas em alertas_residuos  ──> GET /alertasResiduos
```

**Evento publicado:** `movimentacao.registrada`, na exchange `residuos.eventos` (topic), sempre que uma entrada ou saída é gravada, pela rota REST ou pela tool do MCP. É publicado **depois** de a movimentação estar gravada. Corpo, em JSON (`MovimentacaoResiduoEventoDTO`):

```json
{
  "tipo": "REGISTRADA",
  "movimentacaoId": 7,
  "materialId": 1,
  "materialNome": "Sucata de alumínio",
  "tipoMovimentacao": "SAIDA",
  "quantidade": -15.0,
  "ocorridoEm": "2026-12-03T17:20:05Z"
}
```

**O que o consumidor faz** (`AlertaResiduoListener` → `AlertaResiduoService`): busca o material, recalcula o saldo e o valor parado (saldo × preço por unidade) e grava um alerta na tabela `alertas_residuos` (migration V7) quando uma das regras dispara:

| # | Alerta | Quando |
|---|---|---|
| A1 | `ESGOTADO` | Uma `SAIDA` deixou o saldo do material em zero |
| A2 | `VALOR_PARADO` | Uma `ENTRADA` deixou o valor parado igual ou acima de `alertas.valor-limite` (padrão R$ 1.000, variável `ALERTAS_VALOR_LIMITE`): vale vender ou reaproveitar |

Os alertas aparecem em `GET /alertasResiduos` alguns instantes depois da movimentação.

**Confiabilidade:**

| Situação | O que acontece |
|---|---|
| RabbitMQ fora do ar ou travado | A movimentação é gravada e a rota responde `201` na hora. O envio ao broker acontece fora da thread da requisição, num pool de 2 threads (`publica-evento-*`) com até 1.000 envios pendentes. Se o broker recusar, a falha vira log `WARN` e a métrica `residuos.eventos.publicados{resultado=falha}`; com o pool lotado, `resultado=descartado`. Nesses casos o evento daquela movimentação é perdido (não há outbox) |
| Por que o pool | Medido com `docker compose pause rabbitmq`: com o envio dentro da requisição, reconectar a um broker travado segurava o `POST` por 10 a 50 s. Com o pool, o `POST` respondeu em 12 a 36 ms, e os eventos foram publicados quando o broker voltou. O pool não é a fila: a fila é a do RabbitMQ |
| Consumidor falha ao processar | Até 3 tentativas (1 s, depois 2 s). Depois disso a mensagem vai para a fila `residuos.alertas.dlq`, sem travar a fila principal |
| A mesma mensagem chega duas vezes | Não duplica o alerta: o consumidor confere se já existe e a tabela tem `UNIQUE (movimentacao_id, tipo)` |
| Material removido antes do consumo | O evento é ignorado com log `WARN` |

**Onde está no código:**

| Peça | Arquivo |
|---|---|
| Topologia (exchange, filas, DLQ, binding) | `config/RabbitConfig.java` e `carga/definitions.json` (o broker já sobe com ela) |
| Evento | `dto/MovimentacaoResiduoEventoDTO.java` |
| Producer | `messaging/MovimentacaoResiduoEventoPublisher.java`, chamado por `service/MovimentacaoResiduoService.criar` |
| Consumer | `messaging/AlertaResiduoListener.java` → `service/AlertaResiduoService.java` |
| Alerta | `model/AlertaResiduo.java`, `V7__criar_alertas_residuos.sql`, `controller/AlertaResiduoController.java` |
| Testes | `src/test/java/api/messaging/MovimentacaoResiduoEventoPublisherTest.java` e `src/test/java/api/service/AlertaResiduoServiceTest.java` |

**Como ver funcionando:**

1. Suba tudo (`docker compose up -d` e `./mvnw spring-boot:run`) e registre uma entrada grande o bastante, por exemplo 200 kg de um material de R$ 8,50/kg.
2. `GET /alertasResiduos` mostra o alerta `VALOR_PARADO`. O log da API mostra `Evento publicado`, `Evento recebido` e `[ALERTA VALOR_PARADO]`.
3. Painel do RabbitMQ: <http://localhost:15677> (usuário e senha `projeto`), aba **Queues**: `residuos.alertas` e `residuos.alertas.dlq`.
4. Broker fora do ar: `docker compose stop rabbitmq` (ou `docker compose pause rabbitmq`, que simula um broker travado), registre outra movimentação: `201` imediato e log `WARN`. `docker compose start rabbitmq` (ou `unpause`) para voltar.
5. Pico de acessos na fila: `docker compose --profile carga run --rm perftest` publica 200 eventos/s por 30 s (`CARGA_TAXA` e `CARGA_SEGUNDOS` mudam isso). Os eventos do perftest usam o material 1: se ele não existir, são consumidos e ignorados com log `WARN`.
6. Métricas: <http://localhost:8080/actuator/metrics/residuos.eventos.publicados> e `.../residuos.eventos.consumidos`. Saúde do banco e do broker: <http://localhost:8080/actuator/health>.

## Situação do projeto

| Parte | Situação |
|---|---|
| Desenho | Completo: problema e regras neste README, modelo e contrato em `docs/` |
| Estrutura | As 3 entidades têm migration, entidade, Repository, DTOs, Mapper, Service e Controller |
| API e regras | As rotas `POST`, `GET`, `GET /{id}` e `DELETE /{id}` das 3 entidades funcionam, e `PUT /{id}` edita tipos de materiais e materiais; R1, R2 e R3 estão implementadas |
| Consumo por um front | `GET /materiais` devolve o saldo de cada material, `GET /movimentacoesResiduos` aceita o filtro `?materialId=` e traz a data de cada movimentação, e o CORS está liberado para o front em desenvolvimento |

**Validação das mudanças para o frontend:** CORS, saldo, data, filtro e `PUT` foram executados contra a API com PostgreSQL e RabbitMQ em Docker (JDK 25), num banco novo. Os enums chegam ao banco nos valores das migrations (`quilo`, `entrada`).

**Estado atual:** nada planejado nesta etapa está pendente: `PUT` e `DELETE` já estão implementadas.

## Documentação

| Documento | O que tem |
|---|---|
| [Modelo de domínio](docs/modelo-de-dominio.md) | Entidades, relacionamentos, diagrama das tabelas, migrations |
| [Contrato da API](docs/contrato-da-api.md) | Todas as rotas, os DTOs, exemplos de JSON e erros |
| [Autoavaliação](docs/autoavaliacao.md) | Os critérios da revisão do código, marcados pelo grupo |
