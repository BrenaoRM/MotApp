package com.example.financacelular.telas.lancamento

import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.anoMesAoEditarData
import java.time.LocalDate

/**
 * O lançamento [original] com o que a pessoa mudou na folha de edição; null se o [valor] não for um número.
 * A fatura segue a regra de [anoMesAoEditarData]: a parcela fica na dela e a compra no cartão muda pela data.
 */
internal fun lancamentoEditado(
    original: Transacao,
    valor: String,
    descricao: String,
    data: LocalDate,
    categoriaId: Long,
    cartoes: List<CartaoEntity>
): Transacao? {
    val reais = valor.replace(",", ".").toDoubleOrNull() ?: return null
    val cartao = cartoes.find { it.id == original.cartaoId }
    return original.copy(
        valorCentavos = reaisEmCentavos(reais),
        categoriaId = categoriaId,
        descricao = descricao.trim(),
        data = data,
        anoMes = anoMesAoEditarData(original, data, cartao?.diaFechamento)
    )
}
