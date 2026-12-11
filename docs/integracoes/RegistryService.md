# Integração — Registry Service

**Base:** `http://localhost:8081/api/v4` · **Banco:** `mekano_registry` · **REST síncrono**

O Registry é o **catálogo** de clientes, veículos, peças e serviços. O Execution **não chama**
o Registry.

---

## 1. O que existe no Registry

| Recurso | Endpoints |
|---|---|
| Clientes | `POST/GET/PUT/DELETE/PATCH /clientes` |
| Veículos | `POST/GET/PUT/DELETE/PATCH /veiculos` |
| Peças (catálogo) | `POST/GET/PUT/DELETE/PATCH /pecas` |
| Serviços (catálogo) | `POST/GET/PUT/DELETE/PATCH /servicos` |
| Batch interno de peças | `POST /internal/pecas/batch` |

---

## 2. O que **não** existe

- **Não há cadastro de mecânicos, funcionários ou colaboradores.**
- Não há endpoint de OS.
- Não há estoque.
- Não há eventos (sem broker).
- `mecanicoUuid` não pode ser validado contra o Registry.

---

## 3. Como o Execution usa os dados

| Dado | Origem | Como chega ao Execution |
|---|---|---|
| `osUuid` | OS | Evento `OrdemDeServicoCriada` |
| `clienteUuid` | OS/Registry | Evento `OrdemDeServicoCriada` |
| `veiculoUuid` | OS/Registry | Evento `OrdemDeServicoCriada` |
| `descricaoProblema` | OS | Evento `OrdemDeServicoCriada` |
| Itens do diagnóstico | Mecânico via Execution | Request `finalizar-diagnostico`; repassado ao OS |
| `mecanicoUuid` | Operador/JWT (futuro) | Request ou identidade |

O Execution apenas **transporta** os UUIDs; não resolve nomes, placas ou preços.

---

## 4. Mecânico — decisão desta fase

- `mecanicoUuid` é um **UUID opaco**.
- Não há validação de existência.
- Não há nome/e-mail do mecânico no Execution.
- A identidade será resolvida por um serviço de identidade futuro (ou pelo JWT).
- Ver [`../adr/ADR-008-mecanico-sem-cadastro.md`](../adr/ADR-008-mecanico-sem-cadastro.md).

---

## 5. Ajustes necessários

**Nenhum ajuste obrigatório para esta entrega.**

Sugestões futuras:

- Criar um serviço de identidade/usuários (não o Registry).
- Se o Registry ganhar mecânicos, o Execution poderá validar o UUID por consulta.
- Não acoplar o catálogo ao domínio de execução.

---

## 6. Riscos

| Risco | Mitigação |
|---|---|
| `mecanicoUuid` inválido | UUID opaco; validação futura |
| Dados do cliente/veículo divergentes | Execution não os replica; apenas referencia |
| Dependência indevida do catálogo | Nenhuma chamada ao Registry no Execution |
