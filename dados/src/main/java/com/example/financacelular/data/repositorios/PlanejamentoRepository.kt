package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.regras.AcaoResgate
import com.example.financacelular.dominio.regras.emCentavos
import com.example.financacelular.dominio.regras.planejarResgate
import kotlinx.coroutines.flow.Flow
import java.util.Locale

/** Metas, limites de orçamento e investimentos. */
class PlanejamentoRepository(private val banco: AppDatabase) {
    private val metaDao = banco.metaDao()
    private val orcamentoDao = banco.orcamentoDao()
    private val investimentoDao = banco.investimentoDao()

    fun listarMetas(): Flow<List<Meta>> = metaDao.listarTodas()

    suspend fun salvarMeta(meta: Meta) = metaDao.inserir(meta)

    suspend fun atualizarMeta(meta: Meta) = metaDao.atualizar(meta)

    /** Soma ao que está gravado agora, não ao valor que a tela mostrava: dois toques rápidos contam os dois. */
    suspend fun guardarNaMeta(id: Long, valorCentavos: Long) = metaDao.somar(id, valorCentavos)

    suspend fun excluirMeta(meta: Meta) = metaDao.excluir(meta)

    fun listarHistoricoOrcamentos(anoMes: String): Flow<List<Orcamento>> = orcamentoDao.listarHistoricoAteMes(anoMes)

    /** Um limite por categoria e mês: definir de novo troca o valor. Zero vale como "sem limite a partir deste mês". */
    suspend fun definirLimite(categoriaId: Long, anoMes: String, valorCentavos: Long) {
        banco.withTransaction {
            val existente = orcamentoDao.buscarPorCategoriaEMes(categoriaId, anoMes)
            orcamentoDao.definir(
                Orcamento(id = existente?.id ?: 0, categoriaId = categoriaId, anoMes = anoMes, valorLimiteCentavos = valorCentavos)
            )
        }
    }

    fun listarInvestimentos(): Flow<List<InvestimentoEntity>> = investimentoDao.listarTodos()

    suspend fun inserirInvestimento(investimento: InvestimentoEntity) = investimentoDao.inserir(investimento)

    suspend fun deletarInvestimento(investimento: InvestimentoEntity) = investimentoDao.deletar(investimento)

    /**
     * Desconta [valor] dos aportes [ids], do mais recente para o mais antigo. Tudo ou nada, e a partir do que está
     * gravado agora: a lista que a tela mostrava pode estar velha. Falha se o saldo não cobre [valor].
     */
    suspend fun resgatar(ids: List<Long>, valor: Double) {
        banco.withTransaction {
            val porId = investimentoDao.buscarPorIds(ids).associateBy { it.id }
            check(porId.values.sumOf { it.valorInvestidoCentavos } >= emCentavos(valor)) { "Resgate maior que o saldo" }
            for (acao in planejarResgate(ids.mapNotNull { porId[it] }, valor)) {
                when (acao) {
                    is AcaoResgate.Apagar -> investimentoDao.deletar(acao.aporte)
                    is AcaoResgate.Atualizar -> {
                        val aporte = acao.aporte
                        val anoMesStr = String.format(Locale.ROOT, "%04d-%02d", aporte.data.year, aporte.data.monthValue)
                        investimentoDao.atualizar(aporte.copy(valorInvestidoCentavos = reaisEmCentavos(acao.novoValor), anoMes = anoMesStr))
                    }
                }
            }
        }
    }
}
