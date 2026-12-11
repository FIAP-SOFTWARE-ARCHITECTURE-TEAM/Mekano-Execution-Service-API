# Postman — Mekano Execution Service API

A coleção será criada no **Sprint 5**. Este documento registra a organização planejada.

## Arquivos previstos

```text
docs/postman/
├── Mekano-Execution.postman_collection.json
├── Mekano-Execution.postman_environment.json
└── README.md
```

## Organização

| Pasta | Conteúdo |
|---|---|
| `01 - Fila` | Listar, admitir manualmente, prioridade, mecânico |
| `02 - Consultas` | Execução, histórico, status |
| `03 - Diagnóstico` | Iniciar, finalizar, erros |
| `04 - Reparo` | Iniciar, pausar, retomar |
| `05 - Finalização` | Finalizar, reprocessar, confirmar |
| `06 - Erros` | `404`, `409`, `422`, `503` |

## Environment

| Variável | Valor padrão |
|---|---|
| `baseUrl` | `http://localhost:8084/api/v1` |
| `osUrl` | `http://localhost:8080/api/v1` |
| `osUuid` | preenchido no fluxo |
| `mecanicoUuid` | UUID fixo de teste |
| `pecaUuid` | UUID do seed |

## Newman

```bash
newman run docs/postman/Mekano-Execution.postman_collection.json \
  -e docs/postman/Mekano-Execution.postman_environment.json
```

O roteiro E2E está em [`../05-testes-e-postman.md`](../05-testes-e-postman.md).
