"""Assina e publica o catálogo de modelos que o app lê (Design - Catálogo de modelos).

    python publicar_catalogo.py --criar-chave          # uma vez: grava a chave privada e mostra a pública (vai no app)
    python publicar_catalogo.py                        # monta e assina em ia/llm/catalogo/, sem enviar nada
    python publicar_catalogo.py --publicar             # envia os GGUF e o catálogo ao GitHub (só com o OK do dono)
    python publicar_catalogo.py --modos INTELIGENTE,COMPLETA --gguf <pasta>   # o catálogo substitui a lista inteira

A chave privada fica em %USERPROFILE%/.motapp/catalogo.pem, fora do repositório, e nunca é sobrescrita.
"""
import argparse
import base64
import hashlib
import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

import contrato

AQUI = Path(__file__).resolve().parent
CHAVE = Path.home() / ".motapp" / "catalogo.pem"
SAIDA = AQUI / "catalogo"
GGUF = AQUI / "modelos" / "gguf"
REPO = "BrenaoRM/MotApp"
BASE = "https://github.com/%s/releases/download/" % REPO
RELEASE_DO_CATALOGO = "modelo-ia-catalogo"
RELEASE_DA_BASE = "modelo-ia-base"
# modo -> (arquivos (local, release fixa ou None = --release, é adaptador), RAM mínima, tempo limite por pergunta em ms)
MODOS = {
    "RAPIDA": ((("motapp-rapida-q4km.gguf", None, False),), 3_500_000_000, 30_000),
    "MEDIA": ((("motapp-media-q4km.gguf", None, False),), 5_000_000_000, 45_000),
    "INTELIGENTE": ((("qwen35-2b-base-q4km.gguf", RELEASE_DA_BASE, False),
                     ("motapp-inteligente-adaptador.gguf", None, True)), 5_000_000_000, 90_000),
    # base de 2,8 GB dividida (o GitHub aceita até 2 GB por arquivo); "*" = todas as partes, em ordem
    "COMPLETA": ((("partes/qwen35-4b-base-q4km/qwen35-4b-base-q4km-*-of-*.gguf", RELEASE_DA_BASE, False),
                  ("motapp-completa-adaptador.gguf", None, True)), 7_000_000_000, 180_000),
}
_PARTE = re.compile(r"-\d{5}-of-\d{5}$")


def criar_chave(caminho=CHAVE):
    caminho = Path(caminho)
    if caminho.exists():
        raise SystemExit("a chave já existe em %s; não vou sobrescrever" % caminho)
    chave = ec.generate_private_key(ec.SECP256R1())
    caminho.parent.mkdir(parents=True, exist_ok=True)
    caminho.write_bytes(chave.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                            serialization.NoEncryption()))
    return publica(chave)


def carregar_chave(caminho=CHAVE):
    return serialization.load_pem_private_key(Path(caminho).read_bytes(), None)


def publica(chave) -> str:
    return base64.b64encode(chave.public_key().public_bytes(
        serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)).decode()


def _sha256(arquivo: Path):
    h = hashlib.sha256()
    with open(arquivo, "rb") as f:
        while bloco := f.read(1 << 20):
            h.update(bloco)
    return h.hexdigest()


def descrever(arquivo: Path, release: str, marca=None):
    """(entrada do catálogo, nome publicado): o nome leva o começo do hash, então nada publicado é sobrescrito.

    Numa parte de modelo dividido, o hash ([marca], o mesmo para todas) vai antes do número da parte: o llama.cpp
    exige que as partes só difiram nesse número.
    """
    sha = _sha256(arquivo)
    parte = _PARTE.search(arquivo.stem)
    if parte:
        nome = "%s-%s%s.gguf" % (arquivo.stem[:parte.start()], marca or sha[:8], parte.group())
    else:
        nome = "%s-%s.gguf" % (arquivo.stem, sha[:8])
    return {"nome": nome, "url": BASE + release + "/" + nome, "sha256": sha, "bytes": arquivo.stat().st_size}, nome


