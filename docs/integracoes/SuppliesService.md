# Integração — Supplies Service

**Base:** `http://localhost:8082/api/v4` · **Banco:** `mekano_supplies` · **REST síncrono**

O Supplies é o **dono do estoque**. O **Execution não chama o Supplies**: o consumo de peças
permanece dentro do caso de uso de finalização do OS.

---

## 1. Decisão de fronteira

| Pergunta | Resposta |
|---|---|
| Quem reserva peças na aprovação? | O OS, ao consumir `OrcamentoAprovado` |
| Quem consome peças na finalização? | O OS, dentro de `finalizar-execucao` |
| O Execution chama o Supplies? | **Não** |
| O Execution guarda saldo? | **Não** |
| O Execution conhece peças? | Apenas recebe os itens do diagnóstico e repassa ao OS |

### Por que não chamar o Supplies?

1. O OS já possui `EstoquePort` + `SuppliesEstoqueRestAdapter` com `@Retry`, `@Timeout` e
   `@CircuitBreaker`.
2. O consumo precisa ocorrer na **mesma transação** da transição para `FINALIZADA`; se o
   Execution chamasse o Supplies e depois o OS falhasse, haveria inconsistência.
3. Evita dupla responsabilidade sobre o estoque e mantém o Supplies com um único cliente.

---

## 2. Contrato usado pelo OS (referência)

`POST /api/v4/internal/estoque/movimentos`

```json
{
  "pecaUuid": "55555555-5555-5555-5555-555555555555",
  "tipo": "CONSUMO",
  "quantidade": 4,
  "origem": "EXTERNO",
  "referenciaUuid": "77777777-7777-7777-7777-777777777777",
  "idempotencyKey": "os:77777777-7777-7777-7777-777777777777:55555555-5555-5555-5555-555555555555:CONSUMO"
}
```

- `referenciaUuid` = `osUuid`.
- `tipo`: `RESERVA` na aprovação, `CONSUMO` na finalização, `LIBERACAO` em cancelamento.
- `idempotencyKey`: `os:<osUuid>:<pecaUuid>:<TIPO>`.
- `201` aplicado; `200` idempotente; `409` saldo insuficiente ou chave divergente.

Detalhes completos:
`Mekano-Supplies-Purchase-Request-Service-API/docs/resources/EstoqueResource.md`.

---

## 3. Impacto no Execution

| Evento | Efeito no Execution |
|---|---|
| Consumo bem-sucedido no OS | OS publica `OSFinalizada`; Execution fecha |
| `409` de estoque no OS | OS não finaliza; Execution fica em `FINALIZACAO_SOLICITADA` e cai em `FALHA_FINALIZACAO` após timeout |
| Supplies indisponível | OS retorna erro; mensagem não é deletada; DLQ após 5 tentativas |

O Execution **não** tenta compensar estoque. A compensação é responsabilidade do OS/Supplies.

---

## 4. Ajustes necessários

**Nenhum ajuste obrigatório.**

Recomendações de documentação:

- Deixar explícito que o único chamador do estoque é o OS.
- Manter as chaves de idempotência documentadas.
- Não criar endpoints específicos para o Execution.

---

## 5. Riscos

| Risco | Mitigação |
|---|---|
| Consumo duplicado em redelivery | `idempotencyKey` única no ledger |
| Saldo insuficiente na finalização | OS retorna `409`; Execution trata timeout e permite reprocessar |
| Divergência de UUID de peça | UUID vem do item do diagnóstico/OS |
| Execution tentar chamar o Supplies no futuro | Decisão registrada em `adr/ADR-003-ownership-execucao-vs-os.md` |
