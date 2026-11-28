"""Monta teste/perguntas_v2.jsonl: as 65 perguntas antigas convertidas para o contrato 2, os casos reais do dono e
perguntas novas escritas à mão (à parte dos moldes de gerar_planos). Rode de ia/llm: python teste/montar_v2.py"""
import json
from pathlib import Path

AQUI = Path(__file__).resolve().parent
PADRAO = ["Alimentação", "Transporte", "Lazer", "Contas", "Outros"]
MINHAS = ["Comida", "Compras", "Contas", "Transporte", "Lazer", "Outros"]
OUTRAS = ["Mercado", "Saúde", "Pet", "Alimentação", "Lazer", "Roupas", "Casa"]
ORDEM = ["f", "mes", "valor", "tipo", "periodo", "categoria", "texto", "agrupar", "medida", "comparar_com"]


def ordenar(c):
    return {k: c[k] for k in ORDEM if k in c}


def converter(c):
    """Chamada do contrato 1 -> contrato 2."""
    f, mes, cat = c["f"], c.get("mes", "atual"), c.get("categoria")
    periodo = {} if mes == "atual" else {"periodo": mes}
    categoria = {"categoria": cat} if cat else {}
    if f == "ranking":
        return {"f": "consultar", **periodo, "agrupar": "categoria"}
    if f in ("total_mes", "gasto_categoria"):
        return {"f": "consultar", **periodo, **categoria}
    if f == "maior_gasto":
        return {"f": "consultar", **periodo, **categoria, "medida": "maior"}
    if f == "receitas":
        return {"f": "consultar", "tipo": "receita", **periodo}
    if f == "media_mensal":
        return {"f": "consultar", "periodo": "ultimos_6", **categoria, "medida": "media"}
    if f == "comparar_mes_anterior":
        return {"f": "explicar_mudanca", **({} if mes == "atual" else {"mes": mes})}
    return dict(c)


def C(**k):
    return ordenar({"f": "consultar", **k})


def F(f, **k):
    return ordenar({"f": f, **k})


