package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaChave
import com.example.financacelular.dominio.regras.dataDoPagamentoDeFatura
import com.example.financacelular.dominio.regras.descricaoPagamentoFatura
import com.example.financacelular.dominio.regras.faturaQuitadaPorEstePagamento
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Cartões e o pagamento das faturas. */
class CartoesRepository(private val banco: AppDatabase) {
    private val transacaoDao = banco.transacaoDao()
    private val categoriaDao = banco.categoriaDao()
    private val despesaRecorrenteDao = banco.despesaRecorrenteDao()
    private val cartaoDao = banco.cartaoDao()

    suspend fun obterCartaoSync(id: Long): CartaoEntity? = cartaoDao.obterPorIdSync(id)

    suspend fun salvarCartao(cartao: CartaoEntity) { cartaoDao.inserir(cartao) }

    /**
     * Exclui o cartão junto com as compras/parcelas/assinaturas lançadas nele (ficariam órfãs,
     * fora de qualquer fatura). Pagamentos de fatura já registrados no extrato são mantidos.
     */
    suspend fun excluirCartao(cartao: CartaoEntity) {
        banco.withTransaction {
            transacaoDao.excluirTransacoesDoCartao(cartao.id)
            despesaRecorrenteDao.excluirDoCartao(cartao.id)
            cartaoDao.excluir(cartao)
        }
    }

    fun listarTodosCartoes(): Flow<List<CartaoEntity>> = cartaoDao.listarTodos()

    suspend fun listarTodosCartoesSync(): List<CartaoEntity> = cartaoDao.listarTodosSync()

    fun listarTransacoesFatura(cartaoId: Long, anoMes: String): Flow<List<Transacao>> =
        transacaoDao.listarTransacoesFatura(cartaoId, anoMes)

    fun verificarFaturaPagaCartao(cartaoId: Long, anoMes: String): Flow<Boolean> =
        transacaoDao.listarTransacoesPorMes(anoMes).map { lista ->
            lista.any { it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes) }
        }

    /**
     * Registra o pagamento da fatura pelo total que ela tem no banco agora. Devolve true se a fatura está paga ao fim
     * (paga agora ou já estava) e false se não há valor a pagar; nesse caso nada é gravado.
     */
    suspend fun pagarFaturaCartao(cartaoId: Long, anoMes: String): Boolean =
        banco.withTransaction {
            // Já existe pagamento deste cartão neste mês? Então não registra outro (evita toque duplo).
            val jaPaga = transacaoDao.pagamentosDeFaturaDoMes(anoMes).any {
                it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes)
            }
            if (jaPaga) return@withTransaction true

            val totalCentavos = transacaoDao.totalDaFatura(cartaoId, anoMes)
            if (totalCentavos <= 0L) return@withTransaction false

            val categorias = categoriaDao.listarTodasSync()
            val categoriaFatura = categorias.find { it.nome.equals("Fatura", ignoreCase = true) }

            val catId = if (categoriaFatura != null) {
                categoriaFatura.id
            } else {
                categoriaDao.inserir(Categoria(nome = "Fatura", tipo = TipoTransacao.DESPESA))
            }

            val dataPagamento = dataDoPagamentoDeFatura(
                cartao = cartaoDao.obterPorIdSync(cartaoId),
                anoMes = anoMes,
                hoje = LocalDate.now()
            )

            transacaoDao.inserirTransacao(
                Transacao(
                    valorCentavos = totalCentavos,
                    data = dataPagamento,
                    categoriaId = catId,
                    tipo = TipoTransacao.DESPESA,
                    descricao = descricaoPagamentoFatura(cartaoId, anoMes),
                    formaPagamento = FormaPagamento.DINHEIRO,
                    cartaoId = null,
                    anoMes = anoMes,
                    numeroParcela = 1,
                    totalParcelas = 1,
                    pagaFaturaDoCartaoId = cartaoId
                )
            )
            true
        }

    suspend fun cancelarPagamentoFaturaCartao(cartaoId: Long, anoMes: String) {
        banco.withTransaction {
            transacaoDao.pagamentosDeFaturaDoMes(anoMes)
                .filter { it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes) }
                .forEach { transacaoDao.excluirTransacao(it) }
        }
    }
}
