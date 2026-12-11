# Mekano Execution Service API

Microserviço de **Execução e Produção** do ecossistema Mekano.

> **Status atual:** fundação do repositório (estrutura de pastas, Maven multi-módulo,
> runtime Docker Compose, CI e documentação). Os endpoints e casos de uso de negócio
> ainda serão implementados nas próximas etapas.

---

## 1. O que este repositório trata

O **Execution Service** é responsável pelo acompanhamento da execução da Ordem de Serviço
(OS) na oficina. Ele faz a ponte entre a OS aprovada e o trabalho efetivamente executado.

Responsabilidades do serviço:

- **Gerenciar a fila de execução da OS** — organiza e ordena as OS aptas a entrar em execução;
- **Atualizar status durante diagnóstico e reparos** — registra o andamento do serviço
  (diagnóstico, reparo, pausas e conclusão) e mantém o histórico de transições;
- **Comunicar finalização ao OS Service** — notifica o serviço de OS quando a execução
  termina, para que a OS siga o fluxo de entrega/pagamento.

## 2. Limites de ownership

**Dentro do Execution Service:**

- Fila de execução e ordenação das OS;
- Estado/andamento da execução (diagnóstico, reparos, conclusão);
- Histórico de eventos de execução;
- Integração (REST/eventos) com o `Mekano-OS-Service-API` para receber a OS e comunicar a finalização.

**Fora do Execution Service:**

| Contexto | Serviço responsável |
|---|---|
| Criação, orçamento e ciclo de vida da OS | `Mekano-OS-Service-API` |
| Orçamentos e pagamentos | `Mekano-Billing-Service-API` |
| Clientes, veículos, peças e serviços (catálogo) | `Mekano-Registry-Service-API` |
| Estoque, requisições de compra e NF de entrada | `Mekano-Supplies-Purchase-Request-Service-API` |

O Execution **não** é dono da OS nem de dados mestres. Identificadores externos
(`osUuid`, `clienteUuid`, `veiculoUuid`, etc.) são referências, não chaves estrangeiras
entre bancos.

## 3. Stack

| Item | Versão/uso |
|---|---|
| Java | 17 |
| Quarkus | 3.36.0 |
| Maven | Multi-módulo (wrapper) |
| PostgreSQL | 16 |
| Flyway | Migrations |
| Hibernate ORM / Panache | Persistência |
| MapStruct | Mapeamento |
| Lombok | Redução de boilerplate |
| SmallRye OpenAPI | Swagger/OpenAPI |
| JUnit 5 / AssertJ / Mockito / RestAssured | Testes |

## 4. Arquitetura

Clean Architecture, no mesmo padrão dos demais serviços Mekano:

```text
execution-rest            (Quarkus app / resources / DTOs)
  ├── execution-application (services / casos de uso)
  ├── execution-infrastructure (JPA / repositórios / mappers / migrations)
  └── execution-domain (models / VOs / eventos / ports / exceptions)
```

- Pacote base: `com.fiap.mekano.execution.*`
- Prefixo REST: `quarkus.rest.path=/api/v1`
- Banco: `mekano_execution`
- Porta da API: `8084`
- Porta do PostgreSQL: `5436`

Detalhes em [`docs/01-arquitetura.md`](docs/01-arquitetura.md).

## 5. Estrutura de pastas

```text
Mekano-Execution-Service-API/
├── .github/workflows/ci.yml
├── .mvn/wrapper/
├── docs/
├── execution-domain/          # model, valueobject, event, exception, port/in, port/out
├── execution-application/     # service
├── execution-infrastructure/  # entity, mapper, repository, db/migration
├── execution-rest/            # api, dto, exception, mapper, application.properties
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── mvnw / mvnw.cmd
└── pom.xml
```

## 6. Como rodar localmente

### 6.1 Pré-requisitos

- Java 17
- Docker Desktop
- Maven Wrapper (`./mvnw` / `mvnw.cmd`)

### 6.2 Subir banco + API com Docker Compose

