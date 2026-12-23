package com.example.financacelular.telas.configuracoes

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.BancoCorrompido
import com.example.financacelular.data.backup.AcessoDrive
import com.example.financacelular.data.backup.AutorizacaoDrive
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.backup.BackupNaNuvem
import com.example.financacelular.data.backup.GoogleDriveService
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.backup.RevogacoesPendentes
import com.example.financacelular.data.backup.contaConfere
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import com.example.financacelular.data.temDadosLocais
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val MENSAGEM_EXPORT_FALHOU = "Falha ao enviar o backup"
private const val MENSAGEM_ERRO_INESPERADO = "Algo deu errado. Confira o espaço livre e tente de novo"
private const val TAG = "ContaDriveViewModel"

private enum class AcaoPendenteDrive { BACKUP, RESTAURAR, SINCRONIZAR }

/**
 * Conta Google e backup no Drive, com a tela aberta: conectar, trocar, desconectar, enviar e restaurar. Uma instância
 * por Activity, dividida entre as boas-vindas e as Configurações: a trava [processando] é uma só para todos os fluxos.
 */
class ContaDriveViewModel(
    application: Application,
    private val preferencias: PreferenciasDoApp,
    private val autorizacao: AutorizacaoDrive,
    private val nuvem: BackupNaNuvem,
    private val login: LoginGoogle
) : AndroidViewModel(application) {

    /** E-mail da conta, data do último backup e pendências do Drive: fora do backup do Android (ver ContaDrive). */
    private val contaPrefs: SharedPreferences = ContaDrive.prefs(application)
    private val revogacoes = RevogacoesPendentes(application, autorizacao)

    var estaLogadoGoogle: Boolean by mutableStateOf(false)
        private set
    var statusBackupMessage: String by mutableStateOf("")
        private set
    /** Se [statusBackupMessage] é um erro (aviso coral). */
    var statusBackupErro: Boolean by mutableStateOf(false)
        private set

    private fun status(texto: String, erro: Boolean = false) {
        statusBackupErro = erro
        statusBackupMessage = texto
    }
    var emailUtilizador: String by mutableStateOf("")
        private set
    var ultimaDataBackup: String by mutableStateOf("Nunca")
        private set
    var pedidoAutorizacaoDrive: IntentSenderRequest? by mutableStateOf(null)
        private set
    var escolhaBackup: EscolhaBackup? by mutableStateOf(null)
        private set

    /** O arquivo de dados foi danificado e recriado vazio; o backup automático fica parado até a pessoa resolver. */
    var bancoDanificado: Boolean by mutableStateOf(BancoCorrompido.marcado(application))
        private set
    // Campo, e não lambda solta: as preferências guardam o ouvinte só por referência fraca
    private val ouvinteDoBancoDanificado = SharedPreferences.OnSharedPreferenceChangeListener { _, chave ->
        if (chave == ContaDrive.BANCO_CORROMPIDO) bancoDanificado = BancoCorrompido.marcado(application)
    }

    /** Com conta, avisa a cada abertura até resolver; sem conta não há backup a restaurar, e uma vez basta. */
    fun deveAvisarBancoDanificado(): Boolean {
        if (!bancoDanificado) return false
        if (estaLogadoGoogle) return true
        if (contaPrefs.getBoolean(ContaDrive.BANCO_CORROMPIDO_AVISADO, false)) return false
        contaPrefs.edit { putBoolean(ContaDrive.BANCO_CORROMPIDO_AVISADO, true) }
        return true
    }

    override fun onCleared() = contaPrefs.unregisterOnSharedPreferenceChangeListener(ouvinteDoBancoDanificado)

    private var acaoPendente: AcaoPendenteDrive? = null
    /** Conta para a qual o consentimento do Drive foi pedido (ainda não gravada como conectada). */
    private var contaPendente: String? = null
    /** Há conectar/trocar/desconectar em andamento. */
    private var processando = false
    /** A tela de consentimento do Google está aberta: a trava só solta quando o resultado chegar. */
    private var aguardandoConsentimento = false
    /** A última tentativa de desconectar falhou ao revogar; o próximo toque desconecta mesmo assim. */
    private var desconexaoForcavel = false

    init {
        contaPrefs.registerOnSharedPreferenceChangeListener(ouvinteDoBancoDanificado)
        val emailSalvo = contaPrefs.getString(ContaDrive.EMAIL, "") ?: ""
        if (emailSalvo.isNotBlank()) {
            emailUtilizador = emailSalvo
            estaLogadoGoogle = true
        }

        ultimaDataBackup = contaPrefs.getString(ContaDrive.ULTIMA_DATA_BACKUP, "Nunca") ?: "Nunca"

        if (contaPrefs.getBoolean(ContaDrive.RESTAURO_REVERTIDO, false)) {
            contaPrefs.edit { putBoolean(ContaDrive.RESTAURO_REVERTIDO, false) }
            status("Backup não abriu. Dados mantidos", erro = true)
        } else if (contaPrefs.getBoolean(ContaDrive.RESTAURO_FALHOU, false)) {
            contaPrefs.edit { putBoolean(ContaDrive.RESTAURO_FALHOU, false) }
            status("Falha ao restaurar o backup", erro = true)
        }
        // Revogações que falharam ou ficaram para depois do reinício
        viewModelScope.launch { revogacoes.tentarDeNovo() }
    }

    fun limparPedidoAutorizacao() {
        pedidoAutorizacaoDrive = null
    }

    private fun registarBackupRealizado() {
        val dataFormatada = ContaDrive.agoraFormatado()
        ultimaDataBackup = dataFormatada
        contaPrefs.edit { putString(ContaDrive.ULTIMA_DATA_BACKUP, dataFormatada) }
    }

    /**
     * Roda uma ação de Drive com a trava de conta. Se ela pediu consentimento ao usuário, a trava
     * continua ligada até aoReceberResultadoAutorizacaoDrive terminar o fluxo.
     */
    internal fun comTrava(bloco: suspend () -> Unit) {
        if (processando || escolhaBackup != null) return
        processando = true
        executarComTrava(bloco)
    }

    /**
     * Com a trava já ligada: roda [bloco] e a solta no fim. Um erro que ninguém tratou (armazenamento
     * cheio, por exemplo) vira mensagem em vez de fechar o app.
     */
    private fun executarComTrava(bloco: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                bloco()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Falha no fluxo de backup", e)
                status(MENSAGEM_ERRO_INESPERADO, erro = true)
            } finally {
                if (!aguardandoConsentimento) processando = false
            }
        }
    }

    fun realizarBackupNaNuvem(activity: Activity) = comTrava {
        status("Preparando o backup local...")
        val conta = emailUtilizador
        val envio = BackupManager.prepararEnvio(getApplication(), conta)
        if (envio is BackupManager.Envio.Falhou || envio is BackupManager.Envio.ContaMudou) {
            status(MENSAGEM_EXPORT_FALHOU, erro = true)
            return@comTrava
        }

        val accessToken = obterAccessTokenDrive(activity, AcaoPendenteDrive.BACKUP, conta)
        if (accessToken == null) {
            (envio as? BackupManager.Envio.Pronto)?.copia?.delete()
            return@comTrava
        }
        continuarBackupComToken(accessToken, conta, envio)
    }

    fun sincronizarOuEntrarGoogle(activity: Activity) = comTrava {
        val conta = contaEscolhida(activity) ?: return@comTrava
        if (conta.equals(emailUtilizador, ignoreCase = true)) return@comTrava status("Essa conta já está conectada")
        status("Verificando o Google Drive...")
        val accessToken = obterAccessTokenDrive(activity, AcaoPendenteDrive.SINCRONIZAR, conta) ?: return@comTrava
        executarFluxoInteligenteDrive(accessToken, conta)
    }

    /** A conta só é gravada como conectada depois que o Drive dela for autorizado (ver confirmarConta). */
    private suspend fun contaEscolhida(activity: Activity): String? {
        when (val resultado = login.escolherConta(activity)) {
            is ResultadoLogin.Conta -> return resultado.email
            ResultadoLogin.Cancelado -> status("Login cancelado")
            ResultadoLogin.SemContaNoCelular -> status("Adicione uma conta Google no celular", erro = true)
            ResultadoLogin.ContaNaoIdentificada -> status("Não foi possível identificar a conta Google", erro = true)
            ResultadoLogin.Falhou -> status("Não foi possível entrar", erro = true)
        }
        return null
    }

    /**
     * Conecta [conta] sem apagar nada antes da hora: o backup dela é baixado para um arquivo
     * temporário e, se este aparelho também tem dados, quem decide é o usuário (EscolhaBackup).
     */
    private suspend fun executarFluxoInteligenteDrive(accessToken: String, conta: String) {
        status("Procurando backup na nuvem...")
        val temporario = try {
            BackupManager.novoTemporario(getApplication(), BackupManager.PREFIXO_NUVEM)
        } catch (e: IOException) {
            abandonarConta(conta)
            throw e
        }

        when (nuvem.baixarBackup(accessToken, temporario)) {
            GoogleDriveService.ResultadoDownload.ERRO -> {
                temporario.delete()
                status("Sem acesso ao Google Drive", erro = true)
                abandonarConta(conta)
            }
            GoogleDriveService.ResultadoDownload.SEM_BACKUP -> {
                temporario.delete()
                // Sem backup na nuvem não há o que sobrescrever, mesmo com o banco marcado como danificado
                conectarEnviandoDadosDoAparelho(accessToken, conta, aceitaCorrompido = true)
            }
            GoogleDriveService.ResultadoDownload.BAIXADO -> {
                escolherOuAplicar(accessToken, conta, temporario)
            }
        }
    }

    /** Banco danificado e recriado vazio também pergunta: a pessoa pode ter pedido só um backup. */
    internal suspend fun escolherOuAplicar(accessToken: String, conta: String, baixado: File) {
        val temDados = temDadosLocais(getApplication())
        val danificado = BancoCorrompido.marcado(getApplication())
        if (temDados || danificado) {
            status("")
            escolhaBackup = EscolhaBackup(conta, accessToken, baixado, danificado)
        } else {
            aplicarBackupDaNuvem(conta, baixado)
        }
    }

    private suspend fun conectarEnviandoDadosDoAparelho(accessToken: String, conta: String, aceitaCorrompido: Boolean) {
        val context = getApplication<Application>()
        status("A configurar backup automático...")
        val bancoExiste = AppDatabase.existe(context)
        val mesmaConta = conta.equals(emailUtilizador, ignoreCase = true)
        val envio = BackupManager.prepararEnvio(context, emailUtilizador, aceitaCorrompido)
        val ficheiroBackup = (envio as? BackupManager.Envio.Pronto)?.copia
        if (ficheiroBackup == null && (bancoExiste || envio !is BackupManager.Envio.Falhou)) {
            status(MENSAGEM_EXPORT_FALHOU, erro = true)
            abandonarConta(conta)
            return
        }
        if (ficheiroBackup != null) {
            val enviou = try {
                nuvem.uploadBackup(accessToken, ficheiroBackup)
            } finally {
                ficheiroBackup.delete()
            }
            if (!enviou) {
                status(MENSAGEM_EXPORT_FALHOU, erro = true)
                abandonarConta(conta)
                return
            }
        }
        confirmarConta(conta)
        if (ficheiroBackup != null) {
            registarBackupRealizado()
            // O que está no aparelho agora é o que vale: o backup automático volta a funcionar
            contaPrefs.edit(commit = true) { remove(ContaDrive.BANCO_CORROMPIDO) }
        }
        preferencias.concluirBoasVindas()
        status(if (mesmaConta) "Backup enviado" else "Conta conectada")
    }

    /**
     * Troca o banco local pelo backup baixado (validação, troca sob trava e `.bak` ficam em
     * [RestauroBanco], que também adota [conta] quando o banco novo abre). Nada de rede depois da troca: o
     * app reinicia logo em seguida e as revogações ficam para depois do reinício ([RevogacoesPendentes]).
     */
    internal suspend fun aplicarBackupDaNuvem(conta: String, baixado: File) {
        val context = getApplication<Application>()
        status("Backup encontrado! Restaurando dados...")

        val resultado = ContaDrive.trava.withLock {
            withContext(Dispatchers.IO) { RestauroBanco.restaurar(context, baixado, conta) }
        }
        when (resultado) {
            RestauroBanco.Resultado.INVALIDO -> {
                status("Backup da nuvem incompatível", erro = true)
                abandonarConta(conta)
            }
            RestauroBanco.Resultado.FALHOU -> {
                status("Falha ao restaurar o backup", erro = true)
                contaPrefs.edit(commit = true) { putBoolean(ContaDrive.RESTAURO_FALHOU, true) }
                if (!conta.equals(emailUtilizador, ignoreCase = true)) revogacoes.adiar(conta)
            }
            RestauroBanco.Resultado.OK -> preferencias.concluirBoasVindas()
        }
        if (resultado.reabreATela) reiniciarApp(context)
    }

    /**
     * Grava [conta] como a conectada. A gravação vem antes da revogação da antiga (que depende de
     * rede), para o app nunca ficar com o banco de uma conta e o e-mail de outra. Revogação que
     * falha vai para a lista de pendentes ([RevogacoesPendentes]) e é tentada de novo ao abrir o app.
     */
    private suspend fun confirmarConta(conta: String) {
        val anterior = emailUtilizador
        val mudou = !anterior.equals(conta, ignoreCase = true)
        contaPrefs.edit(commit = true) {
            putString(ContaDrive.EMAIL, conta)
            if (mudou) remove(ContaDrive.ULTIMA_DATA_BACKUP)
        }
        // A conta que acabou de ser adotada não pode ficar na lista de revogações pendentes
        revogacoes.tirarDaLista(conta)
        emailUtilizador = conta
        estaLogadoGoogle = true
        if (mudou) ultimaDataBackup = "Nunca"
        if (mudou && anterior.isNotBlank()) revogacoes.revogarOuAdiar(anterior)
    }

    /** A conta nova não foi adotada: tira a permissão que acabou de ganhar (a conectada atual não mexe). */
    private suspend fun abandonarConta(conta: String) {
        if (!conta.equals(emailUtilizador, ignoreCase = true)) revogacoes.revogarOuAdiar(conta)
    }

    fun manterDadosDoAparelho() {
        val escolha = escolhaBackup ?: return
        escolhaBackup = null
        processando = true
        executarComTrava {
            escolha.arquivo.delete()
            conectarEnviandoDadosDoAparelho(escolha.token, escolha.conta, aceitaCorrompido = escolha.bancoDanificado)
        }
    }

    fun restaurarBackupDaContaNova() {
        val escolha = escolhaBackup ?: return
        escolhaBackup = null
        processando = true
        executarComTrava { aplicarBackupDaNuvem(escolha.conta, escolha.arquivo) }
    }

    fun cancelarEscolhaBackup() {
        val escolha = escolhaBackup ?: return
        escolhaBackup = null
        escolha.arquivo.delete()
        status("Nada foi alterado")
        viewModelScope.launch { abandonarConta(escolha.conta) }
    }

    /**
     * Desconecta a conta: tira a permissão no Google e só então limpa o app. Os dados do aparelho
     * e o backup que já está no Drive não são tocados. Sem rede, nada muda.
     */
    fun desconectarGoogle() {
        val conta = emailUtilizador
        if (conta.isBlank() || processando) return
        processando = true
        executarComTrava {
            status("A desconectar...")
            // Se a permissão já foi retirada pela conta Google, não há o que revogar e o app não pode ficar preso
            val revogada = autorizacao.revogar(conta) || autorizacao.jaRetirada(conta)
            var permissaoOrfa = false
            if (!revogada) {
                if (!desconexaoForcavel) {
                    desconexaoForcavel = true
                    status("Sem internet. Toque de novo para desconectar", erro = true)
                    return@executarComTrava
                }
                permissaoOrfa = true
            }
            desconexaoForcavel = false
            login.esquecer()
            contaPrefs.edit(commit = true) {
                remove(ContaDrive.EMAIL)
                remove(ContaDrive.ULTIMA_DATA_BACKUP)
            }
            if (permissaoOrfa) revogacoes.adiar(conta)
            emailUtilizador = ""
            estaLogadoGoogle = false
            ultimaDataBackup = "Nunca"
            status(
                if (permissaoOrfa) {
                    "Desconectado. A permissão será retirada do Google assim que houver conexão"
                } else {
                    "Conta desconectada. Seus dados continuam neste aparelho"
                }
            )
        }
    }

    /**
     * O token precisa ser da conta pedida: confere pelo resultado do Google e, se ele não traz
     * e-mail, pelo dono do token no Drive. Se nada diz de quem é, vale o que foi fixado no pedido.
     */
    private suspend fun recusarSeForDeOutraConta(acesso: AcessoDrive, conta: String): Boolean {
        val dono = acesso.email ?: acesso.token?.let { nuvem.emailDoToken(it) }
        if (contaConfere(dono, conta)) return false
        status("Use a conta $conta", erro = true)
        dono?.let { abandonarConta(it) }
        return true
    }

    fun restaurarBackupDaNuvem(activity: Activity) = comTrava {
        status("A contactar o Google Drive...")
        val accessToken = obterAccessTokenDrive(activity, AcaoPendenteDrive.RESTAURAR) ?: return@comTrava
        continuarRestauroComToken(accessToken)
    }

    fun aoReceberResultadoAutorizacaoDrive(activity: Activity, dataIntent: Intent?) {
        pedidoAutorizacaoDrive = null
        val acao = acaoPendente
        acaoPendente = null
        val conta = contaPendente ?: emailUtilizador
        contaPendente = null
        aguardandoConsentimento = false

        if (dataIntent == null || acao == null || conta.isBlank()) {
            status("Permissão do Drive negada", erro = true)
            processando = false
            return
        }

        // Se o fluxo abrir o sheet de escolha, escolhaBackup já impede outra ação
        executarComTrava {
            try {
                val acesso = autorizacao.lerConsentimento(activity, dataIntent)
                val token = acesso.token
                if (token == null) {
                    status("Permissão do Drive negada", erro = true)
                    return@executarComTrava
                }
                if (recusarSeForDeOutraConta(acesso, conta)) return@executarComTrava

                when (acao) {
                    AcaoPendenteDrive.BACKUP ->
                        continuarBackupComToken(token, conta, BackupManager.prepararEnvio(getApplication(), conta))
                    AcaoPendenteDrive.RESTAURAR -> continuarRestauroComToken(token)
                    AcaoPendenteDrive.SINCRONIZAR -> executarFluxoInteligenteDrive(token, conta)
                }
            } catch (e: ApiException) {
                Log.e(TAG, "Permissão do Drive negada", e)
                status("Permissão do Drive negada", erro = true)
            }
        }
    }

    private suspend fun continuarBackupComToken(accessToken: String, conta: String, envio: BackupManager.Envio) {
        val ficheiroBackup = when (envio) {
            is BackupManager.Envio.Pronto -> envio.copia
            // Banco recriado depois de um estrago: baixa o backup e pergunta em vez de sobrescrever
            BackupManager.Envio.BancoCorrompido -> return executarFluxoInteligenteDrive(accessToken, conta)
            else -> return status(MENSAGEM_EXPORT_FALHOU, erro = true)
        }
        status("Enviando para o Google Drive...")
        val sucesso = try {
            nuvem.uploadBackup(accessToken, ficheiroBackup)
        } finally {
            ficheiroBackup.delete()
        }
        if (sucesso) {
            registarBackupRealizado()
            preferencias.concluirBoasVindas()
            status("Backup enviado")
        } else {
            status(MENSAGEM_EXPORT_FALHOU, erro = true)
        }
    }

    private suspend fun continuarRestauroComToken(accessToken: String) {
        status("Baixando backup da nuvem...")
        // Baixa para um temporário: o banco local só é trocado depois de validar o arquivo
        val temporario = BackupManager.novoTemporario(getApplication(), BackupManager.PREFIXO_NUVEM)

        when (nuvem.baixarBackup(accessToken, temporario)) {
            GoogleDriveService.ResultadoDownload.BAIXADO -> aplicarBackupDaNuvem(emailUtilizador, temporario)
            GoogleDriveService.ResultadoDownload.SEM_BACKUP -> {
                temporario.delete()
                status("Nenhum backup no Drive", erro = true)
            }
            GoogleDriveService.ResultadoDownload.ERRO -> {
                temporario.delete()
                status("Sem acesso ao Google Drive", erro = true)
            }
        }
    }

    private fun reiniciarApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val componentName = intent?.component
        RestauroBanco.telaPrecisaReabrir = true
        val mainIntent = Intent.makeRestartActivityTask(componentName)
        context.startActivity(mainIntent)
    }

    private suspend fun obterAccessTokenDrive(
        activity: Activity,
        acaoSeNaoAutorizado: AcaoPendenteDrive,
        conta: String = emailUtilizador
    ): String? {
        if (conta.isBlank()) {
            status("Nenhuma conta conectada", erro = true)
            return null
        }

        status("A obter autorização do Google Drive...")

        return try {
            val acesso = autorizacao.pedir(activity, conta)
            val consentimento = acesso.consentimento
            when {
                consentimento != null -> {
                    acaoPendente = acaoSeNaoAutorizado
                    contaPendente = conta
                    aguardandoConsentimento = true
                    pedidoAutorizacaoDrive = IntentSenderRequest.Builder(consentimento).build()
                    null
                }
                recusarSeForDeOutraConta(acesso, conta) -> null
                else -> acesso.token
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Falha na autorização do Drive", e)
            status("Falha na autorização do Drive", erro = true)
            null
        }
    }

    companion object {
        val Fabrica = fabrica {
            val app = checkNotNull(this[APPLICATION_KEY])
            ContaDriveViewModel(app, it.preferencias, it.autorizacaoDrive, it.backupNaNuvem, LoginDoCelular(app))
        }
    }
}
