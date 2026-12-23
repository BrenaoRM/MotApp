package com.example.financacelular.data

import androidx.room.withTransaction
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.importacao.Aviso
import com.example.financacelular.dominio.importacao.ContextoDeImportacao
import com.example.financacelular.dominio.importacao.EscolhaDeImportacao
import com.example.financacelular.dominio.importacao.OrigemDaSugestao
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.ContaPropria
import com.example.financacelular.dominio.modelo.ContagemPorCategoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.EstabelecimentoCategoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.GastoCategoria
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.AcaoResgate
import com.example.financacelular.dominio.regras.FaturaChave
import com.example.financacelular.dominio.regras.anoMesDaCobrancaRecorrente
import com.example.financacelular.dominio.regras.calcularVencimentoFatura
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.dataDoPagamentoDeFatura
import com.example.financacelular.dominio.regras.descricaoPagamentoFatura
import com.example.financacelular.dominio.regras.dividirEmParcelas
import com.example.financacelular.dominio.regras.emCentavos
import com.example.financacelular.dominio.regras.faturaQuitadaPorEstePagamento
import com.example.financacelular.dominio.regras.idDaCategoriaFatura
import com.example.financacelular.dominio.regras.planejarResgate
import com.example.financacelular.dominio.regras.recorrentesNoCartaoComAnoMesErrado
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.UUID

private const val MESES_A_FRENTE = 12L

@Suppress("unused")
class FinancaRepository(private val database: AppDatabase) {
    private val dao = database.transacaoDao()
    private val categoriaDao = database.categoriaDao()
    private val metaDao = database.metaDao()
    private val despesaRecorrenteDao = database.despesaRecorrenteDao()
    private val orcamentoDao = database.orcamentoDao()
    private val investimentoDao = database.investimentoDao()
    private val afazerDao = database.afazerDao()
    private val cartaoDao = database.cartaoDao()
    private val estabelecimentoDao = database.estabelecimentoCategoriaDao()
    private val contaPropriaDao = database.contaPropriaDao()
    val alertaDispensadoDao = database.alertaDispensadoDao()

    // ------------------------------------------------------------------
    // Cartões
    // ------------------------------------------------------------------
    fun obterCartao(id: Long): Flow<CartaoEntity?> = cartaoDao.obterPorId(id)
    suspend fun obterCartaoSync(id: Long): CartaoEntity? = cartaoDao.obterPorIdSync(id)
    suspend fun salvarCartao(cartao: CartaoEntity) { cartaoDao.inserir(cartao) }

    /**
     * Exclui o cartão junto com as compras/parcelas/assinaturas lançadas nele (ficariam órfãs,
     * fora de qualquer fatura). Pagamentos de fatura já registrados no extrato são mantidos.
     */
    suspend fun excluirCartao(cartao: CartaoEntity) {
        database.withTransaction {
            dao.excluirTransacoesDoCartao(cartao.id)
            despesaRecorrenteDao.excluirDoCartao(cartao.id)
            cartaoDao.excluir(cartao)
        }
    }
    fun listarTodosCartoes(): Flow<List<CartaoEntity>> = cartaoDao.listarTodos()
    suspend fun listarTodosCartoesSync(): List<CartaoEntity> = cartaoDao.listarTodosSync()

    // ------------------------------------------------------------------
    // Transações
    // ------------------------------------------------------------------
    fun listarTransacoes(): Flow<List<Transacao>> =
        dao.listarTransacoes()

    suspend fun listarTransacoesDoDia(data: LocalDate): List<Transacao> =
        dao.listarTransacoesDoDia(data)

    fun listarTransacoesFatura(cartaoId: Long, anoMes: String): Flow<List<Transacao>> =
        dao.listarTransacoesFatura(cartaoId, anoMes)

    suspend fun salvarTransacao(transacao: Transacao) {
        dao.inserirTransacao(transacao)
    }

    suspend fun atualizarTransacao(transacao: Transacao) {
        dao.atualizarTransacao(transacao)
    }

    suspend fun excluirTransacao(transacao: Transacao) {
        dao.excluirTransacao(transacao)
    }

    suspend fun excluirTransacoes(transacoes: List<Transacao>) {
        database.withTransaction {
            transacoes.forEach { dao.excluirTransacao(it) }
        }
    }

