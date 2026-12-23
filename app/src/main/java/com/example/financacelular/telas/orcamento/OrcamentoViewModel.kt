package com.example.financacelular.telas.orcamento

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

class OrcamentoViewModel(private val dados: Repositorios, mes: MesSelecionado) : ViewModel() {

    private val _mesSelecionado: StateFlow<YearMonth> = mes.mes
    val mesSelecionado: StateFlow<YearMonth> = _mesSelecionado

    // Um fluxo por mês: ao trocar de mês, a lista antiga fica até limites e gastos do novo chegarem juntos
    @OptIn(ExperimentalCoroutinesApi::class)
    val itens: StateFlow<List<ItemOrcamento>> = _mesSelecionado.flatMapLatest { ym ->
        val anoMes = ym.format(FORMATO_ANO_MES)
        combine(
            dados.categorias.listarCategoriasPorTipo(TipoTransacao.DESPESA),
            dados.planejamento.listarHistoricoOrcamentos(anoMes),
            dados.lancamentos.gastoPorCategoriaNoMes(anoMes)
        ) { categorias, historico, gastos -> limitesDoMes(categorias, historico, gastos, anoMes) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun definirLimite(categoria: Categoria, valor: Double, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.planejamento.definirLimite(categoria.id, _mesSelecionado.value.format(FORMATO_ANO_MES), reaisEmCentavos(valor))
        }
    }

    companion object {
        val Fabrica = fabrica { OrcamentoViewModel(it.dados, it.mes) }
    }
}
