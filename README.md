# Tasks API — Spring Boot & Layered Tests

> **Português** | **English** (below)

---

## Português

### Objetivo
API REST de gerenciamento de tarefas construída com **Java 21** e **Spring Boot 3.5**, com foco em validação de entrada, tratamento estruturado de erros (RFC 7807 `ProblemDetail`), regras de negócio claras com proteção contra corrida em banco e cobertura de testes em três camadas:
- **Testes unitários** (`JUnit 5` + `Mockito`) na camada de serviço;
- **Testes de fatia web** (`@WebMvcTest` + `MockMvc`) para contratos HTTP, validação e erros;
- **Testes de integração ponta a ponta** (`@SpringBootTest` + `REST Assured`) sobre o servidor HTTP real e banco H2 em memória, incluindo concorrência e bordas.

### Como rodar
Pré-requisito: **Java 21** (o projeto inclui Maven Wrapper, não exige Maven instalado).

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

Para executar toda a suíte de testes e empacotamento:

```bash
# Linux / macOS
./mvnw clean verify

# Windows (PowerShell / CMD)
.\mvnw.cmd clean verify
```

A API sobe em `http://localhost:8080`. O console do H2 vem desabilitado por padrão (`spring.h2.console.enabled=false`) e pode ser habilitado apenas em desenvolvimento local passando `--spring.h2.console.enabled=true`.

### Endpoints
| Método | Caminho | Descrição |
|--------|---------|-----------|
| `POST` | `/api/v1/tasks` | Cria uma nova tarefa (`201 Created` + cabeçalho `Location`) |
| `GET` | `/api/v1/tasks` | Lista paginada (`VIA_DTO`) com filtros opcionais `status`, `priority`, `search` e `sort` |
| `GET` | `/api/v1/tasks/{id}` | Busca tarefa por ID (`404` se inexistente) |
| `PUT` | `/api/v1/tasks/{id}` | Atualização completa de uma tarefa existente |
| `PATCH` | `/api/v1/tasks/{id}/status` | Atualiza apenas o status da tarefa |
| `DELETE` | `/api/v1/tasks/{id}` | Remove a tarefa (`204 No Content`, ou `404` se inexistente) |

### Exemplos de uso

**Criar tarefa**
```bash
curl -i -X POST http://localhost:8080/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Document API endpoints",
    "description": "Add curl examples to README",
    "priority": "HIGH",
    "dueDate": "2027-01-15"
  }'
```

**Listar com filtros e paginação**
```bash
curl "http://localhost:8080/api/v1/tasks?status=TODO&priority=HIGH&search=API&page=0&size=10"
```

**Atualizar apenas o status**
```bash
curl -X PATCH http://localhost:8080/api/v1/tasks/1/status \
  -H "Content-Type: application/json" \
  -d '{"status": "IN_PROGRESS"}'
```

**Exemplo de erro de validação (400 Bad Request)**
```json
{
  "type": "about:blank",
  "title": "Validation Failed",
  "status": 400,
  "detail": "One or more fields have invalid values",
  "instance": "/api/v1/tasks",
  "timestamp": "2026-12-01T07:20:00Z",
  "errors": {
    "title": "Title must be between 3 and 120 characters"
  }
}
```

