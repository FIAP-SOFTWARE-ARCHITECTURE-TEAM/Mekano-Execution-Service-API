# Postman — Mekano Execution Service API

Coleção: [`Mekano-Execution.postman_collection.json`](Mekano-Execution.postman_collection.json). As variáveis ficam na própria coleção; não há arquivo de environment.

| Variável | Valor padrão |
|---|---|
| `appUrl` | `http://localhost:8084` |
| `baseUrl` | `http://localhost:8084/api/v1` |
| `token` | vazio (JWT EdDSA com perfil `administrador`; não grave o valor no repositório) |
| `osUuid`, `clienteUuid`, `veiculoUuid`, `mecanicoUuid`, `pecaUuid` | UUIDs fictícios |

| Pasta | Conteúdo |
|---|---|
| `00 - Saúde` | Health e métricas |
| `01 - Fila` | Admitir, listar, consultar, prioridade, mecânico |
| `02 - Consultas` | Execuções, detalhe, histórico, status |
| `03 - Diagnóstico` | Iniciar e finalizar (precisa do OS-Service) |
| `04 - Reparo` | Simular aprovação, iniciar, pausar, retomar |
| `05 - Finalização` | Finalizar e reprocessar |

Como subir o serviço e gerar o token: [README](../../README.md#executar-localmente).

```bash
newman run docs/postman/Mekano-Execution.postman_collection.json --env-var "token=$JWT_TESTE"
```

Só com o Execution no ar (Compose, perfil `prod`), as pastas `00` a `02` passam; as demais respondem `503`, `409` ou `403`, porque dependem do OS-Service e da sequência de estados. As pastas `03` a `05` não têm asserções.

O roteiro planejado de ponta a ponta está em [`../05-testes-e-postman.md`](../05-testes-e-postman.md).
