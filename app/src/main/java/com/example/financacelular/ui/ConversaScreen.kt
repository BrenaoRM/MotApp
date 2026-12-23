package com.example.financacelular.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Perguntas
import com.example.financacelular.ia.conversa.Mensagem
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import java.text.NumberFormat
import java.time.LocalDate

/** Gasto do chat aberto na folha de edição; [indice] é a posição da mensagem na conversa. */
private class Rascunho(val indice: Int, val transacao: Transacao)

/** Conversa em tela inteira, sem a barra de navegação: só sai pela seta ou pelo voltar do sistema. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversaScreen(viewModel: AssistenteViewModel, aoVoltar: () -> Unit, aoVerLancamentos: () -> Unit) {
    // Coletar o estado mantém os dados que o chat lê atualizados enquanto a tela está aberta
    val estadoDosDados by viewModel.estado.collectAsStateWithLifecycle()
    val conversa by viewModel.conversa.collectAsStateWithLifecycle()
    val pensando by viewModel.pensando.collectAsStateWithLifecycle()
    val andamento by viewModel.andamento.collectAsStateWithLifecycle()
    val opcoes by viewModel.opcoes.collectAsStateWithLifecycle()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val cartoes by viewModel.cartoes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val estadoIa by GerenciadorDeModelo.estado.collectAsStateWithLifecycle()
    val iaNoChat = rememberIaNoChat(estadoIa)
    LaunchedEffect(estadoIa) { if (estadoIa is EstadoModelo.Pronto) viewModel.prepararModelo() }
    val formato = ValoresVisiveis.formato(remember { NumberFormat.getCurrencyInstance(LocalePtBr) })
    var mostrarIa by rememberSaveable { mutableStateOf(false) }
    var rascunho by remember { mutableStateOf<Rascunho?>(null) }
    var texto by rememberSaveable { mutableStateOf("") }
    var fontes by remember { mutableStateOf<List<Fato>?>(null) }
    var respostaErrada by remember { mutableStateOf<Int?>(null) }
    val lista = rememberLazyListState()
    val consultando = andamento?.consultando
    val parcial = andamento?.parcial.orEmpty()
    val esperando = pensando && conversa.lastOrNull()?.deUsuario == true
    // Entre a pergunta e o primeiro sinal da resposta aparece o "pensando…"
    val aPensar = esperando && consultando == null && parcial.isEmpty()
    // a frase em andamento entra no balão da resposta; antes da primeira frase, num balão próprio
    val parcialSolta = parcial.isNotEmpty() && esperando
    val mostrarOpcoes = !pensando && opcoes.isNotEmpty()
    val itensDaLista = conversa.size +
        listOf(aPensar, consultando != null, parcialSolta, mostrarOpcoes).count { it }
    LaunchedEffect(itensDaLista, conversa.lastOrNull()?.texto, parcial) {
        if (itensDaLista > 0) lista.animateScrollToItem(itensDaLista - 1)
    }
    val podeEnviar = texto.isNotBlank() && !pensando
    fun enviar() {
        if (!podeEnviar) return
        viewModel.perguntar(texto)
        texto = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            IconButton(onClick = aoVoltar, modifier = Modifier.size(Tamanho.toque).offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar")
            }
            Text(
                "Conversar",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (conversa.isNotEmpty()) {
                IconButton(onClick = viewModel::novaConversa, modifier = Modifier.size(Tamanho.toque)) {
                    Icon(
                        Icons.Outlined.Add, contentDescription = "Nova conversa",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (iaNoChat?.suportada == true) PilulaIaAvancada(estadoIa) { mostrarIa = true }
        }

        if (conversa.isEmpty()) {
            val nome = remember { viewModel.nomeDaPessoa().trim() }
            // as sugestões saem dos dados: refeitas quando eles chegam
            val sugestoes = remember(estadoDosDados) { viewModel.sugestoesIniciais() }
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RoxoHero, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(12.dp))
                    // Enquanto não se sabe a situação da IA, só o ícone: o convite não pisca para quem já a tem
                    if (iaNoChat?.convite?.semIa == true) {
                        ConviteSemIa(iaNoChat, estadoIa) { mostrarIa = true }
                    } else if (iaNoChat != null) {
                        Text(
                            if (nome.isEmpty()) "Oi" else "Oi, $nome",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            // Sem suporte à IA avançada, só os atalhos e as perguntas dos botões têm resposta
                            if (iaNoChat.suportada) "Pergunte o que quiser." else "Anote um gasto ou escolha uma pergunta.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            if (iaNoChat?.convite == ConviteDaIa.NOVA_VERSAO) {
                AvisoDeNovaVersao { mostrarIa = true }
                Spacer(Modifier.height(8.dp))
            }
            // Com a IA em uso, as sugestões dos dados; sem suporte, só o que o app responde sozinho; no convite, nenhuma
            when {
                iaNoChat == null || iaNoChat.convite?.semIa == true -> Unit
                !iaNoChat.suportada -> PerguntasEmBotoes(Perguntas.SUGESTOES_INICIAIS, viewModel::perguntar)
                else -> PerguntasEmBotoes(sugestoes, viewModel::perguntar)
            }
        } else {
            LazyColumn(
                state = lista,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                itemsIndexed(conversa) { i, m ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val aindaEscrevendo = i == conversa.lastIndex && !m.deUsuario && pensando
                        if (m.texto.isNotEmpty()) {
                            Balao(
                                m,
                                parcial = if (aindaEscrevendo) parcial else "",
                                aoTocar = m.fontes.takeIf { it.isNotEmpty() }?.let { f -> { fontes = f } },
                            )
                        }
                        if (m.gasto?.valorCentavos != null) {
                            CartaoDoGasto(
                                mensagem = m,
                                categorias = categorias,
                                formato = formato,
                                sugerir = viewModel::categoriaDoGasto,
                                aoRegistrar = { viewModel.registrarGasto(i, it) },
                                aoEditar = { rascunho = Rascunho(i, it) },
                            )
                        }
                        if (i == conversa.lastIndex && !m.deUsuario && !m.registrado && !pensando) {
                            NaoEraIsso(m.marcada) { respostaErrada = i }
                        }
                    }
                }
                if (consultando != null) item { AvisoDeConsulta(consultando) }
                if (parcialSolta) item { Balao(Mensagem(false, ""), parcial = parcial) }
                if (aPensar) item { BalaoPensando() }
                if (mostrarOpcoes) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            opcoes.forEach { o -> Pilula(o) { viewModel.perguntar(o) } }
                        }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp)
            ) {
                BasicTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(RoxoHero),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { enviar() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Mensagem" },
                    decorationBox = { campo ->
                        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            if (texto.isEmpty()) {
                                Text(
                                    "Mensagem",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            campo()
                        }
                    }
                )
            }
            Spacer(Modifier.width(8.dp))
            if (pensando) {
                IconButton(
                    onClick = viewModel::parar,
                    modifier = Modifier.size(52.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                ) {
                    Icon(
                        Icons.Outlined.Stop, contentDescription = "Parar", tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = { enviar() },
                    enabled = podeEnviar,
                    modifier = Modifier
                        .size(52.dp)
                        .background(if (podeEnviar) RoxoHero else RoxoHero.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Enviar", tint = CorSobreRoxo, modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    rascunho?.let { r ->
        BottomSheetEditarTransacao(
            transacao = r.transacao,
            categorias = categorias,
            cartoes = cartoes,
            nova = true,
            onDismiss = { rascunho = null },
            onSalvar = {
                viewModel.registrarGasto(r.indice, it)
                rascunho = null
            },
            onExcluir = { rascunho = null },
        )
    }
    if (mostrarIa) FolhaIaAvancada { mostrarIa = false }
    respostaErrada?.let { i ->
        FolhaNaoEraIsso(
            aoFechar = { respostaErrada = null },
            aoSalvar = {
                viewModel.naoEraIsso(i, it)
                respostaErrada = null
            },
        )
    }
    fontes?.let { f ->
        FolhaDeOndeVeio(
            fatos = f,
            aoFechar = { fontes = null },
            aoVerLancamentos = {
                fontes = null
                aoVerLancamentos()
            },
        )
    }
}

/** "De onde veio": os resultados que o app calculou e que a resposta usou. */
@Composable
private fun FolhaDeOndeVeio(fatos: List<Fato>, aoFechar: () -> Unit, aoVerLancamentos: () -> Unit) {
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha("De onde veio", aoFechar)
        fatos.forEach { fato ->
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    fato.frase.lines().forEach { Text(protegido(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        BotaoSecundario("Ver lançamentos", aoVerLancamentos, Modifier.fillMaxWidth())
    }
}

/** Discreto, embaixo da última resposta; depois de salvo vira "Anotado". */
@Composable
private fun NaoEraIsso(marcada: Boolean, aoTocar: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .offset(y = (-10).dp)
            .heightIn(min = Tamanho.toque)
            .then(if (marcada) Modifier else Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = aoTocar))
            .padding(horizontal = 6.dp)
    ) {
        Text(
            if (marcada) "Anotado" else "Não era isso",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Sugestão ou resposta pronta que a pessoa toca para enviar. */
@Composable
private fun Pilula(texto: String, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    Surface(
        onClick = aoTocar,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.heightIn(min = Tamanho.toque)
    ) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** O que o app está calculando para a resposta. */
@Composable
private fun AvisoDeConsulta(texto: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Box(Modifier.size(8.dp).background(RoxoHero, CircleShape))
        Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun rotuloDaData(data: LocalDate, hoje: LocalDate): String = when {
    data == hoje -> "hoje"
    data == hoje.minusDays(1) -> "ontem"
    else -> "%02d/%02d".format(data.dayOfMonth, data.monthValue) + if (data.year == hoje.year) "" else "/${data.year}"
}

/** Gasto anotado pelo chat: nada é gravado antes de "Registrar" (ou de salvar na folha). */
@Composable
private fun CartaoDoGasto(
    mensagem: Mensagem,
    categorias: List<Categoria>,
    formato: NumberFormat,
    sugerir: suspend (String) -> Categoria?,
    aoRegistrar: (Transacao) -> Unit,
    aoEditar: (Transacao) -> Unit,
) {
    val gasto = mensagem.gasto ?: return
    val centavos = gasto.valorCentavos ?: return
    // A categoria dita no pedido vence a sugestão
    val categoria by produceState<Categoria?>(null, gasto, categorias) {
        value = categorias.firstOrNull { it.id == gasto.categoriaId } ?: sugerir(gasto.descricao)
    }
    val data = gasto.data ?: LocalDate.now()
    fun transacao() = Transacao(
        valorCentavos = centavos,
        data = data,
        categoriaId = categoria?.id ?: 0L,
        tipo = TipoTransacao.DESPESA,
        descricao = gasto.descricao.ifEmpty { null },
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (!mensagem.registrado) {
                Text(
                    (categoria?.nome ?: "Sem categoria") + " · " + rotuloDaData(data, LocalDate.now()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(formato.format(centavos / 100.0), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(gasto.descricao.ifEmpty { "Gasto" }, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            if (mensagem.registrado) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.cores.textoGanho,
                        modifier = Modifier.size(Tamanho.iconePequeno + 2.dp)
                    )
                    Text("Gasto registrado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.cores.textoGanho)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Sem categoria sugerida ou sem descrição, "Registrar" abre a folha para completar
                    BotaoPrincipal(
                        "Registrar",
                        { if (categoria == null || gasto.descricao.isBlank()) aoEditar(transacao()) else aoRegistrar(transacao()) },
                        Modifier.weight(1f),
                    )
                    BotaoSecundario("Editar", { aoEditar(transacao()) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** O texto da resposta com a frase em andamento no fim: os números escondidos ganham fundo e vem o cursor. */
@Composable
private fun comParcial(texto: String, parcial: String): AnnotatedString {
    val fundo = MaterialTheme.colorScheme.surfaceVariant
    val apagado = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        append(texto)
        if (parcial.isEmpty()) return@buildAnnotatedString
        if (texto.isNotEmpty()) append(' ')
        val inicio = length
        append(parcial)
        var i = parcial.indexOf(ESCONDIDO)
        while (i >= 0) {
            addStyle(SpanStyle(color = apagado, background = fundo), inicio + i, inicio + i + ESCONDIDO.length)
            i = parcial.indexOf(ESCONDIDO, i + ESCONDIDO.length)
        }
        withStyle(SpanStyle(color = RoxoHero)) { append('▍') }
    }
}

private const val ESCONDIDO = "R$ …"

/** [aoTocar] = a resposta tem de onde vieram os números. */
@Composable
private fun Balao(m: Mensagem, parcial: String = "", aoTocar: (() -> Unit)? = null) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (m.deUsuario) Alignment.CenterEnd else Alignment.CenterStart) {
        val forma = if (m.deUsuario) RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
        Surface(
            shape = forma,
            color = if (m.deUsuario) RoxoHero else MaterialTheme.colorScheme.surface,
            border = if (m.deUsuario) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 300.dp)
                .then(if (aoTocar == null) Modifier else Modifier.clip(forma).clickable(onClickLabel = "De onde veio", onClick = aoTocar))
        ) {
            Text(
                if (m.deUsuario) AnnotatedString(m.texto) else comParcial(protegido(m.texto), protegido(parcial)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (m.deUsuario) CorSobreRoxo else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

/** "pensando…" no lugar da resposta, até a primeira frase chegar (ou a resposta do sistema atual). */
@Composable
private fun BalaoPensando() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                "pensando…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
