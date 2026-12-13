package com.fiap.mekano.execution.domain.model;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Aggregate root do Execution Service: uma linha por Ordem de Serviço.
 *
 * <p>Mantém o status operacional, a fase, a prioridade e o histórico das transições.
 * O {@code StatusOS} é propriedade do OS Service; aqui apenas refletimos o estado operacional.</p>
 */
@Getter
@Builder(access = AccessLevel.PRIVATE)
public class Execucao {

    private static final int DESCRICAO_MAX = 1000;
    private static final int OBSERVACAO_MAX = 1000;
    private static final int MOTIVO_MAX = 255;

    /**
     * Transições permitidas entre status operacionais.
     *
     * <p>Transições fora deste mapa são ignoradas pelos eventos (guarda contra eventos fora de
     * ordem) e rejeitadas nos comandos REST ({@code 422}).</p>
     */
    private static final Map<StatusExecucao, Set<StatusExecucao>> TRANSICOES_PERMITIDAS =
            criarMapaDeTransicoes();

    private Long id;
    private UUID uuid;
    private UUID osUuid;
    private UUID clienteUuid;
    private UUID veiculoUuid;
    private String descricaoProblema;
    private StatusExecucao status;
    private FaseExecucao fase;
    private StatusExecucao statusAnteriorPausa;
    private PrioridadeExecucao prioridade;
    private UUID mecanicoUuid;
    private String motivoPausa;
    private String ultimaObservacao;
    private LocalDateTime entrouEm;
    private LocalDateTime diagnosticoIniciadoEm;
    private LocalDateTime diagnosticoFinalizadoEm;
    private LocalDateTime reparoIniciadoEm;
    private LocalDateTime finalizacaoSolicitadaEm;
    private LocalDateTime finalizadaEm;
    private LocalDateTime canceladaEm;
    private String motivoCancelamento;
    private Long version;

