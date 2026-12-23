package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.importacao.Aviso
import com.example.financacelular.dominio.importacao.ContextoDeImportacao
import com.example.financacelular.dominio.importacao.EscolhaDeImportacao
import com.example.financacelular.dominio.importacao.OrigemDaSugestao
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.ContaPropria
import com.example.financacelular.dominio.modelo.EstabelecimentoCategoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Transacao
import java.time.YearMonth

/** Leitura e gravação de um extrato importado. */
class ImportacaoRepository(private val banco: AppDatabase) {
    private val transacaoDao = banco.transacaoDao()
    private val categoriaDao = banco.categoriaDao()
    private val estabelecimentoDao = banco.estabelecimentoCategoriaDao()
    private val contaPropriaDao = banco.contaPropriaDao()

    suspend fun contextoDeImportacao(): ContextoDeImportacao = banco.withTransaction {
        val existentes = transacaoDao.listarTransacoesSync()
        ContextoDeImportacao(
            categorias = categoriaDao.listarTodasSync(),
            memoria = estabelecimentoDao.listarTodas().associate { (it.chave to it.tipo) to it.categoriaId },
            contasProprias = contaPropriaDao.listar().toSet(),
            identificadoresJaImportados = transacaoDao.identificadoresExternos().toSet(),
            existentes = existentes,
            usoPorCategoria = existentes.groupingBy { it.categoriaId }.eachCount(),
        )
    }

    suspend fun marcarContaPropria(chave: String, propria: Boolean) {
        if (propria) contaPropriaDao.definir(ContaPropria(chave)) else contaPropriaDao.remover(chave)
    }

    /** Grava os lançamentos escolhidos numa transação só; devolve quantos entraram (repetidos são ignorados). */
    suspend fun importarLancamentos(escolhas: List<EscolhaDeImportacao>): Int {
        val inseridos = banco.withTransaction {
            val ids = transacaoDao.identificadoresExternos().toMutableSet()
            var n = 0
            for (e in escolhas) {
                val s = e.sugestao
                val linha = s.linha
                if (s.bloqueada || linha.identificador in ids) continue
                transacaoDao.inserirTransacao(
                    Transacao(
                        valorCentavos = kotlin.math.abs(linha.valorCentavos),
                        data = linha.data,
                        categoriaId = e.categoriaId,
                        tipo = s.tipo,
                        descricao = s.descricaoParaSalvar,
                        formaPagamento = FormaPagamento.DEBITO,
                        anoMes = YearMonth.from(linha.data).toString(),
                        identificadorExterno = linha.identificador
                    )
                )
                ids.add(linha.identificador)
                n++
                lembrarImportacao(e)
            }
            n
        }
        return inseridos
    }

    private suspend fun lembrarImportacao(e: EscolhaDeImportacao) {
        val s = e.sugestao
        val chave = s.estabelecimento?.let(::chaveDoEstabelecimento)?.takeIf { it.isNotEmpty() } ?: return
        if (s.origem == OrigemDaSugestao.PESSOA || s.aviso == Aviso.MINHA_CONTA) return
        val confiante = s.origem == OrigemDaSugestao.MODELO && !s.incerta && !s.categoriaPorFallback &&
            estabelecimentoDao.buscarCategoria(chave, s.tipo) == null
        if (e.categoriaAlterada || confiante) {
            estabelecimentoDao.definir(EstabelecimentoCategoria(chave, s.tipo, e.categoriaId))
        }
    }
}
