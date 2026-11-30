"""Verificador de frases da IA avançada: todo número da resposta precisa vir dos fatos.

Mesma semântica (e mesmos passos) de app/src/main/java/com/example/financacelular/ia/llm/Verificador.kt;
os dois testes leem app/src/test/resources/ia/llm/casos_verificador.jsonl. Um fato é o dict de
Fato.paraJson(): {"periodo", "frase", "itens": [{"rotulo", "tipo", "valor"}]}.
"""
import re
import unicodedata

_FIM_DE_FRASE = re.compile(r"(?<=[.!?])[ \t\r\n]+|[\r\n]+")
_ESPACOS = re.compile(r"[ \t\r\n\x0b\x0c]+")
# "sobraram R$ 353", "faltaram R$ 1.199": o verbo antes do valor
_SOBRA_OU_FALTA = re.compile(r"\b(sobr|falt)[a-z]*[^0-9.!?;:]{0,25}?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)")
# "R$ 150 sobrando", "R$ 150 faltando": o verbo depois do valor
_VALOR_SOBRANDO = re.compile(r"r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?) +(sobr|falt)ando\b")
# "acima da média de R$ 700", "mais alto que o valor de R$ 910": o valor depois é o comparado
_COMPARA = re.compile(r"\b(?:(acima d|maior (?:do )?que|mais alto (?:do )?que|superior ao?|"
                      r"supera(?:ndo|m)?\b|superou\b|ultrapass(?:a|ando|ou|am)\b)|"
                      r"(abaixo d|menor (?:do )?que|mais baixo (?:do )?que|inferior ao?))"
                      r"[^0-9.!?;:]{0,40}?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)")
# "…de R$ 700 e até o valor de R$ 910": o segundo valor herda a comparação anterior
_CADEIA = re.compile(r",? e (?:ate|inclusive|mesmo) (?:mesmo )?d?[oa]s? (?:(?:valor|total) (?:de )?)?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)")
# "superando a média em R$ 80": o valor é a diferença, não o comparado
_E_DIFERENCA = re.compile(r"\bem (?:cerca de )?$")
_REAIS = re.compile(r"r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)")
_TERMINA_EM_VALOR = re.compile(r"r\$ ?[0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)? *$")
# tempo que só vale se algum fato falar dele
_TEMPOS = ("semana", "ontem")
# "R$ 1.200,00" = reais, "65%" = porcento, outro número = numero. O ponto só vale como milhar (".200").
_NUMERO = re.compile(r"(r\$ ?)?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)( ?%)?")


def frases(texto):
    """Divide em frases sem quebrar "R$ 1.200": só corta em .!? seguido de espaço, ou em quebra de linha."""
    return [f.strip(" \t\r\n") for f in _FIM_DE_FRASE.split(texto) if f.strip(" \t\r\n")]


# Fala interna ("nos fatos") ou "o dia foi" sem número depois: o modelo inventou o dia
_PROIBIDA = re.compile(r"\bfatos?\b|\bdia (foi|é|era)\b(?! *[0-9])")


def verificar_frase(frase, fatos, periodo_vigente, mes_atual=None, ano_atual=None):
    """Devolve (aprovada, novo período vigente).

    mes_atual ("2026-11") é o mês aberto e ano_atual o ano de hoje (padrão: o do mês aberto). Sem eles,
    "mês passado" e "outubro de <ano atual>" não são reconhecidos.
    """
    periodo, casamentos = _casamentos(frase, fatos, periodo_vigente, mes_atual, ano_atual)
    aprovada = (all(casamentos) and not _PROIBIDA.search(frase.lower()) and not _invertida(frase, fatos)
                and not _comparacao_errada(frase) and not _tempo_inventado(frase, fatos))
    return aprovada, periodo


def _sobra_ou_falta(texto):
    t = _normalizar(texto)
    return ([(_canonico(m.group(2)), m.group(1)) for m in _SOBRA_OU_FALTA.finditer(t)]
            + [(_canonico(m.group(1)), m.group(2)) for m in _VALOR_SOBRANDO.finditer(t)])


