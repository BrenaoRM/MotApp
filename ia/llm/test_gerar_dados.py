import difflib
import json
import random
import re
from pathlib import Path

import pytest
import requests

import contrato
import gerar_planos as gp
import gerar_respostas as gr

TESTE = Path(__file__).resolve().parent / "teste" / "perguntas_v4.jsonl"
FATOS = gr.FATOS


def _professor_no_ar():
    try:
        return requests.get(gp.PROFESSOR + "/health", timeout=2).status_code == 200
    except requests.RequestException:
        return False


@pytest.fixture(scope="module")
def planos(tmp_path_factory):
    pasta = tmp_path_factory.mktemp("planos")
    gp.gerar(gp.TOTAL, pasta, usar_professor=False, log=lambda s: None)
    linhas = []
    for nome in ("plano_treino.jsonl", "plano_valid.jsonl"):
        linhas += [json.loads(l) for l in (pasta / nome).read_text(encoding="utf-8").splitlines()]
    return linhas, pasta


def _exemplos():
    return [gp.montar_exemplo(i) for i in range(gp.TOTAL)]


def test_toda_saida_passa_no_ler_plano_e_na_gramatica():
    for e in _exemplos():
        assert gp.aceita_pela_gramatica(e["saida"], e["mes_atual"], e["categorias"], e["cartoes"]), e
        lido = gp.ler_plano(e["saida"], e["mes_atual"], e["categorias"], e["cartoes"])
        assert lido is not None and len(lido) == len(e["chamadas"]), e
        assert [c["f"] for c in e["chamadas"]] == [c["ferramenta"] for c in lido]


def test_ler_plano_descarta_o_que_nao_vale():
    cats = ["Mercado", 'Pet "Rex"']
    ler = lambda s: gp.ler_plano('{"chamadas":[%s]}' % s, "2026-11", cats)
    assert gp.ler_plano("lixo", "2026-11", cats) is None
    assert ler("") == []
    for ruim in ('{"f":"xx"}', '{"f":"poupanca","periodo":"2026-13"}', '{"f":"perguntar","falta":"nada"}', '{"f":"posso_gastar"}', '{"f":"consultar","periodo":"amanha"}',
                 '{"f":"consultar","medida":"soma"}', '{"f":"consultar","categoria":"Outra"}'):
        assert ler(ruim) == [], ruim
    c = ler('{"f":"consultar","periodo":"anterior","categoria":"Pet \\"Rex\\""}')[0]
    assert (c["periodo"], c["categoria"], c["tipo"], c["medida"]) == ("2026-10", 'Pet "Rex"', "despesa", "total")
    assert ler('{"f":"posso_gastar","valor":80.5}')[0]["valor"] == 8050
    assert len(ler(",".join(['{"f":"assinaturas"}'] * 6))) == 4


def test_cada_variante_tem_exemplos_suficientes():
    import collections
    por_ferramenta, medida, agrupar = collections.Counter(), collections.Counter(), collections.Counter()
    for e in _exemplos():
        for c in e["chamadas"]:
            por_ferramenta[c["f"]] += 1
            if c["f"] == "consultar":
                medida[c.get("medida", "total")] += 1
                agrupar[c.get("agrupar")] += 1
    v = contrato.carregar()
    assert all(por_ferramenta[f["nome"]] >= 200 for f in v["ferramentas"]), por_ferramenta
    assert all(medida[m] >= 200 for m in v["valores"]["medida"]), medida
    assert all(agrupar[a] >= 200 for a in v["valores"]["agrupar"]), agrupar


def test_proporcoes_de_planos(planos):
    linhas, _ = planos
    n = len(linhas)
    assert n == gp.TOTAL
    compostas = sum(l["saida"].count('{"f"') >= 2 for l in linhas)
    fora = sum(l["saida"] == '{"chamadas":[]}' for l in linhas)
    historico = sum(l["prompt"].count("<|im_start|>user") > 1 for l in linhas)
    assert compostas / n >= 0.30
    assert fora / n >= 0.10
    assert historico / n >= 0.10


