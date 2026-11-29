"""Do zero aos modelos avaliados, sem supervisão: professor -> dados -> treino do modo pedido -> tabela.

    .venv/Scripts/python rodar_tudo.py [--modo completa]   (retomável: relance e continua de onde parou)

Precisa de dados/gerados/fatos.jsonl (exportado pelo teste ExportarFatosParaTreino). Log: dados/gerados/geracao.log e
modelos/treinos.log.
"""
import argparse
import os
import subprocess
import sys
import time
from pathlib import Path

import requests

AQUI = Path(__file__).resolve().parent
GERADOS = AQUI / "dados" / "gerados"
PY = sys.executable
ENV = {**os.environ, "PYTHONIOENCODING": "utf8", "PYTHONUTF8": "1"}


def no_ar():
    try:
        return requests.get("http://127.0.0.1:8081/health", timeout=2).status_code == 200
    except requests.RequestException:
        return False


# a base publicada de cada modo (o adaptador é treinado sobre ela)
BASES_GGUF = {"inteligente": "qwen35-2b-base-q4km.gguf", "completa": "qwen35-4b-base-q4km.gguf"}


def comandos_do_adaptador(modo):
    """Exporta o adaptador do modo, avalia com a base (gerada na primeira vez) e atualiza a tabela."""
    gguf = AQUI / "modelos" / "gguf"
    base, adaptador = gguf / BASES_GGUF[modo], gguf / ("motapp-%s-adaptador.gguf" % modo)
    return ([PY, "-u", "exportar_gguf.py", "--lora", "modelos/lora/%s/final" % modo, "--adaptador", str(adaptador),
             "--base-gguf", str(base)],
            [PY, "-u", "avaliar_llm.py", "--modelo", str(base), "--adaptador", str(adaptador), "--nome", modo + "-adaptador"],
            [PY, "-u", "avaliar_llm.py", "--tabela"])


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--modo", default="inteligente", choices=sorted(BASES_GGUF))
    modo = ap.parse_args(argv).modo
    GERADOS.mkdir(parents=True, exist_ok=True)
    if not no_ar():
        with open(GERADOS / "servidor.log", "a", encoding="utf-8") as saida:
            subprocess.Popen([str(AQUI / "bin" / "llama-server.exe"), "-m", str(AQUI / "modelos" / "professor" / "Qwen3-8B-Q4_K_M.gguf"),
                              "-ngl", "99", "--port", "8081", "-c", "8192", "--cache-ram", "0"], stdout=saida, stderr=subprocess.STDOUT)
        for _ in range(180):
            if no_ar():
                break
            time.sleep(2)
        else:
            sys.exit("professor não subiu; veja dados/gerados/servidor.log")
    with open(GERADOS / "geracao.log", "a", encoding="utf-8") as log:
        for script in ("gerar_planos.py", "gerar_respostas.py"):
            subprocess.run([PY, "-u", script], cwd=str(AQUI), stdout=log, stderr=subprocess.STDOUT, env=ENV, check=True)
    # o rodar_treinos encerra o professor antes de usar a GPU
    # o Completa só é publicado como base + adaptador: fundir o 4B não serve e pesa na memória
    extra = ["--so-treino"] if modo == "completa" else []
    subprocess.run([PY, "-u", "rodar_treinos.py", "--modos", modo] + extra, cwd=str(AQUI), env=ENV, check=True)
    if not (AQUI / "modelos" / "lora" / modo / "final" / "adapter_config.json").exists():
        sys.exit("o treino não terminou; veja modelos/treinos.log")
    # o que é publicado: base + adaptador, avaliados juntos
    with open(AQUI / "modelos" / "adaptador.log", "a", encoding="utf-8") as log:
        for cmd in comandos_do_adaptador(modo):
            subprocess.run(cmd, cwd=str(AQUI), stdout=log, stderr=subprocess.STDOUT, env=ENV, check=True)


if __name__ == "__main__":
    main()
