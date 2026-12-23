package com.example.financacelular.telas.investimentos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.util.Locale

class InvestimentoViewModel(private val dados: Repositorios) : ViewModel() {
    /** Os ativos da carteira, do maior para o menor; null = carregando. */
    val investimentosAgrupados: StateFlow<List<InvestimentoAgrupado>?> = dados.planejamento.listarInvestimentos()
        .map { agruparAtivos(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun inserirAporte(
        nome: String,
        categoria: String,
        valor: Double,
        dataAporte: LocalDate,
        aoErro: (String) -> Unit,
        aoConcluir: () -> Unit
    ) {
        gravar(ERRO_AO_SALVAR, aoErro, aoConcluir) {
            val anoMesStr = String.format(Locale.ROOT, "%04d-%02d", dataAporte.year, dataAporte.monthValue)
            dados.planejamento.inserirInvestimento(
                InvestimentoEntity(
                    nome = nome,
                    categoria = categoria,
                    valorInvestidoCentavos = reaisEmCentavos(valor),
                    data = dataAporte,
                    anoMes = anoMesStr
                )
            )
        }
    }

    fun deletarAporte(investimento: InvestimentoEntity, aoErro: (String) -> Unit, aoConcluir: () -> Unit) {
        gravar(ERRO_AO_EXCLUIR, aoErro, aoConcluir) {
            dados.planejamento.deletarInvestimento(investimento)
        }
    }

    // Desconta o valor solicitado consumindo dos aportes do mais recente para o mais antigo
    fun resgatarDoAtivo(
        aportes: List<InvestimentoEntity>,
        valorResgate: Double,
        aoErro: (String) -> Unit,
        aoConcluir: () -> Unit
    ) {
        gravar("Não foi possível resgatar. Tente de novo", aoErro, aoConcluir) {
            dados.planejamento.resgatar(aportes.map { it.id }, valorResgate)
        }
    }

    companion object {
        val Fabrica = fabrica { InvestimentoViewModel(it.dados) }
    }
}
