"""Monta teste/perguntas_v4.jsonl: a prova do contrato 3 mais as perguntas do contrato 4 (recortes novos, fatura,
parcelas, divergências, metas, investimentos e agenda). Rode de ia/llm: python teste/montar_v4.py"""
import json
from pathlib import Path

AQUI = Path(__file__).resolve().parent
PADRAO = ["Alimentação", "Transporte", "Lazer", "Contas", "Outros"]
CARTOES = ["Inter", "Nubank"]


def F(f, **campos):
    return dict({"f": f}, **campos)


def C(**campos):
    return F("consultar", **campos)


def linha(pergunta, esperado, historico=()):
    plano = lambda c: json.dumps({"chamadas": c}, ensure_ascii=False, separators=(",", ":"))
    return {"pergunta": pergunta, "mes_atual": "2026-11", "categorias": PADRAO, "cartoes": CARTOES,
            "historico": [[p, plano(c)] for p, c in historico], "plano_esperado": esperado}


FAT, PARC, DIV, METAS, INV, AGENDA = F("fatura"), F("parcelas"), F("divergencias"), F("metas"), F("investimentos"), F("agenda")

NOVAS = [
    linha("o que saiu da minha conta no dia 12?", [C(dia=12)]),
    linha("dia 3 do mês passado eu gastei quanto", [C(periodo="anterior", dia=3)]),
    linha("entre o dia 10 e o 20 foi quanto de Alimentação?", [C(dia=10, ate_dia=20, categoria="Alimentação")]),
    linha("na primeira semana, do 1 ao 7, quanto torrei?", [C(dia=1, ate_dia=7)]),
    linha("sábado é o dia que mais me faz gastar? quanto vai nos sábados", [C(dia_semana="sabado")]),
    linha("quanto vai embora aos domingos com lazer", [C(dia_semana="domingo", categoria="Lazer")]),
    linha("quanto passei no débito esse mês?", [C(pagamento="debito")]),
    linha("e no crédito, como ficou o mês passado?", [C(periodo="anterior", pagamento="credito")]),
    linha("paguei muita coisa em dinheiro vivo?", [C(pagamento="dinheiro")]),
    linha("o que eu comprei no Nubank", [C(cartao="Nubank", agrupar="lancamento")]),
    linha("quanto coloquei no cartão Inter neste mês", [C(cartao="Inter")]),
    linha("teve alguma compra de mais de 300 reais?", [C(acima=300, agrupar="lancamento")]),
    linha("soma só as comprinhas abaixo de 20", [C(abaixo=20)]),
    linha("gastei quanto em 2025 inteiro?", [C(periodo="2025")]),
    linha("quanto gastei de agosto a outubro?", [C(periodo="2026-08", ate_mes="2026-10")]),
    linha("de 4 de outubro até 6 de novembro, quanto saiu?", [C(periodo="2026-10", dia=4, ate_mes="atual", ate_dia=6)]),
    linha("gastos entre 15/9 e 15/10", [C(periodo="2026-09", dia=15, ate_mes="2026-10", ate_dia=15)]),
    linha("de julho pra cá quanto foi?", [C(periodo="2026-07", ate_mes="atual")]),
    linha("quanto torrei com lazer de setembro até outubro",
          [C(periodo="2026-09", ate_mes="2026-10", categoria="Lazer")]),
    linha("soma de dezembro a fevereiro", [C(periodo="2025-12", ate_mes="2026-02")]),
    linha("desde 20 de outubro quanto já gastei", [C(periodo="2026-10", dia=20, ate_mes="atual")]),
    linha("de agosto até o dia 10 de setembro deu quanto", [C(periodo="2026-08", ate_mes="2026-09", ate_dia=10)]),
    linha("me mostra mês a mês de junho a agosto", [C(periodo="2026-06", ate_mes="2026-08", agrupar="mes")]),
    linha("me lista compra por compra de Transporte", [C(categoria="Transporte", agrupar="lancamento")]),
    linha("qual dia da semana pesa mais no meu bolso?", [C(agrupar="dia_semana")]),
    linha("débito ou crédito, onde gasto mais?", [C(agrupar="pagamento")]),
    linha("quanto tá a fatura?", [FAT]),
    linha("quando vence o cartão Inter?", [F("fatura", cartao="Inter")]),
    linha("já paguei a fatura do mês passado?", [F("fatura", mes="anterior")]),
    linha("quanto vai vir na fatura do mês que vem", [F("fatura", mes="proximo")]),
    linha("quanto devo no Nubank agora", [F("fatura", cartao="Nubank")]),
    linha("que dia fecha a fatura?", [FAT]),
    linha("valor da próxima fatura do Inter", [F("fatura", mes="proximo", cartao="Inter")]),
    linha("minha fatura de outubro ficou em quanto", [F("fatura", mes="2026-10")]),
    linha("tô com quantas parcelas rolando?", [PARC]),
    linha("quanto ainda tenho que pagar das compras divididas", [PARC]),
    linha("quando termino de pagar meus parcelamentos", [PARC]),
    linha("do que eu parcelei, o que ainda falta", [PARC]),
    linha("quanto as prestações levam por mês", [PARC]),
    linha("me mostra tudo que está parcelado", [PARC]),
    linha("tem prestação acabando?", [PARC]),
    linha("quanto de parcela eu já comprometi", [PARC]),
    linha("alguma categoria destoou do meu costume esse mês?", [DIV]),
    linha("comparando com os outros meses, onde exagerei?", [DIV]),
    linha("Alimentação tá fora da média?", [F("divergencias", categoria="Alimentação")]),
    linha("no mês passado o que ficou diferente da média", [F("divergencias", mes="anterior")]),
    linha("o Lazer subiu em relação ao que costumo gastar?", [F("divergencias", categoria="Lazer")]),
    linha("vê pra mim quais gastos desviaram da média mensal", [DIV]),
    linha("Contas está acima do normal em outubro?", [F("divergencias", mes="2026-10", categoria="Contas")]),
    linha("em que categoria estou gastando mais que a média", [DIV]),
    linha("minha meta tá andando?", [METAS]),
    linha("falta muito pra juntar o que planejei?", [METAS]),
    linha("quanto por cento da meta eu já fiz", [METAS]),
    linha("quando vou conseguir bater meu objetivo", [METAS]),
    linha("quais objetivos eu cadastrei", [METAS]),
    linha("já completei alguma meta?", [METAS]),
    linha("progresso das minhas metas", [METAS]),
    linha("quanto guardei para as metas", [METAS]),
    linha("quanto dinheiro eu tenho aplicado?", [INV]),
    linha("minha carteira de investimentos como tá", [INV]),
    linha("quanto está em renda fixa", [INV]),
    linha("fiz aporte esse mês?", [INV]),
    linha("resumo do que eu invisto", [INV]),
    linha("em que tipo de investimento coloquei mais", [INV]),
    linha("total aplicado até hoje", [INV]),
    linha("me mostra os aportes", [INV]),
    linha("tenho alguma pendência atrasada?", [AGENDA]),
    linha("o que está marcado pra eu fazer", [AGENDA]),
    linha("quais tarefas faltam", [AGENDA]),
    linha("o que vem aí na minha agenda", [AGENDA]),
    linha("esqueci de fazer alguma coisa?", [AGENDA]),
    linha("lista meus lembretes pendentes", [AGENDA]),
    linha("quais afazeres estão abertos", [AGENDA]),
    linha("tem compromisso chegando?", [AGENDA]),
    linha("e a fatura?", [FAT], [("quanto gastei no crédito esse mês?", [C(pagamento="credito")])]),
    linha("e no Nubank?", [C(cartao="Nubank")], [("quanto passei no cartão Inter", [C(cartao="Inter")])]),
    linha("e em dinheiro?", [C(pagamento="dinheiro")], [("quanto paguei no débito", [C(pagamento="debito")])]),
]


def main():
    antes = (AQUI / "perguntas_v3.jsonl").read_text(encoding="utf-8").splitlines()
    saida = AQUI / "perguntas_v4.jsonl"
    with open(saida, "w", encoding="utf-8", newline="\n") as f:
        for l in antes:
            f.write(l + "\n")
        for l in NOVAS:
            f.write(json.dumps(l, ensure_ascii=False) + "\n")
    print(len(antes) + len(NOVAS), "perguntas em", saida.name)


if __name__ == "__main__":
    main()
