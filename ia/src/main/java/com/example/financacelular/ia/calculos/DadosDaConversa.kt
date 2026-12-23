package com.example.financacelular.ia.calculos

import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.Transacao
import java.time.LocalDate
import java.time.YearMonth

/** Tudo o que as ferramentas precisam para calcular os fatos de uma pergunta. */
data class DadosDaConversa(
    val transacoes: List<Transacao>,
    val categorias: List<Categoria>,
    val recorrentes: List<DespesaRecorrente>,
    val orcamentos: List<Orcamento>,
    val recomendacoes: List<Recomendacao>,
    val atipicos: List<Atipico>,
    val mesAtual: YearMonth,
    val hoje: LocalDate,
    val cartoes: List<CartaoEntity> = emptyList(),
    val metas: List<Meta> = emptyList(),
    val investimentos: List<InvestimentoEntity> = emptyList(),
    val afazeres: List<AfazerEntity> = emptyList(),
    val nome: String = "",
)