### Decisões técnicas e limitações assumidas
- **Java 21 Records** com normalização (`trim`) no construtor compacto antes da validação Bean Validation, mantendo a entidade JPA isolada do contrato da API.
- **RFC 7807 (`ProblemDetail`)** via `@RestControllerAdvice` para respostas padronizadas `400`, `404`, `409` e `500` (incluindo rotas inexistentes e sem mascarar exceções internas).
- **Unicidade atômica no banco**: coluna única `active_title_key` (preenchida com título em minúsculas para tarefas ativas e `NULL` para tarefas `DONE`), garantindo `409 Conflict` mesmo sob requisições simultâneas, além de `@Version` para bloqueio otimista.
- **Busca segura**: caracteres coringa SQL (`%`, `_`, `\`) são escapados na busca textual.
- **Limitações assumidas**: banco H2 em memória (`create-drop`, os dados são perdidos ao encerrar o processo) e sem autenticação/autorização, pois o foco do projeto é modelagem REST, validação e testes em camadas.

---

## English

### Objective
REST API for task management built with **Java 21** and **Spring Boot 3.5**, emphasizing input validation, RFC 7807 structured error handling (`ProblemDetail`), explicit domain rules with database-enforced concurrency safety, and three-layer test coverage:
- **Unit tests** (`JUnit 5` + `Mockito`) for service logic;
- **Web slice tests** (`@WebMvcTest` + `MockMvc`) for HTTP contracts, Bean Validation, and error mapping;
- **End-to-end API integration tests** (`@SpringBootTest` + `REST Assured`) running against a real embedded server and in-memory H2 database, including concurrency and edge cases.

### How to run
Requirement: **Java 21** (Maven Wrapper is included; no local Maven installation required).

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

Run the full test suite and verification:

```bash
# Linux / macOS
./mvnw clean verify

# Windows (PowerShell / CMD)
.\mvnw.cmd clean verify
```

The API listens on `http://localhost:8080`. The H2 console is disabled by default (`spring.h2.console.enabled=false`) and can be enabled for local debugging via `--spring.h2.console.enabled=true`.

### Endpoints
| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/v1/tasks` | Create a new task (`201 Created` + `Location` header) |
| `GET` | `/api/v1/tasks` | Paginated list (`VIA_DTO`) with optional `status`, `priority`, `search`, and `sort` filters |
| `GET` | `/api/v1/tasks/{id}` | Fetch task by ID (`404` if missing) |
| `PUT` | `/api/v1/tasks/{id}` | Full update of an existing task |
| `PATCH` | `/api/v1/tasks/{id}/status` | Update task status only |
| `DELETE` | `/api/v1/tasks/{id}` | Delete task (`204 No Content`, or `404` if missing) |

### Usage examples

**Create a task**
```bash
curl -i -X POST http://localhost:8080/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Document API endpoints",
    "description": "Add curl examples to README",
    "priority": "HIGH",
    "dueDate": "2027-01-15"
  }'
```

**List with filters and pagination**
```bash
curl "http://localhost:8080/api/v1/tasks?status=TODO&priority=HIGH&search=API&page=0&size=10"
```

**Update status only**
```bash
curl -X PATCH http://localhost:8080/api/v1/tasks/1/status \
  -H "Content-Type: application/json" \
  -d '{"status": "IN_PROGRESS"}'
```

**Validation error example (400 Bad Request)**
```json
{
  "type": "about:blank",
  "title": "Validation Failed",
  "status": 400,
  "detail": "One or more fields have invalid values",
  "instance": "/api/v1/tasks",
  "timestamp": "2026-12-01T07:20:00Z",
  "errors": {
    "title": "Title must be between 3 and 120 characters"
  }
}
```

### Technical decisions and assumed limitations
- **Java 21 Records** trim input in compact constructors before Bean Validation runs, decoupling the REST contract from the JPA entity.
- **RFC 7807 `ProblemDetail`** centralized in `GlobalExceptionHandler` for consistent `400`, `404`, `409`, and `500` responses (including unknown routes, without masking internal server errors).
- **Database-enforced uniqueness**: a unique `active_title_key` column (lowercase title for active tasks, `NULL` for `DONE` tasks) prevents duplicate active titles under concurrent requests (`409 Conflict`), alongside `@Version` optimistic locking.
- **Safe search**: SQL `LIKE` wildcards (`%`, `_`, `\`) are escaped before querying.
- **Assumed limitations**: in-memory H2 database (`create-drop`, data is lost when the process stops) and no authentication/authorization layer, as this project focuses on REST design, validation, and layered testing.