```bash
cp .env.example .env
docker compose up -d --build
```

A API ficará disponível em:

- API: `http://localhost:8084/api/v1`
- Swagger UI: `http://localhost:8084/q/swagger-ui`
- Health: `http://localhost:8084/q/health`
- Métricas: `http://localhost:8084/q/metrics`

### 6.3 Rodar em modo dev (Maven)

```bash
docker compose up -d execution-db
./mvnw quarkus:dev -pl execution-rest -am
```

No Windows:

```powershell
docker compose up -d execution-db
.\mvnw.cmd quarkus:dev -pl execution-rest -am
```

### 6.4 Resetar banco

```bash
docker compose down -v
docker compose up -d --build
```

> `docker compose down -v` é destrutivo e remove apenas o volume local do Execution.

## 7. Banco de dados e DBeaver

| Configuração | Valor |
|---|---|
| Driver | PostgreSQL |
| Host | `localhost` |
| Porta | `5436` |
| Database | `mekano_execution` |
| Usuário | `mekano` |
| Senha | `mekano` |

As migrations ficam em
[`execution-infrastructure/src/main/resources/db/migration`](execution-infrastructure/src/main/resources/db/migration)
e serão criadas a partir da primeira etapa de domínio.

## 8. Variáveis de ambiente

| Variável | Default | Descrição |
|---|---|---|
| `EXECUTION_DB_NAME` | `mekano_execution` | Nome do banco local |
| `EXECUTION_DB_USER` | `mekano` | Usuário do banco |
| `EXECUTION_DB_PASSWORD` | `mekano` | Senha do banco |
| `EXECUTION_DB_PORT` | `5436` | Porta exposta do PostgreSQL |
| `EXECUTION_DB_URL` | `jdbc:postgresql://localhost:5436/mekano_execution` | JDBC usada fora do Compose |
| `EXECUTION_API_PORT` | `8084` | Porta exposta da API |
| `EXECUTION_HTTP_PORT` | `8084` | Porta HTTP interna do Quarkus |
| `OS_SERVICE_URL` | `http://localhost:8080` | URL do OS Service (integração futura) |

## 9. Endpoints

Nenhum endpoint de negócio foi implementado nesta etapa. A fundação expõe apenas
os endpoints operacionais do Quarkus:

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/q/health` | Health checks (`live` e `ready`) |
| GET | `/q/openapi` | Especificação OpenAPI |
| GET | `/q/swagger-ui` | Swagger UI |
| GET | `/q/metrics` | Métricas Prometheus |

Os contratos de execução serão documentados em `docs/` na medida em que forem definidos.

## 10. Testes e build

```bash
./mvnw -B verify
```

- Testes por módulo com JUnit 5, Mockito, AssertJ e REST Assured.
- Cobertura via JaCoCo em `**/target/site/jacoco`.
- CI executa build/testes, sobe o Compose e valida `/q/health/ready`.
- A suíte funcional Newman será adicionada junto com os endpoints.

## 11. Branches e fluxo de entrega

| Branch | Objetivo |
|---|---|
| `main` | Branch protegida; recebe apenas merges via Pull Request |
| `start` | Estrutura inicial, docs, POM, Compose e CI |
| `feature/**` | Novas funcionalidades |
| `test/**` | Testes e coleções Postman |

Regras:

- **Nunca** push direto em `main`.
- Exceção única: o commit inicial de fundação, necessário para criar a branch `main` e viabilizar os próximos PRs.
- Cada etapa = uma branch + PR para `main`.
- Merge somente com CI verde.

## 12. Documentação

| Documento | Conteúdo |
|---|---|
| [`docs/README.md`](docs/README.md) | Índice da documentação |
| [`docs/00-escopo.md`](docs/00-escopo.md) | Escopo, limites e responsabilidades |
| [`docs/01-arquitetura.md`](docs/01-arquitetura.md) | Módulos, dependências e integrações |

## 13. Licença

Projeto acadêmico — FIAP. Uso educacional.
