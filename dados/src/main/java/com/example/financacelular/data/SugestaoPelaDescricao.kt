package com.example.financacelular.data

import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.ModeloDeExtrato
import com.example.financacelular.dominio.importacao.SugestorDeCategoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.idDaCategoriaFatura
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Categoria sugerida para a descrição, com as categorias e os lançamentos de agora (nada fica em cache, então não há
 * o que invalidar). [modelo] só é pedido para despesas; se não abrir, vale o histórico. Qualquer erro vira
 * "sem sugestão": a sugestão nunca derruba a tela.
 */
suspend fun sugerirPelaDescricao(
    dados: Repositorios,
    descricao: String,
    tipo: TipoTransacao,
    modelo: () -> ModeloDeExtrato,
): Long? = withContext(Dispatchers.Default) {
    try {
        val todas = dados.categorias.listarCategorias().first()
        val fatura = idDaCategoriaFatura(todas)
        val categorias = todas.filter { it.tipo == tipo && it.id != fatura }
        val classificador = if (tipo == TipoTransacao.DESPESA) semErro(modelo) else null
        SugestorDeCategoria(categorias, dados.lancamentos.exemplosParaIa(tipo), classificador).sugerir(descricao)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }
}

private fun semErro(modelo: () -> ModeloDeExtrato): ModeloDeExtrato? = try {
    modelo()
} catch (e: Throwable) {
    null
}