def montar(modelos, sequencia: int, chave):
    """(json em bytes, assinatura DER)."""
    corpo = json.dumps({"contrato": contrato.carregar()["contrato"], "sequencia": sequencia, "modelos": modelos},
                       ensure_ascii=False, indent=1).encode("utf-8")
    return corpo, chave.sign(corpo, ec.ECDSA(hashes.SHA256()))


def _gh(*args):
    subprocess.run(["gh", *args, "--repo", REPO], check=True)


def _garantir_release(tag):
    if subprocess.run(["gh", "release", "view", tag, "--repo", REPO], capture_output=True).returncode != 0:
        _gh("release", "create", tag, "--prerelease", "--title", tag, "--notes", "Modelos da IA do MotApp.")


def _ja_publicado(release, nome):
    r = subprocess.run(["gh", "release", "view", release, "--repo", REPO, "--json", "assets", "-q", ".assets[].name"],
                       capture_output=True, text=True)
    return r.returncode == 0 and nome in r.stdout.split()


def main(argv=None, chave_em=CHAVE, saida=SAIDA, gguf=GGUF):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--criar-chave", action="store_true")
    ap.add_argument("--publicar", action="store_true")
    ap.add_argument("--release", default="modelo-ia-v4", help="pré-lançamento que recebe os GGUF")
    ap.add_argument("--modos", default="INTELIGENTE", help="modos no catálogo (só os aprovados na avaliação)")
    ap.add_argument("--gguf", help="pasta dos GGUF (padrão: modelos/gguf ao lado deste script)")
    a = ap.parse_args(argv)
    gguf = Path(a.gguf or gguf)
    if a.criar_chave:
        print(criar_chave(chave_em))
        return
    versao = contrato.carregar()["contrato"]
    saida = Path(saida)
    saida.mkdir(parents=True, exist_ok=True)
    arquivo_json = saida / ("catalogo-c%d.json" % versao)
    anterior = json.loads(arquivo_json.read_text(encoding="utf-8"))["sequencia"] if arquivo_json.exists() else 0
    modelos, envios = [], []
    for modo in a.modos.split(","):
        arquivos, ram, tempo = MODOS[modo]
        entradas = []
        for nome_local, fixa, adaptador in arquivos:
            release = fixa or a.release
            marca = None
            if "*" in nome_local:
                locais = sorted(gguf.glob(nome_local))
                if not locais:
                    raise SystemExit("não achei as partes %s em %s" % (nome_local, gguf))
                marca = hashlib.sha256("".join(map(_sha256, locais)).encode()).hexdigest()[:8]
            else:
                locais = [gguf / nome_local]
            for local in locais:
                entrada, nome = descrever(local, release, marca)
                if adaptador:
                    entrada["adaptador"] = True
                entradas.append(entrada)
                envios.append((local, nome, release))
        modelos.append({"modo": modo, "ramMinimaBytes": ram, "tempoLimiteMs": tempo, "arquivos": entradas})
    corpo, assinatura = montar(modelos, anterior + 1, carregar_chave(chave_em))
    arquivo_json.write_bytes(corpo)
    arquivo_sig = arquivo_json.with_suffix(".sig")
    arquivo_sig.write_bytes(assinatura)
    print("catálogo %d em %s" % (anterior + 1, arquivo_json))
    if not a.publicar:
        print("nada foi enviado (use --publicar)")
        return
    with tempfile.TemporaryDirectory() as pasta:
        for origem, nome, release in envios:
            _garantir_release(release)
            if _ja_publicado(release, nome):  # o nome leva o hash: é o mesmo arquivo (a base, numa nova versão)
                print("já publicado: %s" % nome)
                continue
            copia = Path(pasta) / nome
            shutil.copyfile(origem, copia)
            _gh("release", "upload", release, str(copia))
    # o catálogo vai por último: só aponta para arquivos que já estão lá
    _garantir_release(RELEASE_DO_CATALOGO)
    _gh("release", "upload", RELEASE_DO_CATALOGO, str(arquivo_json), str(arquivo_sig), "--clobber")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
