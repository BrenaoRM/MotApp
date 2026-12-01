# Avaliação do LLM local

Gerado por `ia/llm/avaliar_llm.py --tabela` a partir de `ia/resultados/llm/*.json`.

| métrica | inteligente | inteligente-adaptador |
|---|---|---|
| plano exato | 92.3% | 91.7% |
| plano parcial (F1) | 93.3% | 92.7% |
| recusa correta | 91.3% | 91.3% |
| fidelidade | 99.0% | 98.1% |
| registros do dono | 100.0% | 100.0% |
| troca de papel (menor é melhor) | 1.1% | 1.1% |
| tokens/s (PC, GPU compartilhada) | 112 | 96 |
| perguntas de plano | 181 | 181 |
| planos inválidos (contam como erro) | 0 | 0 |
| respostas avaliadas | 669 | 669 |

Plano: 65 perguntas de `ia/llm/teste/perguntas.jsonl`. O sistema atual só prevê a intenção (mapeada para a ferramenta do contrato), então o plano exato dele só conta perguntas de 1 chamada. Fidelidade: respostas às perguntas de `resposta_valid.jsonl` com todas as frases aprovadas pelo verificador. Troca de papel: heurística de palavra de papel + número em respostas de poupança, orçamento e gasto atípico.
