# ADR-001 — Stack: Java 17 + Quarkus 3.36 + Maven multi-módulo

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O Execution Service precisa seguir o mesmo padrão dos demais serviços Mekano (Registry,
Supplies, Billing, OS), ser executável localmente com Docker e evoluir em módulos com
Clean Architecture.

## Decisão

Adotar:

- **Java 17**;
- **Quarkus 3.36.0**;
- **Maven multi-módulo** com `execution-domain`, `execution-application`,
  `execution-infrastructure` e `execution-rest`;
- **Lombok**, **MapStruct**, **Jandex**, **Surefire** e **JaCoCo**.

## Consequências

### Positivas

- Consistência com o ecossistema.
- Build rápido e runtime leve.
- Facilidade de deploy em container.
- Mesmo modelo mental para a equipe.

### Negativas

- Acoplamento à versão do Quarkus.
- Necessidade de coordenar upgrades com os outros serviços.

## Alternativas consideradas

- Spring Boot: descartado por divergir do padrão do ecossistema.
- Micronaut: descartado pelo mesmo motivo.
- Aplicação single-module: descartada por dificultar a separação de camadas.