    // ------------------------------------------------------------------
    // Gestão de Faturas (Suporte a múltiplos cartões)
    // ------------------------------------------------------------------
    fun verificarFaturaPagaCartao(cartaoId: Long, anoMes: String): Flow<Boolean> =
        dao.listarTransacoesPorMes(anoMes).map { lista ->
            lista.any { it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes) }
        }

    /**
     * Registra o pagamento da fatura pelo total que ela tem no banco agora. Devolve true se a fatura está paga ao fim
     * (paga agora ou já estava) e false se não há valor a pagar; nesse caso nada é gravado.
     */
    suspend fun pagarFaturaCartao(cartaoId: Long, anoMes: String): Boolean =
        database.withTransaction {
            // Já existe pagamento deste cartão neste mês? Então não registra outro (evita toque duplo).
            val jaPaga = dao.pagamentosDeFaturaDoMes(anoMes).any {
                it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes)
            }
            if (jaPaga) return@withTransaction true

            val totalCentavos = dao.totalDaFatura(cartaoId, anoMes)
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

            dao.inserirTransacao(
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
        database.withTransaction {
            dao.pagamentosDeFaturaDoMes(anoMes)
                .filter { it.faturaQuitadaPorEstePagamento() == FaturaChave(cartaoId, anoMes) }
                .forEach { dao.excluirTransacao(it) }
        }
    }

    // ------------------------------------------------------------------
    // Compras Parceladas
    // ------------------------------------------------------------------
    suspend fun salvarCompraParcelada(
        descricaoBase: String,
        valorTotalOuParcela: Double,
        tipoCalculo: String,
        numeroParcelas: Int,
        categoriaId: Long,
        cartaoId: Long?,
        diaVencimento: Int,
        diaFechamento: Int,
        anoInicio: Int,
        mesInicio: Int,
        dataCompra: LocalDate
    ) {
        val valoresParcelas =
            if (tipoCalculo == "TOTAL") dividirEmParcelas(valorTotalOuParcela, numeroParcelas)
            else List(numeroParcelas) { valorTotalOuParcela }
        val grupoId = UUID.randomUUID().toString()
        var anoAtual = anoInicio
        var mesAtual = mesInicio
        val listaTransacoes = mutableListOf<Transacao>()

        for (i in 1..numeroParcelas) {
            val mesDaFatura = YearMonth.of(anoAtual, mesAtual)
            val anoMesStr = mesDaFatura.format(FORMATO_ANO_MES)
            val dataTransacao = calcularVencimentoFatura(mesDaFatura, diaVencimento, diaFechamento)

            listaTransacoes.add(
                Transacao(
                    valorCentavos = reaisEmCentavos(valoresParcelas[i - 1]),
                    data = dataTransacao,
                    categoriaId = categoriaId,
                    tipo = TipoTransacao.DESPESA,
                    descricao = "$descricaoBase ($i/$numeroParcelas)",
                    formaPagamento = FormaPagamento.CARTAO_CREDITO,
                    cartaoId = cartaoId,
                    anoMes = anoMesStr,
                    numeroParcela = i,
                    totalParcelas = numeroParcelas,
                    grupoParcelamentoId = grupoId,
                    dataCompra = dataCompra
                )
            )

            mesAtual++
            if (mesAtual > 12) {
                mesAtual = 1
                anoAtual++
            }
        }
        dao.inserirTransacoes(listaTransacoes)
    }

    // ------------------------------------------------------------------
    // Assinaturas / Recorrentes
    // ------------------------------------------------------------------
    private fun descricaoDaRecorrente(recorrente: DespesaRecorrente): String {
        val sufixo = if (recorrente.tipo == TipoTransacao.RECEITA) "(Recorrente)" else "(Assinatura)"
        return "${recorrente.nome} $sufixo"
    }

    private suspend fun gerarMeses(
        recorrente: DespesaRecorrente,
        formaPagamento: FormaPagamento,
        cartaoId: Long?,
        de: YearMonth,
        ate: YearMonth
    ): Boolean {
        val descricao = descricaoDaRecorrente(recorrente)
        val novas = mutableListOf<Transacao>()
        // No cartão, a cobrança entra na fatura pelo fechamento, igual a uma compra avulsa
        val diaFechamento = cartaoId?.let { cartaoDao.obterPorIdSync(it)?.diaFechamento }

        var mes = de
        while (!mes.isAfter(ate)) {
            val mesDaData = String.format(Locale.ROOT, "%04d-%02d", mes.year, mes.monthValue)

            if (dao.contarDaRecorrenteComDataNoMes(recorrente.id, mesDaData) == 0) {
                val dia = minOf(recorrente.diaDoMes, mes.lengthOfMonth())
                val data = mes.atDay(dia)
                val anoMes = anoMesDaCobrancaRecorrente(data, diaFechamento)
                novas.add(
                    Transacao(
                        valorCentavos = recorrente.valorCentavos,
                        data = data,
                        categoriaId = recorrente.categoriaId,
                        tipo = recorrente.tipo,
                        descricao = descricao,
                        formaPagamento = formaPagamento,
                        cartaoId = cartaoId,
                        anoMes = anoMes,
                        numeroParcela = 1,
                        totalParcelas = 1,
                        recorrenteId = recorrente.id
                    )
                )
            }
            mes = mes.plusMonths(1)
        }

        if (novas.isNotEmpty()) dao.inserirTransacoes(novas)
        return novas.isNotEmpty()
    }

    suspend fun salvarAssinaturaCartao(
        nome: String,
        valor: Double,
        categoriaId: Long,
        diaDoMes: Int,
        cartaoId: Long?,
        tipo: TipoTransacao,
        dataInicio: LocalDate = LocalDate.now(),
        formaPagamento: FormaPagamento = FormaPagamento.CARTAO_CREDITO
    ) {
        // Receita e despesa no débito entram direto no saldo; só a despesa no crédito vai para uma fatura
        val semCartao = tipo == TipoTransacao.RECEITA || formaPagamento == FormaPagamento.DEBITO
        require(semCartao || cartaoId != null) { "Assinatura no cartão exige um cartão selecionado" }
        val formaPag = if (semCartao) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO
        val cId = if (semCartao) null else cartaoId

        database.withTransaction {
            val recorrente = DespesaRecorrente(
                nome = nome,
                valorCentavos = reaisEmCentavos(valor),
                categoriaId = categoriaId,
                diaDoMes = diaDoMes,
                tipo = tipo,
                dataCriacao = dataInicio,
                cartaoId = cId,
                formaPagamento = formaPag
            )
            val idGerado = despesaRecorrenteDao.inserir(recorrente)

            val inicio = YearMonth.from(dataInicio)
            val referencia = maxOf(inicio, YearMonth.now())
            gerarMeses(
                recorrente = recorrente.copy(id = idGerado),
                formaPagamento = formaPag,
                cartaoId = cId,
                de = inicio,
                ate = referencia.plusMonths(MESES_A_FRENTE)
            )
        }
    }

    suspend fun gerarRecorrentesPendentes() {
        database.withTransaction {
            val agora = YearMonth.now()
            val limite = agora.plusMonths(MESES_A_FRENTE)
            val cartoes = cartaoDao.listarTodosSync()
            val primeiroCartaoId = cartoes.firstOrNull()?.id
            repararAnoMesDasRecorrentesNoCartao(cartoes)

            for (recorrente in despesaRecorrenteDao.listarTodasSync()) {
                val ultima = dao.ultimaDaRecorrente(recorrente.id)
                // Mês da data da cobrança (no cartão o anoMes é o da fatura, que pode ser o seguinte)
                val mesDaUltima = ultima?.let { YearMonth.from(it.data) }

                // Sem nenhuma cobrança (todas excluídas à mão): recomeça no mês atual, ou no de início se for futuro
                val inicio = maxOf(agora, mesDaUltima?.plusMonths(1) ?: YearMonth.from(recorrente.dataCriacao))
                if (inicio.isAfter(limite)) continue

                val semCartao = recorrente.semCartao
                // Cartão da própria assinatura; se não houver, o da última cobrança; por fim o primeiro cartão.
                // Sem nenhum cartão, não gera cobrança (ficaria órfã, fora de qualquer fatura).
                val cartaoDaAssinatura = if (semCartao) null
                else (recorrente.cartaoId ?: ultima?.cartaoId ?: primeiroCartaoId ?: continue)
                gerarMeses(
                    recorrente = recorrente,
                    formaPagamento = if (semCartao) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
                    cartaoId = cartaoDaAssinatura,
                    de = inicio,
                    ate = limite
                )
            }
        }
    }

    /**
     * Acerta o anoMes das cobranças futuras de assinatura no cartão para a fatura pelo fechamento atual
     * (as antigas eram gravadas no mês da data). Idempotente; não toca em lançamento passado nem em
     * fatura paga. Também corrige quando o usuário muda o dia de fechamento do cartão.
     */
    private suspend fun repararAnoMesDasRecorrentesNoCartao(cartoes: List<CartaoEntity>): Boolean {
        val hoje = LocalDate.now()
        val corrigidas = recorrentesNoCartaoComAnoMesErrado(
            transacoes = dao.cobrancasDeRecorrenteNoCartaoDesde(hoje),
            diaFechamentoPorCartao = cartoes.associate { it.id to it.diaFechamento },
            pagas = conjuntoFaturasPagas(dao.todosPagamentosDeFatura()),
            hoje = hoje
        )
        for (t in corrigidas) dao.atualizarTransacao(t)
        return corrigidas.isNotEmpty()
    }

    suspend fun excluirRecorrente(despesa: DespesaRecorrente) {
        database.withTransaction {
            val descricoes = listOf("${despesa.nome} (Assinatura)", "${despesa.nome} (Recorrente)")
            dao.excluirFuturasDaRecorrente(despesa.id, descricoes, LocalDate.now())
            despesaRecorrenteDao.excluir(despesa)
        }
    }

    // ------------------------------------------------------------------
    // Demais entidades
    // ------------------------------------------------------------------
    fun listarAfazeres(): Flow<List<AfazerEntity>> = afazerDao.listarTodos()
    suspend fun salvarAfazer(afazer: AfazerEntity) = afazerDao.inserir(afazer)
    suspend fun atualizarAfazer(afazer: AfazerEntity) = afazerDao.atualizar(afazer)
    suspend fun excluirAfazer(afazer: AfazerEntity) = afazerDao.excluir(afazer)

    fun listarCategorias(): Flow<List<Categoria>> = categoriaDao.listarTodas()
    fun listarCategoriasPorTipo(tipo: TipoTransacao): Flow<List<Categoria>> = categoriaDao.listarPorTipo(tipo)
    suspend fun salvarCategoria(categoria: Categoria): Long = categoriaDao.inserir(categoria)
    suspend fun atualizarCategoria(categoria: Categoria) = categoriaDao.atualizar(categoria)

    fun contarTransacoesPorCategoria(): Flow<List<ContagemPorCategoria>> = dao.contarPorCategoria()
    fun contarRecorrentesPorCategoria(): Flow<List<ContagemPorCategoria>> = despesaRecorrenteDao.contarPorCategoria()

    /**
     * Exclui a categoria junto com tudo que depende dela: os lançamentos e as recorrências que a usam
     * (as chaves estrangeiras impedem apagar só a categoria) e, em cascata, os limites de orçamento.
     * Tudo numa transação: se algo falhar, nada é apagado.
     */
    suspend fun excluirCategoriaComDados(categoria: Categoria) {
        database.withTransaction {
            dao.excluirPorCategoria(categoria.id)
            despesaRecorrenteDao.excluirPorCategoria(categoria.id)
            estabelecimentoDao.excluirPorCategoria(categoria.id)
            categoriaDao.excluir(categoria)
        }
    }

    /**
     * Passa os lançamentos, as recorrências e a categoria lembrada por estabelecimento para [destino] e só então
     * exclui [categoria]. O limite de orçamento da categoria excluída é descartado (cascata); o do destino fica.
     * Tudo numa transação.
     */
    suspend fun moverEExcluirCategoria(categoria: Categoria, destino: Categoria) {
        database.withTransaction {
            dao.moverPorCategoria(categoria.id, destino.id)
            despesaRecorrenteDao.moverPorCategoria(categoria.id, destino.id)
            estabelecimentoDao.moverPorCategoria(categoria.id, destino.id)
            categoriaDao.excluir(categoria)
        }
    }

    /** Categoria usada da última vez para este estabelecimento detectado (null se nunca vista ou já excluída). */
    suspend fun sugerirCategoria(estabelecimento: String, tipo: TipoTransacao): Categoria? {
        val chave = chaveDoEstabelecimento(estabelecimento)
        if (chave.isEmpty()) return null
        val id = estabelecimentoDao.buscarCategoria(chave, tipo) ?: return null
        return categoriaDao.listarTodasSync().firstOrNull { it.id == id && it.tipo == tipo }
    }

    /**
     * Exemplos (descrição bruta, categoriaId) para a IA de categorias, do mais antigo ao mais novo. Ficam de fora:
     * descrição vazia ou igual ao nome da categoria (o `salvar` grava o nome quando a pessoa não digita nada),
     * pagamento de fatura, categoria "Fatura" e as cópias de parcelamento/assinatura (uma por grupo, a mais nova).
     */
    suspend fun exemplosParaIa(tipo: TipoTransacao): List<Pair<String, Long>> {
        val categorias = categoriaDao.listarTodasSync()
        val nomes = categorias.associate { it.id to chaveDoEstabelecimento(it.nome) }
        val fatura = idDaCategoriaFatura(categorias)
        return dao.comDescricaoParaIa(tipo)
            .filter { it.categoriaId != fatura && chaveDoEstabelecimento(it.descricao!!) != nomes[it.categoriaId] }
            .associateBy { it.grupoParcelamentoId ?: it.recorrenteId?.let { r -> "r$r" } ?: "t${it.id}" }
            .values.sortedBy { it.id }
            .map { it.descricao!! to it.categoriaId }
    }

    // ------------------------------------------------------------------
    // Importação de extrato
    // ------------------------------------------------------------------
    suspend fun contextoDeImportacao(): ContextoDeImportacao {
        val existentes = dao.listarTransacoes().first()
        return ContextoDeImportacao(
            categorias = categoriaDao.listarTodasSync(),
            memoria = estabelecimentoDao.listarTodas().associate { (it.chave to it.tipo) to it.categoriaId },
            contasProprias = contaPropriaDao.listar().toSet(),
            identificadoresJaImportados = dao.identificadoresExternos().toSet(),
            existentes = existentes,
            usoPorCategoria = existentes.groupingBy { it.categoriaId }.eachCount(),
        )
    }

    suspend fun marcarContaPropria(chave: String, propria: Boolean) {
        if (propria) contaPropriaDao.definir(ContaPropria(chave)) else contaPropriaDao.remover(chave)
    }

    /** Grava os lançamentos escolhidos numa transação só; devolve quantos entraram (repetidos são ignorados). */
    suspend fun importarLancamentos(escolhas: List<EscolhaDeImportacao>): Int {
        val inseridos = database.withTransaction {
            val ids = dao.identificadoresExternos().toMutableSet()
            var n = 0
            for (e in escolhas) {
                val s = e.sugestao
                val linha = s.linha
                if (s.bloqueada || linha.identificador in ids) continue
                dao.inserirTransacao(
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

    /** Guarda, sem mostrar a ninguém, a categoria escolhida para o estabelecimento detectado. */
    suspend fun lembrarCategoria(estabelecimento: String, tipo: TipoTransacao, categoriaId: Long) {
        val chave = chaveDoEstabelecimento(estabelecimento)
        if (chave.isNotEmpty()) estabelecimentoDao.definir(EstabelecimentoCategoria(chave, tipo, categoriaId))
    }

    fun listarMetas(): Flow<List<Meta>> = metaDao.listarTodas()
    suspend fun salvarMeta(meta: Meta) = metaDao.inserir(meta)
    suspend fun atualizarMeta(meta: Meta) = metaDao.atualizar(meta)
    suspend fun excluirMeta(meta: Meta) = metaDao.excluir(meta)

    fun listarRecorrentes(): Flow<List<DespesaRecorrente>> = despesaRecorrenteDao.listarTodas()

    fun listarHistoricoOrcamentos(anoMes: String): Flow<List<Orcamento>> = orcamentoDao.listarHistoricoAteMes(anoMes)
    suspend fun buscarOrcamentoDoMes(categoriaId: Long, anoMes: String): Orcamento? = orcamentoDao.buscarPorCategoriaEMes(categoriaId, anoMes)
    suspend fun definirOrcamento(orcamento: Orcamento) = orcamentoDao.definir(orcamento)

    fun listarInvestimentos(): Flow<List<InvestimentoEntity>> = investimentoDao.listarTodos()
    suspend fun inserirInvestimento(investimento: InvestimentoEntity) = investimentoDao.inserir(investimento)
    suspend fun atualizarInvestimento(investimento: InvestimentoEntity) = investimentoDao.atualizar(investimento)
    suspend fun deletarInvestimento(investimento: InvestimentoEntity) = investimentoDao.deletar(investimento)

    /**
     * Desconta [valor] dos aportes [ids], do mais recente para o mais antigo. Tudo ou nada, e a partir do que está
     * gravado agora: a lista que a tela mostrava pode estar velha. Falha se o saldo não cobre [valor].
     */
    suspend fun resgatar(ids: List<Long>, valor: Double) {
        database.withTransaction {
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

    fun gastoPorCategoriaNoMes(anoMes: String): Flow<List<GastoCategoria>> = dao.gastoPorCategoriaNoMes(anoMes)

    companion object {
        @Volatile
        private var INSTANCE: FinancaRepository? = null

        /** Banco em que INSTANCE foi criada: um repositório sobre um banco já fechado não pode ser reaproveitado. */
        @Volatile
        private var BANCO: AppDatabase? = null

        fun getInstance(database: AppDatabase): FinancaRepository {
            val atual = INSTANCE
            if (atual != null && BANCO === database) return atual
            return synchronized(this) {
                val existente = INSTANCE
                if (existente != null && BANCO === database) {
                    existente
                } else {
                    FinancaRepository(database).also {
                        INSTANCE = it
                        BANCO = database
                    }
                }
            }
        }

        fun destruirInstancia() {
            INSTANCE = null
            BANCO = null
        }
    }
}