def test_planos_sao_deterministicos_e_retomaveis(tmp_path):
    gp.gerar(64, tmp_path, usar_professor=False, log=lambda s: None)
    antes = (tmp_path / "plano_treino.jsonl").read_text(encoding="utf-8")
    gp.gerar(64, tmp_path, usar_professor=False, log=lambda s: None)  # nada a fazer
    assert (tmp_path / "plano_treino.jsonl").read_text(encoding="utf-8") == antes
    gp.gerar(96, tmp_path, usar_professor=False, log=lambda s: None)
    outra = tmp_path / "outra"
    gp.gerar(96, outra, usar_professor=False, log=lambda s: None)
    assert (tmp_path / "plano_treino.jsonl").read_text(encoding="utf-8") == (outra / "plano_treino.jsonl").read_text(encoding="utf-8")


def test_perguntas_de_teste_bem_formadas():
    linhas = [json.loads(l) for l in TESTE.read_text(encoding="utf-8").splitlines()]
    assert len(linhas) >= 150
    assert any(l["pergunta"] == "No que é melhor eu gastar menos? e em que eu gastei mais nesse mês, "
                                "quero que me fale também no que gastei mais no mês passado" for l in linhas)
    for l in linhas:
        assert set(l) - {"cartoes"} == {"pergunta", "mes_atual", "categorias", "historico", "plano_esperado"}
        cartoes = l.get("cartoes", [])
        esperado = [dict(c) for c in l["plano_esperado"]]
        plano = gp.serializar_plano(esperado)
        assert gp.aceita_pela_gramatica(plano, l["mes_atual"], l["categorias"], cartoes), l
        assert len(gp.ler_plano(plano, l["mes_atual"], l["categorias"], cartoes)) == len(esperado), l
    assert sum(not l["plano_esperado"] for l in linhas) >= 20
    usadas = [c["f"] for l in linhas for c in l["plano_esperado"]]
    assert all(usadas.count(f["nome"]) >= 8 for f in contrato.carregar()["ferramentas"])


def _perguntas(planos_dir, nomes):
    for nome in nomes:
        for l in (planos_dir / nome).read_text(encoding="utf-8").splitlines():
            yield gp.normalizar(gp._pergunta_do_prompt(json.loads(l)["prompt"]))


def test_nenhuma_pergunta_de_teste_aparece_no_treino_nem_parecida(planos):
    _, pasta = planos
    guarda = gp.Guarda()
    assert len(guarda.teste) >= 150
    for q in set(_perguntas(pasta, ("plano_treino.jsonl", "plano_valid.jsonl"))):
        assert not guarda.parecida_com_teste(q), q


def test_perguntas_de_teste_fora_do_escopo_nao_estao_nas_listas_do_gerador():
    teste = [json.loads(l) for l in TESTE.read_text(encoding="utf-8").splitlines()]
    for l in teste:
        if l["plano_esperado"] or l["historico"]:
            continue
        for f in gp.FORA_DE_ESCOPO:
            assert difflib.SequenceMatcher(None, gp.normalizar(l["pergunta"]), gp.normalizar(f)).ratio() < 0.85, (l["pergunta"], f)


def test_treino_e_validacao_disjuntos_e_sem_duplicata(planos):
    _, pasta = planos
    treino = list(_perguntas(pasta, ("plano_treino.jsonl",)))
    valid = set(_perguntas(pasta, ("plano_valid.jsonl",)))
    assert not set(treino) & valid
    assert len(treino) == len(set(treino))
    linhas = (pasta / "plano_treino.jsonl").read_text(encoding="utf-8").splitlines()
    assert len(linhas) == len(set(linhas))


