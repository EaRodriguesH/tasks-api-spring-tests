# Tasks API — Spring Boot & Layered Tests

> **Português** | **English** (below)

---

## Português

### Objetivo
API REST de gerenciamento de tarefas construída com **Java 21** e **Spring Boot 3**, com foco em validação de entrada, tratamento estruturado de erros (RFC 7807 `ProblemDetail`), regras de negócio claras e cobertura de testes em três camadas:
- **Testes unitários** (`JUnit 5` + `Mockito`) na camada de serviço;
- **Testes de fatia web** (`@WebMvcTest` + `MockMvc`) para contratos HTTP, validação e erros;
- **Testes de integração ponta a ponta** (`@SpringBootTest` + `REST Assured`) sobre o servidor HTTP real e banco H2 em memória.

### Como rodar
Pré-requisito: **Java 21** (o projeto inclui Maven Wrapper, não exige Maven instalado).

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

Para executar toda a suíte de testes:

```bash
./mvnw clean test
# ou no Windows:
.\mvnw.cmd clean test
```

A API sobe em `http://localhost:8080` e o console do H2 fica disponível em `http://localhost:8080/h2-console` (`JDBC URL: jdbc:h2:mem:tasksdb`, usuário `sa`, senha vazia).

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

### Decisões técnicas
- **Java 21 Records** para DTOs imutáveis de entrada e saída, mantendo a entidade JPA isolada do contrato da API.
- **RFC 7807 (`ProblemDetail`)** via `@RestControllerAdvice` para padronizar respostas 400, 404 e 409 com detalhes por campo.
- **Regra de unicidade contextual**: não é permitido criar ou reabrir uma tarefa ativa (`TODO` ou `IN_PROGRESS`) com o mesmo título (case-insensitive) de outra tarefa ativa; tarefas `DONE` permitem reutilizar o título.
- **Banco H2 em memória**: garante build e testes determinísticos sem depender de containers ou bancos externos.

---

## English

### Objective
REST API for task management built with **Java 21** and **Spring Boot 3**, emphasizing input validation, RFC 7807 structured error handling (`ProblemDetail`), explicit domain rules, and three-layer test coverage:
- **Unit tests** (`JUnit 5` + `Mockito`) for service logic;
- **Web slice tests** (`@WebMvcTest` + `MockMvc`) for HTTP contracts, Bean Validation, and error mapping;
- **End-to-end API integration tests** (`@SpringBootTest` + `REST Assured`) running against a real embedded server and in-memory H2 database.

### How to run
Requirement: **Java 21** (Maven Wrapper is included).

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows
.\mvnw.cmd spring-boot:run
```

Run the full test suite:

```bash
./mvnw clean test
# Windows:
.\mvnw.cmd clean test
```

The API listens on `http://localhost:8080` and the H2 console is available at `http://localhost:8080/h2-console`.

### Endpoints
| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/v1/tasks` | Create a new task (`201 Created` + `Location` header) |
| `GET` | `/api/v1/tasks` | Paginated list with optional `status`, `priority`, and `search` filters |
| `GET` | `/api/v1/tasks/{id}` | Fetch task by ID (`404` if missing) |
| `PUT` | `/api/v1/tasks/{id}` | Full update of an existing task |
| `PATCH` | `/api/v1/tasks/{id}/status` | Update task status only |
| `DELETE` | `/api/v1/tasks/{id}` | Delete task (`204 No Content`) |

### Technical decisions
- **Java 21 Records** for request/response DTOs to decouple the REST contract from the JPA entity.
- **RFC 7807 `ProblemDetail`** centralized in `GlobalExceptionHandler` for consistent `400`, `404`, and `409` responses.
- **Contextual uniqueness rule**: active tasks (`TODO` / `IN_PROGRESS`) cannot share the same case-insensitive title (`409 Conflict`), while completed (`DONE`) tasks do not block reuse.
- **In-memory H2**: enables fast, zero-setup local runs and CI pipelines without external services.
