package com.example.financacelular.conteiner

import android.annotation.SuppressLint
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.financacelular.data.ClassificadorDoApp
import com.example.financacelular.data.agenda.AgendaDoCelular
import com.example.financacelular.data.agenda.AgendaGoogle
import com.example.financacelular.data.backup.AutorizacaoDrive
import com.example.financacelular.data.backup.AutorizacaoGoogle
import com.example.financacelular.data.backup.BackupNaNuvem
import com.example.financacelular.data.backup.GoogleDriveService
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.ModeloDeExtrato

/**
 * O que as telas recebem pronto. Vale para o processo inteiro e não abre nada ao nascer: um restauro pendente precisa
 * terminar antes de o banco ser aberto.
 */
class Conteiner private constructor(private val app: Context) {
    /** Os repositórios do banco aberto agora; depois de um restauro são outros, então ninguém guarda por conta própria. */
    val dados: Repositorios get() = Repositorios.de(app)
    val mes = MesSelecionado()
    val agendaGoogle: AgendaGoogle = AgendaDoCelular(app)
    val preferencias by lazy { PreferenciasDoApp(app) }
    val autorizacaoDrive: AutorizacaoDrive = AutorizacaoGoogle(app)
    val backupNaNuvem: BackupNaNuvem = GoogleDriveService

    fun classificador(): ModeloDeExtrato = ClassificadorDoApp.abrir(app)

    companion object {
        @SuppressLint("StaticFieldLeak") // é o contexto do aplicativo, que vive tanto quanto o processo
        @Volatile
        private var atual: Conteiner? = null

        fun de(context: Context): Conteiner {
            val app = context.applicationContext
            atual?.let { if (it.app === app) return it }
            return synchronized(this) { atual?.takeIf { it.app === app } ?: Conteiner(app).also { atual = it } }
        }
    }
}

/** Como o Android cria um ViewModel que recebe tudo pelo construtor. */
inline fun <reified VM : ViewModel> fabrica(crossinline criar: CreationExtras.(Conteiner) -> VM): ViewModelProvider.Factory =
    viewModelFactory { initializer { criar(Conteiner.de(checkNotNull(this[APPLICATION_KEY]))) } }
