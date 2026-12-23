package com.example.financacelular.telas.importar

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.ContextoDeImportacao
import com.example.financacelular.dominio.importacao.EscolhaDeImportacao
import com.example.financacelular.dominio.importacao.FormatoInvalido
import com.example.financacelular.dominio.importacao.ImportadorDeExtrato
import com.example.financacelular.dominio.importacao.LeitorDeExtrato
import com.example.financacelular.dominio.importacao.LinhaDoExtrato
import com.example.financacelular.dominio.importacao.ModeloDeExtrato
import com.example.financacelular.dominio.importacao.SugestaoDeImportacao
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.Categoria
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

data class ItemDeRevisao(
    val sugestao: SugestaoDeImportacao,
    val marcado: Boolean,
    val categoriaId: Long?,
    val categoriaAlterada: Boolean,
)

sealed interface EstadoImportacao {
    data object Carregando : EstadoImportacao
    data class Erro(val mensagem: String) : EstadoImportacao
    data class Revisao(
        val itens: List<ItemDeRevisao>,
        val categorias: List<Categoria>,
        val salvando: Boolean,
        /** Falha ao gravar (a revisão continua aberta para tentar de novo). */
        val mensagemDeErro: String? = null,
        /** Linhas do arquivo que não entraram: formato inválido ou identificador repetido. */
        val linhasIgnoradas: Int = 0,
        /** "Transferência entre minhas contas" está recalculando as sugestões: edições e gravação ficam bloqueadas. */
        val recalculando: Boolean = false,
    ) : EstadoImportacao {
        val selecionadas: Int get() = itens.count { it.marcado }

        /** Há algo marcado, não está gravando e toda linha marcada tem categoria. */
        val podeSalvar: Boolean
            get() = selecionadas > 0 && !salvando && !recalculando && itens.all { !it.marcado || it.categoriaId != null }
    }
    data class Concluido(val quantidade: Int) : EstadoImportacao
}

/**
 * Lê o extrato escolhido (a Uri fica no [SavedStateHandle] para a tela se refazer após recriação),
 * sugere categorias e grava os lançamentos marcados.
 */