MUD, PROJ, RES, ECON, ASS = F("explicar_mudanca"), F("projecao_mes"), F("resumo_do_mes"), F("como_economizar"), F("assinaturas")
NOVAS = [
    # casos reais do registro de testes (2026-11-28)
    (MINHAS, "No que eu mais gastei em compras esse mês?", [C(categoria="Compras", agrupar="nome")]),
    (MINHAS, "No que eu mais gastei na categoria em compras?", [C(categoria="Compras", agrupar="nome")]),
    (MINHAS, "Com o que eu mais gastei em comida e qual dia?", [C(categoria="Comida", medida="maior")]),
    (MINHAS, "Com o que eu mais gastei na categoria Comida, e qual dia?", [C(categoria="Comida", medida="maior")]),
    (MINHAS, "Qual foi a coisa mais cara que eu comprei esse mes", [C(medida="maior")]),
    # nome do gasto
    (PADRAO, "quanto torrei no uber nos ultimos 3 meses", [C(periodo="ultimos_3", texto="uber")]),
    (PADRAO, "quanto deu de ifood essa semana?", [C(periodo="semana", texto="ifood")]),
    (PADRAO, "quantas vezes pedi ifood esse mes", [C(texto="ifood", medida="quantidade")]),
    (PADRAO, "o netflix saiu por quanto em outubro", [C(periodo="2026-10", texto="netflix")]),
    (MINHAS, "quanto foi na padaria mês passado?", [C(periodo="anterior", texto="padaria")]),
    (MINHAS, "soma pra mim o que paguei de gasolina no ano", [C(periodo="ano", texto="gasolina")]),
    (PADRAO, "spotify esse mês comparado com o anterior", [C(texto="spotify", comparar_com="anterior")]),
    (PADRAO, "quantas compras fiz na amazon nos últimos 6 meses", [C(periodo="ultimos_6", texto="amazon", medida="quantidade")]),
    (OUTRAS, "quanto saiu em ração esse ano", [C(periodo="ano", texto="ração")]),
    # listas e grupos
    (MINHAS, "me fala o nome das coisas em que mais gastei em Compras", [C(categoria="Compras", agrupar="nome")]),
    (OUTRAS, "em quais lugares saiu mais dinheiro do Mercado mês passado", [C(periodo="anterior", categoria="Mercado", agrupar="nome")]),
    (PADRAO, "quais lojas levaram mais do meu dinheiro", [C(agrupar="nome")]),
    (PADRAO, "que dia dessa semana eu gastei mais?", [C(periodo="semana", agrupar="dia")]),
    (PADRAO, "qual foi o dia mais pesado do mês", [C(agrupar="dia")]),
    (PADRAO, "em qual mês desse ano eu mais gastei", [C(periodo="ano", agrupar="mes")]),
    (PADRAO, "me mostra mês a mês os últimos 6 meses", [C(periodo="ultimos_6", agrupar="mes")]),
    (PADRAO, "gastei mais no cartão de crédito ou no débito?", [C(agrupar="pagamento")]),
    (PADRAO, "separa meus gastos do mês passado por forma de pagamento", [C(periodo="anterior", agrupar="pagamento")]),
    (OUTRAS, "divide por categoria o que gastei no ano passado", [C(periodo="ano_anterior", agrupar="categoria")]),
    # tempo
    (PADRAO, "quanto gastei hoje", [C(periodo="hoje")]),
    (PADRAO, "e ontem, foi quanto no total?", [C(periodo="ontem")]),
    (PADRAO, "total da semana passada", [C(periodo="semana_anterior")]),
    (PADRAO, "quanto já gastei nesse ano inteiro", [C(periodo="ano")]),
    (PADRAO, "soma dos gastos dos últimos 12 meses", [C(periodo="ultimos_12")]),
    (PADRAO, "esse ano to gastando mais que no ano passado?", [C(periodo="ano", comparar_com="ano_anterior")]),
    (PADRAO, "qual foi minha menor despesa do mês", [C(medida="menor")]),
    (MINHAS, "quantos gastos eu lancei em Lazer", [C(categoria="Lazer", medida="quantidade")]),
    (MINHAS, "na média, quanto vai de Comida por mês", [C(periodo="ultimos_6", categoria="Comida", medida="media")]),
    (PADRAO, "entrou mais dinheiro esse mês que no passado?", [C(tipo="receita", comparar_com="anterior")]),
    (PADRAO, "quanto ganhei no ano", [C(tipo="receita", periodo="ano")]),
    # porquê
    (PADRAO, "por que esse mês saiu tão mais caro?", [MUD]),
    (PADRAO, "o que fez meu gasto aumentar", [MUD]),
    (MINHAS, "por que gastei tanto com Compras", [F("explicar_mudanca", categoria="Compras")]),
    (PADRAO, "explica a diferença de outubro pro mês de antes", [F("explicar_mudanca", mes="2026-10")]),
    (PADRAO, "por qual motivo mês passado fechou mais alto", [F("explicar_mudanca", mes="anterior")]),
    (MINHAS, "Transporte subiu por causa de quê?", [F("explicar_mudanca", categoria="Transporte")]),
    (PADRAO, "onde foi que aumentou em relação a outubro", [MUD]),
    (PADRAO, "gastei menos agora, o que mudou?", [MUD]),
    # posso gastar
    (PADRAO, "posso pedir uma pizza de 80 reais?", [F("posso_gastar", valor=80)]),
    (MINHAS, "dá pra gastar 150 em Lazer esse fim de semana?", [F("posso_gastar", valor=150, categoria="Lazer")]),
    (PADRAO, "consigo comprar um tênis de R$ 300?", [F("posso_gastar", valor=300)]),
    (PADRAO, "cabe no orçamento um fone de 120", [F("posso_gastar", valor=120)]),
    (MINHAS, "vale a pena gastar 2000 em Compras agora", [F("posso_gastar", valor=2000, categoria="Compras")]),
    (PADRAO, "se eu torrar 45 reais hoje fica apertado?", [F("posso_gastar", valor=45)]),
    (OUTRAS, "rola pagar 90 de Saúde esse mês?", [F("posso_gastar", valor=90, categoria="Saúde")]),
    (PADRAO, "tenho condição de pagar 600 num curso?", [F("posso_gastar", valor=600)]),
    (PADRAO, "posso pedir um lanche?", [PROJ]),
    # projeção
    (PADRAO, "como é que eu vou fechar esse mês?", [PROJ]),
    (PADRAO, "no ritmo que tô, quanto gasto até dia 30", [PROJ]),
    (PADRAO, "vai sobrar alguma coisa no fim do mês?", [PROJ]),
    (PADRAO, "faz uma previsão dos meus gastos", [PROJ]),
    (PADRAO, "estimativa de como termina novembro", [PROJ]),
    (PADRAO, "se continuar assim fico no vermelho?", [PROJ]),
    (PADRAO, "quanto devo gastar no total até o mês acabar", [PROJ]),
    (PADRAO, "projeta meu mês", [PROJ]),
    # resumo
    (PADRAO, "como andam minhas finanças?", [RES]),
    (PADRAO, "me dá um panorama do mês", [RES]),
    (PADRAO, "resumão aí", [RES]),
    (PADRAO, "como eu tô de dinheiro", [RES]),
    (PADRAO, "tá tudo certo com meus gastos esse mês?", [RES]),
    (PADRAO, "faz um balanço pra mim", [RES]),
    (PADRAO, "qual a situação do mês", [RES]),
    (PADRAO, "quero uma visão geral", [RES]),
    # demais ferramentas
    (PADRAO, "estourei algum limite?", [F("orcamento_restante")]),
    (MINHAS, "falta quanto pro limite de Lazer", [F("orcamento_restante", categoria="Lazer")]),
    (MINHAS, "quanto do orçamento de Comida sobrou mês passado", [F("orcamento_restante", mes="anterior", categoria="Comida")]),
    (PADRAO, "o que tá sendo cobrado todo mês de mim", [ASS]),
    (PADRAO, "lista meus pagamentos fixos", [ASS]),
    (PADRAO, "quanto consegui guardar em outubro", [F("poupanca", mes="2026-10")]),
    (PADRAO, "fechei no azul?", [F("poupanca")]),
    (PADRAO, "apareceu alguma cobrança esquisita?", [F("atipicos")]),
    (PADRAO, "teve gasto fora do comum mês passado", [F("atipicos", mes="anterior")]),
    (PADRAO, "preciso apertar o cinto, onde?", [ECON]),
    (PADRAO, "que dica você me dá pra poupar", [ECON]),
    (PADRAO, "quais mensalidades saem da minha conta sozinhas", [ASS]),
    (PADRAO, "tenho quantas assinaturas hoje em dia", [ASS]),
    (PADRAO, "onde dá pra enxugar meus gastos", [ECON]),
    # compostas
    (MINHAS, "quanto gastei de Comida e posso pedir uma pizza de 60?", [C(categoria="Comida"), F("posso_gastar", valor=60)]),
    (PADRAO, "me dá um resumo e fala se vai sobrar no fim", [RES, PROJ]),
    (PADRAO, "por que subiu e como economizo?", [MUD, ECON]),
    (PADRAO, "quanto foi de uber e de ifood esse mês", [C(texto="uber"), C(texto="ifood")]),
    # fora do escopo
    (PADRAO, "qual a capital da Itália", []),
    (PADRAO, "me indica um restaurante japonês", []),
    (PADRAO, "quantos anos tem a lua", []),
    (PADRAO, "posso levar meu cachorro no avião?", []),
    (PADRAO, "qual pizza combina com vinho", []),
    (PADRAO, "comprar dólar agora é boa?", []),
    (PADRAO, "quanto custa um playstation hoje na loja", []),
    (PADRAO, "como pedir demissão", []),
]


def main():
    linhas = []
    for l in (AQUI / "perguntas.jsonl").read_text(encoding="utf-8").splitlines():
        q = json.loads(l)
        q["plano_esperado"] = [converter(c) for c in q["plano_esperado"]]
        q["historico"] = [[p, json.dumps({"chamadas": [converter(c) for c in json.loads(s)["chamadas"]]},
                                         ensure_ascii=False, separators=(",", ":"))] for p, s in q["historico"]]
        linhas.append(q)
    for categorias, pergunta, plano in NOVAS:
        linhas.append({"pergunta": pergunta, "mes_atual": "2026-11", "categorias": categorias, "historico": [],
                       "plano_esperado": plano})
    (AQUI / "perguntas_v2.jsonl").write_text(
        "".join(json.dumps(q, ensure_ascii=False) + "\n" for q in linhas), encoding="utf-8", newline="\n")
    print(len(linhas))


if __name__ == "__main__":
    main()
