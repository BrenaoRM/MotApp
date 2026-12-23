package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.ContagemPorCategoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.cobrancaDoMes
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.recorrentesNoCartaoComAnoMesErrado
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

private const val MESES_A_FRENTE = 12L

/** Assinaturas e ganhos fixos, e as cobranças que eles geram até 12 meses à frente. */
class RecorrentesRepository(private val banco: AppDatabase) {
    private val transacaoDao = banco.transacaoDao()
    private val despesaRecorrenteDao = banco.despesaRecorrenteDao()
    private val cartaoDao = banco.cartaoDao()

    fun listarRecorrentes(): Flow<List<DespesaRecorrente>> = despesaRecorrenteDao.listarTodas()

    fun contarRecorrentesPorCategoria(): Flow<List<ContagemPorCategoria>> = despesaRecorrenteDao.contarPorCategoria()

    /** Grava as cobranças que faltam entre os meses [de] e [ate] (inclusive). */
    private suspend fun gerarMeses(
        recorrente: DespesaRecorrente,
        formaPagamento: FormaPagamento,
        cartaoId: Long?,
        de: YearMonth,
        ate: YearMonth
    ) {
        val diaFechamento = cartaoId?.let { cartaoDao.obterPorIdSync(it)?.diaFechamento }
        val novas = generateSequence(de) { it.plusMonths(1) }.takeWhile { !it.isAfter(ate) }.toList()
            .filter { transacaoDao.contarDaRecorrenteComDataNoMes(recorrente.id, it.format(FORMATO_ANO_MES)) == 0 }
            .map { cobrancaDoMes(recorrente, it, formaPagamento, cartaoId, diaFechamento) }
        if (novas.isNotEmpty()) transacaoDao.inserirTransacoes(novas)
    }

    suspend fun salvarAssinaturaCartao(
        nome: String,
        valor: Double,
        categoriaId: Long,
        diaDoMes: Int,
        cartaoId: Long?,
        tipo: TipoTransacao,
        dataInicio: LocalDate = LocalDate.now(),
        formaPagamento: FormaPagamento = FormaPagamento.CARTAO_CREDITO
    ) {
        // Receita e despesa no débito entram direto no saldo; só a despesa no crédito vai para uma fatura
        val semCartao = tipo == TipoTransacao.RECEITA || formaPagamento == FormaPagamento.DEBITO
        require(semCartao || cartaoId != null) { "Assinatura no cartão exige um cartão selecionado" }
        val formaPag = if (semCartao) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO
        val cId = if (semCartao) null else cartaoId

        banco.withTransaction {
            val recorrente = DespesaRecorrente(
                nome = nome,
                valorCentavos = reaisEmCentavos(valor),
                categoriaId = categoriaId,
                diaDoMes = diaDoMes,
                tipo = tipo,
                dataCriacao = dataInicio,
                cartaoId = cId,
                formaPagamento = formaPag
            )
            val idGerado = despesaRecorrenteDao.inserir(recorrente)

            val inicio = YearMonth.from(dataInicio)
            val referencia = maxOf(inicio, YearMonth.now())
            gerarMeses(
                recorrente = recorrente.copy(id = idGerado),
                formaPagamento = formaPag,
                cartaoId = cId,
                de = inicio,
                ate = referencia.plusMonths(MESES_A_FRENTE)
            )
        }
    }

    suspend fun gerarRecorrentesPendentes() {
        banco.withTransaction {
            val agora = YearMonth.now()
            val limite = agora.plusMonths(MESES_A_FRENTE)
            val cartoes = cartaoDao.listarTodosSync()
            val primeiroCartaoId = cartoes.firstOrNull()?.id
            repararAnoMesDasRecorrentesNoCartao(cartoes)

            for (recorrente in despesaRecorrenteDao.listarTodasSync()) {
                val ultima = transacaoDao.ultimaDaRecorrente(recorrente.id)
                // Mês da data da cobrança (no cartão o anoMes é o da fatura, que pode ser o seguinte)
                val mesDaUltima = ultima?.let { YearMonth.from(it.data) }

                // Sem nenhuma cobrança (todas excluídas à mão): recomeça no mês atual, ou no de início se for futuro
                val inicio = maxOf(agora, mesDaUltima?.plusMonths(1) ?: YearMonth.from(recorrente.dataCriacao))
                if (inicio.isAfter(limite)) continue

                val semCartao = recorrente.semCartao
                // Cartão da própria assinatura; se não houver, o da última cobrança; por fim o primeiro cartão.
                // Sem nenhum cartão, não gera cobrança (ficaria órfã, fora de qualquer fatura).
                val cartaoDaAssinatura = if (semCartao) null
                else (recorrente.cartaoId ?: ultima?.cartaoId ?: primeiroCartaoId ?: continue)
                gerarMeses(
                    recorrente = recorrente,
                    formaPagamento = if (semCartao) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
                    cartaoId = cartaoDaAssinatura,
                    de = inicio,
                    ate = limite
                )
            }
        }
    }

    /**
     * Acerta o anoMes das cobranças futuras de assinatura no cartão para a fatura pelo fechamento atual
     * (as antigas eram gravadas no mês da data). Idempotente; não toca em lançamento passado nem em
     * fatura paga. Também corrige quando o usuário muda o dia de fechamento do cartão.
     */
    private suspend fun repararAnoMesDasRecorrentesNoCartao(cartoes: List<CartaoEntity>) {
        val hoje = LocalDate.now()
        val corrigidas = recorrentesNoCartaoComAnoMesErrado(
            transacoes = transacaoDao.cobrancasDeRecorrenteNoCartaoDesde(hoje),
            diaFechamentoPorCartao = cartoes.associate { it.id to it.diaFechamento },
            pagas = conjuntoFaturasPagas(transacaoDao.todosPagamentosDeFatura()),
            hoje = hoje
        )
        for (t in corrigidas) transacaoDao.atualizarTransacao(t)
    }

    suspend fun excluirRecorrente(despesa: DespesaRecorrente) {
        banco.withTransaction {
            val descricoes = listOf("${despesa.nome} (Assinatura)", "${despesa.nome} (Recorrente)")
            transacaoDao.excluirFuturasDaRecorrente(despesa.id, descricoes, LocalDate.now())
            despesaRecorrenteDao.excluir(despesa)
        }
    }
}
