import base64
import json
from pathlib import Path

import pytest
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import ec

import publicar_catalogo as pc

GOLDEN = Path(__file__).resolve().parents[2] / "app/src/test/resources/ia/llm/catalogo"


def test_monta_assina_e_nao_envia_sem_publicar(tmp_path, monkeypatch):
    def proibido(*a, **k):
        raise AssertionError("não pode chamar o gh")

    monkeypatch.setattr(pc.subprocess, "run", proibido)
    (tmp_path / "g").mkdir()
    (tmp_path / "g" / "motapp-media-q4km.gguf").write_bytes(b"modelo")
    chave = tmp_path / "k.pem"
    pc.main(["--criar-chave"], chave_em=chave)
    for esperado in (1, 2):
        pc.main(["--modos", "MEDIA"], chave_em=chave, saida=tmp_path / "s", gguf=tmp_path / "g")
        corpo = (tmp_path / "s" / "catalogo-c4.json").read_bytes()
        dados = json.loads(corpo)
        assert dados["sequencia"] == esperado and dados["contrato"] == 4
    a = dados["modelos"][0]["arquivos"][0]
    assert a["bytes"] == 6 and a["nome"].endswith(a["sha256"][:8] + ".gguf") and a["url"].startswith(pc.BASE)
    pc.carregar_chave(chave).public_key().verify((tmp_path / "s" / "catalogo-c4.sig").read_bytes(), corpo, ec.ECDSA(hashes.SHA256()))
    with pytest.raises(SystemExit):
        pc.main(["--criar-chave"], chave_em=chave)


def test_golden_do_app(request):
    """Com --atualizar-golden grava o catálogo que o CatalogoTest do app precisa aceitar."""
    if request.config.getoption("--atualizar-golden"):
        chave = ec.generate_private_key(ec.SECP256R1())
        arquivo = {"nome": "m-aaaaaaaa.gguf", "url": pc.BASE + "modelo-ia-v3/m-aaaaaaaa.gguf", "sha256": "a" * 64, "bytes": 10}
        corpo, sig = pc.montar([{"modo": "MEDIA", "ramMinimaBytes": 5, "tempoLimiteMs": 45000, "arquivos": [arquivo]}], 1, chave)
        GOLDEN.mkdir(parents=True, exist_ok=True)
        (GOLDEN / "catalogo-c3.json").write_bytes(corpo)
        (GOLDEN / "catalogo-c3.sig.b64").write_text(base64.b64encode(sig).decode(), encoding="ascii")
        (GOLDEN / "chave.pub").write_text(pc.publica(chave), encoding="ascii")
    chave_publica = pc.serialization.load_der_public_key(base64.b64decode((GOLDEN / "chave.pub").read_text()))
    chave_publica.verify(base64.b64decode((GOLDEN / "catalogo-c3.sig.b64").read_text()),
                         (GOLDEN / "catalogo-c3.json").read_bytes(), ec.ECDSA(hashes.SHA256()))


def _arquivos_da_inteligente(tmp_path):
    g = tmp_path / "g"
    g.mkdir()
    (g / "qwen35-2b-base-q4km.gguf").write_bytes(b"base")
    (g / "motapp-inteligente-adaptador.gguf").write_bytes(b"ajuste")
    pc.main(["--criar-chave"], chave_em=tmp_path / "k.pem")
    return {"chave_em": tmp_path / "k.pem", "saida": tmp_path / "s", "gguf": g}


def test_inteligente_sai_como_base_mais_adaptador(tmp_path, monkeypatch):
    def proibido(*a, **k):
        raise AssertionError("não pode chamar o gh")

    monkeypatch.setattr(pc.subprocess, "run", proibido)
    pc.main([], **_arquivos_da_inteligente(tmp_path))
    modelos = json.loads((tmp_path / "s" / "catalogo-c4.json").read_bytes())["modelos"]
    assert [m["modo"] for m in modelos] == ["INTELIGENTE"]
    base, ajuste = modelos[0]["arquivos"]
    assert "/modelo-ia-base/" in base["url"] and not base.get("adaptador")
    assert "/modelo-ia-v4/" in ajuste["url"] and ajuste["adaptador"] is True


def test_completa_sai_com_a_base_dividida_e_o_nome_que_o_llama_exige(tmp_path):
    g = tmp_path / "g"
    partes = g / "partes" / "qwen35-4b-base-q4km"
    partes.mkdir(parents=True)
    for n, texto in ((1, b"um"), (2, b"dois")):
        (partes / ("qwen35-4b-base-q4km-%05d-of-00002.gguf" % n)).write_bytes(texto)
    (g / "motapp-completa-adaptador.gguf").write_bytes(b"ajuste")
    pc.main(["--criar-chave"], chave_em=tmp_path / "k.pem")
    pc.main(["--modos", "COMPLETA", "--gguf", str(g)], chave_em=tmp_path / "k.pem", saida=tmp_path / "s")
    modelo = json.loads((tmp_path / "s" / "catalogo-c4.json").read_bytes())["modelos"][0]
    um, dois, ajuste = modelo["arquivos"]
    assert modelo["modo"] == "COMPLETA" and modelo["ramMinimaBytes"] == 7_000_000_000
    assert um["nome"].endswith("-00001-of-00002.gguf")
    assert dois["nome"] == um["nome"].replace("-00001-of-", "-00002-of-")
    assert um["url"].endswith(um["nome"]) and "/modelo-ia-base/" in dois["url"]
    assert ajuste["adaptador"] is True


def test_publicar_nao_reenvia_o_que_ja_esta_na_release(tmp_path, monkeypatch):
    kw = _arquivos_da_inteligente(tmp_path)
    ja_la = pc.descrever(kw["gguf"] / "qwen35-2b-base-q4km.gguf", "modelo-ia-base")[1]
    comandos = []

    def falso(cmd, **k):
        comandos.append(cmd)
        nomes = ja_la if "modelo-ia-base" in cmd else ""
        return pc.subprocess.CompletedProcess(cmd, 0, stdout=nomes + "\n", stderr="")

    monkeypatch.setattr(pc.subprocess, "run", falso)
    pc.main(["--publicar"], **kw)
    envios = [c for c in comandos if c[1:3] == ["release", "upload"]]
    assert [c[3] for c in envios] == ["modelo-ia-v4", "modelo-ia-catalogo"]
    assert envios[0][4].endswith(".gguf") and "adaptador" in envios[0][4]
