package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaChave
import com.example.financacelular.dominio.regras.anoMesDaCobrancaRecorrente
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.estaPendente
import com.example.financacelular.dominio.regras.estaRealizada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class ExtratoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: FinancaRepository = FinancaRepository.getInstance(AppDatabase.getInstance(application))

    val categorias: StateFlow<List<Categoria>> = repository.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Cartões cadastrados (para mostrar o nome do cartão em cada lançamento)
    val cartoes: StateFlow<List<CartaoEntity>> = repository.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 1. LANÇAMENTOS REALIZADOS (Débito/Dinheiro com data <= hoje OU Crédito cuja fatura já foi PAGA)
    // null = ainda carregando (a tela não mostra o estado vazio enquanto isso)
    val todasTransacoes: StateFlow<List<Transacao>?> = repository.listarTransacoes()
        .map { transacoes ->
            val hoje = LocalDate.now()
            val faturasPagas = conjuntoFaturasPagas(transacoes)

            transacoes.filter { t -> t.estaRealizada(faturasPagas, hoje) }
        }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // 2. FUTUROS LANÇAMENTOS / PENDENTES (Débito/Dinheiro futuro OU Crédito com Fatura PENDENTE)
    val futurosLancamentos: StateFlow<List<Transacao>> = combine(
        repository.listarTransacoes(),
        repository.listarRecorrentes(),
        repository.listarTodosCartoes()
    ) { transacoes, recorrentes, cartoes ->
        val hoje = LocalDate.now()
        val mesAtualStr = String.format(Locale.ROOT, "%04d-%02d", hoje.year, hoje.monthValue)
        val faturasPagas = conjuntoFaturasPagas(transacoes)
        val primeiroCartaoId = cartoes.firstOrNull()?.id

        // Transações de cartão com fatura em aberto OU dinheiro/débito futuros
        val transacoesFuturasBanco = transacoes.filter { t -> t.estaPendente(faturasPagas, hoje) }

        // Projeta assinaturas/recorrentes do mês atual que ainda não foram lançadas
        val recorrentesPrevistas = recorrentes.mapNotNull { recorrente ->
            // Receita e despesa no débito não têm cartão nem fatura
            val ehReceita = recorrente.semCartao
            val diaSeguro = minOf(recorrente.diaDoMes, hoje.lengthOfMonth())
            val dataPrevista = LocalDate.of(hoje.year, hoje.monthValue, diaSeguro)
            // Assinatura que só começa num mês futuro não tem cobrança prevista neste mês
            if (YearMonth.from(recorrente.dataCriacao).isAfter(YearMonth.from(hoje))) return@mapNotNull null

            // Pela data da cobrança, não pelo anoMes (no cartão o anoMes é o mês da fatura)
            val jaLancada = transacoes.any { t ->
                val mesmoMes = t.data.toString().startsWith(mesAtualStr)
                mesmoMes && (
                        t.recorrenteId == recorrente.id ||
                                // Descrição só vale para cobranças antigas sem vínculo (evita confundir assinaturas de mesmo nome)
                                (t.recorrenteId == null && (
                                        t.descricao == "${recorrente.nome} (Assinatura)" ||
                                                t.descricao == "${recorrente.nome} (Recorrente)"
                                        ))
                        )
            }

            // Despesa: mesma ordem do gerador (gerarRecorrentesPendentes): cartão da assinatura, o da última
            // cobrança, por fim o primeiro cartão. Receita: sem cartão.
            val cartaoDaUltima = transacoes.filter { it.recorrenteId == recorrente.id }.maxByOrNull { it.data }?.cartaoId
            val cartaoPrevisto = if (ehReceita) null else (recorrente.cartaoId ?: cartaoDaUltima ?: primeiroCartaoId)
            val diaFechamento = cartaoPrevisto?.let { id -> cartoes.find { it.id == id }?.diaFechamento }
            val anoMesPrevisto = anoMesDaCobrancaRecorrente(dataPrevista, diaFechamento)
            val faturaDesteMesPaga = cartaoPrevisto != null &&
                    FaturaChave(cartaoPrevisto, anoMesPrevisto) in faturasPagas

            if (!ehReceita && cartaoPrevisto == null) {
                null // despesa de cartão sem nenhum cartão cadastrado: não há fatura para prever
            } else if (!jaLancada && (ehReceita || !faturaDesteMesPaga)) {
                Transacao(
                    id = -1,
                    valorCentavos = recorrente.valorCentavos,
                    data = dataPrevista,
                    tipo = recorrente.tipo,
                    categoriaId = recorrente.categoriaId,
                    descricao = "${recorrente.nome} (Previsto)",
                    formaPagamento = if (ehReceita) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
                    cartaoId = cartaoPrevisto,
                    anoMes = anoMesPrevisto
                )
            } else null
        }

        (transacoesFuturasBanco + recorrentesPrevistas).sortedBy { it.data }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun atualizar(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_SALVAR, aoErro) { repository.atualizarTransacao(transacao) }
    }

    fun excluir(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_EXCLUIR, aoErro) { repository.excluirTransacao(transacao) }
    }
}