def _comparacao_errada(frase):
    """A frase diz "acima de B" sem nenhum valor maior que B antes (ou "abaixo de B" sem nenhum menor)."""
    texto = _normalizar(frase)
    for m in _COMPARA.finditer(texto):
        antes = texto[:m.start()]
        valores = [float(_canonico(v)) for v in _REAIS.findall(antes)]
        # "R$ 210 acima da média": o valor colado é a diferença, não o comparado
        if not valores or _TERMINA_EM_VALOR.search(antes):
            continue
        if _E_DIFERENCA.search(texto[m.start():texto.rfind("r$", 0, m.start(3))]):
            continue
        cadeia = _CADEIA.match(texto, m.end())
        for dito in [m.group(3)] + ([cadeia.group(1)] if cadeia else []):
            outro = float(_canonico(dito))
            if not any(v > outro if m.group(1) else v < outro for v in valores):
                return True
    return False


def _tempo_inventado(frase, fatos):
    texto = _normalizar(frase)
    return any(_posicao(t, texto) >= 0 and not any(_posicao(t, _normalizar(f["frase"])) >= 0 for f in fatos) for t in _TEMPOS)


def _invertida(frase, fatos):
    """A frase diz que sobrou um valor que o fato diz que faltou, ou o contrário."""
    ditos = {}
    for f in fatos:
        for valor, verbo in _sobra_ou_falta(f["frase"]):
            ditos.setdefault(valor, set()).add(verbo)
    return any(valor in ditos and verbo not in ditos[valor] for valor, verbo in _sobra_ou_falta(frase))


def fatos_citados(frases_aprovadas, fatos, mes_atual=None, ano_atual=None):
    """Índices (base 0) dos fatos com algum item citado nas frases, seguindo o período vigente."""
    periodo, citados = None, set()
    for frase in frases_aprovadas:
        periodo, casamentos = _casamentos(frase, fatos, periodo, mes_atual, ano_atual)
        for indices in casamentos:
            citados |= indices
    return citados


def _casamentos(frase, fatos, periodo_vigente, mes_atual, ano_atual):
    """Como _casar, na frase escrita; se sobrar número sem fato, vale a leitura com as datas como o app escreve."""
    texto = _normalizar(frase)
    lido = _casar(texto, fatos, periodo_vigente)
    if mes_atual and not all(lido[1]):
        datado = _casar(_datar(texto, mes_atual, ano_atual), fatos, periodo_vigente)
        if all(datado[1]):
            return datado
    return lido


def _datar(texto, mes_atual, ano_atual):
    """"mês passado" vira o mês anterior, "ano passado" o ano anterior e o ano de hoje depois do mês some."""
    ano, mes = (int(x) for x in mes_atual.split("-"))
    ano_atual = ano_atual or ano
    anterior_ano, anterior_mes = (ano - 1, 12) if mes == 1 else (ano, mes - 1)
    anterior = _MESES[anterior_mes - 1] + ("" if anterior_ano == ano_atual else " de %d" % anterior_ano)
    texto = re.sub(r"\b(%s) de %d\b" % ("|".join(_MESES), ano_atual), r"\1", texto)
    texto = re.sub(r"\b(?:mes passado|ultimo mes)\b", anterior, texto)
    return re.sub(r"\bano (?:passado|anterior)\b", str(ano - 1), texto)


def _casar(texto, fatos, periodo_vigente):
    """Novo período vigente e, para cada número do texto, os índices dos fatos com item que casa."""
    periodo = _periodo(texto, fatos, periodo_vigente)
    casamentos = []
    for m in _NUMERO.finditer(_mascarar(texto, fatos)):
        tipo = "reais" if m.group(1) else "porcento" if m.group(3) else "numero"
        valor = _canonico(m.group(2))
        casamentos.append({
            n for n, f in enumerate(fatos)
            if (f["periodo"] is None or f["periodo"] == periodo) and any(
                i["tipo"] == tipo and _canonico(i["valor"]) == valor
                and (i["rotulo"] is None or _posicao(_normalizar(i["rotulo"]), texto) >= 0)
                for i in f["itens"])
        })
    return periodo, casamentos


