package com.example.financacelular.design.componentes

import androidx.compose.runtime.saveable.Saver

/**
 * Guarda a opção pelo nome, para o `rememberSaveable`. Sem isto o Android grava o nome da classe, que muda a cada
 * versão (o R8 renomeia), e a tela restaurada depois de uma atualização não acharia a classe antiga.
 * [padrao] vale quando a opção guardada não existe mais.
 */
inline fun <reified T : Enum<T>> porNome(padrao: T): Saver<T, String> =
    Saver(save = { it.name }, restore = { nome -> enumValues<T>().firstOrNull { it.name == nome } ?: padrao })

/** Igual a [porNome], para opção que pode estar vazia. */
inline fun <reified T : Enum<T>> porNomeOuNulo(): Saver<T?, String> =
    Saver(save = { it?.name }, restore = { nome -> enumValues<T>().firstOrNull { it.name == nome } })
