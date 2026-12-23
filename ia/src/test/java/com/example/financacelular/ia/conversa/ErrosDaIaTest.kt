package com.example.financacelular.ia.conversa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ErrosDaIaTest {
    @get:Rule val pasta = TemporaryFolder()

    private fun erro(pergunta: String, queria: String = "") =
        ErroDaIa(pergunta, "Você gastou R$ 41.", listOf("consultar periodo=semana"), listOf("oi"), queria, "2026-12-07", "1.33")

    @Test
    fun `guarda e le do mais novo para o mais antigo`() {
        val erros = ErrosDaIa(File(pasta.root, "erros.jsonl"))
        erros.guardar(erro("a"))
        erros.guardar(erro("b\ncom quebra", "queria a \"agenda\""))
        assertEquals(listOf(erro("b\ncom quebra", "queria a \"agenda\""), erro("a")), erros.listar())
    }

    @Test
    fun `sem arquivo a lista e vazia e linha estragada nao derruba as outras`() {
        val arquivo = File(pasta.root, "erros.jsonl")
        val erros = ErrosDaIa(arquivo)
        assertEquals(emptyList<ErroDaIa>(), erros.listar())
        erros.guardar(erro("a"))
        arquivo.appendText("{estragada\n")
        erros.guardar(erro("b"))
        assertEquals(listOf("b", "a"), erros.listar().map { it.pergunta })
    }

    @Test
    fun `guarda no maximo os mais novos`() {
        val erros = ErrosDaIa(File(pasta.root, "erros.jsonl"), maximo = 2)
        listOf("a", "b", "c").forEach { erros.guardar(erro(it)) }
        assertEquals(listOf("c", "b"), erros.listar().map { it.pergunta })
    }

    @Test
    fun `apagar tira o arquivo`() {
        val arquivo = File(pasta.root, "erros.jsonl")
        val erros = ErrosDaIa(arquivo)
        erros.guardar(erro("a"))
        erros.apagar()
        assertFalse(arquivo.exists())
        assertEquals(emptyList<ErroDaIa>(), erros.listar())
    }
}
