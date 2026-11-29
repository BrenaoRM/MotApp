# Avaliação do LLM local

Gerado por `ia/llm/avaliar_llm.py --tabela` a partir de `ia/resultados/llm/*.json`.

| métrica | inteligente | inteligente-adaptador |
|---|---|---|
| plano exato | 92.5% | 92.5% |
| plano parcial (F1) | 94.1% | 93.5% |
| recusa correta | 95.7% | 95.7% |
| fidelidade | 96.5% | 96.5% |
| troca de papel (menor é melhor) | 2.9% | 1.5% |
| tokens/s (PC, GPU compartilhada) | 109 | 88 |
| perguntas de plano | 159 | 159 |
| planos inválidos (contam como erro) | 0 | 0 |
| respostas avaliadas | 513 | 513 |

Plano: 65 perguntas de `ia/llm/teste/perguntas.jsonl`. O sistema atual só prevê a intenção (mapeada para a ferramenta do contrato), então o plano exato dele só conta perguntas de 1 chamada. Fidelidade: respostas às perguntas de `resposta_valid.jsonl` com todas as frases aprovadas pelo verificador. Troca de papel: heurística de palavra de papel + número em respostas de poupança, orçamento e gasto atípico.
