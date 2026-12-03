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
- [Carta-desafio sorteada](#carta-desafio-sorteada)
- [MCP (assistente de IA)](#mcp-assistente-de-ia)
- [Mensageria (carta bônus C★)](#mensageria-carta-bônus-c)
- [Limitações do projeto](#limitações-do-projeto)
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

**Domínio:** gestão de resíduos de produção. As entidades, os nomes e as regras (R1 a R3 e os alertas A1 e A2) pertencem a esse tema: o saldo de um material é a soma das movimentações dele, e o valor parado é saldo × preço por unidade.

**Aplicação prática: processamento em tempo real.** Cada entrada ou saída registrada vira um evento (`movimentacao.registrada`) publicado numa fila do RabbitMQ. Um consumidor processa o evento assim que ele chega, recalcula o saldo e o valor parado do material e gera alertas (`ESGOTADO`, `VALOR_PARADO`) consultáveis em `GET /alertasResiduos`. A aplicação usa os dados reais do domínio (materiais, saldos e preços) e não cria entidade só para encaixá-la. O detalhamento está em [Mensageria](#mensageria-carta-bônus-c).

## Tecnologias

| O quê | Qual |
|---|---|
| Linguagem | Java 25 |
| Framework | Spring Boot 3.5 (Web, Validation, Data JPA) |
| Banco de dados | PostgreSQL 16, em Docker |
| Migrations | Flyway |
| Documentação da API | springdoc-openapi (Swagger UI) |
| Persistência | Spring Data JPA (Hibernate) sobre PostgreSQL |
| MCP | Spring AI 1.1.8, `spring-ai-starter-mcp-server-webmvc`, endpoint `/mcp` ([detalhes](#mcp-assistente-de-ia)) |
| Assistente de IA | Cliente de modelo compatível com a API da OpenAI; Ollama (`qwen2.5:3b`) em Docker, no profile opcional `ia` |
| Mensageria | RabbitMQ 3.13, em Docker, com Spring AMQP ([detalhes](#mensageria-carta-bônus-c)) |
| Observabilidade | Spring Boot Actuator (`/actuator/health` e `/actuator/metrics`) |
| Testes | JUnit, via `./mvnw test` |
| Frontend | React, Vite e TypeScript, em [`frontend/`](frontend/README.md) |
| Hospedagem | Vercel (`Dockerfile.vercel` e `frontend/vercel.json`) |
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
| AlertaResiduo | Um aviso gerado pelo consumidor da fila: material `ESGOTADO` ou com `VALOR_PARADO` acima do limite. Guarda o saldo e o valor parado do momento | Referencia a movimentação e o material pelos ids, sem chave estrangeira: é um registro histórico e continua existindo se eles forem removidos |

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
| `GET` | `/assistente/status` | Diz se o servidor de modelos de IA está no ar e quais modelos tem | Nenhuma | `200` | Nenhum |
| `POST` | `/assistente` | Conversa com um modelo de IA que usa as tools do [MCP](#mcp-assistente-de-ia) | Nenhuma | `200` | `400`, `502` |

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

### Exemplos de cada rota

Endereço base: `http://localhost:8080`. Valores aceitos: `unidadeMedida` em `UNIDADE`, `PECA`, `METRO`, `QUILO`; `movimentacaoResiduo` em `ENTRADA`, `SAIDA`. O `POST /movimentacoesResiduos` já tem exemplo acima.

#### Tipos de materiais

`GET /tiposMateriais` → `200`

```json
[{ "id": 1, "nome": "Metal" }, { "id": 2, "nome": "Biológico" }]
```

`GET /tiposMateriais/1` → `200`

```json
{ "id": 1, "nome": "Metal" }
```

`POST /tiposMateriais` → `201`

```json
// requisição
{ "nome": "Metal" }
// resposta
{ "id": 1, "nome": "Metal" }
```

`PUT /tiposMateriais/1` → `200`

```json
// requisição
{ "nome": "Metal e ligas" }
// resposta
{ "id": 1, "nome": "Metal e ligas" }
```

`DELETE /tiposMateriais/1` → `204`, sem corpo. Se algum material ainda usa o tipo, devolve `400`.

#### Materiais

`GET /materiais` → `200` (cada material com o `saldo`)

```json
[
  {
    "id": 1,
    "nome": "Sucata de alumínio",
    "unidadeMedida": "QUILO",
    "precoPorUnidade": 8.5,
    "tipoMaterial": { "id": 1, "nome": "Metal" },
    "saldo": 10.0
  }
]
```

`GET /materiais/1` → `200`: o mesmo objeto de um item acima.

`POST /materiais` → `201` (regra R3; o material nasce com `saldo` zero)

```json
// requisição
{
  "nome": "Sucata de alumínio",
  "precoPorUnidade": 8.5,
  "unidadeMedida": "QUILO",
  "tipoMaterialId": 1
}
// resposta
{
  "id": 1,
  "nome": "Sucata de alumínio",
  "unidadeMedida": "QUILO",
  "precoPorUnidade": 8.5,
  "tipoMaterial": { "id": 1, "nome": "Metal" },
  "saldo": 0.0
}
```

`PUT /materiais/1` → `200` (regra R3; só `nome` e `precoPorUnidade` mudam)

```json
// requisição
{ "nome": "Sucata de alumínio limpa", "precoPorUnidade": 9.75 }
// resposta
{
  "id": 1,
  "nome": "Sucata de alumínio limpa",
  "unidadeMedida": "QUILO",
  "precoPorUnidade": 9.75,
  "tipoMaterial": { "id": 1, "nome": "Metal" },
  "saldo": 10.0
}
```

`DELETE /materiais/1` → `204`, sem corpo. Se o material ainda tem movimentações, devolve `400`.

#### Movimentações de resíduos

`GET /movimentacoesResiduos` e `GET /movimentacoesResiduos?materialId=1` → `200`, da mais recente para a mais antiga (o `material` de cada item vem como no exemplo do `POST`; foi omitido aqui)

```json
[
  {
    "id": 2,
    "tipoMovimentacaoResiduo": "SAIDA",
    "quantidade": -15.0,
    "descricao": "Saída referente à venda do material para terceiros",
    "criadoEm": "2026-10-15T14:23:11"
  },
  {
    "id": 1,
    "tipoMovimentacaoResiduo": "ENTRADA",
    "quantidade": 25.0,
    "descricao": "Entrada referente à sobra da produção",
    "criadoEm": "2026-10-15T09:10:47"
  }
]
```

`GET /movimentacoesResiduos/1` → `200`: o mesmo objeto de um item acima, com `material`.

`DELETE /movimentacoesResiduos/1` → `204`, sem corpo.

#### Alertas

`GET /alertasResiduos` → `200`, do mais recente para o mais antigo

```json
[
  {
    "id": 1,
    "tipo": "VALOR_PARADO",
    "movimentacaoId": 3,
    "materialId": 1,
    "materialNome": "Sucata de alumínio",
    "saldo": 150.0,
    "valorParado": 1275.0,
    "mensagem": "Há R$ 1.275,00 parados em \"Sucata de alumínio\" (saldo de 150,00 quilo), chegou ao limite de R$ 1.000,00: vale vender ou reaproveitar.",
    "criadoEm": "2026-12-03T14:23:11"
  }
]
```

#### Assistente de IA

`GET /assistente/status` → `200`

```json
{
  "disponivel": true,
  "servidor": "http://localhost:11434/v1",
  "modeloPadrao": "qwen2.5:3b",
  "modelos": ["qwen2.5:3b"],
  "mensagem": null
}
```

`POST /assistente` → `200`. O modelo recebe as tools do MCP; as que ele chamar aparecem em `passos`. Com `somenteLeitura: true` ele só vê as tools que não alteram dados.

```json
// requisição
{
  "mensagens": [{ "papel": "usuario", "texto": "Liste os materiais com o saldo" }],
  "modelo": "",
  "somenteLeitura": true
}
// resposta
{
  "resposta": "A Sucata de alumínio tem saldo de 10 kg.",
  "modelo": "qwen2.5:3b",
  "passos": [
    { "ferramenta": "listar_materiais", "argumentos": "{}", "resultado": "[...]", "erro": false }
  ]
}
```

### Erros

Todo erro sai no mesmo formato (`ErroDTO`): `status`, `erro`, `mensagem`, `caminho`, `timestamp` e `campos`. Esta tabela mostra quando cada status aparece; os exemplos vêm logo abaixo.

| Status | Quando acontece |
|---|---|
| `400` | Regra de negócio violada (R1, R2 ou R3): a `mensagem` diz qual |
| `400` | Campo inválido no corpo: a lista `campos` diz qual corrigir |
| `400` | JSON ilegível, ou parâmetro com tipo errado (`?materialId=abc`) |
| `400` | Apagar um tipo de material ou um material que ainda é usado por outro registro |
| `404` | Id que não existe, na rota ou no corpo (`materialId`, `tipoMaterialId`) |
| `502` | O servidor de modelos do assistente está fora do ar ou falhou (só em `/assistente`) |

**`400`, regra de negócio violada (R1)**, em `POST /movimentacoesResiduos`:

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

**`400`, campo inválido**, em `POST /tiposMateriais` com `{ "nome": "" }`. A mensagem de cada campo vem da validação do DTO:

```json
{
  "status": 400,
  "erro": "Bad Request",
  "mensagem": "Dados inválidos: confira a lista de campos",
  "caminho": "/tiposMateriais",
  "timestamp": "2026-10-14T19:30:00",
  "campos": [{ "campo": "nome", "mensagem": "Nome não pode ser vazio!" }]
}
```

**`404`, id que não existe**, em `GET /materiais/999`:

```json
{
  "status": 404,
  "erro": "Not Found",
  "mensagem": "Material não encontrado!",
  "caminho": "/materiais/999",
  "timestamp": "2026-10-14T19:30:00",
  "campos": []
}
```

**`400`, parâmetro com tipo errado**, em `GET /movimentacoesResiduos?materialId=abc`: devolve a mensagem "Parâmetro inválido: confira a lista de campos", e `campos` identifica o parâmetro `materialId`.

**`502`, servidor de modelos fora do ar**, em `POST /assistente`: o mesmo formato, com `status` `502`, `erro` `Bad Gateway` e a `mensagem` explicando a falha.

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

## Carta-desafio sorteada

**C3 — 🤖 Segundo Cérebro** (Aula 14: MCP + IA no desenvolvimento): expor parte da API para um agente de IA operar, para automatizar tarefas do domínio. A mensageria é a carta secreta C★, implementada além da sorteada ([Mensageria](#mensageria-carta-bônus-c)).

| Critério de aceite | Como foi atendido |
|---|---|
| Servidor MCP com ao menos uma tool ligada a uma funcionalidade real da API | O servidor MCP sobe junto com a API em `/mcp`. As 8 tools chamam os mesmos Services das rotas REST (`MaterialService`, `MovimentacaoResiduoService`, `TipoMaterialService`), em `mcp/EconomiaCircularMcpTools.java`. O recurso `economia-circular://regras` e o prompt `planejar_coleta` ficam em `mcp/EconomiaCircularMcpContexto.java` |
| Descrição clara da tool para o agente saber quando usá-la | Cada tool tem `description` que diz quando usar, o que consultar antes (por exemplo `listar_materiais` antes de `registrar_movimentacao_residuo`) e as regras que valem. Tools de leitura e de escrita são marcadas com `readOnlyHint` e `destructiveHint` |
| Demonstração de um agente chamando a tool com sucesso | Pelo Claude Code ou Claude Desktop, como em [MCP](#mcp-assistente-de-ia), ou pela tela `assistente.html` da própria API (`POST /assistente`), que mostra cada tool chamada em `passos` |

**Integração com o tema.** O agente opera o estoque de resíduos: consulta materiais e saldos, cadastra material e registra entradas e saídas respeitando R1, R2 e R3. Uma entrada ou saída registrada pelo agente também publica o evento na fila e pode gerar alerta, como pela rota REST.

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

## Limitações do projeto
- **Sem autenticação.** Nenhuma rota exige login, inclusive o `/mcp` e o `/assistente`. Use o MCP só em ambiente local.
- **Eventos podem se perder.** Com o RabbitMQ fora do ar ou o pool de envio lotado, a movimentação é gravada, mas o evento daquela movimentação é perdido (não há outbox) e o alerta correspondente não é gerado.
- **Saldo calculado na hora.** O saldo é a soma das movimentações, calculada a cada consulta, sem coluna de saldo guardada.
- **Assistente depende de um modelo local.** `/assistente` precisa do Ollama (profile `ia` do `docker-compose.yml`) ou de outro servidor compatível. Modelos pequenos podem errar ao escolher tools.
- **A API não roda dentro do `docker-compose.yml`.** O compose sobe PostgreSQL e RabbitMQ (e o Ollama, no profile `ia`); a API roda com `./mvnw spring-boot:run`.
- **Testes de backend limitados.** Há testes do publisher de eventos e do `AlertaResiduoService`; as demais camadas não têm testes automatizados no backend.
- **Fora do escopo:** logística de transporte de resíduos e gerenciamento de destinos homologados.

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
