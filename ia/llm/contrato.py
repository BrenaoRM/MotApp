"""Contrato compartilhado entre treino/avaliação (Python) e o app (Kotlin).

Os textos e a gramática aqui gerados devem bater byte a byte com os golden em
app/src/test/resources/ia/llm. Mantenha tudo com concatenação simples.
"""
import json
from pathlib import Path

CONTRATO = Path(__file__).resolve().parents[2] / "app/src/main/assets/ia/llm/contrato.json"
NOMES_DOS_MESES = [
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
]
MAX_CHAMADAS = 4
MESES_NA_GRAMATICA = 24
ANOS_NA_GRAMATICA = 3
REGRA_DIA = r'''dia ::= "3" [0-1] | [1-2] [0-9] | [1-9]'''
REGRA_DO_CAMPO = {"comparar_com": "periodo", "ate_mes": "mes", "ate_dia": "dia", "dia_semana": "dia-semana", "acima": "valor", "abaixo": "valor"}


def carregar() -> dict:
    return json.loads(CONTRATO.read_text(encoding="utf-8"))


def _turno(papel: str, texto: str) -> str:
    return "<|im_start|>" + papel + "\n" + texto + "<|im_end|>\n"


def _nome_do_mes(mes: str) -> str:
    ano, numero = mes.split("-")
    return NOMES_DOS_MESES[int(numero) - 1] + " de " + ano


def montar_prompt_plano(pergunta, mes_atual, categorias, historico, cartoes=()) -> str:
    texto = _turno("system", carregar()["sistema_plano"])
    for p, plano in historico[-2:]:
        texto += _turno("user", "Pergunta: " + p)
        texto += _turno("assistant", plano)
    usuario = ("Mês atual: " + _nome_do_mes(mes_atual) + " (" + mes_atual + ")\n"
               + "Categorias: " + ", ".join(categorias) + "\n"
               + ("Cartões: " + ", ".join(cartoes) + "\n" if cartoes else "")
               + "Pergunta: " + pergunta)
    return texto + _turno("user", usuario) + "<|im_start|>assistant\n"


MAX_RESPOSTA_NA_CONVERSA = 300


def montar_prompt_resposta(pergunta, fatos, conversa=()) -> str:
    """conversa = [(pergunta, resposta mostrada)] das trocas anteriores; só as 2 últimas entram, cortadas."""
    linhas = "".join(str(i + 1) + ". " + f["frase"] + "\n" for i, f in enumerate(fatos))
    usuario = "Pergunta: " + pergunta + "\nFatos:\n" + linhas.rstrip("\n")
    antes = "".join(_turno("user", "Pergunta: " + p) + _turno("assistant", r[:MAX_RESPOSTA_NA_CONVERSA])
                    for p, r in list(conversa)[-2:])
    return (_turno("system", carregar()["sistema_resposta"])
            + antes + _turno("user", usuario) + "<|im_start|>assistant\n")


def _gbnf(literal: str) -> str:
    r"""Literal GBNF entre aspas: escapa `\` como `\\` e `"` como `\\"`, nada mais.

    Nomes de categoria: primeiro json.dumps(nome, ensure_ascii=False) (aspas e
    barra viram escapes JSON, \n etc.; acentos e emoji ficam literais em UTF-8),
    depois este escape GBNF sobre o resultado inteiro (inclusive as aspas externas).
    """
    return '"' + literal.replace("\\", "\\\\").replace('"', '\\"') + '"'


def _meses_ate(mes_atual: str) -> list:
    ano, mes = (int(x) for x in mes_atual.split("-"))
    saida = []
    for _ in range(MESES_NA_GRAMATICA):
        saida.append("%04d-%02d" % (ano, mes))
        mes -= 1
        if mes == 0:
            mes, ano = 12, ano - 1
    return saida


REGRA_TEXTO = r'''texto ::= "\"" [^"\\\x00-\x1F]{1,30} "\""'''
REGRA_VALOR = r'''valor ::= [1-9] [0-9]{0,8} ("." [0-9] [0-9])?'''


def _opcoes(lista) -> str:
    return " | ".join(_gbnf('"' + v + '"') for v in lista)


def gramatica_plano(mes_atual, categorias, cartoes=()) -> str:
    contrato = carregar()
    ferramentas, valores = contrato["ferramentas"], contrato["valores"]
    # sem categorias ou sem cartões: o campo some
    sem = ([] if categorias else ["categoria"]) + ([] if cartoes else ["cartao"])
    ferramentas = [dict(f, campos=[c for c in f["campos"] if c not in sem]) for f in ferramentas]
    meses = _meses_ate(mes_atual)
    regras = ["root ::= " + _gbnf('{"chamadas":[') + " (chamada (" + _gbnf(",")
              + " chamada){0," + str(MAX_CHAMADAS - 1) + "})? " + _gbnf("]}")]
    regras.append("chamada ::= " + " | ".join("c-" + f["nome"].replace("_", "-") for f in ferramentas))
    for f in ferramentas:
        corpo = _gbnf('{"f":"' + f["nome"] + '"')
        for campo in f["campos"]:
            regra = "mes-fatura" if f["nome"] == "fatura" and campo == "mes" else REGRA_DO_CAMPO.get(campo, campo)
            parte = _gbnf(',"' + campo + '":') + " " + regra
            corpo += " " + (parte if campo in f["obrigatorios"] else "(" + parte + ")?")
        corpo += " " + _gbnf("}")
        regras.append("c-" + f["nome"].replace("_", "-") + " ::= " + corpo)
    regras.append("mes ::= " + _opcoes(["atual", "anterior"] + meses))
    regras.append("mes-fatura ::= " + _gbnf('"proximo"') + " | mes")
    regras.append("tipo ::= " + _opcoes(valores["tipo"]))
    anos = [str(int(mes_atual[:4]) - i) for i in range(ANOS_NA_GRAMATICA)]
    regras.append("periodo ::= " + _opcoes(valores["periodo"] + anos + meses))
    regras.append("pagamento ::= " + _opcoes(valores["pagamento"]))
    regras.append("dia-semana ::= " + _opcoes(valores["dia_semana"]))
    regras.append(REGRA_DIA)
    regras.append("agrupar ::= " + _opcoes(valores["agrupar"]))
    regras.append("medida ::= " + _opcoes(valores["medida"]))
    regras.append("falta ::= " + _opcoes(valores["falta"]))
    regras.append(REGRA_TEXTO)
    regras.append(REGRA_VALOR)
    if categorias:
        regras.append("categoria ::= " + " | ".join(
            _gbnf(json.dumps(c, ensure_ascii=False)) for c in categorias))
    if cartoes:
        regras.append("cartao ::= " + " | ".join(_gbnf(json.dumps(c, ensure_ascii=False)) for c in cartoes))
    return "\n".join(regras) + "\n"
