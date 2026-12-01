"""Monta teste/perguntas_v3.jsonl (v2 no contrato 3 + períodos, continuações e `perguntar`) e teste/registros.jsonl
(a rodada de testes do dono de 2026-11-28). Rode de ia/llm: python teste/montar_v3.py"""
import json
from pathlib import Path

AQUI = Path(__file__).resolve().parent
PADRAO = ["Alimentação", "Transporte", "Lazer", "Contas", "Outros"]
MINHAS = ["Comida", "Compras", "Contas", "Transporte", "Lazer", "Outros"]


def F(f, **campos):
    return dict({"f": f}, **campos)


ATIP, ECON, PROJ, SOBRA = F("atipicos"), F("como_economizar"), F("projecao_mes"), F("poupanca")
ATIP6 = F("atipicos", periodo="ultimos_6")


def converter(c):
    """Contrato 2 -> 3: `atipicos` e `poupanca` trocam "mes" por "periodo"."""
    if c["f"] in ("atipicos", "poupanca") and "mes" in c:
        return F(c["f"], periodo=c["mes"])
    return c


def plano(chamadas):
    return json.dumps({"chamadas": chamadas}, ensure_ascii=False, separators=(",", ":"))


def linha(pergunta, esperado, historico=(), categorias=PADRAO):
    return {"pergunta": pergunta, "mes_atual": "2026-11", "categorias": categorias,
            "historico": [[p, plano(c)] for p, c in historico], "plano_esperado": esperado}


def P(falta):
    return F("perguntar", falta=falta)


NOVAS = [
    linha("sobrou alguma coisa nos últimos três meses?", [F("poupanca", periodo="ultimos_3")]),
    linha("quanto guardei esse ano todo", [F("poupanca", periodo="ano")]),
    linha("nos últimos 6 meses, fechei no positivo?", [F("poupanca", periodo="ultimos_6")]),
    linha("algum gasto estranho nos últimos três meses?", [F("atipicos", periodo="ultimos_3")]),
    linha("cobranças esquisitas desse ano", [F("atipicos", periodo="ano")]),
    linha("de um ano pra cá teve algo fora da curva?", [F("atipicos", periodo="ultimos_12")]),
    linha("quanto que deu aquele lance", [P("categoria")]),
    linha("me fala o valor daquela outra coisa", [P("categoria")]),
    linha("e quanto foi daquela outra vez", [P("periodo")]),
    linha("qual era o total lá daquele tempo", [P("periodo")]),
    linha("será que eu consigo levar", [P("valor")]),
    linha("compro ou não compro", [P("valor")]),
    linha("dá uma olhada pra mim no financeiro", [P("assunto")]),
    linha("queria entender uma coisa aqui das contas", [P("assunto")]),
    linha("me tira uma dúvida sobre grana", [P("assunto")]),
    linha("sobre meu dinheiro, o que você sabe", [P("assunto")]),
    linha("é a de Lazer", [F("consultar", categoria="Lazer")], [("quanto que deu aquele lance", [P("categoria")])]),
    linha("o do mês retrasado", [F("consultar", periodo="2026-09")], [("e quanto foi daquela outra vez", [P("periodo")])]),
    linha("custa 90 pila", [F("posso_gastar", valor=90)], [("compro ou não compro", [P("valor")])]),
    linha("quero ver onde cortar", [ECON], [("dá uma olhada pra mim no financeiro", [P("assunto")])]),
    linha("não tinha outro?", [ATIP6], [("apareceu alguma cobrança esquisita?", [ATIP])]),
    linha("de onde saiu essa estimativa?", [PROJ], [("projeta meu mês", [PROJ])]),
]

R = linha
REGISTROS = [
    R("Com o que devo economizar?", [ECON], categorias=MINHAS),
    R("Quais gastos sao fora do padrão?", [ATIP], categorias=MINHAS),
    R("Quais gastos fora do padrão em outubro?", [F("atipicos", periodo="2026-10")], categorias=MINHAS),
    R("Quanto eu gastei esse mês?", [F("consultar")], categorias=MINHAS),
    R("Quanto eu gastei no mês passado", [F("consultar", periodo="anterior")], categorias=MINHAS),
    R("Quanto eu gastei durante os últimos 3 meses", [F("consultar", periodo="ultimos_3")], categorias=MINHAS),
    R("Quanto sobrou esse mês? E mês passado? E nós 3 últimos meses?",
      [SOBRA, F("poupanca", periodo="anterior"), F("poupanca", periodo="ultimos_3")], categorias=MINHAS),
    R("O que está fora do padrão?", [ATIP], categorias=MINHAS),
    R("E nos outros meses?", [ATIP6], [("O que está fora do padrão?", [ATIP])], MINHAS),
    R("Teve mais algum? Você disse que são dois", [ATIP6], [("E nos outros meses?", [ATIP6])], MINHAS),
    R("O que você recomenda eu reduzir em gastos?", [ECON], categorias=MINHAS),
    R("Mas em quais itens devo diminuir o consumo?", [ECON], [("O que você recomenda eu reduzir em gastos?", [ECON])], MINHAS),
    R("Quais são os 2 gastos fora do padrão que tive nos últimos meses?", [ATIP6], categorias=MINHAS),
    R("E nos 4 ultimos meses?", [ATIP6], [("O que está fora do padrão?", [ATIP])], MINHAS),
    R("Que diminuir o meu gasto, onde devo diminuir você acha? Alguma categoria especifica?", [ECON], categorias=MINHAS),
    R("Qual é o saldo previsto para esse mês?", [PROJ], categorias=MINHAS),
    R("Porque o previsto é 3543?", [PROJ], [("Qual é o saldo previsto para esse mês?", [PROJ])], MINHAS),
    R("porque o previsto e esse valor", [PROJ], [("qual e o saldo previsto para esse mes", [PROJ])], MINHAS),
]


def main():
    linhas = []
    for l in (AQUI / "perguntas_v2.jsonl").read_text(encoding="utf-8").splitlines():
        q = json.loads(l)
        q["plano_esperado"] = [converter(c) for c in q["plano_esperado"]]
        q["historico"] = [[p, plano([converter(c) for c in json.loads(s)["chamadas"]])] for p, s in q["historico"]]
        linhas.append(q)
    for nome, conteudo in (("perguntas_v3.jsonl", linhas + NOVAS), ("registros.jsonl", REGISTROS)):
        (AQUI / nome).write_text("".join(json.dumps(q, ensure_ascii=False) + "\n" for q in conteudo),
                                 encoding="utf-8", newline="\n")
        print(nome, len(conteudo))


if __name__ == "__main__":
    main()
