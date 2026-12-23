package com.example.financacelular.ia.conversa

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Uma resposta que a pessoa marcou com "Não era isso". [tentou] = as funções que a IA chamou; [queria] pode ser vazio. */
data class ErroDaIa(
    val pergunta: String,
    val resposta: String,
    val tentou: List<String>,
    val anteriores: List<String>,
    val queria: String = "",
    val data: String = "",
    val versao: String = "",
)

/** As respostas marcadas, uma por linha (JSON). Só saem do aparelho se a pessoa exportar. */
class ErrosDaIa(private val arquivo: File, private val maximo: Int = 500) {
    /** Do mais novo para o mais antigo. */
    @Synchronized
    fun listar(): List<ErroDaIa> {
        if (!arquivo.exists()) return emptyList()
        return arquivo.readLines().mapNotNull { linha -> runCatching { ler(JSONObject(linha)) }.getOrNull() }.reversed()
    }

    @Synchronized
    fun guardar(erro: ErroDaIa) {
        val todos = (listar().reversed() + erro).takeLast(maximo)
        arquivo.parentFile?.mkdirs()
        arquivo.writeText(todos.joinToString("") { escrever(it).toString() + "\n" })
    }

    @Synchronized
    fun apagar() {
        arquivo.delete()
    }

    private fun escrever(e: ErroDaIa) = JSONObject()
        .put("pergunta", e.pergunta).put("resposta", e.resposta).put("tentou", JSONArray(e.tentou))
        .put("anteriores", JSONArray(e.anteriores)).put("queria", e.queria).put("data", e.data).put("versao", e.versao)

    private fun ler(o: JSONObject) = ErroDaIa(
        o.getString("pergunta"), o.getString("resposta"), o.getJSONArray("tentou").textos(),
        o.getJSONArray("anteriores").textos(), o.optString("queria"), o.optString("data"), o.optString("versao"),
    )

    private fun JSONArray.textos() = List(length()) { getString(it) }

    companion object {
        /** Fora do backup do Android: fica só neste celular. */
        fun doApp(context: Context) = ErrosDaIa(File(context.noBackupFilesDir, "ia-erros.jsonl"))

        private fun pastaDeEnvio(context: Context) = File(context.cacheDir, "erros-ia")

        /** Abre o compartilhar do Android com o arquivo. */
        fun compartilhar(context: Context) {
            val pasta = pastaDeEnvio(context).apply { deleteRecursively(); mkdirs() }
            val copia = File(pasta, "motapp-erros-ia-${LocalDate.now()}.txt")
            File(context.noBackupFilesDir, "ia-erros.jsonl").copyTo(copia, overwrite = true)
            val envio = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copia))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(envio, "Exportar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun apagarTudo(context: Context) {
            doApp(context).apagar()
            pastaDeEnvio(context).deleteRecursively()
        }
    }
}
