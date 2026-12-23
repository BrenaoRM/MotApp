package com.example.financacelular.telas.configuracoes

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.core.content.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.backup.AcessoDrive
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Conectar, trocar e desconectar: em qualquer ponto, os dados só vão para a conta que a pessoa escolheu. */
@RunWith(AndroidJUnit4::class)
class ContaDriveViewModelTest : TesteComBancoDoApp() {
    private val antiga = "a@example.com"
    private val nova = "b@example.com"
    private val autorizacao = AutorizacaoDeMentira()
    private val nuvem = NuvemDeMentira()
    private val login = LoginDeMentira(ResultadoLogin.Conta(nova))
    private val lojas = mutableListOf<ViewModelStore>()
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).get() }
    private val prefs get() = ContaDrive.prefs(app)
    private val aRevogar get() = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, null).orEmpty()
    private val preferencias get() = Conteiner.de(app).preferencias

    /** Uma Activity nova: a anterior, se houver, é encerrada com o que estivesse fazendo. */
    private fun abrir(): ContaDriveViewModel {
        lojas.forEach { it.clear() }
        val loja = ViewModelStore().also { lojas += it }
        val fabrica = viewModelFactory { initializer { ContaDriveViewModel(app, preferencias, autorizacao, nuvem, login) } }
        return ViewModelProvider(loja, fabrica)[ContaDriveViewModel::class.java]
    }

    private fun conectadaEm(conta: String) = prefs.edit(commit = true) {
        putString(ContaDrive.EMAIL, conta)
        putString(ContaDrive.ULTIMA_DATA_BACKUP, "01/12/2026 às 02:00")
    }

    private fun comDadosNoAparelho() = runBlocking {
        repo.cartoes.salvarCartao(CartaoEntity(nome = "Cartão", diaFechamento = 10, diaVencimento = 17))
    }

    private fun esperar(oQue: String, condicao: () -> Boolean) = runBlocking {
        try {
            withTimeout(20_000) { while (!condicao()) delay(10) }
        } catch (e: TimeoutCancellationException) {
            throw AssertionError("não aconteceu: $oQue", e)
        }
    }

    private fun ContaDriveViewModel.esperarMensagem(texto: String) = try {
        esperar(texto) { statusBackupMessage == texto }
    } catch (_: AssertionError) {
        assertEquals(texto, statusBackupMessage)
    }

    private fun pedeConsentimento() {
        val tela = PendingIntent.getActivity(app, 0, Intent(app, Activity::class.java), PendingIntent.FLAG_IMMUTABLE)
        autorizacao.aoPedir = { AcessoDrive(null, consentimento = tela.intentSender) }
    }

    private fun assertContinuaNaAntiga() {
        assertEquals(antiga, ContaDrive.email(app))
        assertEquals("01/12/2026 às 02:00", prefs.getString(ContaDrive.ULTIMA_DATA_BACKUP, null))
        assertEquals("nada foi enviado", emptyList<String>(), nuvem.enviados)
    }

    private fun temporarios() = app.cacheDir.list().orEmpty()
        .filter { it.startsWith(BackupManager.PREFIXO_ENVIO) || it.startsWith(BackupManager.PREFIXO_NUVEM) }

    @After
    fun limpar() {
        lojas.forEach { it.clear() }
        // Um envio cancelado ainda pode estar soltando a trava, que vale para o processo inteiro
        esperar("trava solta") { !ContaDrive.trava.isLocked }
        RestauroBanco.telaPrecisaReabrir = false
        prefs.edit(commit = true) { clear() }
    }

    @Test
    fun conectarContaSemBackupEnviaOsDadosEConcluiAsBoasVindas() {
        val viewModel = abrir()

        viewModel.sincronizarOuEntrarGoogle(activity)

        viewModel.esperarMensagem("Conta conectada")
        assertEquals(nova, ContaDrive.email(app))
        assertEquals(nova, viewModel.emailUtilizador)
        assertTrue(viewModel.estaLogadoGoogle)
        assertEquals(listOf("token de $nova"), nuvem.enviados)
        assertEquals(prefs.getString(ContaDrive.ULTIMA_DATA_BACKUP, null), viewModel.ultimaDataBackup)
        assertTrue(preferencias.boasVindasConcluidas.value)
        assertEquals(emptyList<String>(), temporarios())
    }

    @Test
    fun trocarParaContaComBackupPerguntaAntesDeMexerEmQualquerCoisa() {
        conectadaEm(antiga)
        comDadosNoAparelho()
        nuvem.backup = byteArrayOf(1)
        val viewModel = abrir()

        viewModel.sincronizarOuEntrarGoogle(activity)
        esperar("a pergunta") { viewModel.escolhaBackup != null }
        assertEquals(nova, viewModel.escolhaBackup!!.conta)
        assertContinuaNaAntiga()

        viewModel.manterDadosDoAparelho()
        viewModel.esperarMensagem("Conta conectada")
        assertEquals("os dados vão para a conta nova", listOf("token de $nova"), nuvem.enviados)
        assertEquals(nova, ContaDrive.email(app))
        assertEquals("só a antiga perde a permissão", listOf(antiga), autorizacao.revogadas)
    }

    @Test
    fun restaurarODaContaNovaSoTrocaAContaJuntoComOBanco() {
        conectadaEm(antiga)
        comDadosNoAparelho()
        val copia = (runBlocking { BackupManager.prepararEnvio(app, antiga) } as BackupManager.Envio.Pronto).copia
        nuvem.backup = copia.readBytes()
        copia.delete()
        val viewModel = abrir()
        viewModel.sincronizarOuEntrarGoogle(activity)
        esperar("a pergunta") { viewModel.escolhaBackup != null }

        viewModel.restaurarBackupDaContaNova()

        esperar("o reinício") { RestauroBanco.telaPrecisaReabrir }
        assertContinuaNaAntiga()
        assertEquals(nova, prefs.getString(ContaDrive.RESTAURO_CONTA, null))
        RestauroBanco.concluirPendente(app)
        assertEquals(nova, ContaDrive.email(app))
        assertEquals("a antiga perde a permissão depois do reinício", setOf(antiga), aRevogar)
        assertEquals("restaurar não envia nada", emptyList<String>(), nuvem.enviados)
    }

    @Test
    fun cancelarAEscolhaMantemAContaETiraAPermissaoDaNova() {
        conectadaEm(antiga)
        comDadosNoAparelho()
        nuvem.backup = byteArrayOf(1)
        val viewModel = abrir()
        viewModel.sincronizarOuEntrarGoogle(activity)
        esperar("a pergunta") { viewModel.escolhaBackup != null }

        viewModel.cancelarEscolhaBackup()

        viewModel.esperarMensagem("Nada foi alterado")
        assertNull(viewModel.escolhaBackup)
        assertContinuaNaAntiga()
        assertEquals(listOf(nova), autorizacao.revogadas)
        assertEquals("a cópia baixada foi apagada", emptyList<String>(), temporarios())
    }

    @Test
    fun envioQueFalhaNaoTrocaAConta() {
        conectadaEm(antiga)
        nuvem.aoEnviar = { false }
        val viewModel = abrir()

        viewModel.sincronizarOuEntrarGoogle(activity)

        viewModel.esperarMensagem("Falha ao enviar o backup")
        esperar("a permissão da nova sai") { autorizacao.revogadas == listOf(nova) }
        assertContinuaNaAntiga()
        assertEquals(antiga, viewModel.emailUtilizador)
    }

    @Test
    fun tokenDeOutraContaNaoRecebeOsDados() {
        conectadaEm(antiga)
        autorizacao.aoPedir = { AcessoDrive("token", email = "intrusa@example.com") }
        val viewModel = abrir()

        viewModel.realizarBackupNaNuvem(activity)

        viewModel.esperarMensagem("Use a conta $antiga")
        esperar("a outra perde a permissão") { autorizacao.revogadas == listOf("intrusa@example.com") }
        assertContinuaNaAntiga()
    }

    @Test
    fun umaTravaSoParaTodosOsFluxos() {
        conectadaEm(antiga)
        val rede = CompletableDeferred<Boolean>()
        nuvem.aoEnviar = { rede.await() }
        val viewModel = abrir()
        viewModel.realizarBackupNaNuvem(activity)
        viewModel.esperarMensagem("Enviando para o Google Drive...")

        viewModel.sincronizarOuEntrarGoogle(activity)
        viewModel.restaurarBackupDaNuvem(activity)
        viewModel.realizarBackupNaNuvem(activity)
        viewModel.desconectarGoogle()

        assertEquals("nenhum outro fluxo começou", "Enviando para o Google Drive...", viewModel.statusBackupMessage)
        assertEquals(antiga, viewModel.emailUtilizador)
        rede.complete(true)
        viewModel.esperarMensagem("Backup enviado")
        assertEquals(listOf("token de $antiga"), nuvem.enviados)
        assertEquals(emptyList<String>(), autorizacao.revogadas)
    }

    @Test
    fun consentimentoSeguraATravaETerminaNaContaPedida() {
        conectadaEm(antiga)
        pedeConsentimento()
        val viewModel = abrir()
        viewModel.sincronizarOuEntrarGoogle(activity)
        esperar("o pedido") { viewModel.pedidoAutorizacaoDrive != null }
        viewModel.limparPedidoAutorizacao()

        viewModel.desconectarGoogle()
        assertEquals("a tela do Google está aberta", antiga, viewModel.emailUtilizador)

        autorizacao.aoLerConsentimento = { AcessoDrive("token de $nova", email = nova) }
        viewModel.aoReceberResultadoAutorizacaoDrive(activity, Intent())
        viewModel.esperarMensagem("Conta conectada")
        assertEquals(nova, ContaDrive.email(app))
        assertEquals(listOf("token de $nova"), nuvem.enviados)
    }

    @Test
    fun consentimentoRecusadoSoltaATrava() {
        conectadaEm(antiga)
        pedeConsentimento()
        val viewModel = abrir()
        viewModel.realizarBackupNaNuvem(activity)
        esperar("o pedido") { viewModel.pedidoAutorizacaoDrive != null }
        autorizacao.aoLerConsentimento = { throw ApiException(Status.RESULT_CANCELED) }

        viewModel.aoReceberResultadoAutorizacaoDrive(activity, Intent())

        viewModel.esperarMensagem("Permissão do Drive negada")
        assertContinuaNaAntiga()
        var rodou = false
        viewModel.comTrava { rodou = true }
        assertTrue("a trava soltou", rodou)
    }

    @Test
    fun recriadoComOConsentimentoAbertoNaoAdotaConta() {
        conectadaEm(antiga)
        pedeConsentimento()
        val anterior = abrir()
        anterior.sincronizarOuEntrarGoogle(activity)
        esperar("o pedido") { anterior.pedidoAutorizacaoDrive != null }

        val depois = abrir()
        autorizacao.aoLerConsentimento = { AcessoDrive("token de $nova", email = nova) }
        depois.aoReceberResultadoAutorizacaoDrive(activity, Intent())

        assertEquals("Permissão do Drive negada", depois.statusBackupMessage)
        assertEquals(antiga, depois.emailUtilizador)
        assertContinuaNaAntiga()
    }

    @Test
    fun recriadoNoMeioDoEnvioDaTrocaContinuaNaContaAntiga() {
        conectadaEm(antiga)
        var enviando = false
        nuvem.aoEnviar = { enviando = true; awaitCancellation() }
        abrir().sincronizarOuEntrarGoogle(activity)
        esperar("o envio") { enviando }

        val depois = abrir()

        assertEquals(antiga, depois.emailUtilizador)
        assertContinuaNaAntiga()
        esperar("a cópia do banco sai do cache") { temporarios().isEmpty() }
        nuvem.aoEnviar = { true }
        depois.realizarBackupNaNuvem(activity)
        depois.esperarMensagem("Backup enviado")
        assertEquals(listOf("token de $antiga"), nuvem.enviados)
    }

    @Test
    fun recriadoComAPerguntaAbertaNadaMuda() {
        conectadaEm(antiga)
        comDadosNoAparelho()
        nuvem.backup = byteArrayOf(1)
        val anterior = abrir()
        anterior.sincronizarOuEntrarGoogle(activity)
        esperar("a pergunta") { anterior.escolhaBackup != null }

        val depois = abrir()

        assertNull(depois.escolhaBackup)
        depois.manterDadosDoAparelho()
        assertEquals("sem pergunta não há o que confirmar", "", depois.statusBackupMessage)
        assertContinuaNaAntiga()
    }

    @Test
    fun desconectarSemRedeAvisaEOSegundoToqueDeixaARevogacaoParaDepois() {
        conectadaEm(antiga)
        preferencias.concluirBoasVindas()
        autorizacao.revoga = false
        val viewModel = abrir()

        viewModel.desconectarGoogle()
        viewModel.esperarMensagem("Sem internet. Toque de novo para desconectar")
        assertContinuaNaAntiga()

        viewModel.desconectarGoogle()
        viewModel.esperarMensagem("Desconectado. A permissão será retirada do Google assim que houver conexão")
        assertEquals("", ContaDrive.email(app))
        assertFalse(viewModel.estaLogadoGoogle)
        assertNull(prefs.getString(ContaDrive.ULTIMA_DATA_BACKUP, null))
        assertEquals(setOf(antiga), aRevogar)
        assertTrue("desligar a conta não volta às boas-vindas", preferencias.boasVindasConcluidas.value)

        autorizacao.revoga = true
        abrir()
        esperar("a revogação ao reabrir") { aRevogar.isEmpty() }
        assertEquals(listOf(antiga), autorizacao.revogadas)
    }

    @Test
    fun aFabricaDoAppAbreComAContaGravada() {
        conectadaEm(antiga)

        val viewModel = tela(ContaDriveViewModel::class.java, ContaDriveViewModel.Fabrica)

        assertEquals(antiga, viewModel.emailUtilizador)
        assertEquals("01/12/2026 às 02:00", viewModel.ultimaDataBackup)
    }
}
