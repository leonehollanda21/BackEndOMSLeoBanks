# 📈 LeoBanks — OMS (Order Management System)

> Microsserviço de **alta performance** responsável pelo **processamento de ordens de compra e venda de ativos financeiros** da plataforma LeoBanks.  
> Construído com **Java 21 + Spring Boot 3.3**, acesso ao banco via **JdbcTemplate puro** (sem ORM), **PostgreSQL** e mensageria assíncrona com **RabbitMQ**.

---

## ⚡ Quick Start — Como rodar localmente

### Pré-requisitos

| Ferramenta | Versão |
|---|---|
| Java | 21 (LTS) |
| Maven | 3.9+ |
| Docker Desktop | qualquer versão recente |

> ⚠️ O **RabbitMQ é compartilhado com o Ledger**. Certifique-se de que o `docker compose` do **BackEndLedgerLeoBanks** está rodando antes de iniciar o OMS.

### 1. Suba o PostgreSQL do OMS

O OMS tem seu próprio banco PostgreSQL na porta **5433** (para não conflitar com o Ledger na 5432):

```bash
cd BackEndOMSLeoBanks
docker compose up -d
```

Verifique se o container subiu:

```bash
docker compose ps
# Esperado: oms-postgres  Running
```

### 2. Confirme que o RabbitMQ do Ledger está no ar

```bash
cd ../BackEndLedgerLeoBanks
docker compose ps
# rabbitmq deve aparecer como Running
```

### 3. Rode a aplicação Spring Boot

```bash
cd ../BackEndOMSLeoBanks
mvn spring-boot:run
```

A API estará disponível em **http://localhost:8082**  
Swagger UI: **http://localhost:8082/swagger-ui.html**

### 4. Parar os serviços

```bash
# Mantém os dados
docker compose down

# Apaga os volumes (reseta o banco)
docker compose down -v
```

---


## 📋 Índice

