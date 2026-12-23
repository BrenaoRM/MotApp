package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.util.Locale

data class InvestimentoAgrupado(
    val nome: String,
    val categoria: String,
    val valorTotal: Double,
    val percentualDoTotal: Float,
    val aportes: List<InvestimentoEntity>
)

class InvestimentoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: FinancaRepository = FinancaRepository.getInstance(AppDatabase.getInstance(application))

    /** null = carregando. */
    val investimentos: StateFlow<List<InvestimentoEntity>?> = repository.listarInvestimentos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Agrupa os investimentos pelo nome somando os valores e calculando % da carteira
    val investimentosAgrupados: StateFlow<List<InvestimentoAgrupado>?> = investimentos.map { lista ->
        if (lista == null) return@map null
        val patrimonioTotal = lista.somaEmReais { it.valorInvestidoCentavos }
        lista.groupBy { it.nome.trim().lowercase() }.map { (_, grupo) ->
            val primeiro = grupo.first()
            val totalAtivo = grupo.somaEmReais { it.valorInvestidoCentavos }
            val percentual = if (patrimonioTotal > 0) (totalAtivo / patrimonioTotal).toFloat() else 0f
            InvestimentoAgrupado(
                nome = primeiro.nome,
                categoria = primeiro.categoria,
                valorTotal = totalAtivo,
                percentualDoTotal = percentual,
                aportes = grupo.sortedByDescending { it.data }
            )
        }.sortedByDescending { it.valorTotal }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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
            repository.inserirInvestimento(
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
            repository.deletarInvestimento(investimento)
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
            repository.resgatar(aportes.map { it.id }, valorResgate)
        }
    }
}
