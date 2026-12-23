package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.AlertaDispensado
import com.example.financacelular.dominio.modelo.ContagemPorCategoria
import com.example.financacelular.dominio.modelo.GastoCategoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.agruparComprasParceladas
import com.example.financacelular.dominio.regras.idDaCategoriaFatura
import com.example.financacelular.dominio.regras.montarCompraParcelada
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** Lançamentos (ganhos, gastos e parcelas). */
class LancamentosRepository(private val banco: AppDatabase) {
    private val transacaoDao = banco.transacaoDao()
    private val categoriaDao = banco.categoriaDao()
    private val alertaDispensadoDao = banco.alertaDispensadoDao()

    fun listarTransacoes(): Flow<List<Transacao>> =
        transacaoDao.listarTransacoes()

    suspend fun listarTransacoesDoDia(data: LocalDate): List<Transacao> =
        transacaoDao.listarTransacoesDoDia(data)

    suspend fun salvarTransacao(transacao: Transacao) {
        transacaoDao.inserirTransacao(transacao)
    }

    suspend fun atualizarTransacao(transacao: Transacao) {
        transacaoDao.atualizarTransacao(transacao)
    }

    suspend fun excluirTransacao(transacao: Transacao) {
        transacaoDao.excluirTransacao(transacao)
    }

    /**
     * Exclui as parcelas ainda não pagas da compra [chave] (a de [agruparComprasParceladas]). Procura no que está gravado
     * agora: se uma fatura foi paga depois que a tela carregou, a parcela dela fica.
     */
    suspend fun excluirParcelasPendentes(chave: String) {
        banco.withTransaction {
            agruparComprasParceladas(transacaoDao.listarTransacoesSync())
                .find { it.chave == chave }
                ?.transacoesPendentes
                ?.forEach { transacaoDao.excluirTransacao(it) }
        }
    }

    /** Grava todas as parcelas de uma compra no cartão, agrupadas, a partir da fatura [primeiraFatura]. */
    suspend fun salvarCompraParcelada(
        descricaoBase: String,
        valorTotal: Double,
        numeroParcelas: Int,
        categoriaId: Long,
        cartaoId: Long?,
        diaVencimento: Int,
        diaFechamento: Int,
        primeiraFatura: YearMonth,
        dataCompra: LocalDate
    ) {
        transacaoDao.inserirTransacoes(
            montarCompraParcelada(
                descricaoBase = descricaoBase,
                valorTotal = valorTotal,
                numeroParcelas = numeroParcelas,
                categoriaId = categoriaId,
                cartaoId = cartaoId,
                diaVencimento = diaVencimento,
                diaFechamento = diaFechamento,
                primeiraFatura = primeiraFatura,
                dataCompra = dataCompra,
                grupoId = UUID.randomUUID().toString()
            )
        )
    }

    fun gastoPorCategoriaNoMes(anoMes: String): Flow<List<GastoCategoria>> = transacaoDao.gastoPorCategoriaNoMes(anoMes)

    fun contarTransacoesPorCategoria(): Flow<List<ContagemPorCategoria>> = transacaoDao.contarPorCategoria()

    /**
     * Exemplos (descrição bruta, categoriaId) para a IA de categorias, do mais antigo ao mais novo. Ficam de fora:
     * descrição vazia ou igual ao nome da categoria (o `salvar` grava o nome quando a pessoa não digita nada),
     * pagamento de fatura, categoria "Fatura" e as cópias de parcelamento/assinatura (uma por grupo, a mais nova).
     */
    suspend fun exemplosParaIa(tipo: TipoTransacao): List<Pair<String, Long>> {
        val categorias = categoriaDao.listarTodasSync()
        val nomes = categorias.associate { it.id to chaveDoEstabelecimento(it.nome) }
        val fatura = idDaCategoriaFatura(categorias)
        return transacaoDao.comDescricaoParaIa(tipo)
            .filter { it.categoriaId != fatura && chaveDoEstabelecimento(it.descricao!!) != nomes[it.categoriaId] }
            .associateBy { it.grupoParcelamentoId ?: it.recorrenteId?.let { r -> "r$r" } ?: "t${it.id}" }
            .values.sortedBy { it.id }
            .map { it.descricao!! to it.categoriaId }
    }

    /** Lançamentos que o assistente apontou como fora do padrão e a pessoa dispensou. */
    fun listarAlertasDispensados(): Flow<List<Long>> = alertaDispensadoDao.listarIds()

    suspend fun dispensarAlerta(transacaoId: Long) {
        alertaDispensadoDao.dispensar(AlertaDispensado(transacaoId, System.currentTimeMillis()))
    }
}