def _periodo(texto, fatos, anterior):
    """Regra 1: o primeiro período dos fatos citado na frase; empate na posição fica com o mais longo."""
    melhor, posicao = anterior, -1
    for p in dict.fromkeys(f["periodo"] for f in fatos if f["periodo"] is not None):
        i = min((j for j in (_posicao(x, texto) for x in _formas(_normalizar(p))) if j >= 0), default=-1)
        if i >= 0 and (posicao < 0 or i < posicao
                       or (i == posicao and len(_normalizar(p)) > len(_normalizar(melhor)))):
            melhor, posicao = p, i
    return melhor


_MESES = ("janeiro", "fevereiro", "marco", "abril", "maio", "junho",
          "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")
_ULTIMOS = re.compile(r"ultimos (3|6|12) meses")
_POR_EXTENSO = {"3": "tres", "6": "seis", "12": "doze"}


def _formas(periodo):
    """Um intervalo "A a B" também vale dito "A até B" ou "entre A e B"; "últimos 3 meses", por extenso."""
    ultimos = _ULTIMOS.fullmatch(periodo)
    if ultimos:
        n = _POR_EXTENSO[ultimos.group(1)]
        return [periodo, "ultimos %s meses" % n, "%s ultimos meses" % n, "%s ultimos meses" % ultimos.group(1)]
    if " a " not in periodo:
        return [periodo]

    def com(meio):
        return periodo.replace(" a ", meio, 1)

    return [periodo, com(" ate "), com(" ate o dia "), com(" ao dia "), "entre " + com(" e "), "entre " + com(" e o dia ")]


def _mascarar(texto, fatos):
    """Regra 2: apaga da frase os períodos ("outubro de 2025") e os rótulos com letra ("Carro 2") que têm dígito.

    Rótulo só de dígitos ("99") não é apagado: os números dele são conferidos como qualquer outro.
    """
    rotulos = {x for f in fatos if f["periodo"] is not None for x in _formas(_normalizar(f["periodo"]))}
    rotulos |= {r for r in (_normalizar(i["rotulo"]) for f in fatos for i in f["itens"] if i["rotulo"] is not None)
                if any(c.isalpha() for c in r)}
    for r in sorted((r for r in rotulos if any(c.isdigit() for c in r)), key=lambda r: (-len(r), r)):
        i = _posicao(r, texto)
        while i >= 0:
            texto = texto[:i] + " " * len(r) + texto[i + len(r):]
            i = _posicao(r, texto)
    return texto


def _posicao(rotulo, texto):
    """Primeira ocorrência de rotulo em texto como palavra inteira, ou -1."""
    if not rotulo:
        return -1
    i = texto.find(rotulo)
    while i >= 0:
        fim = i + len(rotulo)
        if (i == 0 or not texto[i - 1].isalnum()) and (fim == len(texto) or not texto[fim].isalnum()):
            return i
        i = texto.find(rotulo, i + 1)
    return -1


def _normalizar(s):
    """Minúsculas, só ASCII (sem acento e sem emoji), espaços simples; aspas simples valem como duplas."""
    s = "".join(c for c in unicodedata.normalize("NFKD", s.lower().replace("'", '"')) if ord(c) < 128)
    return _ESPACOS.sub(" ", s).strip(" ")


def _canonico(valor):
    """"1.200,00" e "1200" viram "1200"; centavos que não são zero ficam ("1200,50")."""
    inteiro, _, fracao = valor.replace(".", "").partition(",")
    return inteiro if fracao.strip("0") == "" else inteiro + "," + fracao
