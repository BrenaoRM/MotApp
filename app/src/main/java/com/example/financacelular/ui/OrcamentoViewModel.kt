package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.GastoCategoria
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

data class ItemOrcamento(
    val categoria: Categoria,
    val limite: Double?,
    val limiteHerdado: Boolean,
    val gasto: Double
)

class OrcamentoViewModel(application: Application) : AndroidViewModel(application) {

    private val dados = Repositorios.de(application)

    private val _mesSelecionado: StateFlow<YearMonth> = MesGlobal.mes
    val mesSelecionado: StateFlow<YearMonth> = _mesSelecionado

    private val anoMesTexto: Flow<String> = _mesSelecionado.map { it.format(FORMATO_ANO_MES) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val historicoOrcamentos: Flow<List<Orcamento>> =
        anoMesTexto.flatMapLatest { dados.planejamento.listarHistoricoOrcamentos(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val gastosDoMes: Flow<List<GastoCategoria>> =
        anoMesTexto.flatMapLatest { dados.lancamentos.gastoPorCategoriaNoMes(it) }

    val itens: StateFlow<List<ItemOrcamento>> = combine(
        dados.categorias.listarCategoriasPorTipo(TipoTransacao.DESPESA),
        historicoOrcamentos,
        gastosDoMes,
        anoMesTexto
    ) { categorias, historico, gastos, anoMesAtual ->
        // "Fatura" é categoria do sistema: o pagamento duplicaria as compras do cartão já contadas
        categorias.filterNot { it.nome.equals("Fatura", ignoreCase = true) }.map { categoria ->
            val entradasCategoria = historico.filter { it.categoriaId == categoria.id }
            val entradaMaisRecente = entradasCategoria.firstOrNull()

            val limiteEfetivo: Double?
            val limiteHerdado: Boolean

            if (entradaMaisRecente == null) {
                limiteEfetivo = null
                limiteHerdado = false
            } else if (entradaMaisRecente.anoMes == anoMesAtual) {
                limiteEfetivo = if (entradaMaisRecente.valorLimite > 0) entradaMaisRecente.valorLimite else null
                limiteHerdado = false
            } else {
                limiteEfetivo = if (entradaMaisRecente.valorLimite > 0) entradaMaisRecente.valorLimite else null
                limiteHerdado = limiteEfetivo != null
            }

            ItemOrcamento(
                categoria = categoria,
                limite = limiteEfetivo,
                limiteHerdado = limiteHerdado,
                gasto = gastos.find { it.categoriaId == categoria.id }?.total ?: 0.0
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun mesAnterior() {
        MesGlobal.anterior()
    }

    fun mesSeguinte() {
        MesGlobal.seguinte()
    }

    fun definirLimite(categoria: Categoria, valor: Double, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.planejamento.definirLimite(categoria.id, _mesSelecionado.value.format(FORMATO_ANO_MES), reaisEmCentavos(valor))
        }
    }
}
