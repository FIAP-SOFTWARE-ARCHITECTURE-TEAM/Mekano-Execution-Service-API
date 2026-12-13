package com.fiap.mekano.execution.domain.port.in;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarReparoCommand;
import com.fiap.mekano.execution.domain.port.in.command.PausarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.ReprocessarFinalizacaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.RetomarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.SimularAprovacaoCommand;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoFinalizacao;

import java.util.UUID;

/**
 * Casos de uso de execução: admissão, prioridade, mecânico e consultas.
 */
public interface ExecucaoUseCase {

    /**
     * Admite uma OS na fila. Idempotente por {@code osUuid}: quando já existe com os mesmos
     * dados retorna a execução existente; com dados divergentes retorna {@code 409}.
     *
     * @param comando dados da admissão
     * @return execução admitida/normalizada e indicador de criação
     */
    ResultadoAdmissao admitir(AdmitirExecucaoCommand comando);

    /**
     * Altera a prioridade de um item que está na fila.
     *
     * @param comando dados da alteração
     * @return execução atualizada
     */
    Execucao alterarPrioridade(AlterarPrioridadeCommand comando);

    /**
     * Atribui um mecânico a um item que está na fila.
     *
     * @param comando dados da atribuição
     * @return execução atualizada
     */
    Execucao atribuirMecanico(AtribuirMecanicoCommand comando);

    /**
     * Inicia o diagnóstico da OS, solicitando a transição ao OS Service.
     *
     * @param comando dados do início do diagnóstico
     * @return execução atualizada
     */
    Execucao iniciarDiagnostico(IniciarDiagnosticoCommand comando);

    /**
     * Finaliza o diagnóstico da OS, solicitando a transição ao OS Service e registrando
     * descrição e itens no histórico local.
     *
     * @param comando dados da finalização
     * @return execução atualizada
     */
    Execucao finalizarDiagnostico(FinalizarDiagnosticoCommand comando);

    /**
     * Simula a aprovação do orçamento (dev/test), avançando para {@code AGUARDANDO_REPARO}.
     *
     * @param comando dados da simulação
     * @return execução atualizada
     */
    Execucao simularAprovacao(SimularAprovacaoCommand comando);

    /**
     * Inicia o reparo da OS, solicitando a transição ao OS Service e registrando o mecânico.
     *
     * @param comando dados do início do reparo
     * @return execução atualizada
     */
    Execucao iniciarReparo(IniciarReparoCommand comando);

    /**
     * Pausa localmente a execução, sem alterar o {@code StatusOS}.
     *
     * @param comando dados da pausa
     * @return execução atualizada
     */
    Execucao pausar(PausarExecucaoCommand comando);

    /**
     * Retoma localmente a execução para o status anterior à pausa.
     *
     * @param comando dados da retomada
     * @return execução atualizada
     */
    Execucao retomar(RetomarExecucaoCommand comando);

    /**
     * Solicita a finalização do reparo, gravando {@code ExecucaoFinalizada} no outbox na mesma
     * transação e mudando para {@code FINALIZACAO_SOLICITADA}.
     *
     * @param comando dados da finalização
     * @return execução atualizada e identidade do evento
     */
    ResultadoFinalizacao finalizar(FinalizarExecucaoCommand comando);

    /**
     * Reprocessa uma finalização em {@code FALHA_FINALIZACAO}, recolocando o evento no outbox.
     *
     * @param comando dados do reprocessamento
     * @return execução atualizada e identidade do evento
     */
    ResultadoFinalizacao reprocessarFinalizacao(ReprocessarFinalizacaoCommand comando);

    /**
     * Consulta a execução de uma OS.
     *
     * @param osUuid identificador da OS
     * @return execução encontrada
     */
    Execucao consultar(UUID osUuid);

    /**
     * Lista execuções com filtros e paginação.
     *
     * @param filtro filtros aplicados
     * @return página de execuções
     */
    Pagina<Execucao> listar(FiltroExecucao filtro);

    /**
     * Lista o histórico de uma execução, do mais recente para o mais antigo.
     *
     * @param osUuid identificador da OS
     * @param page   página (0-based)
     * @param size   tamanho da página
     * @return página de eventos
     */
    Pagina<ExecucaoEvento> historico(UUID osUuid, int page, int size);
}