def test_sem_conector_repetido_nas_perguntas(planos):
    _, pasta = planos
    for q in _perguntas(pasta, ("plano_treino.jsonl", "plano_valid.jsonl")):
        palavras = q.split()
        for k in range(len(palavras) - 1):
            # "4/4" vira "4 4" na normalização: é uma data, não palavra repetida
            assert palavras[k] != palavras[k + 1] or palavras[k].isdigit(), q
        for k in range(len(palavras) - 3):
            assert palavras[k:k + 2] != palavras[k + 2:k + 4], q
    assert gp.limpar("Quero saber quero saber quanto, e agora agora") == "Quero saber quanto, e agora"


def test_parafrase_so_de_uma_chamada_e_sem_financas_no_fora_do_escopo(monkeypatch):
    dois = {"chamadas": [{"f": "resumo_do_mes"}, {"f": "assinaturas"}], "historico": [], "pergunta": "x"}
    assert gp.parafrasear(dois, 1) is None
    respostas = iter(["quanto eu gastei este mês?", "me conta uma piada", "quanto gastei no mes passado", "o total deste mês"])
    monkeypatch.setattr(gp, "completar", lambda *a, **k: next(respostas))
    fora = {"chamadas": [], "historico": [], "pergunta": "Qual a capital da frança"}
    assert gp.parafrasear(fora, 1) is None
    assert gp.parafrasear(fora, 1) == "me conta uma piada"
    atual = {"chamadas": [{"f": "consultar"}], "historico": [], "pergunta": "x"}
    assert gp.parafrasear(atual, 1) is None   # "mes passado" onde o plano diz atual
    assert gp.parafrasear(atual, 1) == "o total deste mês"


def test_resume_nao_duplica_linhas(tmp_path):
    gp.gerar(96, tmp_path, usar_professor=False, log=lambda s: None)
    # simula queda no meio do bloco seguinte: linhas escritas sem registro no .feito
    with open(tmp_path / "plano_treino.jsonl", "a", encoding="utf-8") as f:
        f.write('{"prompt":"lixo","saida":"x"}' + chr(10))
    gp.gerar(160, tmp_path, usar_professor=False, log=lambda s: None)
    limpo = tmp_path / "limpo"
    gp.gerar(160, limpo, usar_professor=False, log=lambda s: None)
    for nome in ("plano_treino.jsonl", "plano_valid.jsonl"):
        assert (tmp_path / nome).read_text(encoding="utf-8") == (limpo / nome).read_text(encoding="utf-8")


def test_normalizar():
    assert gp.normalizar("  Quanto gastei, com  Mercado?! ") == "quanto gastei com mercado"
    assert gp.normalizar("Saúde: ÇÃO") == "saude cao"


def test_valor_por_extenso():
    for t in ["Você gastou duzentos reais.", "Foram mil reais em maio.", "Gastou cem com lazer", "gastou três reais",
              "cerca de quinhentos", "dois mil", "vinte por cento"]:
        assert gr.tem_valor_por_extenso(t), t
    for t in ["Você gastou R$ 200 em Lazer.", "Um conselho: reduza o delivery.", "Em maio, três categorias subiram.",
              "Gastou 10% a mais."]:
        assert not gr.tem_valor_por_extenso(t), t


def test_avaliar_resposta():
    fato = {"ferramenta": "TOTAL_DO_MES", "periodo": "novembro", "frase": "Em novembro você gastou R$ 1.946 com Casa.",
            "itens": [{"rotulo": "Casa", "tipo": "reais", "valor": "1.946"}]}
    assert gr.avaliar_resposta("Em novembro você gastou R$ 1.946 com Casa.", [fato]) is None
    assert gr.avaliar_resposta("Em novembro você gastou R$ 1.900 com Casa.", [fato]) == "verificador"
    assert gr.avaliar_resposta("Em novembro você gastou quase dois mil reais com Casa.", [fato]) == "extenso"
    assert gr.avaliar_resposta("Em novembro seus gastos foram altos.", [fato]) == "sem_fato"
    assert gr.avaliar_resposta("", [fato]) == "formato"


