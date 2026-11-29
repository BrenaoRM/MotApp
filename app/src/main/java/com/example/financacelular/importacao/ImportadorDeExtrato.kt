package com.example.financacelular.importacao

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.data.chaveDoEstabelecimento
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class OrigemDaSugestao { MEMORIA, PESSOA, MODELO, RECEITA_MAIS_USADA, PADRAO }

enum class Aviso { INVESTIMENTO, FATURA, MINHA_CONTA, JA_IMPORTADO, POSSIVEL_DUPLICATA, SINAL_INCONSISTENTE, PESSOA }

data class SugestaoDeImportacao(
    val linha: LinhaDoExtrato,
    val natureza: NaturezaDaLinha,
    val tipo: TipoTransacao,
    val categoriaId: Long?,
    val origem: OrigemDaSugestao,
    val incerta: Boolean,
    val marcada: Boolean,
    val bloqueada: Boolean,
    val aviso: Aviso?,
    val estabelecimento: String?,
    val descricaoParaSalvar: String,
    /** true quando a categoria veio do "Outros"/primeira despesa por não haver categoria equivalente. */
    val categoriaPorFallback: Boolean = false,
)

data class ContextoDeImportacao(
    val categorias: List<Categoria>,
    val memoria: Map<Pair<String, TipoTransacao>, Long>,
    val contasProprias: Set<String>,
    val identificadoresJaImportados: Set<String>,
    val existentes: List<Transacao>,
    val usoPorCategoria: Map<Long, Int>,
)

data class EscolhaDeImportacao(
    val sugestao: SugestaoDeImportacao,
    val categoriaId: Long,
    val categoriaAlterada: Boolean,
)

class ImportadorDeExtrato(private val modelo: ModeloDeExtrato) {
    fun sugerir(linhas: List<LinhaDoExtrato>, ctx: ContextoDeImportacao): List<SugestaoDeImportacao> =
        linhas.map { sugerirLinha(it, ctx) }

    private fun sugerirLinha(linha: LinhaDoExtrato, ctx: ContextoDeImportacao): SugestaoDeImportacao {
        val natureza = RegrasDeNatureza.identificar(linha.descricao, linha.valorCentavos)
        val tipo = if (linha.valorCentavos < 0) TipoTransacao.DESPESA else TipoTransacao.RECEITA
        val estabelecimento = NormalizadorDeDescricao.estabelecimento(linha.descricao)
        val chave = estabelecimento?.let(::chaveDoEstabelecimento)?.takeIf { it.isNotEmpty() }
        val bloqueada = natureza.tratamento == Tratamento.INVESTIMENTO || natureza.tratamento == Tratamento.FATURA
        val ehTransferencia = natureza.natureza == NaturezaContabil.TRANSFERENCIA_SAIDA ||
            natureza.natureza == NaturezaContabil.TRANSFERENCIA_ENTRADA
        val minhaConta = ehTransferencia && chave != null && chave in ctx.contasProprias
        val jaImportado = linha.identificador in ctx.identificadoresJaImportados
        val valorAbs = abs(linha.valorCentavos)
        val duplicata = !jaImportado && ctx.existentes.any {
            it.tipo == tipo && it.valorCentavos == valorAbs &&
                abs(ChronoUnit.DAYS.between(it.data, linha.data)) <= 1
        }
        val pessoa = !minhaConta && natureza.natureza == NaturezaContabil.TRANSFERENCIA_SAIDA &&
            RegraDePessoa.ehPessoa(linha.descricao)

        val c = categoria(linha, natureza, tipo, chave, pessoa, ctx)

        val aviso = when {
            jaImportado -> Aviso.JA_IMPORTADO
            natureza.tratamento == Tratamento.INVESTIMENTO -> Aviso.INVESTIMENTO
            natureza.tratamento == Tratamento.FATURA -> Aviso.FATURA
            minhaConta -> Aviso.MINHA_CONTA
            duplicata -> Aviso.POSSIVEL_DUPLICATA
            natureza.sinalInconsistente -> Aviso.SINAL_INCONSISTENTE
            c.origem == OrigemDaSugestao.PESSOA -> Aviso.PESSOA
            else -> null
        }
        val marcada = !jaImportado && !bloqueada && !minhaConta && !duplicata && !natureza.sinalInconsistente
        return SugestaoDeImportacao(
            linha = linha, natureza = natureza, tipo = tipo, categoriaId = c.id, origem = c.origem,
            incerta = c.incerta, marcada = marcada, bloqueada = bloqueada, aviso = aviso,
            estabelecimento = estabelecimento,
            descricaoParaSalvar = NormalizadorDeDescricao.descricaoParaSalvar(linha.descricao),
            categoriaPorFallback = c.fallback,
        )
    }

    private class Escolha(val id: Long?, val origem: OrigemDaSugestao, val incerta: Boolean, val fallback: Boolean)

    private fun categoria(
        linha: LinhaDoExtrato, natureza: NaturezaDaLinha, tipo: TipoTransacao, chave: String?,
        pessoa: Boolean, ctx: ContextoDeImportacao,
    ): Escolha {
        chave?.let { ctx.memoria[it to tipo] }?.let { return Escolha(it, OrigemDaSugestao.MEMORIA, false, false) }
        if (tipo == TipoTransacao.RECEITA) {
            val receitas = ctx.categorias.filter { it.tipo == TipoTransacao.RECEITA }
            val maisUsada = receitas.filter { (ctx.usoPorCategoria[it.id] ?: 0) > 0 }
                .maxByOrNull { ctx.usoPorCategoria[it.id] ?: 0 }
            if (maisUsada != null) return Escolha(maisUsada.id, OrigemDaSugestao.RECEITA_MAIS_USADA, false, false)
            return Escolha(receitas.firstOrNull()?.id, OrigemDaSugestao.PADRAO, false, false)
        }
        if (pessoa) {
            val m = mapearCategoriaComFallback(modelo.categoriaPessoas, ctx.categorias)
            return Escolha(m.id, OrigemDaSugestao.PESSOA, false, m.porFallback)
        }
        if (natureza.natureza == NaturezaContabil.NAO_IDENTIFICADA) {
            val m = mapearCategoriaComFallback("Outros", ctx.categorias)
            return Escolha(m.id, OrigemDaSugestao.PADRAO, true, m.porFallback)
        }
        val p = modelo.probabilidades(linha.descricao)
        val ordem = p.indices.sortedByDescending { p[it] }
        val top1 = p[ordem[0]]
        val top2 = if (ordem.size > 1) p[ordem[1]] else 0.0
        val m = mapearCategoriaComFallback(modelo.classes[ordem[0]], ctx.categorias)
        val incerta = top1 < modelo.limiarConfianca || top1 - top2 < modelo.limiarMargem
        return Escolha(m.id, OrigemDaSugestao.MODELO, incerta, m.porFallback)
    }
}