class ImportarExtratoViewModel(
    private val salvo: SavedStateHandle,
    private val dados: Repositorios,
    private val classificador: () -> ModeloDeExtrato,
    private val abrirArquivo: (Uri) -> InputStream?
) : ViewModel() {

    private val _estado = MutableStateFlow<EstadoImportacao>(EstadoImportacao.Carregando)
    val estado: StateFlow<EstadoImportacao> = _estado.asStateFlow()

    private var importador: ImportadorDeExtrato? = null
    private var linhas: List<LinhaDoExtrato> = emptyList()
    private var contexto: ContextoDeImportacao? = null
    private var ignoradas = 0

    // Edições da pessoa, por identificador, reaplicadas quando as sugestões são recalculadas. Os mapas ficam no
    // SavedStateHandle, que guarda o conteúdo deles quando o Android encerra o processo.
    private val marcacoes: HashMap<String, Boolean> = mapaSalvo("marcacoes")
    private val categoriasEscolhidas: HashMap<String, Long> = mapaSalvo("categorias_escolhidas")

    init {
        carregar()
    }

    private fun <T> mapaSalvo(chave: String): HashMap<String, T> =
        salvo.get<HashMap<String, T>>(chave) ?: HashMap<String, T>().also { salvo[chave] = it }

    private fun carregar() {
        _estado.value = EstadoImportacao.Carregando
        viewModelScope.launch {
            try {
                val uri = Uri.parse(requireNotNull(salvo.get<String>(CHAVE_URI)))
                val bytes = withContext(Dispatchers.IO) {
                    abrirArquivo(uri)?.use { lerComLimite(it) }
                        ?: throw IllegalStateException("Arquivo ilegível")
                }
                val sugestoes = withContext(Dispatchers.Default) {
                    val leitura = LeitorDeExtrato.ler(bytes)
                    val modelo = classificador()
                    val novoImportador = ImportadorDeExtrato(modelo)
                    val novoContexto = dados.importacao.contextoDeImportacao()
                    // Identificador repetido: fica a primeira linha, as outras contam como ignoradas.
                    val vistos = HashSet<String>()
                    val unicas = leitura.linhas.filter { vistos.add(it.identificador) }
                    ignoradas = leitura.linhasInvalidas.size + (leitura.linhas.size - unicas.size)
                    importador = novoImportador
                    linhas = unicas
                    contexto = novoContexto
                    novoImportador.sugerir(unicas, novoContexto)
                }
                _estado.value = EstadoImportacao.Revisao(montar(sugestoes), contexto!!.categorias, salvando = false, linhasIgnoradas = ignoradas)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FormatoInvalido) {
                _estado.value = EstadoImportacao.Erro("Formatação do arquivo CSV inválida")
            } catch (e: Throwable) {
                // Inclui falhas de inicialização (regex/modelo): mostra mensagem em vez de derrubar o app.
                _estado.value = EstadoImportacao.Erro("Não foi possível ler o arquivo")
            }
        }
    }

    private fun montar(sugestoes: List<SugestaoDeImportacao>): List<ItemDeRevisao> = sugestoes.map { s ->
        val id = s.linha.identificador
        ItemDeRevisao(
            sugestao = s,
            marcado = !s.bloqueada && (marcacoes[id] ?: s.marcada),
            categoriaId = categoriasEscolhidas[id] ?: s.categoriaId,
            categoriaAlterada = id in categoriasEscolhidas,
        )
    }

    private fun revisao(): EstadoImportacao.Revisao? = _estado.value as? EstadoImportacao.Revisao

    private fun atualizarItem(indice: Int, f: (ItemDeRevisao) -> ItemDeRevisao) {
        val r = revisao() ?: return
        if (r.salvando || r.recalculando || indice !in r.itens.indices) return
        _estado.value = r.copy(itens = r.itens.mapIndexed { i, it -> if (i == indice) f(it) else it })
    }

    fun alternar(indice: Int) {
        val r = revisao() ?: return
        if (r.salvando || r.recalculando) return
        val item = r.itens.getOrNull(indice) ?: return
        if (item.sugestao.bloqueada) return
        val novo = !item.marcado
        marcacoes[item.sugestao.linha.identificador] = novo
        atualizarItem(indice) { it.copy(marcado = novo) }
    }

    fun escolherCategoria(indice: Int, categoriaId: Long) {
        val r = revisao() ?: return
        if (r.salvando || r.recalculando) return
        val item = r.itens.getOrNull(indice) ?: return
        categoriasEscolhidas[item.sugestao.linha.identificador] = categoriaId
        atualizarItem(indice) { it.copy(categoriaId = categoriaId, categoriaAlterada = true) }
    }

    /** Cria uma categoria do tipo da linha, deixa-a disponível na revisão e a escolhe nessa linha. */
    fun criarCategoria(indice: Int, nome: String, icone: String? = null) {
        val r = revisao() ?: return
        if (r.salvando || r.recalculando) return
        val item = r.itens.getOrNull(indice) ?: return
        val nomeTratado = nome.trim()
        if (nomeTratado.isEmpty()) return
        val tipo = item.sugestao.tipo
        val identificador = item.sugestao.linha.identificador
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { dados.categorias.salvarCategoria(Categoria(nome = nomeTratado, tipo = tipo, icone = icone)) }
                val nova = Categoria(id = id, nome = nomeTratado, tipo = tipo, icone = icone)
                categoriasEscolhidas[identificador] = id
                val atual = revisao() ?: return@launch
                _estado.value = atual.copy(
                    categorias = atual.categorias + nova,
                    itens = atual.itens.map {
                        if (it.sugestao.linha.identificador == identificador) it.copy(categoriaId = id, categoriaAlterada = true) else it
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                revisao()?.let { _estado.value = it.copy(mensagemDeErro = "Não foi possível criar a categoria") }
            }
        }
    }

    /** Grava (ou desfaz) "transferência entre minhas contas" para a contraparte da linha e recalcula as sugestões mantendo as edições. */
    fun marcarMinhaConta(indice: Int, propria: Boolean) {
        val r = revisao() ?: return
        if (r.salvando || r.recalculando) return
        val nome = r.itens.getOrNull(indice)?.sugestao?.estabelecimento ?: return
        val chave = chaveDoEstabelecimento(nome)
        // A regra nova vale para todas as linhas da contraparte: some a marcação manual delas.
        r.itens.filter { it.sugestao.estabelecimento?.let(::chaveDoEstabelecimento) == chave }
            .forEach { marcacoes.remove(it.sugestao.linha.identificador) }
        _estado.value = r.copy(recalculando = true, mensagemDeErro = null)
        viewModelScope.launch {
            try {
                // Só o cálculo das sugestões roda fora da Main; os mapas de edição são lidos na Main.
                val (novoContexto, sugestoes) = withContext(Dispatchers.Default) {
                    dados.importacao.marcarContaPropria(chave, propria)
                    val c = dados.importacao.contextoDeImportacao()
                    c to importador!!.sugerir(linhas, c)
                }
                contexto = novoContexto
                val atual = revisao() ?: return@launch
                _estado.value = atual.copy(itens = montar(sugestoes), categorias = novoContexto.categorias, recalculando = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                revisao()?.let { _estado.value = it.copy(recalculando = false, mensagemDeErro = "Não foi possível salvar a escolha") }
            }
        }
    }

    fun salvar() {
        val r = revisao() ?: return
        if (!r.podeSalvar) return
        _estado.value = r.copy(salvando = true, mensagemDeErro = null)
        val escolhas = r.itens.filter { it.marcado }.map {
            EscolhaDeImportacao(it.sugestao, it.categoriaId!!, it.categoriaAlterada)
        }
        viewModelScope.launch {
            try {
                val n = withContext(Dispatchers.IO) { dados.importacao.importarLancamentos(escolhas) }
                _estado.value = EstadoImportacao.Concluido(n)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estado.value = r.copy(salvando = false, mensagemDeErro = "Não foi possível importar os lançamentos")
            }
        }
    }

    companion object {
        val Fabrica = fabrica {
            val app = checkNotNull(this[APPLICATION_KEY])
            ImportarExtratoViewModel(createSavedStateHandle(), it.dados, it::classificador, app.contentResolver::openInputStream)
        }


        const val CHAVE_URI = "uri"
        internal const val LIMITE_DO_ARQUIVO = 5 * 1024 * 1024

        /** Lê no máximo [LIMITE_DO_ARQUIVO] bytes; um byte a mais já basta para recusar o arquivo. */
        internal fun lerComLimite(entrada: java.io.InputStream): ByteArray {
            val saida = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                saida.write(buffer, 0, n)
                if (saida.size() > LIMITE_DO_ARQUIVO) throw IllegalStateException("Arquivo grande demais")
            }
            return saida.toByteArray()
        }
    }
}
