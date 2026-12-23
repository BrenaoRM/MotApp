package com.example.financacelular.telas.extrato

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaChave
import com.example.financacelular.dominio.regras.cobrancaDoMes
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.estaComFaturaPaga
import com.example.financacelular.dominio.regras.estaPendente
import com.example.financacelular.dominio.regras.estaRealizada
import java.time.LocalDate
import java.time.YearMonth

/** O que o Extrato mostra, tirado de uma vez só do banco: um lançamento nunca aparece nas duas listas, nem some das duas. */
data class LancamentosDoExtrato(
    /** Débito e dinheiro com data até hoje, e compra no cartão com a fatura paga. */
    val realizados: List<Transacao>,
    /** O que ainda vai acontecer, do mais próximo ao mais distante, com as recorrentes previstas do mês. */
    val pendentes: List<Transacao>
)

internal fun lancamentosDoExtrato(
    transacoes: List<Transacao>,
    recorrentes: List<DespesaRecorrente>,
    cartoes: List<CartaoEntity>,
    hoje: LocalDate
): LancamentosDoExtrato {
    val faturasPagas = conjuntoFaturasPagas(transacoes)
    val previstas = recorrentesPrevistas(recorrentes, transacoes, cartoes, faturasPagas, hoje)
    return LancamentosDoExtrato(
        realizados = transacoes.filter { it.estaRealizada(faturasPagas, hoje) },
        pendentes = (transacoes.filter { it.estaPendente(faturasPagas, hoje) } + previstas).sortedBy { it.data }
    )
}

/**
 * Cobranças deste mês das assinaturas e ganhos fixos que ainda não foram lançadas. O lançamento é o mesmo que o gerador
 * gravaria ([cobrancaDoMes]), com "(Previsto)" no nome e id -1: não abre nem é gravado.
 */
internal fun recorrentesPrevistas(
    recorrentes: List<DespesaRecorrente>,
    transacoes: List<Transacao>,
    cartoes: List<CartaoEntity>,
    faturasPagas: Set<FaturaChave>,
    hoje: LocalDate
): List<Transacao> {
    val mes = YearMonth.from(hoje)
    // Pela data da cobrança, não pelo anoMes (no cartão o anoMes é o mês da fatura)
    val doMes = transacoes.filter { YearMonth.from(it.data) == mes }
    return recorrentes.mapNotNull { recorrente ->
        // Assinatura que só começa num mês futuro não tem cobrança prevista neste mês
        if (YearMonth.from(recorrente.dataCriacao).isAfter(mes)) return@mapNotNull null
        if (doMes.any { it.ehCobrancaDe(recorrente) }) return@mapNotNull null

        // Receita e despesa no débito não têm cartão nem fatura. No cartão, a mesma ordem do gerador
        // (gerarRecorrentesPendentes): o da assinatura, o da última cobrança e por fim o primeiro.
        val semCartao = recorrente.semCartao
        val cartaoId = if (semCartao) null else {
            recorrente.cartaoId
                ?: transacoes.filter { it.recorrenteId == recorrente.id }.maxByOrNull { it.data }?.cartaoId
                ?: cartoes.firstOrNull()?.id
                ?: return@mapNotNull null // sem nenhum cartão cadastrado não há fatura para prever
        }
        val prevista = cobrancaDoMes(
            recorrente = recorrente,
            mes = mes,
            formaPagamento = if (semCartao) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
            cartaoId = cartaoId,
            diaFechamento = cartoes.find { it.id == cartaoId }?.diaFechamento
        )
        if (prevista.estaComFaturaPaga(faturasPagas)) return@mapNotNull null
        prevista.copy(id = -1, descricao = "${recorrente.nome} (Previsto)", recorrenteId = null)
    }
}

/** A descrição só vale para cobranças antigas, sem vínculo: assinaturas de mesmo nome não se confundem. */
private fun Transacao.ehCobrancaDe(recorrente: DespesaRecorrente): Boolean =
    recorrenteId == recorrente.id || (recorrenteId == null &&
        (descricao == "${recorrente.nome} (Assinatura)" || descricao == "${recorrente.nome} (Recorrente)"))