def test_limite_de_frases_vem_do_contrato_e_conselho_so_com_economia_com_itens():
    assert gr.MAX_FRASES == 6
    fato = {"ferramenta": "TOTAL_DO_MES", "periodo": None, "frase": "x", "itens": [{"rotulo": None, "tipo": "numero", "valor": "7"}]}
    seis = " ".join(["Gastou 7."] * 6)
    assert gr.avaliar_resposta(seis + " Gastou 7.", [fato]) == "tamanho"
    assert gr.avaliar_resposta(seis, [fato]) is None
    vazio = {"ferramenta": "COMO_ECONOMIZAR", "periodo": None, "frase": "Não vi nada para ajustar.", "itens": []}
    cheio = {"ferramenta": "COMO_ECONOMIZAR", "periodo": None, "frase": "Revise 7 assinaturas.",
             "itens": [{"rotulo": None, "tipo": "numero", "valor": "7"}]}
    assert not gr._tem_economia([vazio]) and gr._tem_economia([cheio])
    assert gr.avaliar_resposta("Gastou 7. Conselho: revise as assinaturas.", [fato]) == "meta"
    assert gr.avaliar_resposta(seis + " Conselho: revise as assinaturas.", [fato, cheio]) is None


@pytest.mark.skipif(not FATOS.exists(), reason="fatos.jsonl não gerado")
def test_caso_de_resposta_usa_fatos_verificaveis_e_sem_itens_so_deterministico():
    fatos, pulados = gr.carregar_fatos()
    assert len(fatos) > 10000 and 0 <= pulados < 400, pulados
    com, sem = gr.separar_fatos(fatos)
    assert sem and all(not f["itens"] for f in sem) and all(f["itens"] for f in com)
    for i in range(200):
        pergunta, escolhidos, det = gr.montar_caso(i, com, sem)
        assert "{" not in pergunta, pergunta
        # até 4 fatos pedidos; a média e o conselho do app vêm além deles
        assert pergunta and 1 <= sum("chamada" in f for f in escolhidos) <= 4
        assert all(gr.fato_se_verifica(f) for f in escolhidos)
        if i % gr.SEM_ITENS_A_CADA == 0:
            assert det and len(escolhidos) == 1 and not escolhidos[0]["itens"]
            assert gr._tentar(pergunta, escolhidos, True)[1] == escolhidos[0]["frase"]
        else:
            assert not det and all(f["itens"] for f in escolhidos)


@pytest.mark.skipif(not FATOS.exists(), reason="fatos.jsonl não gerado")
def test_perguntas_de_resposta_nao_vazam_o_teste():
    fatos, _ = gr.carregar_fatos()
    com, sem = gr.separar_fatos(fatos)
    guarda = gp.Guarda()
    # o guarda é usado pelo gerador antes de chamar o professor; aqui só confirmo que ele pega os casos de teste
    teste = json.loads(TESTE.read_text(encoding="utf-8").splitlines()[26])["pergunta"]
    assert not guarda.aceita(teste)
    assert not guarda.aceita(teste.upper() + "!!")


@pytest.mark.llama
@pytest.mark.skipif(not _professor_no_ar(), reason="professor (porta 8081) fora do ar")
def test_professor_parafraseia_planos(tmp_path):
    gp.gerar(40, tmp_path, usar_professor=True, taxa_parafrase=1.0, log=lambda s: None)
    linhas = [json.loads(l) for l in (tmp_path / "plano_treino.jsonl").read_text(encoding="utf-8").splitlines()]
    assert linhas
    for l in linhas:
        assert l["saida"].startswith('{"chamadas":[')


@pytest.mark.llama
@pytest.mark.skipif(not (_professor_no_ar() and FATOS.exists()), reason="professor ou fatos ausentes")
def test_professor_gera_respostas_verificadas(tmp_path):
    resultado = gr.gerar(6, tmp_path, log=lambda s: None)
    assert resultado["aprovadas"] >= 6
    linhas = [json.loads(l) for l in (tmp_path / "resposta_treino.jsonl").read_text(encoding="utf-8").splitlines()]
    assert linhas and all(l["prompt"].endswith("<|im_start|>assistant\n") and l["saida"] for l in linhas)


