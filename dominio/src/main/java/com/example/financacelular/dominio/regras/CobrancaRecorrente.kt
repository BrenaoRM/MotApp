package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import java.time.YearMonth

/** "(Assinatura)" e "(Recorrente)" reconhecem cobranças já gravadas: não podem mudar. */
private fun descricaoDaRecorrente(recorrente: DespesaRecorrente): String {
    val sufixo = if (recorrente.tipo == TipoTransacao.RECEITA) "(Recorrente)" else "(Assinatura)"
    return "${recorrente.nome} $sufixo"
}

/**
 * A cobrança de [recorrente] com data em [mes]. No cartão ela entra na fatura pelo [diaFechamento], igual a uma compra
 * avulsa; sem cartão, [diaFechamento] é null.
 */
fun cobrancaDoMes(
    recorrente: DespesaRecorrente,
    mes: YearMonth,
    formaPagamento: FormaPagamento,
    cartaoId: Long?,
    diaFechamento: Int?,
): Transacao {
    val data = mes.atDay(minOf(recorrente.diaDoMes, mes.lengthOfMonth()))
    return Transacao(
        valorCentavos = recorrente.valorCentavos,
        data = data,
        categoriaId = recorrente.categoriaId,
        tipo = recorrente.tipo,
        descricao = descricaoDaRecorrente(recorrente),
        formaPagamento = formaPagamento,
        cartaoId = cartaoId,
        anoMes = anoMesDaCobrancaRecorrente(data, diaFechamento),
        numeroParcela = 1,
        totalParcelas = 1,
        recorrenteId = recorrente.id
    )
}
