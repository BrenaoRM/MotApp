package com.example.financacelular.ia.llm

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** Só se baixa modelo daqui. */
internal const val BASE_DOS_MODELOS = "https://github.com/BrenaoRM/MotApp/releases/download/"

data class Catalogo(val contrato: Int, val sequencia: Int, val modelos: List<ModeloDisponivel>)

fun chavePublica(base64: String): PublicKey =
    KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(java.util.Base64.getDecoder().decode(base64)))

/**
 * O catálogo, só se a assinatura confere, é do contrato do app, não é mais velho que o guardado e cada arquivo é
 * aceitável; senão null.
 */
fun lerCatalogo(json: ByteArray, assinatura: ByteArray, chave: PublicKey, contratoDoApp: Int, sequenciaGuardada: Int): Catalogo? =
    try {
        val confere = Signature.getInstance("SHA256withECDSA").run {
            initVerify(chave)
            update(json)
            verify(assinatura)
        }
        val raiz = JSONObject(String(json, Charsets.UTF_8))
        val contrato = raiz.getInt("contrato")
        val sequencia = raiz.getInt("sequencia")
        val lista = raiz.getJSONArray("modelos")
        val modelos = (0 until lista.length()).map { modeloDeJson(lista.getJSONObject(it).put("contrato", contrato)) }
        val aceitavel = modelos.all { m ->
            m.arquivos.isNotEmpty() && m.arquivos.all(::arquivoAceitavel) &&
                // adaptador: no máximo um, por último, e nunca no lugar da base
                !m.arquivos.first().adaptador && m.arquivos.dropLast(1).none { it.adaptador }
        }
        if (confere && contrato == contratoDoApp && sequencia >= sequenciaGuardada && aceitavel) {
            Catalogo(contrato, sequencia, modelos)
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

private val SHA_256 = Regex("[0-9a-fA-F]{64}")

private fun arquivoAceitavel(a: ArquivoDeModelo) =
    a.url.startsWith(BASE_DOS_MODELOS) && ".." !in a.url && a.nome.isNotBlank() && '/' !in a.nome && '\\' !in a.nome &&
        ".." !in a.nome && SHA_256.matches(a.sha256) && a.bytes > 0

internal fun ModeloDisponivel.paraJson(): JSONObject = JSONObject()
    .put("modo", modo.name).put("contrato", contrato).put("ramMinimaBytes", ramMinimaBytes).put("tempoLimiteMs", tempoLimiteMs)
    .put(
        "arquivos",
        JSONArray(
            arquivos.map {
                JSONObject().put("nome", it.nome).put("url", it.url).put("sha256", it.sha256).put("bytes", it.bytes)
                    .put("adaptador", it.adaptador)
            },
        ),
    )

/** Lança se faltar campo ou o modo for desconhecido. */
internal fun modeloDeJson(o: JSONObject): ModeloDisponivel {
    val a = o.getJSONArray("arquivos")
    return ModeloDisponivel(
        ModoIa.valueOf(o.getString("modo")),
        (0 until a.length()).map {
            val f = a.getJSONObject(it)
            ArquivoDeModelo(
                f.getString("nome"), f.getString("url"), f.getString("sha256"), f.getLong("bytes"), f.optBoolean("adaptador"),
            )
        },
        o.getLong("ramMinimaBytes"), o.getLong("tempoLimiteMs"), o.getInt("contrato"),
    )
}

/** O catálogo baixado do pré-lançamento fixo e guardado no aparelho. Só baixa: nada da pessoa é enviado. */
object RepositorioDeCatalogo {
    private const val ARQUIVO = "catalogo.json"
    private const val ASSINATURA = "catalogo.sig"
    private const val URL_BASE = BASE_DOS_MODELOS + "modelo-ia-catalogo/"
    private const val MAXIMO_BYTES = 64 * 1024

    internal fun guardado(pasta: File, chave: PublicKey, contrato: Int): Catalogo? = try {
        lerCatalogo(File(pasta, ARQUIVO).readBytes(), File(pasta, ASSINATURA).readBytes(), chave, contrato, 0)
    } catch (_: IOException) {
        null
    }

    /** Guarda o catálogo se ele for válido e não for mais velho que o guardado. */
    internal fun aceitar(pasta: File, json: ByteArray, assinatura: ByteArray, chave: PublicKey, contrato: Int): Catalogo? {
        val sequencia = guardado(pasta, chave, contrato)?.sequencia ?: 0
        val novo = lerCatalogo(json, assinatura, chave, contrato, sequencia) ?: return null
        pasta.mkdirs()
        File(pasta, ARQUIVO).writeBytes(json)
        File(pasta, ASSINATURA).writeBytes(assinatura)
        return novo
    }

    /** Baixa e guarda; chamar fora da thread principal. Falha de rede ou catálogo recusado: null, e vale o que havia. */
    internal fun baixar(pasta: File, chave: PublicKey, contrato: Int): Catalogo? = try {
        aceitar(pasta, ler("catalogo-c$contrato.json"), ler("catalogo-c$contrato.sig"), chave, contrato)
    } catch (_: IOException) {
        null
    }

    private fun ler(nome: String): ByteArray {
        val con = URL(URL_BASE + nome).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 8_000
            con.readTimeout = 8_000
            if (con.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${con.responseCode}")
            val bytes = con.inputStream.use { entrada ->
                val saida = java.io.ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (saida.size() <= MAXIMO_BYTES) {
                    val n = entrada.read(buf)
                    if (n < 0) break
                    saida.write(buf, 0, n)
                }
                saida.toByteArray()
            }
            if (bytes.size > MAXIMO_BYTES) throw IOException("Catálogo grande demais")
            return bytes
        } finally {
            con.disconnect()
        }
    }
}