def test_continuacoes_e_perguntar_estao_nos_exemplos():
    exemplos = _exemplos()
    depois = [e for e in exemplos if e["historico"] and '"perguntar"' in e["historico"][-1][1]]
    sobre = [e for e in exemplos if e["historico"] and e["chamadas"] == [{"f": "atipicos", "periodo": "ultimos_6"}]]
    assert len(depois) >= 800 and len(sobre) >= 300, (len(depois), len(sobre))
    for e in exemplos:
        if len(e["chamadas"]) > 1:
            assert all(c["f"] != "perguntar" for c in e["chamadas"]), e
    assert gp.ler_plano('{"chamadas":[{"f":"perguntar","falta":"valor"},{"f":"assinaturas"}]}', "2026-11", [])[0]["ferramenta"] == "assinaturas"


def test_registros_do_dono_ficam_fora_do_treino():
    guarda = gp.Guarda()
    assert not guarda.aceita("Teve mais algum? Você disse que são dois")


def test_reforco_de_recusa_so_gera_fora_do_escopo():
    ex = [gp.montar_exemplo(i) for i in range(gp.TOTAL_BASE, gp.TOTAL)]
    assert len(ex) >= 1000
    assert all(e["chamadas"] == [] for e in ex)
    assert 0.35 <= sum(bool(e["historico"]) for e in ex) / len(ex) <= 0.65
    textos = " ".join(gp.normalizar(e["pergunta"]) for e in ex)
    assert all(pista in textos for pista in ("posso", "investir", "dolar"))


def test_recusas_novas_ficam_fora_do_treino():
    novas = [json.loads(l) for l in gp.RECUSAS_NOVAS.read_text(encoding="utf-8").splitlines()]
    assert len(novas) >= 20 and all(l["plano_esperado"] == [] for l in novas)
    guarda = gp.Guarda()
    assert all(guarda.parecida_com_teste(gp.normalizar(l["pergunta"])) for l in novas)


def test_recortes_do_contrato_4_aparecem_e_a_pergunta_os_diz():
    import collections
    vistos = collections.Counter()
    for e in _exemplos():
        for c in e["chamadas"]:
            vistos.update(k for k in ("dia", "ate_dia", "dia_semana", "pagamento", "cartao", "acima", "abaixo") if k in c)
            texto = gp.normalizar(e["pergunta"])
            if "cartao" in c:
                assert c["cartao"] in e["cartoes"]
                assert gp.normalizar(c["cartao"]) in texto, e
            if "dia" in c and not e["historico"]:
                assert str(c["dia"]) in texto, e
    assert all(vistos[k] >= 150 for k in ("dia", "ate_dia", "dia_semana", "pagamento", "cartao", "acima", "abaixo")), vistos


def test_media_sem_periodo_olha_os_ultimos_seis_meses():
    def periodo(campos):
        return gp.ler_plano('{"chamadas":[{"f":"consultar",%s}]}' % campos, "2026-11", [])[0]["periodo"]

    assert periodo('"medida":"media"') == "ultimos_6"
    for campos in ('"medida":"media","periodo":"atual"', '"medida":"media","dia":5', '"medida":"media","ate_mes":"atual"',
                   '"medida":"media","comparar_com":"anterior"', '"medida":"total"'):
        assert periodo(campos) == "2026-11", campos
    assert periodo('"medida":"media","periodo":"2026-08"') == "2026-08"


def test_texto_com_nome_de_categoria_vira_a_categoria():
    cats = ["🍔 Lanche", "Saúde"]

    def ler(campos):
        return gp.ler_plano('{"chamadas":[{"f":"consultar",%s}]}' % campos, "2026-11", cats)[0]

    assert (ler('"texto":"lanche"')["categoria"], ler('"texto":"lanche"')["texto"]) == ("🍔 Lanche", None)
    assert ler('"texto":"saude"')["categoria"] == "Saúde"
    assert (ler('"texto":"uber"')["categoria"], ler('"texto":"uber"')["texto"]) == (None, "uber")
    assert ler('"categoria":"Saúde","texto":"lanche"')["texto"] == "lanche"
    assert ler('"tipo":"receita","texto":"lanche"')["categoria"] is None


