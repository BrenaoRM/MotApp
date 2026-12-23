package com.example.financacelular.ia

import java.io.File

/** Carrega os assets e os arquivos de exemplo nos testes JVM (o diretório de trabalho é `app/`). */
internal object GoldenIa {
    fun recurso(nome: String): String =
        checkNotNull(javaClass.classLoader!!.getResource("ia/$nome")) { nome }.readText(Charsets.UTF_8)

    fun asset(nome: String): File = File("src/main/assets/ia/$nome")
}