    /**
     * Cria uma execução recém-admitida em {@code AGUARDANDO_DIAGNOSTICO}.
     *
     * @param osUuid            identificador da OS
     * @param clienteUuid       identificador do cliente
     * @param veiculoUuid       identificador do veículo
     * @param descricaoProblema descrição do problema relatado
     * @param prioridade        prioridade na fila (nula aplica o padrão {@code 5})
     * @param agora             instante da admissão
     * @return nova execução
     */
    public static Execucao criar(UUID osUuid,
                                 UUID clienteUuid,
                                 UUID veiculoUuid,
                                 String descricaoProblema,
                                 PrioridadeExecucao prioridade,
                                 LocalDateTime agora) {
        validarObrigatorio(osUuid, "osUuid");
        validarObrigatorio(clienteUuid, "clienteUuid");
        validarObrigatorio(veiculoUuid, "veiculoUuid");
        if (descricaoProblema == null || descricaoProblema.isBlank()) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("descricaoProblema"));
        }
        String descricao = descricaoProblema.trim();
        if (descricao.length() > DESCRICAO_MAX) {
            throw AppException.requisicaoInvalida(
                    "O campo descricaoProblema deve ter no máximo %d caracteres".formatted(DESCRICAO_MAX));
        }

        LocalDateTime instante = agora == null ? LocalDateTime.now() : agora;

        return Execucao.builder()
                .uuid(UUID.randomUUID())
                .osUuid(osUuid)
                .clienteUuid(clienteUuid)
                .veiculoUuid(veiculoUuid)
                .descricaoProblema(descricao)
                .status(StatusExecucao.AGUARDANDO_DIAGNOSTICO)
                .fase(FaseExecucao.DIAGNOSTICO)
                .prioridade(prioridade == null ? PrioridadeExecucao.padrao() : prioridade)
                .entrouEm(instante)
                .version(0L)
                .build();
    }

    /**
     * Reconstitui uma execução já persistida.
     *
     * @param id                     chave primária
     * @param uuid                   UUID público da execução
     * @param osUuid                 identificador da OS
     * @param clienteUuid            identificador do cliente
     * @param veiculoUuid            identificador do veículo
     * @param descricaoProblema      descrição do problema
     * @param status                 status operacional
     * @param fase                   fase atual
     * @param statusAnteriorPausa    status anterior à pausa
     * @param prioridade             prioridade na fila
     * @param mecanicoUuid           mecânico atribuído
     * @param motivoPausa            motivo da pausa
     * @param ultimaObservacao       última observação
     * @param entrouEm               instante de entrada na fila
     * @param diagnosticoIniciadoEm  início do diagnóstico
     * @param diagnosticoFinalizadoEm fim do diagnóstico
     * @param reparoIniciadoEm       início do reparo
     * @param finalizacaoSolicitadaEm solicitação de finalização
     * @param finalizadaEm           confirmação da finalização
     * @param canceladaEm            cancelamento
     * @param motivoCancelamento     motivo do cancelamento
     * @param version                versão para lock otimista
     * @return execução reconstituída
     */
    public static Execucao reconstitute(Long id,
                                        UUID uuid,
                                        UUID osUuid,
                                        UUID clienteUuid,
                                        UUID veiculoUuid,
                                        String descricaoProblema,
                                        StatusExecucao status,
                                        FaseExecucao fase,
                                        StatusExecucao statusAnteriorPausa,
                                        PrioridadeExecucao prioridade,
                                        UUID mecanicoUuid,
                                        String motivoPausa,
                                        String ultimaObservacao,
                                        LocalDateTime entrouEm,
                                        LocalDateTime diagnosticoIniciadoEm,
                                        LocalDateTime diagnosticoFinalizadoEm,
                                        LocalDateTime reparoIniciadoEm,
                                        LocalDateTime finalizacaoSolicitadaEm,
                                        LocalDateTime finalizadaEm,
                                        LocalDateTime canceladaEm,
                                        String motivoCancelamento,
                                        Long version) {
        return Execucao.builder()
                .id(id)
                .uuid(uuid)
                .osUuid(osUuid)
                .clienteUuid(clienteUuid)
                .veiculoUuid(veiculoUuid)
                .descricaoProblema(descricaoProblema)
                .status(status)
                .fase(fase)
                .statusAnteriorPausa(statusAnteriorPausa)
                .prioridade(prioridade == null ? PrioridadeExecucao.padrao() : prioridade)
                .mecanicoUuid(mecanicoUuid)
                .motivoPausa(motivoPausa)
                .ultimaObservacao(ultimaObservacao)
                .entrouEm(entrouEm)
                .diagnosticoIniciadoEm(diagnosticoIniciadoEm)
                .diagnosticoFinalizadoEm(diagnosticoFinalizadoEm)
                .reparoIniciadoEm(reparoIniciadoEm)
                .finalizacaoSolicitadaEm(finalizacaoSolicitadaEm)
                .finalizadaEm(finalizadaEm)
                .canceladaEm(canceladaEm)
                .motivoCancelamento(motivoCancelamento)
                .version(version)
                .build();
    }

    /**
     * Gera o evento de admissão da execução.
     *
     * @param origem     origem da admissão (evento do OS ou comando da API)
     * @param observacao observação opcional
     * @param agora      instante do evento
     * @return evento de histórico
     */
    public ExecucaoEvento eventoAdmissao(OrigemEvento origem, String observacao, LocalDateTime agora) {
        return registrarEvento(TipoEventoExecucao.EXECUCAO_ADMITIDA, null, status,
                null, fase, origem, observacao, null, agora);
    }

    /**
     * Altera a prioridade de um item que está na fila.
     *
     * @param novaPrioridade nova prioridade validada
     * @param observacao     observação opcional
     * @param agora          instante do evento
     * @return evento gerado ou vazio quando a prioridade não mudou
     * @throws AppException {@code 422} quando a execução não está na fila
     */
    public Optional<ExecucaoEvento> alterarPrioridade(PrioridadeExecucao novaPrioridade,
                                                      String observacao,
                                                      LocalDateTime agora) {
        exigirNaFila();
        if (novaPrioridade == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("prioridade"));
        }
        if (novaPrioridade.equals(prioridade)) {
            return Optional.empty();
        }
        int anterior = prioridade.getValor();
        prioridade = novaPrioridade;
        String payload = "{\"prioridadeAnterior\":%d,\"prioridadeNova\":%d}"
                .formatted(anterior, novaPrioridade.getValor());
        return Optional.of(registrarEvento(TipoEventoExecucao.PRIORIDADE_ALTERADA, status, status,
                fase, fase, OrigemEvento.COMANDO_API, observacao, payload, agora));
    }

    /**
     * Atribui um mecânico ao item da fila.
     *
     * @param mecanico  identificador opaco do mecânico
     * @param observacao observação opcional
     * @param agora     instante do evento
     * @return evento gerado ou vazio quando o mecânico é o mesmo
     * @throws AppException {@code 422} quando a execução não está na fila
     */
    public Optional<ExecucaoEvento> atribuirMecanico(UUID mecanico, String observacao, LocalDateTime agora) {
        exigirNaFila();
        if (mecanico == null) {
            throw AppException.requisicaoInvalida(Messages.mecanicoObrigatorio());
        }
        if (mecanico.equals(mecanicoUuid)) {
            return Optional.empty();
        }
        mecanicoUuid = mecanico;
        String payload = "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
        return Optional.of(registrarEvento(TipoEventoExecucao.MECANICO_ATRIBUIDO, status, status,
                fase, fase, OrigemEvento.COMANDO_API, observacao, payload, agora));
    }

    /**
     * Aplica uma transição de status vinda de evento do OS.
     *
     * <p>Estados terminais não regridem e transições fora do mapa são ignoradas, garantindo
     * idempotência e proteção contra eventos fora de ordem.</p>
     *
     * @param novo       status desejado
     * @param origem     origem do evento
     * @param observacao observação opcional
     * @param agora      instante do evento
     * @return evento de histórico ou vazio quando não há mudança
     */
    public Optional<ExecucaoEvento> aplicarStatus(StatusExecucao novo,
                                                  OrigemEvento origem,
                                                  String observacao,
                                                  LocalDateTime agora) {
        if (novo == null) {
            return Optional.empty();
        }
        if (novo == StatusExecucao.CANCELADA) {
            return cancelar(observacao, origem, agora);
        }
        if (status == novo || status.ehTerminal()) {
            return Optional.empty();
        }
        if (!transicaoPermitida(status, novo)) {
            return Optional.empty();
        }
        return Optional.of(transicionar(novo, origem, observacao, null, agora));
    }

    /**
     * Confirma o início da execução (reparo) informado pelo OS, registrando o mecânico.
     *
     * @param mecanico   mecânico informado pelo OS (pode ser nulo)
     * @param origem     origem do evento
     * @param observacao observação opcional
     * @param agora      instante do evento
     * @return evento de histórico ou vazio quando nada mudou
     */
    public Optional<ExecucaoEvento> confirmarExecucaoIniciada(UUID mecanico,
                                                              OrigemEvento origem,
                                                              String observacao,
                                                              LocalDateTime agora) {
        if (status.ehTerminal()) {
            return Optional.empty();
        }
        if (status == StatusExecucao.PAUSADA) {
            boolean mecanicoNovo = mecanico != null && !mecanico.equals(mecanicoUuid);
            boolean pausaDeDiagnostico = statusAnteriorPausa != StatusExecucao.EM_REPARO;
            if (!mecanicoNovo && !pausaDeDiagnostico) {
                return Optional.empty();
            }
            if (mecanico != null) {
                mecanicoUuid = mecanico;
            }
            statusAnteriorPausa = StatusExecucao.EM_REPARO;
            String payload = mecanico == null
                    ? null
                    : "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
            return Optional.of(registrarEvento(TipoEventoExecucao.ESTADO_RECONCILIADO, status, status,
                    fase, fase, origem, observacao, payload, agora));
        }

        boolean mecanicoNovo = mecanico != null && !mecanico.equals(mecanicoUuid);
        boolean transicao = status != StatusExecucao.EM_REPARO
                && transicaoPermitida(status, StatusExecucao.EM_REPARO);

        if (!transicao && !mecanicoNovo) {
            return Optional.empty();
        }

        if (mecanico != null) {
            mecanicoUuid = mecanico;
        }

        String payload = mecanico == null
                ? null
                : "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);

        if (transicao) {
            return Optional.of(transicionar(StatusExecucao.EM_REPARO, origem, observacao, payload, agora));
        }
        return Optional.of(registrarEvento(TipoEventoExecucao.MECANICO_ATRIBUIDO, status, status,
                fase, fase, origem, observacao, payload, agora));
    }

    /**
     * Valida se o diagnóstico pode ser iniciado no estado atual.
     *
     * @throws AppException {@code 422} quando o status não permite início de diagnóstico
     */
    public void validarInicioDiagnostico() {
        if (status != StatusExecucao.AGUARDANDO_DIAGNOSTICO && status != StatusExecucao.EM_DIAGNOSTICO) {
            throw AppException.transicaoInvalida(Messages.diagnosticoNaoIniciavel(status));
        }
    }

    /**
     * Inicia o diagnóstico ({@code AGUARDANDO_DIAGNOSTICO → EM_DIAGNOSTICO}).
     *
     * <p>Quando já está em {@code EM_DIAGNOSTICO}, a operação é idempotente: apenas atualiza o
     * mecânico quando informado e diferente do atual.</p>
     *
     * @param mecanico   mecânico responsável (opcional)
     * @param observacao observação opcional
     * @param agora      instante da operação
     * @return evento de histórico ou vazio quando nada mudou
     */
    public Optional<ExecucaoEvento> iniciarDiagnostico(UUID mecanico, String observacao, LocalDateTime agora) {
        validarInicioDiagnostico();

        if (status == StatusExecucao.EM_DIAGNOSTICO) {
            if (mecanico == null || mecanico.equals(mecanicoUuid)) {
                return Optional.empty();
            }
            mecanicoUuid = mecanico;
            String payload = "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
            return Optional.of(registrarEvento(TipoEventoExecucao.MECANICO_ATRIBUIDO, status, status,
                    fase, fase, OrigemEvento.COMANDO_API, observacao, payload, agora));
        }

        if (mecanico != null) {
            mecanicoUuid = mecanico;
        }
        String payload = mecanico == null
                ? null
                : "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
        return Optional.of(transicionar(StatusExecucao.EM_DIAGNOSTICO, OrigemEvento.COMANDO_API,
                observacao, payload, agora));
    }

    /**
     * Valida se o diagnóstico pode ser finalizado no estado atual.
     *
     * @throws AppException {@code 422} quando o status não é {@code EM_DIAGNOSTICO}
     */
    public void validarFinalizacaoDiagnostico() {
        if (status != StatusExecucao.EM_DIAGNOSTICO) {
            throw AppException.transicaoInvalida(Messages.diagnosticoNaoFinalizavel(status));
        }
    }

    /**
     * Finaliza o diagnóstico ({@code EM_DIAGNOSTICO → AGUARDANDO_APROVACAO}) e registra a
     * descrição e os itens sugeridos no histórico local.
     *
     * @param descricao  descrição do diagnóstico
     * @param itens      peças e serviços sugeridos (pode ser nulo)
     * @param observacao observação opcional
     * @param agora      instante da operação
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> finalizarDiagnostico(String descricao,
                                                         List<ItemDiagnostico> itens,
                                                         String observacao,
                                                         LocalDateTime agora) {
        validarFinalizacaoDiagnostico();
        if (descricao == null || descricao.isBlank()) {
            throw AppException.requisicaoInvalida(Messages.diagnosticoSemDescricao());
        }
        String descricaoNormalizada = truncar(descricao.trim(), DESCRICAO_MAX);
        List<ItemDiagnostico> itensNormalizados = itens == null ? List.of() : List.copyOf(itens);
        String payload = payloadDiagnostico(descricaoNormalizada, itensNormalizados);
        return Optional.of(transicionar(StatusExecucao.AGUARDANDO_APROVACAO, OrigemEvento.COMANDO_API,
                observacao, payload, agora));
    }

    /**
     * Aplica a aprovação simulada do orçamento ({@code AGUARDANDO_APROVACAO → AGUARDANDO_REPARO}).
     *
     * @param observacao observação opcional
     * @param agora      instante da operação
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> simularAprovacao(String observacao, LocalDateTime agora) {
        if (status != StatusExecucao.AGUARDANDO_APROVACAO) {
            throw AppException.transicaoInvalida(Messages.aprovacaoNaoSimulavel(status));
        }
        return Optional.of(transicionar(StatusExecucao.AGUARDANDO_REPARO,
                OrigemEvento.RECONCILIACAO, observacao, null, agora));
    }

    /**
     * Valida se o reparo pode ser iniciado no estado atual.
     *
     * @throws AppException {@code 422} quando o status não permite início de reparo
     */
    public void validarInicioReparo() {
        if (status != StatusExecucao.AGUARDANDO_REPARO && status != StatusExecucao.EM_REPARO) {
            throw AppException.transicaoInvalida(Messages.reparoNaoIniciavel(status));
        }
    }

    /**
     * Inicia o reparo ({@code AGUARDANDO_REPARO → EM_REPARO}).
     *
     * <p>Quando já está em {@code EM_REPARO}, a operação é idempotente: apenas troca o mecânico
     * quando informado e diferente do atual.</p>
     *
     * @param mecanico   mecânico responsável (obrigatório)
     * @param observacao observação opcional
     * @param agora      instante da operação
     * @return evento de histórico ou vazio quando nada mudou
     */
    public Optional<ExecucaoEvento> iniciarReparo(UUID mecanico, String observacao, LocalDateTime agora) {
        validarInicioReparo();
        if (mecanico == null) {
            throw AppException.requisicaoInvalida(Messages.mecanicoObrigatorio());
        }

        if (status == StatusExecucao.EM_REPARO) {
            if (mecanico.equals(mecanicoUuid)) {
                return Optional.empty();
            }
            mecanicoUuid = mecanico;
            String payload = "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
            return Optional.of(registrarEvento(TipoEventoExecucao.MECANICO_ATRIBUIDO, status, status,
                    fase, fase, OrigemEvento.COMANDO_API, observacao, payload, agora));
        }

        mecanicoUuid = mecanico;
        String payload = "{\"mecanicoUuid\":\"%s\"}".formatted(mecanico);
        return Optional.of(transicionar(StatusExecucao.EM_REPARO, OrigemEvento.COMANDO_API,
                observacao, payload, agora));
    }

    /**
     * Pausa localmente a execução ({@code EM_DIAGNOSTICO}/{@code EM_REPARO → PAUSADA}).
     *
     * @param motivo motivo da pausa (obrigatório)
     * @param agora  instante da operação
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> pausar(String motivo, LocalDateTime agora) {
        if (status != StatusExecucao.EM_DIAGNOSTICO && status != StatusExecucao.EM_REPARO) {
            throw AppException.transicaoInvalida(Messages.pausaNaoPermitida(status));
        }
        if (motivo == null || motivo.isBlank()) {
            throw AppException.requisicaoInvalida(Messages.motivoPausaObrigatorio());
        }
        String payload = "{\"motivo\":\"%s\",\"statusAnterior\":\"%s\"}"
                .formatted(escapar(motivo), status);
        return Optional.of(transicionar(StatusExecucao.PAUSADA, OrigemEvento.COMANDO_API,
                motivo, payload, agora));
    }

    /**
     * Retoma a execução pausada para o status anterior à pausa.
     *
     * @param observacao observação opcional
     * @param agora      instante da operação
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> retomar(String observacao, LocalDateTime agora) {
        if (status != StatusExecucao.PAUSADA) {
            throw AppException.transicaoInvalida(Messages.retomadaNaoPermitida(status));
        }
        if (statusAnteriorPausa == null) {
            throw AppException.transicaoInvalida(Messages.retomadaNaoPermitida(status));
        }
        return Optional.of(transicionar(statusAnteriorPausa, OrigemEvento.COMANDO_API,
                observacao, null, agora));
    }

    /**
     * Solicita a finalização do reparo ({@code EM_REPARO → FINALIZACAO_SOLICITADA}).
     *
     * @param observacao observação final opcional
     * @param agora      instante da solicitação
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> solicitarFinalizacao(String observacao, LocalDateTime agora) {
        if (status != StatusExecucao.EM_REPARO) {
            throw AppException.transicaoInvalida(Messages.finalizacaoNaoPermitida(status));
        }
        return Optional.of(transicionar(StatusExecucao.FINALIZACAO_SOLICITADA,
                OrigemEvento.COMANDO_API, observacao, null, agora));
    }

    /**
     * Marca a finalização como falha após o timeout sem confirmação do OS.
     *
     * @param motivo motivo da falha
     * @param agora  instante da falha
     * @return evento de histórico ou vazio quando o estado já mudou
     */
    public Optional<ExecucaoEvento> marcarFalhaFinalizacao(String motivo, LocalDateTime agora) {
        if (status != StatusExecucao.FINALIZACAO_SOLICITADA) {
            return Optional.empty();
        }
        String observacao = motivo == null || motivo.isBlank()
                ? Messages.finalizacaoNaoConfirmada()
                : motivo;
        return Optional.of(transicionar(StatusExecucao.FALHA_FINALIZACAO,
                OrigemEvento.SISTEMA, observacao, null, agora));
    }

    /**
     * Reprocessa uma finalização que falhou ({@code FALHA_FINALIZACAO → FINALIZACAO_SOLICITADA}).
     *
     * @param observacao observação opcional
     * @param agora      instante do reprocessamento
     * @return evento de histórico
     */
    public Optional<ExecucaoEvento> reprocessarFinalizacao(String observacao, LocalDateTime agora) {
        if (status != StatusExecucao.FALHA_FINALIZACAO) {
            throw AppException.transicaoInvalida(Messages.reprocessamentoNaoPermitido(status));
        }
        return Optional.of(transicionar(StatusExecucao.FINALIZACAO_SOLICITADA,
                OrigemEvento.COMANDO_API, observacao, null, agora));
    }

    /**
     * Confirma a finalização da execução após o evento do OS.
     *
     * @param origem     origem do evento
     * @param observacao observação opcional
     * @param agora      instante do evento
     * @return evento de histórico ou vazio quando a transição não se aplica
     */
    public Optional<ExecucaoEvento> finalizar(OrigemEvento origem, String observacao, LocalDateTime agora) {
        if (status == StatusExecucao.FINALIZADA || status.ehTerminal()) {
            return Optional.empty();
        }
        if (!transicaoPermitida(status, StatusExecucao.FINALIZADA)) {
            return Optional.empty();
        }
        return Optional.of(transicionar(StatusExecucao.FINALIZADA, origem, observacao, null, agora));
    }

    /**
     * Cancela a execução.
     *
     * <p>Já cancelada ou finalizada não gera novo evento: estados terminais nunca regridem.</p>
     *
     * @param motivo     motivo do cancelamento
     * @param origem     origem do evento
     * @param agora      instante do evento
     * @return evento de histórico ou vazio quando não aplicável
     */
    public Optional<ExecucaoEvento> cancelar(String motivo, OrigemEvento origem, LocalDateTime agora) {
        if (status.ehTerminal()) {
            return Optional.empty();
        }
        StatusExecucao anterior = status;
        StatusExecucao statusNovo = StatusExecucao.CANCELADA;
        FaseExecucao faseAnterior = fase;
        status = statusNovo;
        canceladaEm = agora == null ? LocalDateTime.now() : agora;
        motivoCancelamento = truncar(motivo, MOTIVO_MAX);
        if (motivo != null && !motivo.isBlank()) {
            ultimaObservacao = truncar(motivo, OBSERVACAO_MAX);
        }
        String payload = motivo == null ? null : "{\"motivo\":\"%s\"}".formatted(escapar(motivo));
        return Optional.of(registrarEvento(TipoEventoExecucao.EXECUCAO_CANCELADA, anterior, statusNovo,
                faseAnterior, fase, origem, motivo, payload, agora));
    }

    /**
     * Indica se a execução está aguardando ação na fila.
     *
     * @return {@code true} quando o status é de fila
     */
    public boolean estaNaFila() {
        return status != null && status.estaNaFila();
    }

    /**
     * Último instante de atualização relevante da execução.
     *
     * @return maior timestamp conhecido, começando por {@code entrouEm}
     */
    public LocalDateTime atualizadoEm() {
        LocalDateTime ultimo = entrouEm;
        for (LocalDateTime instante : new LocalDateTime[]{
                diagnosticoIniciadoEm, diagnosticoFinalizadoEm, reparoIniciadoEm,
                finalizacaoSolicitadaEm, finalizadaEm, canceladaEm}) {
            if (instante != null && (ultimo == null || instante.isAfter(ultimo))) {
                ultimo = instante;
            }
        }
        return ultimo;
    }

    /**
     * Verifica se a admissão recebida é compatível com os dados já persistidos.
     *
     * @param cliente          cliente informado
     * @param veiculo          veículo informado
     * @param descricao        descrição informada
     * @return {@code true} quando não há divergência
     */
    public boolean admissaoCompativel(UUID cliente, UUID veiculo, String descricao) {
        return Objects.equals(clienteUuid, cliente)
                && Objects.equals(veiculoUuid, veiculo)
                && Objects.equals(descricaoProblema, descricao == null ? null : descricao.trim());
    }

    private ExecucaoEvento transicionar(StatusExecucao novo,
                                        OrigemEvento origem,
                                        String observacao,
                                        String payload,
                                        LocalDateTime agora) {
        StatusExecucao anterior = status;
        FaseExecucao faseAnterior = fase;
        LocalDateTime instante = agora == null ? LocalDateTime.now() : agora;

        if (novo == StatusExecucao.PAUSADA) {
            statusAnteriorPausa = anterior;
            motivoPausa = truncar(observacao, MOTIVO_MAX);
        }
        if (anterior == StatusExecucao.PAUSADA) {
            statusAnteriorPausa = null;
            motivoPausa = null;
        }

        status = novo;
        FaseExecucao fasePadrao = novo.fasePadrao();
        fase = fasePadrao == null ? faseAnterior : fasePadrao;

        switch (novo) {
            case EM_DIAGNOSTICO -> diagnosticoIniciadoEm = instante;
            case AGUARDANDO_APROVACAO -> diagnosticoFinalizadoEm = instante;
            case EM_REPARO -> reparoIniciadoEm = instante;
            case FINALIZACAO_SOLICITADA -> finalizacaoSolicitadaEm = instante;
            case FINALIZADA -> finalizadaEm = instante;
            case CANCELADA -> canceladaEm = instante;
            default -> {
                // demais estados não possuem timestamp próprio
            }
        }
        if (observacao != null && !observacao.isBlank()) {
            ultimaObservacao = truncar(observacao, OBSERVACAO_MAX);
        }

        return registrarEvento(tipoEventoDe(novo, anterior), anterior, novo,
                faseAnterior, fase, origem, observacao, payload, instante);
    }

    private ExecucaoEvento registrarEvento(TipoEventoExecucao tipo,
                                           StatusExecucao anterior,
                                           StatusExecucao novo,
                                           FaseExecucao faseAnterior,
                                           FaseExecucao faseNova,
                                           OrigemEvento origem,
                                           String observacao,
                                           String payload,
                                           LocalDateTime agora) {
        return ExecucaoEvento.registrar(uuid, osUuid, tipo, anterior, novo, faseAnterior, faseNova,
                origem, observacao, payload, agora == null ? LocalDateTime.now() : agora);
    }

    private void exigirNaFila() {
        if (!estaNaFila()) {
            throw AppException.transicaoInvalida(Messages.somenteItensDaFila(status));
        }
    }

    private static TipoEventoExecucao tipoEventoDe(StatusExecucao novo, StatusExecucao anterior) {
        return switch (novo) {
            case EM_DIAGNOSTICO -> anterior == StatusExecucao.PAUSADA
                    ? TipoEventoExecucao.EXECUCAO_RETOMADA
                    : TipoEventoExecucao.DIAGNOSTICO_INICIADO;
            case AGUARDANDO_APROVACAO -> TipoEventoExecucao.DIAGNOSTICO_FINALIZADO;
            case EM_REPARO -> anterior == StatusExecucao.PAUSADA
                    ? TipoEventoExecucao.EXECUCAO_RETOMADA
                    : TipoEventoExecucao.REPARO_INICIADO;
            case PAUSADA -> TipoEventoExecucao.EXECUCAO_PAUSADA;
            case FINALIZACAO_SOLICITADA -> TipoEventoExecucao.FINALIZACAO_SOLICITADA;
            case FINALIZADA -> TipoEventoExecucao.FINALIZACAO_CONFIRMADA;
            case FALHA_FINALIZACAO -> TipoEventoExecucao.FINALIZACAO_FALHOU;
            case CANCELADA -> TipoEventoExecucao.EXECUCAO_CANCELADA;
            default -> TipoEventoExecucao.ESTADO_RECONCILIADO;
        };
    }

    private static boolean transicaoPermitida(StatusExecucao atual, StatusExecucao novo) {
        return TRANSICOES_PERMITIDAS.getOrDefault(atual, Set.of()).contains(novo);
    }

    private static Map<StatusExecucao, Set<StatusExecucao>> criarMapaDeTransicoes() {
        Map<StatusExecucao, Set<StatusExecucao>> mapa = new EnumMap<>(StatusExecucao.class);
        mapa.put(StatusExecucao.AGUARDANDO_DIAGNOSTICO,
                EnumSet.of(StatusExecucao.EM_DIAGNOSTICO, StatusExecucao.PAUSADA));
        mapa.put(StatusExecucao.EM_DIAGNOSTICO,
                EnumSet.of(StatusExecucao.PAUSADA, StatusExecucao.AGUARDANDO_APROVACAO));
        mapa.put(StatusExecucao.PAUSADA,
                EnumSet.of(StatusExecucao.EM_DIAGNOSTICO, StatusExecucao.EM_REPARO));
        mapa.put(StatusExecucao.AGUARDANDO_APROVACAO,
                EnumSet.of(StatusExecucao.AGUARDANDO_REPARO));
        mapa.put(StatusExecucao.AGUARDANDO_REPARO,
                EnumSet.of(StatusExecucao.EM_REPARO, StatusExecucao.PAUSADA));
        mapa.put(StatusExecucao.EM_REPARO,
                EnumSet.of(StatusExecucao.PAUSADA, StatusExecucao.FINALIZACAO_SOLICITADA));
        mapa.put(StatusExecucao.FINALIZACAO_SOLICITADA,
                EnumSet.of(StatusExecucao.FINALIZADA, StatusExecucao.FALHA_FINALIZACAO));
        mapa.put(StatusExecucao.FALHA_FINALIZACAO,
                EnumSet.of(StatusExecucao.FINALIZACAO_SOLICITADA, StatusExecucao.FINALIZADA));
        return mapa;
    }

    private static void validarObrigatorio(Object valor, String campo) {
        if (valor == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio(campo));
        }
    }

    private static String truncar(String valor, int tamanho) {
        if (valor == null) {
            return null;
        }
        return valor.length() <= tamanho ? valor : valor.substring(0, tamanho);
    }

    private static String escapar(String valor) {
        return valor.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String payloadDiagnostico(String descricao, List<ItemDiagnostico> itens) {
        StringBuilder itensJson = new StringBuilder("[");
        for (int i = 0; i < itens.size(); i++) {
            ItemDiagnostico item = itens.get(i);
            if (i > 0) {
                itensJson.append(',');
            }
            itensJson.append("{\"referenciaUuid\":\"").append(item.referenciaUuid())
                    .append("\",\"tipo\":\"").append(item.tipo())
                    .append("\",\"quantidade\":").append(item.quantidade()).append('}');
        }
        itensJson.append(']');
        return "{\"descricao\":\"%s\",\"itens\":%s}".formatted(escapar(descricao), itensJson);
    }
}
