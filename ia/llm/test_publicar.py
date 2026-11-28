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
        corpo = (tmp_path / "s" / "catalogo-c2.json").read_bytes()
        dados = json.loads(corpo)
        assert dados["sequencia"] == esperado and dados["contrato"] == 2
    a = dados["modelos"][0]["arquivos"][0]
    assert a["bytes"] == 6 and a["nome"].endswith(a["sha256"][:8] + ".gguf") and a["url"].startswith(pc.BASE)
    pc.carregar_chave(chave).public_key().verify((tmp_path / "s" / "catalogo-c2.sig").read_bytes(), corpo, ec.ECDSA(hashes.SHA256()))
    with pytest.raises(SystemExit):
        pc.main(["--criar-chave"], chave_em=chave)


def test_golden_do_app(request):
    """Com --atualizar-golden grava o catálogo que o CatalogoTest do app precisa aceitar."""
    if request.config.getoption("--atualizar-golden"):
        chave = ec.generate_private_key(ec.SECP256R1())
        arquivo = {"nome": "m-aaaaaaaa.gguf", "url": pc.BASE + "modelo-ia-v3/m-aaaaaaaa.gguf", "sha256": "a" * 64, "bytes": 10}
        corpo, sig = pc.montar([{"modo": "MEDIA", "ramMinimaBytes": 5, "tempoLimiteMs": 45000, "arquivos": [arquivo]}], 1, chave)
        GOLDEN.mkdir(parents=True, exist_ok=True)
        (GOLDEN / "catalogo-c2.json").write_bytes(corpo)
        (GOLDEN / "catalogo-c2.sig.b64").write_text(base64.b64encode(sig).decode(), encoding="ascii")
        (GOLDEN / "chave.pub").write_text(pc.publica(chave), encoding="ascii")
    chave_publica = pc.serialization.load_der_public_key(base64.b64decode((GOLDEN / "chave.pub").read_text()))
    chave_publica.verify(base64.b64decode((GOLDEN / "catalogo-c2.sig.b64").read_text()),
                         (GOLDEN / "catalogo-c2.json").read_bytes(), ec.ECDSA(hashes.SHA256()))