def test_conselho_fora_de_economia_e_rejeitado():
    fatos = [{"ferramenta": "CONSULTAR", "periodo": "novembro", "frase": "Em novembro você gastou R$ 10.",
              "itens": [{"rotulo": None, "tipo": "reais", "valor": "10"}]}]
    assert gr.avaliar_resposta("Em novembro você gastou R$ 10. Revise seus gastos.", fatos) == "meta"
    assert chr(8) not in gr._CONSELHO.pattern


def test_periodo_entre_meses_diz_as_duas_pontas():
    rnd = random.Random(3)
    dias = {"f": "consultar", "periodo": "2026-10", "dia": 4, "ate_mes": "2026-11", "ate_dia": 6}
    meses = {"f": "consultar", "periodo": "2025-12", "ate_mes": "2026-02"}
    for _ in range(60):
        cru = gp.texto_da_chamada(dias, rnd)
        t = gp.normalizar(cru)
        assert re.search(r"\b4\b", t) and re.search(r"\b6\b", t), t
        assert ("outubro" in t and "novembro" in t) or ("4/10" in cru and "6/11" in cru), cru
        t = gp.normalizar(gp.texto_da_chamada(meses, rnd))
        assert "dezembro" in t and "fevereiro" in t, t


def test_periodos_entre_meses_aparecem_no_treino():
    cs = [c for e in _exemplos() for c in e["chamadas"] if "ate_mes" in c]
    assert len(cs) >= 300
    assert sum("dia" in c and "ate_dia" in c for c in cs) >= 100
    assert sum("dia" not in c and "ate_dia" not in c for c in cs) >= 80
    assert any(c["ate_mes"] == "atual" for c in cs)


def test_professor_recebe_um_estilo_por_pergunta_e_o_treino_nao(monkeypatch):
    vistos = []
    frase = "Em novembro você gastou R$ 10."
    monkeypatch.setattr(gp, "completar", lambda prompt, **kw: vistos.append(prompt) or frase)
    fato = {"ferramenta": "CONSULTAR", "periodo": "novembro", "frase": frase,
            "itens": [{"rotulo": None, "tipo": "reais", "valor": "10"}]}
    for n in range(60):
        prompt, _, _ = gr._tentar("pergunta numero %d" % n, [fato], False)
        assert not any(e and e in prompt for e in gr.ESTILOS)
    pedidos = [e for e in gr.ESTILOS if e]
    assert all(sum(e in p for e in pedidos) <= 1 for p in vistos)
    assert len({e for p in vistos for e in pedidos if e in p}) >= 10
    assert not any("gerúndio" in e for e in pedidos)
    assert "Diga cada período do jeito que o fato diz" in vistos[0] and "Não faça contas" in vistos[0]


def test_resposta_leva_o_contexto_do_fato_e_a_conversa():
    base = {"ferramenta": "CONSULTAR", "periodo": "novembro", "frase": "Em novembro você gastou R$ 10.",
            "itens": [{"rotulo": None, "tipo": "reais", "valor": "10"}], "chamada": {"f": "consultar"}}
    extra = {"ferramenta": "CONSULTAR", "periodo": None, "frase": "Para comparar, a média foi de R$ 8.",
             "itens": [{"rotulo": None, "tipo": "reais", "valor": "8"}]}
    _, fatos, _ = gr.montar_caso(1, [dict(base, contexto=[extra])] * 5, [base])
    assert extra in fatos
    conversa = gr.conversa_do_caso(1, [base])
    assert conversa and not gr.conversa_do_caso(2, [base])
    prompt = contrato.montar_prompt_resposta("agora", [base], conversa)
    assert gr._pergunta_da_resposta(prompt) == "agora"
