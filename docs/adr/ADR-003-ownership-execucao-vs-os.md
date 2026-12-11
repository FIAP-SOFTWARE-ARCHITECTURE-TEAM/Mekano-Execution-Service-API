# ADR-003 — Ownership: Execution x OS

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O `StatusOS` e o ciclo de vida macro pertencem ao OS Service. O Execution precisa controlar
fila, diagnóstico, pausa e reparo — estados que o OS não modela.

Havia o risco de dois donos do mesmo estado ou de o Execution alterar o banco do OS.

## Decisão

- O **OS** continua dono do `StatusOS`, da abertura, do histórico macro e da consulta de status.
- O **Execution** é dono do **status operacional** (fila, diagnóstico, pausa, reparo,
  finalização solicitada).
- O Execution **solicita** transições ao OS:
  - REST para diagnóstico e início de reparo;
  - evento `ExecucaoFinalizada` para finalização.
- O Execution **não** acessa o banco do OS.
- O Execution **não** chama o Supplies; o consumo de peças é do OS.
- O Execution **não** cria orçamento nem processa pagamento.

## Consequências

### Positivas

- Fronteiras claras.
- Cada serviço evolui seu schema.
- O histórico macro fica no OS; o operacional no Execution.

### Negativas

- Dependência de rede do OS para comandos.
- Necessidade de reconciliação.
- Duplicação controlada de alguns timestamps.

## Alternativas consideradas

- Execution dono do `StatusOS`: descartado por quebrar o ownership do OS.
- OS dono da fila: descartado por misturar contextos e não atender ao requisito.
- Banco compartilhado: descartado por acoplamento.