- [Visão Geral](#-visão-geral)
- [Arquitetura e Fluxo de Ordem](#-arquitetura-e-fluxo-de-ordem)
- [Stack de Tecnologias](#-stack-de-tecnologias)
- [Estrutura do Projeto](#-estrutura-do-projeto)
- [Modelos de Dados](#-modelos-de-dados-banco-de-dados)
- [Endpoints da API](#-endpoints-da-api)
- [Ciclo de Vida de uma Ordem](#-ciclo-de-vida-de-uma-ordem)
- [Evento Assíncrono (RabbitMQ)](#-evento-assíncrono-rabbitmq)
- [Como Rodar a Aplicação](#-como-rodar-a-aplicação)
- [Variáveis de Ambiente](#-variáveis-de-ambiente)
- [Documentação Interativa (Swagger)](#-documentação-interativa-swagger)
- [Monitoramento (Actuator)](#-monitoramento-actuator)
- [Testando com Postman / cURL](#-testando-com-postman--curl)

---

## 🎯 Visão Geral

O **OMS Service** é o motor de ordens de investimento da plataforma **LeoBanks**. Sua responsabilidade é:

- **Receber ordens de compra (`BUY`) e venda (`SELL`)** de ativos financeiros (ações, FIIs, ETFs, BDRs)
- **Persistir a ordem imediatamente** no PostgreSQL com status `PENDING_FUNDS`
- **Publicar um evento assíncrono** `OrderCreatedEvent` no RabbitMQ para que o **Ledger** valide o saldo e debite a conta do cliente
- **Consultar ordens** por ID ou por conta do cliente (com paginação)

> ⚠️ O OMS **não valida saldo** — essa é responsabilidade exclusiva do Ledger. A comunicação é 100% assíncrona via eventos. Isso garante **baixíssima latência** na porta de entrada da API de ordens.

---

## 🏗️ Arquitetura e Fluxo de Ordem

```
Cliente (App/BFF)
       │
       │  POST /api/orders
       ▼
┌──────────────────────────────────────────────────────────────┐
│                      OMS Service (:8081)                     │
│                                                              │
│  OrderController ──► OrderService ──► OrderRepository        │
│        │                  │                  │               │
│   Bean Validation    Cria Order          JdbcTemplate        │
│                      PENDING_FUNDS       (SQL puro)          │
│                           │                  │               │
│                    OrderEventPublisher   PostgreSQL:5433      │
│                           │                                  │
└───────────────────────────┼──────────────────────────────────┘
                            │
                    OrderCreatedEvent
                    (JSON via AMQP)
                            │
                            ▼
                    RabbitMQ :5672
                    oms.exchange
                    oms.queue.order-created
                            │
                            ▼
                  ┌─────────────────────┐
                  │   Ledger Service    │
                  │  (:8080 ou outro)   │
                  │                     │
                  │  Valida saldo       │
                  │  Debita conta       │
                  │  Atualiza status    │
                  │  CONFIRMED/REJECTED │
                  └─────────────────────┘
```

### Camadas da aplicação

| Camada | Responsabilidade |
|---|---|
| **Controller** | Recebe HTTP, valida DTO com Bean Validation, delega ao Service |
| **Service** | Orquestra: cria entidade → persiste → publica evento |
| **Domain/Model** | Entidades POJO puras com factory methods e invariantes de negócio |
| **Repository** | Acesso ao banco via `NamedParameterJdbcTemplate` — SQL bruto, zero ORM |
| **Publisher** | Encapsula o `RabbitTemplate`, isola infraestrutura do domínio |
| **Config** | Exchange, Queue, Binding RabbitMQ + serialização JSON |
| **Exception** | Handler global com respostas HTTP padronizadas (404/400/500) |

---

## 🛠️ Stack de Tecnologias

### ☕ Java 21 + Spring Boot 3.3.5

Versão LTS com Virtual Threads, Records e Pattern Matching. O Spring Boot fornece autoconfiguração para toda a infraestrutura (JDBC, RabbitMQ, Actuator, Flyway).

### 🗃️ JdbcTemplate (sem JPA/Hibernate)

**Decisão de arquitetura de elite:** em vez do Spring Data JPA, o OMS usa `NamedParameterJdbcTemplate`.

| | JPA/Hibernate | JdbcTemplate |
|---|---|---|
| Overhead em runtime | Alto (reflection, cache de sessão, lazy loading) | **Zero** |
| Controle do SQL | Gerado automaticamente | **100% explícito** |
| Latência de escrita | Maior | **Mínima** |
| Transparência | Baixa | **Alta** |

Em sistemas de trading, **cada milissegundo importa**. SQL puro com prepared statements bem indexados é imbatível para operações de INSERT de alta frequência.

### 🐘 PostgreSQL 16 (porta 5433)

Banco de dados relacional com:
- **Coluna computada** `total_amount = quantity * unit_price` calculada e armazenada automaticamente pelo banco
- **CHECK constraints** garantindo que `quantity > 0`, `unit_price > 0` e `status` só aceite valores válidos
- **Índices compostos** em `account_id`, `asset_id`, `status` e `created_at` para queries analíticas rápidas

> Usa a porta **5433** para não conflitar com o Ledger (porta 5432).

### 🦅 Flyway (Migrations automáticas)

Controle de versão do schema — as tabelas são criadas automaticamente ao subir a aplicação.

| Script | O que cria |
|---|---|
| `V1__create_orders_and_assets_tables.sql` | Tabela `orders` com colunas computadas e índices + tabela `assets` com seed de 5 ativos |

### 🐰 RabbitMQ 3.13 (broker compartilhado com o Ledger)

**Topologia de mensageria:**

```
OMS publica ──► oms.exchange (Direct Exchange)
                      │
                      └── routing key: oms.routing.order-created
                                │
                                ▼
                    oms.queue.order-created (durable, TTL: 24h)
                                │
                                ▼
                         Ledger consome
```

A mensagem é serializada automaticamente em **JSON** via `Jackson2JsonMessageConverter`.

### 📖 SpringDoc OpenAPI 2.6.0 (Swagger UI)

Documentação interativa gerada automaticamente a partir das anotações do código. Disponível em:
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **JSON spec:** `http://localhost:8081/api-docs`

### 🩺 Spring Boot Actuator

Endpoints de saúde e métricas sem código adicional.

### 📜 Lombok 1.18.34

Reduz boilerplate gerando getters, construtores e loggers em tempo de compilação.

---

## 📂 Estrutura do Projeto

```
BackEndOMSLeoBanks/
├── docker-compose.yml                        # Sobe apenas o Postgres:5433
├── pom.xml                                   # Dependências Maven
└── src/
    ├── main/
    │   ├── java/com/leobanksoms/
    │   │   ├── OmsServiceApplication.java              # Entry point Spring Boot
    │   │   ├── config/
    │   │   │   └── RabbitMQConfig.java                 # Exchange, Queue, Binding, JSON converter
    │   │   ├── domain/model/
    │   │   │   ├── Order.java                          # Entidade POJO + factory method newOrder()
    │   │   │   ├── OrderStatus.java                    # Enum: PENDING_FUNDS → CONFIRMED/REJECTED/EXECUTED
    │   │   │   └── OrderType.java                      # Enum: BUY | SELL
    │   │   ├── messaging/
    │   │   │   ├── event/
    │   │   │   │   └── OrderCreatedEvent.java           # Java Record imutável (contrato do evento)
    │   │   │   └── publisher/
    │   │   │       └── OrderEventPublisher.java         # Encapsula RabbitTemplate
    │   │   ├── repository/
    │   │   │   └── OrderRepository.java                # NamedParameterJdbcTemplate — SQL puro
    │   │   ├── service/
    │   │   │   └── OrderService.java                   # Orquestra: salva → publica evento
    │   │   ├── api/
    │   │   │   ├── controller/
    │   │   │   │   └── OrderController.java            # POST/GET /api/orders
    │   │   │   └── dto/
    │   │   │       ├── CreateOrderRequest.java         # Record com Bean Validation
    │   │   │       └── OrderResponse.java              # Record de saída (resposta HTTP)
    │   │   └── exception/
    │   │       ├── OrderNotFoundException.java         # Lançada quando orderId não existe
    │   │       └── GlobalExceptionHandler.java         # Mapeia exceções → HTTP 404/400/500
    │   └── resources/
    │       ├── application.yml                         # Config de BD, RabbitMQ, Flyway, Actuator
    │       └── db/migration/
    │           └── V1__create_orders_and_assets_tables.sql
    └── test/
        └── java/com/leobanksoms/
            └── OmsServiceApplicationTests.java
```

---

## 🗄️ Modelos de Dados (Banco de Dados)

### Tabela `orders`

| Coluna | Tipo | Descrição |
|---|---|---|
| `id` | `UUID` | Identificador único da ordem (PK, gerado pela aplicação) |
| `account_id` | `UUID` | Conta do cliente que originou a ordem |
| `asset_id` | `VARCHAR(20)` | Código do ativo (ex: `PETR4`, `BOVA11`) |
| `quantity` | `NUMERIC(18,8)` | Quantidade de ativos (até 8 casas decimais para cripto) |
| `unit_price` | `NUMERIC(18,8)` | Preço unitário no momento da ordem |
| `total_amount` | `NUMERIC(18,8)` | **Coluna computada** = `quantity × unit_price` (gerado pelo banco) |
| `order_type` | `VARCHAR(10)` | `BUY` ou `SELL` |
| `status` | `VARCHAR(30)` | Status atual do ciclo de vida da ordem |
| `created_at` | `TIMESTAMPTZ` | Data/hora de criação da ordem com timezone |
| `updated_at` | `TIMESTAMPTZ` | Última atualização de status |

**Constraints:**
- `quantity > 0` e `unit_price > 0` — garantidos a nível de banco
- `order_type IN ('BUY', 'SELL')` — apenas valores válidos
- `status IN ('PENDING_FUNDS', 'CONFIRMED', 'REJECTED', 'EXECUTED', 'CANCELLED')`

**Índices de performance:**
```sql
idx_orders_account_id  -- queries por conta do cliente
idx_orders_status      -- filtros por status (dashboards operacionais)
idx_orders_asset_id    -- histórico de ordens de um ativo
idx_orders_created_at  -- ordenação cronológica (DESC)
```

### Tabela `assets` (Catálogo)

| Coluna | Tipo | Descrição |
|---|---|---|
| `id` | `VARCHAR(20)` | Código do ativo (PK, ex: `PETR4`) |
| `name` | `VARCHAR(100)` | Nome completo do ativo |
| `asset_type` | `VARCHAR(20)` | `STOCK`, `FII`, `BDR`, `ETF`, `FIXED_INCOME` |
| `is_active` | `BOOLEAN` | Indica se o ativo está disponível para negociação |
| `created_at` | `TIMESTAMPTZ` | Data de cadastro |

**Ativos pré-cadastrados (seed):**

| Ticker | Nome | Tipo |
|---|---|---|
| `PETR4` | Petrobras PN | STOCK |
| `VALE3` | Vale ON | STOCK |
| `ITUB4` | Itaú Unibanco PN | STOCK |
| `MXRF11` | Maxi Renda FII | FII |
| `BOVA11` | iShares Ibovespa ETF | ETF |

---

## 🌐 Endpoints da API

**Base URL:** `http://localhost:8081`

### Ordens (`/api/orders`)

| Método | Rota | Descrição | Status de Sucesso |
|---|---|---|---|
| `POST` | `/api/orders` | Criar nova ordem de compra ou venda | `201 Created` |
| `GET` | `/api/orders/{orderId}` | Buscar detalhes de uma ordem pelo UUID | `200 OK` |
| `GET` | `/api/orders/account/{accountId}` | Listar ordens de uma conta (paginado) | `200 OK` |

**Parâmetros de paginação** (GET por conta):

| Parâmetro | Padrão | Descrição |
|---|---|---|
| `page` | `0` | Número da página (0-indexed) |
| `size` | `20` | Quantidade de registros por página |

### Códigos de Erro

| Status HTTP | Quando ocorre |
|---|---|
| `400 Bad Request` | Campo obrigatório ausente, `quantity ≤ 0`, `orderType` inválido |
| `404 Not Found` | `orderId` não existe no banco |
| `500 Internal Server Error` | Falha na conexão com banco ou RabbitMQ |

---

## 🔄 Ciclo de Vida de uma Ordem

```
                   POST /api/orders
                         │
                         ▼
                  ┌─────────────┐
                  │PENDING_FUNDS│  ← Status inicial. Evento publicado no RabbitMQ.
                  └──────┬──────┘
                         │
              ┌──────────┴──────────┐
              │                     │
              ▼                     ▼
       ┌──────────┐          ┌──────────┐
       │CONFIRMED │          │ REJECTED │  ← Ledger atualizou via outro evento
       └────┬─────┘          └──────────┘
            │
            ▼
       ┌──────────┐
       │ EXECUTED │  ← B3 confirmou a execução
       └──────────┘
            │
            ▼ (alternativa)
       ┌──────────┐
       │CANCELLED │  ← Cliente cancelou antes da execução
       └──────────┘
```

| Status | Quem define | Significado |
|---|---|---|
| `PENDING_FUNDS` | OMS (na criação) | Aguardando validação de saldo pelo Ledger |
| `CONFIRMED` | Ledger (via evento) | Saldo OK, débito realizado, ordem pronta para execução |
| `REJECTED` | Ledger (via evento) | Saldo insuficiente ou conta bloqueada |
| `EXECUTED` | Motor de execução (futuro) | Ordem executada na bolsa (B3) |
| `CANCELLED` | Cliente (futuro) | Cancelada antes da execução |

---

## 📨 Evento Assíncrono (RabbitMQ)

### `OrderCreatedEvent` — publicado pelo OMS

**Exchange:** `oms.exchange` (Direct)  
**Routing Key:** `oms.routing.order-created`  
**Fila:** `oms.queue.order-created` (durable, TTL: 24h)

**Payload JSON:**

```json
{
  "eventId":     "uuid-único-do-evento",
  "orderId":     "uuid-da-ordem",
  "accountId":   "uuid-da-conta-do-cliente",
  "assetId":     "PETR4",
  "quantity":    100,
  "unitPrice":   38.50,
  "totalAmount": 3850.00,
  "orderType":   "BUY"
}
```

**Para que serve:** o Ledger consome este evento, verifica se `account.balance >= totalAmount`, debita o valor e responde com um evento de `CONFIRMED` ou `REJECTED`.

> 🐰 **Painel RabbitMQ:** `http://localhost:15672` (guest / guest)  
> Navegue em **Queues → oms.queue.order-created** para ver as mensagens em tempo real.

---

## 🚀 Como Rodar a Aplicação

### Pré-requisitos

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) rodando
- Java 21 instalado (`java -version`)
- Maven instalado (ou usar o `mvnw` incluído no projeto, se disponível)

> ⚠️ O RabbitMQ é compartilhado com o **Ledger**. Certifique-se de que o container do Ledger está rodando antes de subir o OMS.

### Passo 1 — Subir o RabbitMQ (via Ledger)

```bash
cd ../BackEndLedgerLeoBanks
docker compose up -d
```

### Passo 2 — Subir o PostgreSQL do OMS

```bash
cd ../BackEndOMSLeoBanks
docker compose up -d
```

Verifique se o container subiu:

```bash
docker compose ps
# ✔ oms-postgres  Running
```

### Passo 3 — Rodar a aplicação Spring Boot

```bash
# Com Maven instalado globalmente:
mvn spring-boot:run

# Ou com o wrapper (se disponível):
./mvnw spring-boot:run
```

A aplicação subirá na porta **8081**. O Flyway criará automaticamente as tabelas `orders` e `assets` no primeiro boot.

### Verificar se está funcionando

```bash
# Health check
curl http://localhost:8081/actuator/health
# Esperado: {"status":"UP"}
```

### Parar os serviços

```bash
# Parar containers (mantém dados)
docker compose down

# Parar e apagar volumes (reseta banco)
docker compose down -v
```

---

## 🔧 Variáveis de Ambiente

| Variável | Padrão (local) | Descrição |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5433/oms_db` | URL de conexão do PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | `leobanks` | Usuário do banco |
| `SPRING_DATASOURCE_PASSWORD` | `leobanks` | Senha do banco |
| `SPRING_RABBITMQ_HOST` | `localhost` | Host do RabbitMQ |
| `SPRING_RABBITMQ_PORT` | `5672` | Porta AMQP do RabbitMQ |
| `SPRING_RABBITMQ_USERNAME` | `guest` | Usuário do RabbitMQ |
| `SPRING_RABBITMQ_PASSWORD` | `guest` | Senha do RabbitMQ |
| `SERVER_PORT` | `8081` | Porta HTTP da aplicação |

---

## 📖 Documentação Interativa (Swagger)

Com a aplicação rodando, acesse:

👉 **`http://localhost:8081/swagger-ui.html`**

Você encontrará todos os endpoints documentados com exemplos de request/response, podendo disparar requisições diretamente pelo navegador.

---

## 🩺 Monitoramento (Actuator)

| Endpoint | URL | Informação |
|---|---|---|
| Health Check | `http://localhost:8081/actuator/health` | Status da aplicação e dependências |
| Info | `http://localhost:8081/actuator/info` | Informações gerais |
| Métricas | `http://localhost:8081/actuator/metrics` | CPU, memória, tempo de resposta |

---

## 🧪 Testando com Postman / cURL

### Fluxo completo de teste

Siga esta sequência para validar todo o funcionamento do OMS:

---

#### 1️⃣ Criar uma Ordem de Compra (BUY)

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "accountId":  "a3f4c2d1-1234-5678-abcd-ef0123456789",
    "assetId":    "PETR4",
    "quantity":   100,
    "unitPrice":  38.50,
    "orderType":  "BUY"
  }'
```

**Resposta esperada (`201 Created`):**

```json
{
  "id":          "550e8400-e29b-41d4-a716-446655440000",
  "accountId":   "a3f4c2d1-1234-5678-abcd-ef0123456789",
  "assetId":     "PETR4",
  "quantity":    100,
  "unitPrice":   38.50,
  "totalAmount": 3850.00,
  "orderType":   "BUY",
  "status":      "PENDING_FUNDS",
  "createdAt":   "2026-04-04T13:00:00-03:00"
}
```

> Guarde o `id` retornado para os próximos passos!

---

#### 2️⃣ Consultar a Ordem pelo ID

```bash
curl http://localhost:8081/api/orders/{orderId}
```

---

#### 3️⃣ Listar Ordens de uma Conta (com paginação)

```bash
# Página 0, 20 resultados por página
curl "http://localhost:8081/api/orders/account/a3f4c2d1-1234-5678-abcd-ef0123456789?page=0&size=20"

# Página seguinte
curl "http://localhost:8081/api/orders/account/a3f4c2d1-1234-5678-abcd-ef0123456789?page=1&size=20"
```

---

#### 4️⃣ Criar uma Ordem de Venda (SELL)

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "accountId":  "a3f4c2d1-1234-5678-abcd-ef0123456789",
    "assetId":    "BOVA11",
    "quantity":   50,
    "unitPrice":  112.90,
    "orderType":  "SELL"
  }'
```

---

#### 5️⃣ Testar Validações — Erros esperados

**Quantidade zero (deve retornar 400):**

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "a3f4c2d1-1234-5678-abcd-ef0123456789",
    "assetId":   "VALE3",
    "quantity":  0,
    "unitPrice": 60.00,
    "orderType": "BUY"
  }'
```

**Resposta esperada (`400 Bad Request`):**

```json
{
  "timestamp":  "2026-04-04T13:00:00-03:00",
  "status":     400,
  "error":      "VALIDATION_ERROR",
  "violations": {
    "quantity": "quantity deve ser maior que zero"
  }
}
```

**Order ID inexistente (deve retornar 404):**

```bash
curl http://localhost:8081/api/orders/00000000-0000-0000-0000-000000000000
```

**Resposta esperada (`404 Not Found`):**

```json
{
  "timestamp": "2026-04-04T13:00:00-03:00",
  "status":    404,
  "error":     "ORDER_NOT_FOUND",
  "message":   "Ordem não encontrada: 00000000-0000-0000-0000-000000000000"
}
```

---

#### 6️⃣ Verificar o Evento no RabbitMQ

Após criar uma ordem:

1. Acesse `http://localhost:15672` (guest / guest)
2. Vá em **Queues** → `oms.queue.order-created`
3. Clique em **Get Messages** para ver o payload JSON do evento publicado

---

#### 7️⃣ Verificar no Banco de Dados (direto no PostgreSQL)

```bash
# Conectar ao container do Postgres
docker exec -it oms-postgres psql -U leobanks -d oms_db

# Listar todas as ordens
SELECT id, asset_id, quantity, unit_price, total_amount, order_type, status
FROM orders
ORDER BY created_at DESC;

# Ver ativos cadastrados
SELECT * FROM assets;

# Sair
\q
```

---

### Importar no Postman

Para testar via Postman, crie uma nova **Collection** com as seguintes requisições:

| Nome | Método | URL |
|---|---|---|
| Criar Ordem (BUY) | `POST` | `http://localhost:8081/api/orders` |
| Criar Ordem (SELL) | `POST` | `http://localhost:8081/api/orders` |
| Buscar Ordem por ID | `GET` | `http://localhost:8081/api/orders/{{orderId}}` |
| Listar Ordens da Conta | `GET` | `http://localhost:8081/api/orders/account/{{accountId}}?page=0&size=20` |
| Health Check | `GET` | `http://localhost:8081/actuator/health` |

> 💡 Use a variável de ambiente do Postman `orderId` para guardar o ID retornado no POST e reutilizar nos GETs.

---

## 👤 Autor

**Leone** — Projeto LeoBanks  
Microsserviço construído com foco em **performance para sistemas de trading**: JdbcTemplate sem ORM, invariantes de negócio na entidade de domínio, comunicação assíncrona via RabbitMQ e controle total do SQL.
