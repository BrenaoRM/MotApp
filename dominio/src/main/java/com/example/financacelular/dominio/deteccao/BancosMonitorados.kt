package com.example.financacelular.dominio.deteccao

data class Banco(val pacote: String, val nome: String)

/** Apps de banco cujas notificações podem ser lidas. Nenhum vem ligado: a pessoa escolhe em Configurações. */
object BancosMonitorados {
    // Pacotes conferidos na Play Store em 2026-11-18.
    val todos: List<Banco> = listOf(
        Banco("br.com.intermedium", "Inter"),
        Banco("com.nu.production", "Nubank"),
        Banco("com.itau", "Itaú"),
        Banco("com.bradesco", "Bradesco"),
        Banco("com.c6bank.app", "C6 Bank"),
        Banco("com.santander.app", "Santander"),
        Banco("br.com.bb.android", "Banco do Brasil"),
        Banco("br.com.gabba.Caixa", "Caixa"),
        Banco("com.picpay", "PicPay"),
        Banco("com.mercadopago.wallet", "Mercado Pago")
    )

    fun porPacote(pacote: String): Banco? = todos.firstOrNull { it.pacote == pacote }

    /** Na ordem em que a lista aparece; pacote desconhecido fica de fora. */
    fun nomes(pacotes: Set<String>): List<String> = todos.filter { it.pacote in pacotes }.map { it.nome }
}
