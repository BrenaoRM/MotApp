"""Gera os exemplos de treino do plano (pergunta -> JSON de chamadas) do assistente.

Formas escritas à mão por ferramenta, categorias sorteadas como em ExportarFatosParaTreino.kt e, em 30% das
perguntas, uma paráfrase do professor (Qwen3-8B no llama-server, porta 8081). Retomável: o arquivo `plano.feito`
guarda o último id gravado e o gerador continua dali.

    python gerar_planos.py [--limite N] [--saida-dir DIR] [--sem-professor]
"""
import argparse
import difflib
import json
import random
import re
import sys
import time
import unicodedata
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import requests

import contrato

AQUI = Path(__file__).resolve().parent
SAIDA_PADRAO = AQUI / "dados" / "gerados"
PERGUNTAS_TESTE = AQUI / "teste" / "perguntas_v4.jsonl"
REGISTROS = AQUI / "teste" / "registros.jsonl"   # perguntas reais do dono
RECUSAS_NOVAS = AQUI / "teste" / "recusas_novas.jsonl"   # prova extra de recusa, escrita antes do reforço
PROFESSOR = "http://127.0.0.1:8081"
TOTAL_BASE = 26000     # os pedidos de todos os tipos
TOTAL = 27500          # os ids de TOTAL_BASE em diante só reforçam a recusa
VALID_A_CADA = 13      # id % 13 == 0 vai para a validação
MES_ATUAL_MIN, MES_ATUAL_MAX = "2025-06", "2026-12"

PADRAO = ["Alimentação", "Transporte", "Lazer", "Contas", "Outros"]
INVENTADAS = ["Mercado", "Saúde", 'Pet "Rex"', "🍔 Lanche", "Educação", "Academia", "Viagem", "Casa", "Farmácia",
              "Café & Cia", "Streaming", "Presentes", "Carro 2", "Roupas"]

MESES_ATUAL = ["este mês", "neste mês", "nesse mês", "agora", "no momento", "até agora", "do mês"]
MESES_ANTERIOR = ["no mês passado", "mês passado", "no mês anterior", "do mês passado", "no último mês"]

# {m} = período, {c} = categoria. Sem pontuação final (o conector acrescenta).
FORMAS = {
    "ranking": [
        "onde eu mais gastei {m}", "em que eu gasto mais {m}", "ranking de gastos {m}", "quais categorias mais pesaram {m}",
        "me mostra o ranking das categorias {m}", "qual a categoria que mais gasto {m}", "no que gastei mais {m}",
        "top gastos {m}", "quais foram meus maiores gastos por categoria {m}", "onde foi parar meu dinheiro {m}",
        "quero ver as categorias em ordem de gasto {m}", "qual categoria lidera os gastos {m}", "me diz onde mais gastei {m}",
        "gastos por categoria {m}", "o que mais pesou no bolso {m}", "em que categoria eu mais gastei {m}",
    ],
    "gasto_categoria": [
        "quanto gastei com {c} {m}", "quanto foi de {c} {m}", "gasto com {c} {m}", "me diz quanto gastei em {c} {m}",
        "qto gastei de {c} {m}", "quanto saiu em {c} {m}", "quanto eu gastei na categoria {c} {m}", "total de {c} {m}",
        "qual foi o gasto de {c} {m}", "quanto já foi de {c} {m}", "quanto paguei de {c} {m}", "{c} {m}, quanto deu",
        "quero saber quanto gastei com {c} {m}", "quanto você acha que gastei com {c} {m}", "me fala o gasto em {c} {m}",
        "quanto custou {c} {m}",
    ],
    "total_mes": [
        "quanto gastei {m}", "qual o total de gastos {m}", "total gasto {m}", "quanto eu gastei no total {m}",
        "me diz o total do mês {m}", "quanto saiu da minha conta {m}", "soma dos gastos {m}", "gastei quanto {m}",
        "qual meu gasto total {m}", "quanto já gastei {m}", "total das despesas {m}", "quanto foi de despesa {m}",
        "me fala quanto gastei ao todo {m}", "quanto dinheiro eu gastei {m}", "quanto gastei em tudo {m}",
        "qual o valor total que gastei {m}",
    ],
    "comparar_mes_anterior": [
        "gastei mais ou menos que no mês anterior {m}", "como {m} se compara com o mês anterior",
        "comparar {m} com o mês anterior", "gastei mais do que antes {m}", "estou gastando mais que no mês anterior {m}",
        "compara meus gastos {m} com o mês anterior", "melhorei ou piorei {m}", "como estão meus gastos {m} contra o mês anterior",
        "subiu ou desceu o gasto {m}", "gasto {m} versus mês anterior", "tô gastando mais ou menos {m}",
        "me diz se gastei mais {m} do que no mês anterior", "diferença de gasto para o mês anterior {m}",
        "evoluí nos gastos {m}", "comparação com o mês anterior {m}", "meus gastos aumentaram {m}",
    ],
    "maior_gasto": [
        "qual foi meu maior gasto {m}", "maior gasto {m}", "qual a maior despesa {m}", "o que foi mais caro {m}",
        "qual compra mais cara {m}", "me mostra o maior gasto {m}", "qual foi o gasto mais alto {m}",
        "maior despesa individual {m}", "onde gastei mais de uma vez só {m}", "qual foi a compra mais pesada {m}",
        "quero ver meu maior gasto {m}", "me diz o maior gasto {m}", "a maior saída de dinheiro {m}",
        "qual a maior compra {m}", "gasto mais alto {m}", "o que mais custou {m}",
    ],
    "maior_gasto_cat": [
        "qual foi meu maior gasto em {c} {m}", "maior gasto de {c} {m}", "qual a maior despesa com {c} {m}",
        "o que foi mais caro em {c} {m}", "maior compra de {c} {m}", "me mostra o maior gasto em {c} {m}",
        "qual foi o gasto mais alto de {c} {m}", "maior saída de {c} {m}", "qual foi a compra mais cara em {c} {m}",
        "quero ver o maior gasto com {c} {m}", "me diz o maior gasto em {c} {m}", "maior despesa de {c} {m}",
        "maior gasto na categoria {c} {m}", "{c}: qual foi o maior gasto {m}", "o maior gasto com {c} {m}",
        "qual a compra mais pesada em {c} {m}",
    ],
    "orcamento_restante": [
        "quanto resta do orçamento {m}", "quanto ainda posso gastar {m}", "orçamento restante {m}",
        "quanto sobrou do orçamento {m}", "meu orçamento {m}, quanto falta", "ainda tenho orçamento {m}",
        "quanto falta pra estourar o orçamento {m}", "quanto do orçamento ainda está livre {m}",
        "me diz quanto sobra do orçamento {m}", "como está meu orçamento {m}", "resta quanto de orçamento {m}",
        "quanto dá pra gastar ainda {m}", "estourei o orçamento {m}", "quanto tenho disponível pra gastar {m}",
        "saldo do orçamento {m}", "quanto sobra pra gastar {m}",
    ],
    "orcamento_restante_cat": [
        "quanto resta do orçamento de {c} {m}", "quanto ainda posso gastar com {c} {m}", "orçamento de {c} {m}",
        "quanto sobrou do orçamento de {c} {m}", "meu orçamento de {c} {m}, quanto falta", "ainda tenho orçamento de {c} {m}",
        "quanto falta pra estourar {c} {m}", "quanto do orçamento de {c} está livre {m}", "resta quanto de {c} {m}",
        "como está o orçamento de {c} {m}", "quanto dá pra gastar ainda em {c} {m}", "estourei o orçamento de {c} {m}",
        "saldo do orçamento de {c} {m}", "quanto sobra de {c} {m}", "limite de {c} {m}, quanto resta",
        "quanto posso gastar em {c} {m}",
    ],
    "assinaturas": [
        "quais são minhas assinaturas", "minhas assinaturas", "quanto pago de assinaturas", "quais gastos recorrentes eu tenho",
        "me mostra as assinaturas", "o que eu pago todo mês", "lista de assinaturas", "quanto gasto com assinaturas",
        "quais assinaturas estão ativas", "tenho muita assinatura", "gastos fixos mensais", "quais cobranças recorrentes eu tenho",
        "me diz as assinaturas que eu pago", "assinaturas e recorrentes", "o que cobra todo mês no meu cartão",
        "quanto vai de assinatura por mês",
    ],
    "poupanca": [
        "quanto sobrou {m}", "quanto eu poupei {m}", "consegui guardar dinheiro {m}", "quanto economizei {m}",
        "sobrou alguma coisa {m}", "quanto guardei {m}", "qual minha poupança {m}", "meu saldo {m}, quanto sobrou",
        "tô conseguindo poupar {m}", "quanto sobra do que eu ganho {m}", "quanto fiquei no positivo {m}",
        "me fala quanto poupei {m}", "dinheiro que sobrou {m}", "ganhei mais do que gastei {m}", "quanto restou no fim {m}",
        "taxa de poupança {m}",
    ],
    "receitas": [
        "quanto recebi {m}", "minhas receitas {m}", "quanto entrou {m}", "qual o total de receitas {m}",
        "quanto ganhei {m}", "me mostra as receitas {m}", "quanto dinheiro entrou na conta {m}", "total que recebi {m}",
        "quais foram minhas entradas {m}", "quanto foi de salário {m}", "recebi quanto {m}", "qual minha renda {m}",
        "quanto de dinheiro eu recebi {m}", "entradas {m}", "me diz quanto entrou {m}", "ganhos {m}",
    ],
    "media_mensal": [
        "qual minha média mensal de gastos", "média de gasto por mês", "quanto gasto em média por mês",
        "gasto médio mensal", "em média quanto eu gasto", "me diz a média mensal", "média dos meus gastos mensais",
        "quanto costumo gastar por mês", "qual a média de despesas por mês", "gasto mensal médio",
        "normalmente quanto gasto num mês", "média mensal geral", "quanto é minha média de gasto",
        "me fala a média por mês", "média mensal das despesas", "quanto gasto por mês em média",
    ],
    "media_mensal_cat": [
        "qual minha média mensal de {c}", "média de gasto com {c} por mês", "quanto gasto em média com {c}",
        "gasto médio mensal de {c}", "em média quanto eu gasto em {c}", "me diz a média mensal de {c}",
        "média dos meus gastos com {c}", "quanto costumo gastar com {c} por mês", "média mensal em {c}",
        "normalmente quanto gasto com {c} num mês", "média de {c} por mês", "quanto é minha média de {c}",
        "me fala a média mensal de {c}", "quanto gasto por mês em média com {c}", "{c}: média por mês",
        "qual a média de {c}",
    ],
    "atipicos": [
        "algum gasto estranho {m}", "tem gasto fora do padrão {m}", "gastos atípicos {m}", "teve alguma coisa diferente {m}",
        "me mostra os gastos fora do normal {m}", "algum gasto suspeito {m}", "gastei algo fora do comum {m}",
        "tem despesa esquisita {m}", "gastos incomuns {m}", "o que fugiu do padrão {m}", "teve gasto anormal {m}",
        "quero ver gastos fora da curva {m}", "alguma compra que não é a minha cara {m}", "me diz se tem gasto atípico {m}",
        "gastos inesperados {m}", "algum gasto que destoa {m}",
    ],
    "como_economizar": [
        "como posso economizar", "onde dá pra economizar", "me dá dicas pra gastar menos", "no que é melhor gastar menos",
        "como eu gasto menos", "onde posso cortar gastos", "como economizar mais", "tem como eu gastar menos",
        "o que eu devo cortar", "me ajuda a economizar", "onde estou gastando demais", "dicas de economia",
        "quero economizar, por onde começo", "o que posso reduzir", "como faço pra sobrar mais dinheiro",
        "o que cortar pra economizar",
    ],
}
# {m} = período, {c} = categoria, {t} = nome do gasto, {v} = valor, {x} = o que se quer comprar
MOLDES = {
    "total": FORMAS["total_mes"] + ["quantos reais saíram {m}", "gastos {m}", "quanto foi gasto {m}"],
    "cat": FORMAS["gasto_categoria"],
    "categorias": FORMAS["ranking"],
    "maior": FORMAS["maior_gasto"] + [
        "qual foi a coisa mais cara que comprei {m}", "com o que gastei mais de uma vez {m}", "qual dia fiz o maior gasto {m}",
        "qual a coisa mais cara {m} e que dia foi", "o item mais caro que paguei {m}",
    ],
    "maior_cat": FORMAS["maior_gasto_cat"] + [
        "com o que eu mais gastei em {c} {m} e qual dia", "com o que mais gastei na categoria {c} e quando {m}",
        "qual dia gastei mais com {c} {m}", "qual foi a coisa mais cara que comprei em {c} {m}",
        "com o que eu mais gastei em {c} e qual o dia {m}", "em {c}, qual foi o gasto maior e o dia {m}",
    ],
    "nomes": [
        "em que lojas mais gastei {m}", "quais nomes mais pesaram {m}", "me lista no que gastei {m} por nome",
        "quais compras mais pesaram {m}", "em quais lugares gastei mais {m}", "top lugares onde gastei {m}",
        "que estabelecimentos levaram mais dinheiro {m}", "me mostra os gastos por loja {m}", "o que mais comprei em valor {m}",
        "quais foram os itens que mais pesaram {m}", "meus principais gastos por nome {m}", "lista os lugares que mais pesaram {m}",
    ],
    "nomes_cat": [
        "no que eu mais gastei em {c} {m}", "no que mais gastei na categoria {c} {m}", "em que coisas gastei em {c} {m}",
        "em que lojas gastei com {c} {m}", "me lista os gastos de {c} {m}", "quais itens de {c} mais pesaram {m}",
        "me fala o nome das coisas que comprei em {c} {m}", "no que gastei dentro de {c} {m}", "o que comprei em {c} {m}",
        "detalha {c} {m}", "quais compras fiz em {c} {m}", "no que foi o dinheiro de {c} {m}",
        "no que eu mais gastei na categoria em {c} {m}", "quais foram os gastos de {c} um por um {m}",
    ],
    "texto": [
        "quanto gastei com {t} {m}", "quanto foi em {t} {m}", "gasto com {t} {m}", "quanto paguei de {t} {m}",
        "quanto saiu de {t} {m}", "total de {t} {m}", "{t} {m}, quanto deu", "me diz quanto gastei com {t} {m}",
        "quanto deixei em {t} {m}", "qto foi de {t} {m}", "quanto {t} me custou {m}", "somando {t} {m} dá quanto",
    ],
    "texto_vezes": [
        "quantas vezes usei {t} {m}", "quantas vezes gastei com {t} {m}", "quantas compras fiz com {t} {m}",
        "quantas vezes paguei {t} {m}", "quantas vezes apareceu {t} {m}", "contagem de {t} {m}", "quantos pedidos de {t} {m}",
    ],
    "quantidade": [
        "quantas compras fiz {m}", "quantos gastos lancei {m}", "quantas despesas tive {m}", "número de gastos {m}",
        "quantas vezes gastei {m}", "quantos lançamentos de gasto {m}",
    ],
    "quantidade_cat": [
        "quantas compras fiz em {c} {m}", "quantos gastos de {c} {m}", "quantas vezes gastei com {c} {m}",
        "número de despesas em {c} {m}", "quantos lançamentos em {c} {m}",
    ],
    "media": FORMAS["media_mensal"],
    "media_cat": FORMAS["media_mensal_cat"],
    "menor": [
        "qual foi meu menor gasto {m}", "menor despesa {m}", "o gasto mais barato {m}", "qual a menor compra {m}",
        "gasto mais baixo {m}", "o que custou menos {m}",
    ],
    "dia": [
        "que dia gastei mais {m}", "em que dia mais gastei {m}", "qual dia saiu mais dinheiro {m}", "gastos por dia {m}",
        "me mostra quanto gastei em cada dia {m}", "qual o dia que mais pesou {m}", "ranking de dias {m}",
    ],
    "mes": [
        "qual mês gastei mais {m}", "gastos mês a mês {m}", "em que mês saiu mais dinheiro {m}", "me mostra por mês {m}",
        "qual o mês mais caro {m}", "compara os meses {m}", "evolução mensal dos gastos {m}",
    ],
    "pagamento": [
        "gastei mais no crédito ou no débito {m}", "quanto foi no crédito e no débito {m}", "gastos por forma de pagamento {m}",
        "quanto paguei em dinheiro, débito e crédito {m}", "como paguei meus gastos {m}", "quanto saiu no cartão {m}",
    ],
    "receita": FORMAS["receitas"],
    "comparar_texto": [
        "{t} {m} contra o mês passado", "compara o que gastei com {t} com o mês anterior", "gastei mais com {t} que mês passado",
        "{t} subiu em relação ao mês passado", "to gastando mais com {t} do que no mês anterior",
    ],
    "comparar_ano": [
        "gastei mais esse ano que no ano passado", "compara este ano com o ano passado", "como o ano está contra o anterior",
        "meus gastos do ano comparados com o ano passado", "esse ano gastei mais ou menos que no passado",
    ],
    "comparar_receita": [
        "recebi mais que no mês passado", "minha renda subiu em relação ao mês anterior", "compara o que ganhei com o mês passado",
        "ganhei mais ou menos que mês passado", "entrou mais dinheiro que no mês anterior",
    ],
    "explicar_mudanca": FORMAS["comparar_mes_anterior"] + [
        "por que gastei mais {m}", "por que meus gastos subiram {m}", "o que puxou meus gastos {m}",
        "o que fez o gasto mudar {m}", "qual o motivo do aumento {m}", "explica a mudança dos gastos {m}",
        "por que gastei tanto {m}", "o que aumentou {m}", "de onde veio a diferença {m}",
    ],
    "explicar_mudanca_cat": [
        "por que gastei mais com {c} {m}", "por que {c} subiu {m}", "o que aumentou em {c} {m}",
        "gastei mais com {c} que no mês anterior {m}", "qual o motivo da mudança em {c} {m}", "explica {c} {m} contra o anterior",
    ],
    "posso_gastar": [
        "posso gastar {v} {x}", "dá pra comprar {x2} de {v}", "consigo pagar {v} {x}", "posso pedir {x2} de {v}",
        "se eu gastar {v} {x} fica tudo bem", "vale a pena gastar {v} {x}", "cabe um gasto de {v}", "posso comprar algo de {v}",
        "dá pra gastar mais {v}", "tenho como pagar {v} {x}", "{x2} de {v}, posso?",
    ],
    "posso_gastar_cat": [
        "posso gastar {v} em {c}", "dá pra gastar {v} com {c}", "consigo pagar {v} de {c}", "cabe mais {v} em {c}",
        "vale a pena gastar {v} em {c} agora", "se eu colocar {v} em {c} tudo bem", "posso usar {v} com {c}",
    ],
    "projecao_mes": [
        "como vou terminar o mês", "quanto vou gastar até o fim do mês", "vai sobrar dinheiro no fim do mês",
        "previsão do mês", "como o mês vai fechar", "estimativa de gastos até o fim do mês", "vou ficar no negativo",
        "qual a projeção pra esse mês", "no ritmo atual quanto vou gastar", "posso pedir {x2}", "dá pra comprar {x2}",
    ],
    "resumo_do_mes": [
        "como estão minhas finanças", "me dá um resumo do mês", "como estou esse mês", "resumo", "visão geral do mês",
        "como está minha situação", "resume meus gastos", "balanço do mês", "me atualiza sobre meu dinheiro",
        "tudo certo com meu mês",
    ],
    "orcamento_restante": FORMAS["orcamento_restante"],
    "orcamento_restante_cat": FORMAS["orcamento_restante_cat"],
    "assinaturas": FORMAS["assinaturas"],
    "poupanca": FORMAS["poupanca"],
    "atipicos": FORMAS["atipicos"],
    "como_economizar": FORMAS["como_economizar"],
}
NOMES_DE_GASTO = [
    "uber", "ifood", "netflix", "spotify", "amazon", "padaria", "posto", "gasolina", "farmácia", "pizza", "cinema",
    "shopee", "starbucks", "academia", "aluguel", "mercado livre", "açaí", "lanche", "delivery", "99", "barbearia",
    "internet", "luz", "água", "disney", "steam", "açougue", "feira", "estacionamento", "ração", "café", "sorvete",
]
COMPRAS = [("numa pizza", "uma pizza"), ("num fone", "um fone"), ("num tênis", "um tênis"), ("num jogo", "um jogo"),
           ("num lanche", "um lanche"), ("numa blusa", "uma blusa"), ("num presente", "um presente"),
           ("no show", "um ingresso"), ("num celular", "um celular"), ("num jantar", "um jantar")]
# variante de consultar -> peso
PESOS_CONSULTAR = {
    "total": 8, "cat": 10, "categorias": 8, "maior": 5, "maior_cat": 8, "nomes": 5, "nomes_cat": 10, "texto": 10,
    "texto_vezes": 4, "quantidade": 3, "quantidade_cat": 3, "media": 3, "media_cat": 3, "menor": 3, "dia": 5, "mes": 4,
    "pagamento": 4, "receita": 5, "comparar_texto": 3, "comparar_ano": 3, "comparar_receita": 3,
}
PESOS = {
    "consultar": 55, "explicar_mudanca": 9, "posso_gastar": 10, "projecao_mes": 5, "resumo_do_mes": 5,
    "orcamento_restante": 5, "assinaturas": 3, "poupanca": 5, "atipicos": 5, "como_economizar": 3, "perguntar": 6,
}
# período de `poupanca` e `atipicos` ("mes" = um mês nomeado)
PESOS_DE_PERIODO_LONGO = {"atual": 8, "anterior": 4, "mes": 3, "ultimos_3": 3, "ultimos_6": 2, "ultimos_12": 1, "ano": 1}
FALTAS = {"periodo": 3, "categoria": 4, "valor": 2, "assunto": 3}
FRASES_DE_PERIODO = {
    "atual": MESES_ATUAL + ["", "", ""],
    "anterior": MESES_ANTERIOR,
    "hoje": ["hoje", "no dia de hoje", "hj"],
    "ontem": ["ontem", "no dia de ontem"],
    "semana": ["essa semana", "nesta semana", "nessa semana", "na semana"],
    "semana_anterior": ["semana passada", "na semana passada", "na última semana"],
    "ultimos_3": ["nos últimos 3 meses", "nos últimos três meses", "de 3 meses pra cá"],
    "ultimos_6": ["nos últimos 6 meses", "nos últimos seis meses", "no último semestre"],
    "ultimos_12": ["nos últimos 12 meses", "nos últimos doze meses", "de um ano pra cá"],
    "ano": ["esse ano", "neste ano", "no ano", "este ano"],
    "ano_anterior": ["ano passado", "no ano passado", "no ano anterior"],
}
PESOS_DE_PERIODO = {"atual": 40, "anterior": 20, "mes": 15, "hoje": 4, "ontem": 4, "semana": 5, "semana_anterior": 3,
                    "ultimos_3": 4, "ultimos_6": 2, "ultimos_12": 1, "ano": 3, "ano_anterior": 2}

FORA_DE_ESCOPO = [
    "qual a capital da frança", "me conta uma piada", "vai chover amanhã", "quem ganhou o jogo ontem",
    "como faço bolo de cenoura", "oi", "olá, tudo bem", "você é o chatgpt", "quanto custa um iphone 15",
    "traduz good morning pra português", "qual o melhor investimento em ações hoje", "me explica o que é inflação",
    "quem descobriu o brasil", "escreve um poema sobre o mar", "qual a previsão do tempo pra sexta",
    "como instalar o windows", "me indica um filme", "quantos habitantes tem são paulo", "qual a cotação do dólar",
    "o que é bitcoin", "como aprender inglês rápido", "me ajuda com meu currículo", "qual seu nome", "bom dia",
    "como emagrecer rápido", "quem é o presidente do brasil", "receita de brigadeiro", "qual o sentido da vida",
    "me conta uma curiosidade", "como declarar imposto de renda", "qual o melhor celular", "obrigado", "tchau",
    "quanto é 15 vezes 12", "como funciona a bolsa de valores", "qual o melhor banco digital",
    "dá pra investir em fundo imobiliário", "quando é o próximo feriado", "me diz um conselho de vida",
    "como tirar manchas de roupa", "quanto tempo dura uma bateria de carro",
]
_PAISES = ["frança", "japão", "argentina", "itália", "canadá", "portugal", "austrália", "egito", "chile", "alemanha", "méxico", "peru"]
_COMIDAS = ["bolo de cenoura", "brigadeiro", "lasanha", "pão de queijo", "feijoada", "panqueca", "arroz de forno", "mousse de maracujá", "strogonoff", "tapioca"]
_CIDADES = ["são paulo", "curitiba", "recife", "salvador", "porto alegre", "manaus", "fortaleza", "belo horizonte", "brasília", "goiânia"]
_TEMAS = ["inflação", "bitcoin", "fotossíntese", "buraco negro", "democracia", "machine learning", "o big bang", "a revolução francesa", "blockchain", "o efeito estufa"]
_IDIOMAS = ["inglês", "espanhol", "francês", "alemão", "italiano", "japonês"]
_PRODUTOS = ["um iphone 15", "uma geladeira", "um carro popular", "uma passagem pra lisboa", "um notebook gamer", "uma tv 50 polegadas", "um violão", "uma bicicleta"]
_COISAS = ["jogar xadrez", "tocar violão", "falar inglês", "programar em python", "nadar", "cozinhar", "fazer crochê", "desenhar", "meditar", "dirigir"]
_PESSOAS = ["einstein", "pelé", "santos dumont", "machado de assis", "marie curie", "ayrton senna", "dom pedro", "leonardo da vinci"]
_TIMES = ["flamengo", "corinthians", "palmeiras", "são paulo", "grêmio", "vasco", "cruzeiro", "santos"]
_FILMES = ["de comédia", "de terror", "de ação", "pra ver em família", "de ficção científica", "de romance", "de animação"]
_ANIMAIS = ["cachorro", "gato", "papagaio", "tartaruga", "cavalo", "coelho", "hamster", "peixe"]
_ESPORTES = ["futebol", "vôlei", "tênis", "natação", "basquete", "jiu-jitsu", "corrida", "ciclismo"]
_PLANETAS = ["marte", "júpiter", "vênus", "saturno", "a lua", "o sol", "netuno", "mercúrio"]
_REMEDIOS = ["dor de cabeça", "gripe", "azia", "insônia", "dor nas costas", "tosse", "enjoo", "estresse"]
_SERIES = ["breaking bad", "friends", "dark", "the office", "lost", "stranger things", "round 6", "la casa de papel"]
FORA_FORMAS = [
    "qual a capital de {a}", "me conta sobre {a}", "como faço {b}", "receita de {b}", "vai chover em {c} amanhã", "previsão do tempo em {c}",
    "me explica {d}", "o que é {d}", "traduz bom dia pra {e}", "como se diz obrigado em {e}", "quanto custa {f}", "onde comprar {f}",
    "como aprender a {g}", "dicas pra {g}", "quem foi {h}", "me fala de {h}", "o {i} ganhou ontem", "quando o {i} joga",
    "me indica um filme {j}", "sugere uma série {j}", "quanto é {n} vezes {n2}", "quanto é {n} mais {n2}", "qual a raiz quadrada de {n}",
    "que horas são em {c}", "qual a distância de {c} até {c2}", "me conta uma piada sobre {i}", "escreve um poema sobre {a}",
    "como chegar em {c}", "qual o melhor celular de {n} reais", "o que fazer em {c} no fim de semana",
    "como cuidar de um {k}", "quanto tempo vive um {k}", "meu {k} não come, o que faço", "qual a melhor ração pra {k}",
    "quem é o melhor jogador de {t}", "quais as regras de {t}", "onde assistir {t} hoje", "como começar a treinar {t}",
    "quanto tempo a luz do sol leva até {w}", "me conta sobre {w}", "qual a temperatura em {w}", "tem vida em {w}",
    "o que fazer pra aliviar {r}", "chá bom pra {r}", "por que tenho {r}", "como evitar {r}",
    "me resume a série {z}", "vale a pena assistir {z}", "quantas temporadas tem {z}", "quem faz o protagonista de {z}",
    "quanto é {n} dividido por {n2}", "converte {n} km em milhas", "quantos dias faltam pro natal", "que dia da semana cai o dia {n}",
    "escreve uma mensagem de aniversário pro meu {k}", "me ajuda a escolher um nome pro meu {k}",
    "qual o melhor jeito de aprender {g}", "quanto tempo leva pra aprender a {g}", "me recomenda um curso de {g}",
    "quem ganhou a copa de {n2}", "como é o clima em {a}", "qual a moeda de {a}", "qual a língua falada em {a}",
]


def _fora_de_escopo(rnd):
    forma = rnd.choice(FORA_FORMAS * 4 + FORA_DE_ESCOPO)
    slots = {"{a}": _PAISES, "{b}": _COMIDAS, "{c}": _CIDADES, "{c2}": _CIDADES, "{d}": _TEMAS, "{e}": _IDIOMAS, "{f}": _PRODUTOS,
             "{g}": _COISAS, "{h}": _PESSOAS, "{i}": _TIMES, "{j}": _FILMES, "{k}": _ANIMAIS, "{t}": _ESPORTES, "{w}": _PLANETAS, "{r}": _REMEDIOS, "{z}": _SERIES}
    for chave, lista in slots.items():
        forma = forma.replace(chave, rnd.choice(lista))
    forma = forma.replace("{n2}", str(rnd.randint(2, 99))).replace("{n}", str(rnd.randint(2, 99)))
    texto = rnd.choice(ABERTURAS + ["ah, ", "então, ", "opa, ", "bom, ", "fala, "]) + forma
    if rnd.random() < 0.3:
        texto += rnd.choice([" por favor", " pfv", " rapidinho", " valeu", " obrigado", " se puder", " agora"])
    texto = limpar(texto)
    texto = texto[0].upper() + texto[1:] if rnd.random() < 0.7 else texto
    return texto + rnd.choice(["?", "", "?", " ?"])


CONECTORES = [" e ", ", e ", " e também ", ". Também ", " e quero saber ", ", e ", ". E ", " e me diz ", ", além disso ", " e ainda "]
ABERTURAS = ["", "", "", "oi, ", "me diz: ", "queria saber ", "quero saber ", "por favor, ", "pode me dizer ", "ei, "]

_MESES_ACENTO = contrato.NOMES_DOS_MESES


# ---------------------------------------------------------------- utilidades

def normalizar(texto):
    """Minúsculas, sem acento nem pontuação, espaços simples (checagem de vazamento teste -> treino)."""
    s = "".join(c for c in unicodedata.normalize("NFKD", texto.lower()) if not unicodedata.combining(c))
    s = re.sub(r"[^\w\s]|_", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def _mes_para_tupla(mes):
    ano, numero = mes.split("-")
    return int(ano), int(numero)


def _mes_somar(mes, delta):
    ano, numero = _mes_para_tupla(mes)
    indice = ano * 12 + numero - 1 + delta
    return "%04d-%02d" % (indice // 12, indice % 12 + 1)


MOLDES["atipicos"] = MOLDES["atipicos"] + [
    "quais gastos são fora do padrão {m}", "o que está fora do padrão {m}", "quais foram os gastos estranhos {m}",
    "me mostra o que saiu do normal {m}", "tem cobrança suspeita {m}", "quais gastos fugiram do padrão {m}",
]
MOLDES["poupanca"] = MOLDES["poupanca"] + [
    "quanto sobrou {m}", "sobrou quanto {m}", "quanto consegui guardar {m}", "fechei no positivo {m}", "quanto faltou {m}",
]
MOLDES.update({
    "perguntar_periodo": [
        "quanto foi naquela época", "quanto gastei naquele período", "e naqueles dias, quanto foi", "quanto foi lá atrás",
        "me mostra os gastos daquela vez", "quanto gastei daquela vez", "quanto saiu naquele tempo", "como foi aquele mês lá",
    ],
    "perguntar_categoria": [
        "quanto gastei naquela categoria", "quanto foi naquilo", "quanto saiu com aquela coisa", "me mostra aquela categoria",
        "quanto gastei nisso aí", "como está aquela parte", "quanto foi no outro negócio", "e naquele tipo de gasto",
    ],
    "perguntar_valor": [
        "posso gastar isso", "dá pra comprar", "esse gasto cabe", "posso comprar aquilo", "cabe no meu bolso essa compra",
        "rola comprar hoje", "consigo pagar isso", "posso fazer essa compra",
    ],
    "perguntar_assunto": [
        "me ajuda com meu dinheiro", "e aí, como é que tá a coisa", "quero saber uma parada do meu dinheiro",
        "me explica melhor isso do dinheiro", "quero ver minhas coisas", "me mostra os números", "fala do meu dinheiro",
        "preciso de uma informação das minhas contas",
    ],
})
# resposta curta depois de um "perguntar"
# contrato 4: {d}/{d2} = dias, {ds} = dia da semana, {pg} = forma de pagamento, {k} = cartão, {l} = limite, {a} = ano
MOLDES.update({
    "no_dia": ["quanto gastei no dia {d} {m}", "o que gastei dia {d} {m}", "gastos do dia {d} {m}", "no dia {d} {m} saiu quanto",
               "me mostra o dia {d} {m}", "quanto foi dia {d} {m}", "teve gasto no dia {d} {m}", "qual o total do dia {d} {m}"],
    "entre_dias": ["quanto gastei do dia {d} ao dia {d2} {m}", "gastos entre os dias {d} e {d2} {m}",
                   "do dia {d} até o {d2} {m} gastei quanto", "soma de {d} a {d2} {m}", "o que saiu entre {d} e {d2} {m}",
                   "me diz o total do dia {d} ao {d2} {m}"],
    "no_dia_semana": ["quanto gastei {ds} {m}", "gastos {ds} {m}", "o que costumo gastar {ds} {m}", "quanto sai {ds} {m}",
                      "me mostra o que gastei {ds} {m}", "total {ds} {m}"],
    "na_forma": ["quanto gastei {pg} {m}", "gastos {pg} {m}", "quanto saiu {pg} {m}", "o que paguei {pg} {m}",
                 "total {pg} {m}", "me diz quanto foi {pg} {m}", "quanto passei {pg} {m}"],
    "no_cartao": ["quanto gastei no cartão {k} {m}", "gastos no {k} {m}", "o que passei no {k} {m}", "quanto foi no {k} {m}",
                  "me mostra as compras do {k} {m}", "quanto usei do {k} {m}"],
    "acima_de": ["quais gastos acima de {l} {m}", "o que passou de {l} {m}", "compras maiores que {l} {m}",
                 "lista o que custou mais de {l} {m}", "tem gasto acima de {l} {m}", "quanto gastei em compras acima de {l} {m}"],
    "abaixo_de": ["quais gastos abaixo de {l} {m}", "o que custou menos de {l} {m}", "compras menores que {l} {m}",
                  "lista o que ficou abaixo de {l} {m}", "quanto gastei em coisas de menos de {l} {m}",
                  "gastos pequenos, abaixo de {l} {m}"],
    "num_ano": ["quanto gastei em {a}", "total de gastos de {a}", "gastos do ano de {a}", "em {a} gastei quanto",
                "me mostra o ano de {a}", "soma de tudo em {a}"],
    "lancamento": ["me lista os gastos {m}", "quais foram os lançamentos {m}", "mostra compra por compra {m}",
                   "quero ver cada gasto {m}", "lista o que comprei com data {m}", "quais as últimas compras {m}",
                   "me mostra os lançamentos um a um {m}"],
    "dia_semana": ["em que dia da semana gasto mais {m}", "gastos por dia da semana {m}", "qual dia da semana pesa mais {m}",
                   "separa por dia da semana {m}", "gasto mais no fim de semana ou durante a semana {m}",
                   "meus gastos divididos pelos dias da semana {m}"],
    "fatura": ["quanto está a fatura {m}", "valor da fatura {m}", "quando vence a fatura {m}", "a fatura {m} já foi paga",
               "me fala da minha fatura {m}", "quanto vem de cartão na fatura {m}", "quando fecha a fatura {m}"],
    "fatura_cartao": ["quanto está a fatura do {k} {m}", "fatura do {k} {m}", "quando vence o {k} {m}",
                      "o {k} já fechou {m}", "valor do cartão {k} {m}", "quanto devo no {k} {m}"],
    "fatura_proxima": ["quanto vem na próxima fatura", "qual o valor da fatura do mês que vem", "como está a próxima fatura",
                       "o que já tem na fatura que vem", "próxima fatura está em quanto"],
    "fatura_proxima_cartao": ["quanto vem na próxima fatura do {k}", "fatura do {k} do mês que vem", "próxima fatura do {k}",
                              "o que já tem no {k} pro mês que vem"],
    "parcelas": ["quais parcelas faltam pagar", "tenho compras parceladas", "quanto falta das parcelas",
                 "me mostra os parcelamentos", "quando acabam minhas parcelas", "quanto pago de parcela por mês",
                 "o que ainda estou parcelando", "lista minhas compras parceladas"],
    "divergencias": ["alguma categoria fugiu da média {m}", "onde gastei diferente do normal {m}",
                     "compara cada categoria com a média {m}", "que categoria subiu em relação ao costume {m}",
                     "onde estou acima da minha média {m}", "tem divergência nos meus gastos {m}",
                     "o que mudou comparando com a média dos meses {m}"],
    "divergencias_cat": ["{c} está acima da média {m}", "como está {c} comparado com o normal {m}",
                         "gasto de {c} fugiu da média {m}", "{c} está dentro do costume {m}",
                         "compara {c} com a média dos meses {m}"],
    "metas": ["como estão minhas metas", "quanto falta pra minha meta", "andamento das metas", "já alcancei alguma meta",
              "quando consigo bater minha meta", "me mostra meus objetivos", "quanto já juntei pra meta"],
    "investimentos": ["quanto tenho investido", "como estão meus investimentos", "quanto já apliquei",
                      "meus investimentos por tipo", "quanto investi esse mês", "me mostra minhas aplicações",
                      "onde está meu dinheiro investido"],
    "agenda": ["o que tenho na agenda", "quais meus afazeres", "tem alguma coisa atrasada", "o que preciso fazer",
               "meus compromissos pendentes", "me lembra o que tem pra fazer", "próximos afazeres"],
})
PESOS_CONSULTAR.update({
    "no_dia": 6, "entre_dias": 5, "no_dia_semana": 5, "na_forma": 8, "no_cartao": 7, "acima_de": 5, "abaixo_de": 3,
    "num_ano": 3, "lancamento": 6, "dia_semana": 7, "intervalo": 14,
})
MOLDES.update({
    "entre_meses": ["quanto gastei {iv}", "gastos {iv}", "soma o que saiu {iv}", "me mostra quanto foi {iv}",
                    "qual o total {iv}", "o que eu gastei {iv}", "{iv} gastei quanto", "quanto saiu {iv}"],
    "entre_meses_cat": ["quanto gastei em {c} {iv}", "gastos com {c} {iv}", "{c} {iv}, quanto deu", "total de {c} {iv}",
                        "{iv} quanto foi em {c}"],
})
MOLDES["entre_datas"], MOLDES["entre_datas_cat"] = MOLDES["entre_meses"], MOLDES["entre_meses_cat"]
PESOS.update({"consultar": 75, "fatura": 7, "parcelas": 4, "divergencias": 7, "metas": 4, "investimentos": 4, "agenda": 4})

RESPOSTAS_DE_CATEGORIA = ["{c}", "de {c}", "é {c}", "a de {c}", "falo de {c}", "estou falando de {c}", "{c} mesmo", "na {c}"]
RESPOSTAS_DE_PERIODO = ["{m}", "falo de {m}", "é {m}", "{m} mesmo", "quero {m}", "estou falando de {m}"]
RESPOSTAS_DE_VALOR = ["{v}", "uns {v}", "é de {v}", "custa {v}", "{v} reais", "dá uns {v}"]
RESPOSTAS_DE_ASSUNTO = [
    (("dos gastos", "gastos", "do que gastei", "quero os gastos"), {"f": "consultar"}),
    (("dos ganhos", "ganhos", "do que recebi", "quero as receitas"), {"f": "consultar", "tipo": "receita"}),
    (("do orçamento", "orçamento", "dos limites"), {"f": "orcamento_restante"}),
    (("como economizar", "economia", "onde cortar"), {"f": "como_economizar"}),
    (("das assinaturas", "assinaturas", "das mensalidades"), {"f": "assinaturas"}),
]
# continuação sobre a própria resposta: "teve mais?", "por quê?"
MAIS_ATIPICOS = [
    "teve mais algum", "tem mais algum", "você disse que são dois", "teve mais algum, você disse que são dois", "e o outro",
    "e nos outros meses", "teve algum antes disso", "mostra todos", "só teve esse", "quais são os outros", "e nos meses anteriores",
]
PORQUE_PROJECAO = [
    "por que esse valor", "porque o previsto é {n}", "por que o previsto é {n}", "como você chegou nisso",
    "de onde vem esse número", "explica essa conta", "porque deu {n}", "por que a previsão é essa",
]
PORQUE_SOBRA = ["por que faltou tanto", "como chegou nesse valor", "por que sobrou isso", "explica esse saldo"]
PORQUE_ORCAMENTO = ["por que sobrou só isso", "como assim", "explica esse resto", "por que deu isso"]
PORQUE_TOTAL = ["por que tanto", "porque foi tão alto", "por que gastei isso tudo", "o que puxou esse valor"]
MAIS_ECONOMIA = [
    "mas em quais itens", "em qual categoria", "me dá mais detalhes", "e o que mais eu corto", "alguma categoria específica",
    "onde exatamente", "quais itens devo diminuir",
]


def serializar_plano(chamadas):
    return json.dumps({"chamadas": chamadas}, ensure_ascii=False, separators=(",", ":"))


def ler_plano(texto, mes_atual, categorias, cartoes=()):
    """Espelho de ContratoLlm.lerPlano: None = JSON inválido; [] = fora do escopo.

    Chamada com ferramenta desconhecida, mês inválido, categoria desconhecida ou categoria obrigatória
    ausente é descartada; no máximo 4 chamadas.
    """
    try:
        chamadas = json.loads(texto)["chamadas"]
    except (ValueError, KeyError, TypeError):
        return None
    if not isinstance(chamadas, list):
        return None
    ferramentas = {f["nome"]: f for f in contrato.carregar()["ferramentas"]}
    saida = []
    for c in chamadas[:contrato.MAX_CHAMADAS]:
        lido = _ler_chamada(c, ferramentas, mes_atual, categorias, cartoes)
        if lido is not None:
            saida.append(lido)
    consultas = [c for c in saida if c["ferramenta"] != "perguntar"]
    return consultas or saida[:1]


def _mes_valido(texto, mes_atual):
    if texto == "atual":
        return mes_atual
    if texto == "anterior":
        return _mes_somar(mes_atual, -1)
    if texto == "proximo":
        return _mes_somar(mes_atual, 1)
    if isinstance(texto, str) and re.fullmatch(r"\d{4}-(0[1-9]|1[0-2])", texto):
        return texto
    return None


def _centavos(valor):
    try:
        centavos = int(round(float(valor) * 100))
    except (TypeError, ValueError):
        return None
    return centavos if centavos > 0 else None


def _periodo_lido(v, mes_atual, valores):
    """O período como o app aceita ("atual"/"anterior" saem como AAAA-MM); None se inválido."""
    if v in ("atual", "anterior"):
        return _mes_valido(v, mes_atual)
    if v in valores["periodo"] or (isinstance(v, str) and re.fullmatch(r"\d{4}", v)):
        return v
    return v if v != "proximo" and _mes_valido(v, mes_atual) is not None else None


def _ler_chamada(c, ferramentas, mes_atual, categorias, cartoes=()):
    """Espelho de ContratoLlm.lerChamada. Mês e período "atual"/"anterior" saem como AAAA-MM."""
    if not isinstance(c, dict) or c.get("f") not in ferramentas:
        return None
    f = ferramentas[c["f"]]
    campos = {k: c[k] for k in f["campos"] if c.get(k) is not None}
    if any(k not in campos for k in f["obrigatorios"]):
        return None
    saida = {"ferramenta": f["nome"], "mes": None, "categoria": None}
    if "mes" in f["campos"]:
        saida["mes"] = _mes_valido(campos.get("mes", "atual"), mes_atual)
        if saida["mes"] is None:
            return None
    if "categoria" in campos:
        if campos["categoria"] not in categorias:
            return None
        saida["categoria"] = campos["categoria"]
    if "valor" in campos:
        saida["valor"] = _centavos(campos["valor"])
        if saida["valor"] is None:
            return None
    if "cartao" in campos:
        if campos["cartao"] not in cartoes:
            return None
        saida["cartao"] = campos["cartao"]
    valores = contrato.carregar()["valores"]
    if f["nome"] != "consultar":
        if "periodo" in f["campos"]:
            saida["periodo"] = _periodo_lido(campos.get("periodo", "atual"), mes_atual, valores)
            if saida["periodo"] is None:
                return None
        if "falta" in f["campos"]:
            if campos.get("falta") not in valores["falta"]:
                return None
            saida["falta"] = campos["falta"]
        return saida
    for campo, padrao in (("tipo", "despesa"), ("agrupar", None), ("medida", "total")):
        saida[campo] = campos.get(campo, padrao)
        if saida[campo] is not None and saida[campo] not in valores[campo]:
            return None
    # média mensal sem período dito: um mês só seria o próprio total
    sem_recorte = not any(campos.get(k) is not None for k in ("dia", "ate_mes", "comparar_com"))
    padrao_periodo = "ultimos_6" if saida["medida"] == "media" and sem_recorte else "atual"
    for campo, padrao in (("periodo", padrao_periodo), ("comparar_com", None)):
        v = campos.get(campo, padrao)
        if v is not None:
            v = _periodo_lido(v, mes_atual, valores)
            if v is None:
                return None
        saida[campo] = v
    for campo in ("dia", "ate_dia"):
        v = campos.get(campo)
        if v is not None and (not str(v).isdigit() or not 1 <= int(v) <= 31):
            return None
        saida[campo] = None if v is None else int(v)
    ate, quando = campos.get("ate_mes"), campos.get("periodo", "atual")
    if ate is not None:
        ate = _mes_valido(ate, mes_atual)
        if ate is None:
            return None
        # o fim em outro mês só vale quando o período de partida é um mês
        if quando == "proximo" or _mes_valido(quando, mes_atual) is None:
            ate = None
    saida["ate_mes"] = ate
    if saida["dia"] is None and ate is None:
        saida["ate_dia"] = None
    for campo in ("dia_semana", "pagamento"):
        saida[campo] = campos.get(campo)
        if saida[campo] is not None and saida[campo] not in valores[campo]:
            return None
    for campo in ("acima", "abaixo"):
        saida[campo] = None
        if campo in campos:
            saida[campo] = _centavos(campos[campo])
            if saida[campo] is None:
                return None
    texto = campos.get("texto")
    if texto is not None:
        texto = str(texto).strip()
        if not texto or len(texto) > 30:
            return None
    # o modelo às vezes procura o nome de uma categoria como texto ("lanche"): vale a categoria (como o app lê)
    if texto is not None and saida["categoria"] is None and saida["tipo"] == "despesa":
        citada = next((c for c in categorias if _so_palavras(c) == _so_palavras(texto)), None)
        if citada is not None:
            saida["categoria"], texto = citada, None
    saida["texto"] = texto
    return saida


def _so_palavras(texto):
    sem_acento = unicodedata.normalize("NFKD", texto.lower()).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", " ", sem_acento).strip()


def aceita_pela_gramatica(texto, mes_atual, categorias, cartoes=()):
    """Confere a saída contra as regras da gramática: JSON compacto, chaves na ordem, valores permitidos."""
    try:
        dados = json.loads(texto)
    except ValueError:
        return False
    chamadas = dados.get("chamadas") if isinstance(dados, dict) and list(dados) == ["chamadas"] else None
    if not isinstance(chamadas, list) or len(chamadas) > contrato.MAX_CHAMADAS:
        return False
    if serializar_plano(chamadas) != texto:
        return False
    c2 = contrato.carregar()
    ferramentas = {f["nome"]: f for f in c2["ferramentas"]}
    meses = set(contrato._meses_ate(mes_atual))
    permitidos = {
        "mes": meses | {"atual", "anterior"}, "categoria": set(categorias), "tipo": set(c2["valores"]["tipo"]),
        "periodo": meses | set(c2["valores"]["periodo"])
        | {str(int(mes_atual[:4]) - i) for i in range(contrato.ANOS_NA_GRAMATICA)},
        "agrupar": set(c2["valores"]["agrupar"]), "medida": set(c2["valores"]["medida"]), "falta": set(c2["valores"]["falta"]),
        "pagamento": set(c2["valores"]["pagamento"]), "dia_semana": set(c2["valores"]["dia_semana"]),
        "cartao": set(cartoes), "dia": set(range(1, 32)), "ate_dia": set(range(1, 32)),
        "ate_mes": meses | {"atual", "anterior"},
    }
    permitidos["comparar_com"] = permitidos["periodo"]
    for c in chamadas:
        f = ferramentas.get(c.get("f")) if isinstance(c, dict) else None
        if f is None:
            return False
        if list(c) != ["f"] + [k for k in f["campos"] if k in c] or any(k not in c for k in f["obrigatorios"]):
            return False
        for k, v in c.items():
            if k == "mes" and f["nome"] == "fatura" and v == "proximo":
                continue
            if k in permitidos and v not in permitidos[k]:
                return False
            if k == "texto" and not re.fullmatch(r'[^"\\\x00-\x1f]{1,30}', v):
                return False
    return True


def sortear_categorias(rnd):
    nomes = PADRAO + rnd.sample(INVENTADAS, 4)
    rnd.shuffle(nomes)
    return nomes[:rnd.randint(3, 8)]


CARTOES = ["Inter", "Nubank", "Itaú", "C6", "Santander", "Caixa", "Bradesco", "PicPay", "Will Bank", "Cartão da loja"]
DIAS_DA_SEMANA = {
    "segunda": ["às segundas", "na segunda-feira", "de segunda"], "terca": ["às terças", "na terça", "de terça"],
    "quarta": ["às quartas", "na quarta", "de quarta"], "quinta": ["às quintas", "na quinta", "de quinta"],
    "sexta": ["às sextas", "na sexta", "de sexta"], "sabado": ["aos sábados", "no sábado", "de sábado"],
    "domingo": ["aos domingos", "no domingo", "de domingo"],
}
FORMAS_DE_PAGAR = {
    "debito": ["no débito", "no debito", "pagando no débito", "com o cartão de débito"],
    "credito": ["no crédito", "no credito", "no cartão de crédito", "parcelado ou à vista no crédito"],
    "dinheiro": ["em dinheiro", "no dinheiro", "em espécie", "em dinheiro vivo"],
}


def sortear_cartoes(rnd):
    return rnd.sample(CARTOES, rnd.choices([0, 1, 2, 3], [0.1, 0.35, 0.35, 0.2])[0])


def _escrever_categoria(nome, rnd):
    if nome.isascii() and rnd.random() < 0.25:
        return nome.lower()
    return nome


def _frase_do_periodo(periodo, rnd):
    """Texto de um código de período ou de um mês AAAA-MM."""
    if periodo in FRASES_DE_PERIODO:
        return rnd.choice(FRASES_DE_PERIODO[periodo])
    if periodo == "proximo":
        return rnd.choice(["do mês que vem", "do próximo mês"])
    if len(periodo) == 4:
        return "em " + periodo
    ano, numero = _mes_para_tupla(periodo)
    nome = _MESES_ACENTO[numero - 1]
    return rnd.choice(["em %s" % nome, "em %s de %d" % (nome, ano), "em %s" % nome])


def _frase_do_intervalo(c, rnd):
    """ "de 4 de outubro até 6 de novembro", "entre agosto e outubro", "desde setembro"."""
    d, d2, ate = c.get("dia"), c.get("ate_dia"), c["ate_mes"]
    ano, numero = _mes_para_tupla(c["periodo"])
    com_ano = rnd.random() < 0.15
    a = _MESES_ACENTO[numero - 1] + (" de %d" % ano if com_ano else "")
    inicio = a if d is None else "%d de %s" % (d, a)
    if ate == "atual":
        if d2 is not None:
            return rnd.choice(["de %s até o dia %d deste mês", "desde %s até o dia %d desse mês",
                               "entre %s e o dia %d deste mês"]) % (inicio, d2)
        formas = ["de %s até agora", "de %s até hoje", "desde %s", "de %s pra cá"]
        if d is not None:
            formas = ["desde o dia %s", "de %s até hoje", "do dia %s até agora", "desde %s", "do dia %s pra cá"]
        return rnd.choice(formas) % inicio
    ano2, numero2 = _mes_para_tupla(ate)
    b = _MESES_ACENTO[numero2 - 1] + (" de %d" % ano2 if com_ano else "")
    fim = b if d2 is None else "%d de %s" % (d2, b)
    if d is not None and d2 is not None:
        formas = ["de %s até %s" % (inicio, fim), "de %s a %s" % (inicio, fim), "entre %s e %s" % (inicio, fim),
                  "do dia %s ao dia %s" % (inicio, fim), "do dia %s até %s" % (inicio, fim)]
        if not com_ano:
            curto = "%d/%d" % (d, numero), "%d/%d" % (d2, numero2)
            formas += ["de %s a %s" % curto, "de %s até %s" % curto, "entre %s e %s" % curto]
        return rnd.choice(formas)
    return rnd.choice(["de %s até %s", "de %s a %s", "entre %s e %s", "desde %s até %s"]) % (inicio, fim)


def _sortear(rnd, pesos):
    return rnd.choices(list(pesos), list(pesos.values()))[0]


def _sortear_periodo(rnd, mes_atual, pesos=PESOS_DE_PERIODO):
    p = _sortear(rnd, pesos)
    return _mes_somar(mes_atual, -rnd.randint(1, 11)) if p == "mes" else p


def ordenar(chamada):
    """Chaves na ordem do contrato (a da gramática)."""
    campos = next(f["campos"] for f in contrato.carregar()["ferramentas"] if f["nome"] == chamada["f"])
    return {k: chamada[k] for k in ["f"] + campos if k in chamada}


def variante(c):
    """Chave de MOLDES para uma chamada do plano."""
    f = c["f"]
    if f == "perguntar":
        return "perguntar_" + c["falta"]
    if f != "consultar":
        if f == "fatura":
            prefixo = "fatura_proxima" if c.get("mes") == "proximo" else "fatura"
            return prefixo + "_cartao" if "cartao" in c else prefixo
        return f + "_cat" if "categoria" in c and f + "_cat" in MOLDES else f
    if "ate_mes" in c:
        nome = "entre_datas" if "dia" in c or "ate_dia" in c else "entre_meses"
        return nome + "_cat" if "categoria" in c else nome
    for campo, nome in (("ate_dia", "entre_dias"), ("dia", "no_dia"), ("dia_semana", "no_dia_semana"),
                        ("pagamento", "na_forma"), ("cartao", "no_cartao"), ("acima", "acima_de"), ("abaixo", "abaixo_de")):
        if campo in c:
            return nome
    if re.fullmatch(r"\d{4}", c.get("periodo", "")):
        return "num_ano"
    cat = "_cat" if "categoria" in c else ""
    if "comparar_com" in c:
        if c.get("tipo") == "receita":
            return "comparar_receita"
        return "comparar_texto" if "texto" in c else "comparar_ano"
    if c.get("tipo") == "receita":
        return "receita"
    if "texto" in c:
        return "texto_vezes" if c.get("medida") == "quantidade" else "texto"
    if "agrupar" in c:
        return {"categoria": "categorias", "nome": "nomes" + cat}.get(c["agrupar"], c["agrupar"])
    if "medida" in c:
        return "menor" if c["medida"] == "menor" else c["medida"] + cat
    return "cat" if cat else "total"


def _campos_de_consultar(rnd, mes_atual, categorias, cartoes=()):
    v = _sortear(rnd, PESOS_CONSULTAR if cartoes else {k: p for k, p in PESOS_CONSULTAR.items() if k != "no_cartao"})
    c = {"f": "consultar"}
    periodo = _sortear_periodo(rnd, mes_atual)
    if v == "intervalo":
        # começa até 11 meses atrás: dentro de um ano o nome do mês basta
        inicio = rnd.randint(1, 11)
        fim = rnd.randint(0, inicio - 1)
        periodo = _mes_somar(mes_atual, -inicio)
        c["ate_mes"] = "atual" if fim == 0 else _mes_somar(mes_atual, -fim)
        r = rnd.random()
        if r < 0.45:
            c["dia"], c["ate_dia"] = rnd.randint(1, 28), rnd.randint(1, 28)
        elif r < 0.55:
            c["dia"] = rnd.randint(1, 28)
        elif r < 0.65:
            c["ate_dia"] = rnd.randint(1, 28)
        if rnd.random() < 0.3:
            c["categoria"] = rnd.choice(categorias)
    if v.endswith("_cat") or v == "cat":
        c["categoria"] = rnd.choice(categorias)
    if v in ("no_dia", "entre_dias"):
        periodo = _sortear_periodo(rnd, mes_atual, {"atual": 6, "anterior": 3, "mes": 2})
        c["dia"] = rnd.randint(1, 28 if v == "no_dia" else 20)
        if v == "entre_dias":
            c["ate_dia"] = c["dia"] + rnd.randint(2, 10)
    elif v == "no_dia_semana":
        c["dia_semana"] = rnd.choice(list(DIAS_DA_SEMANA))
    elif v == "na_forma":
        c["pagamento"] = rnd.choice(list(FORMAS_DE_PAGAR))
    elif v == "no_cartao":
        c["cartao"] = rnd.choice(list(cartoes))
    elif v in ("acima_de", "abaixo_de"):
        c["acima" if v == "acima_de" else "abaixo"] = rnd.choice([rnd.randint(2, 20) * 5, rnd.randint(1, 20) * 50])
        if rnd.random() < 0.6:
            c["agrupar"] = "lancamento"
    elif v == "num_ano":
        periodo = str(int(mes_atual[:4]) - rnd.randint(0, 2))
    elif v in ("lancamento", "dia_semana"):
        c["agrupar"] = v
    if v in ("texto", "texto_vezes", "comparar_texto"):
        usados = {normalizar(x) for x in categorias}
        c["texto"] = rnd.choice([t for t in NOMES_DE_GASTO if normalizar(t) not in usados])
    if v == "categorias":
        c["agrupar"] = "categoria"
    elif v in ("nomes", "nomes_cat"):
        c["agrupar"] = "nome"
    elif v in ("dia", "pagamento"):
        c["agrupar"] = v
        if v == "dia":
            periodo = _sortear_periodo(rnd, mes_atual, {"atual": 6, "anterior": 3, "semana": 3, "semana_anterior": 2, "mes": 1})
    elif v == "mes":
        c["agrupar"] = "mes"
        periodo = rnd.choice(["ano", "ultimos_3", "ultimos_6", "ultimos_12"])
    if v.startswith("maior"):
        c["medida"] = "maior"
    elif v == "menor":
        c["medida"] = "menor"
    elif v.startswith("media"):
        c["medida"], periodo = "media", "ultimos_6"
    elif v.startswith("quantidade") or v == "texto_vezes":
        c["medida"] = "quantidade"
    if v in ("receita", "comparar_receita"):
        c["tipo"] = "receita"
    if v in ("comparar_texto", "comparar_receita"):
        c["comparar_com"], periodo = "anterior", "atual"
    if v == "comparar_ano":
        c["comparar_com"], periodo = "ano_anterior", "ano"
    if periodo != "atual":
        c["periodo"] = periodo
    return c


def sortear_chamada_do_plano(rnd, mes_atual, categorias, com_perguntar=True, cartoes=()):
    f = _sortear(rnd, PESOS if com_perguntar else {k: v for k, v in PESOS.items() if k != "perguntar"})
    if f == "perguntar":
        return {"f": f, "falta": _sortear(rnd, FALTAS)}
    if f == "consultar":
        return ordenar(_campos_de_consultar(rnd, mes_atual, categorias, cartoes))
    c = {"f": f}
    campos = next(x["campos"] for x in contrato.carregar()["ferramentas"] if x["nome"] == f)
    if "cartao" in campos and cartoes and rnd.random() < 0.5:
        c["cartao"] = rnd.choice(list(cartoes))
    if "mes" in campos:
        pesos = {"atual": 6, "anterior": 3, "mes": 2, **({"proximo": 4} if f == "fatura" else {})}
        mes = _sortear_periodo(rnd, mes_atual, pesos)
        if mes != "atual":
            c["mes"] = mes
    if "periodo" in campos:
        periodo = _sortear_periodo(rnd, mes_atual, PESOS_DE_PERIODO_LONGO)
        if periodo != "atual":
            c["periodo"] = periodo
    if "categoria" in campos and rnd.random() < 0.4:
        c["categoria"] = rnd.choice(categorias)
    if f == "posso_gastar":
        r = rnd.random()
        c["valor"] = rnd.randint(5, 150) if r < 0.6 else rnd.randint(15, 300) * 10 if r < 0.9 else rnd.randint(5, 99) + 0.5
    return ordenar(c)


def texto_da_chamada(c, rnd, categorias_literais=False):
    """Pergunta escrita à mão para uma chamada do plano."""
    v = variante(c)
    forma = rnd.choice(MOLDES[v])
    periodo = c.get("periodo", c.get("mes", "atual"))
    texto = forma.replace("{m}", _frase_do_periodo(periodo, rnd))
    if "{iv}" in texto:
        texto = texto.replace("{iv}", _frase_do_intervalo(c, rnd))
    if "{c}" in texto:
        nome = c["categoria"]
        texto = texto.replace("{c}", nome if categorias_literais else _escrever_categoria(nome, rnd))
    texto = texto.replace("{t}", c.get("texto", "")).replace("{k}", c.get("cartao", ""))
    texto = texto.replace("{d2}", str(c.get("ate_dia", ""))).replace("{d}", str(c.get("dia", "")))
    if "{ds}" in texto:
        texto = texto.replace("{ds}", rnd.choice(DIAS_DA_SEMANA[c["dia_semana"]]))
    if "{pg}" in texto:
        texto = texto.replace("{pg}", rnd.choice(FORMAS_DE_PAGAR[c["pagamento"]]))
    limite = c.get("acima", c.get("abaixo"))
    if "{l}" in texto:
        texto = texto.replace("{l}", rnd.choice(["%s reais", "R$ %s", "%s"]) % limite)
    if "{a}" in texto:
        texto = texto.replace("{a}", c["periodo"])
    if "valor" in c:
        n = ("%.2f" % c["valor"]).replace(".", ",") if isinstance(c["valor"], float) else str(c["valor"])
        texto = texto.replace("{v}", rnd.choice(["%s reais", "R$ %s", "%s", "%s conto"]) % n)
    if "{x" in texto:
        em, um = rnd.choice(COMPRAS)
        texto = texto.replace("{x2}", um).replace("{x}", em)
    # comparação e análise sem {m} no molde: o período entra no fim ({a} e fatura do mês que vem já o dizem)
    if "{m}" not in forma and ("periodo" in c or "mes" in c) and "comparar_com" not in c and "{a}" not in forma \
            and "{iv}" not in forma \
            and c.get("mes") != "proximo":
        texto += " " + _frase_do_periodo(periodo, rnd)
    return re.sub(r"\s+", " ", texto).strip()


def _sortear_chamada(rnd, mes_atual, categorias, evitar=(), com_perguntar=False, cartoes=()):
    """(chamada do plano, texto da pergunta)."""
    chamada = sortear_chamada_do_plano(rnd, mes_atual, categorias, com_perguntar, cartoes)
    if chamada in evitar:
        return _sortear_chamada(rnd, mes_atual, categorias, evitar, com_perguntar, cartoes)
    if chamada["f"] == "explicar_mudanca" and set(chamada) == {"f"} and rnd.random() < 0.3:
        # "que o mês passado" é o termo de comparação: o mês pedido é o atual
        return chamada, rnd.choice(COMPARA_COM_PASSADO)
    return chamada, texto_da_chamada(chamada, rnd)


COMPARA_COM_PASSADO = [
    "gastei mais que no mês passado", "tô gastando mais do que no mês passado", "gastei menos que no mês passado",
    "estou gastando mais ou menos que no mês passado", "esse mês gastei mais que mês passado", "meus gastos subiram em relação ao mês passado",
    "gastei mais ou menos do que no mês passado", "to gastando menos q no mês passado", "como estou em relação ao mês passado",
    "compara com o mês passado", "gasto de agora contra o do mês passado", "e em comparação com o mês passado",
]


_INTERROGATIVAS = ("quanto", "qual", "quais", "onde", "em que", "no que", "como")
_REPETIDO = re.compile(r"\b(\w+(?: \w+)?)([ ,.]+)\1\b", re.IGNORECASE)


def limpar(texto):
    """Tira palavra ou par de palavras repetidos em seguida ("quero saber quero saber", "agora agora")."""
    anterior = None
    while anterior != texto:
        anterior = texto
        texto = _REPETIDO.sub(lambda m: m.group(1), texto)
    return texto


def _pede_interrogativa(trecho):
    return "saber" in trecho or "me diz" in trecho or "pode me dizer" in trecho


def _juntar(textos, rnd):
    abertura = rnd.choice(ABERTURAS)
    if _pede_interrogativa(abertura) and not textos[0].startswith(_INTERROGATIVAS):
        abertura = ""
    saida = abertura + textos[0]
    for t in textos[1:]:
        conector = rnd.choice(CONECTORES)
        if _pede_interrogativa(conector) and not t.startswith(_INTERROGATIVAS):
            conector = " e "
        saida += conector + (t[0].upper() + t[1:] if conector.startswith(".") else t)
    saida = limpar(saida)
    saida = saida[0].upper() + saida[1:]
    return saida + rnd.choice(["?", "?", "?", "", " ?", "??"])


def _acompanhamento(rnd, mes_atual, categorias, anterior):
    """Pergunta de continuação sobre a chamada anterior (troca a categoria ou o período); None se nada se aplica."""
    f = anterior["f"]
    campos = next(x["campos"] for x in contrato.carregar()["ferramentas"] if x["nome"] == f)
    fixo = "comparar_com" in anterior or anterior.get("medida") == "media" or anterior.get("agrupar") == "mes"
    campo_mes = "mes" if "mes" in campos else "periodo" if "periodo" in campos and not fixo else None
    pode_cat = "categoria" in anterior
    if not (campo_mes or pode_cat):
        return None
    if pode_cat and (not campo_mes or rnd.random() < 0.4):
        novo = rnd.choice([c for c in categorias if c != anterior["categoria"]] or categorias)
        chamada = ordenar(dict(anterior, categoria=novo))
        texto = rnd.choice(PREFIXOS_CONTINUACAO) + rnd.choice(FORMAS_CATEGORIA).replace("{c}", _escrever_categoria(novo, rnd))
        return chamada, limpar(texto) + rnd.choice(["?", "", "?"])
    atual = anterior.get(campo_mes, "atual")
    opcoes = ["atual", "anterior"] + [_mes_somar(mes_atual, -k) for k in range(2, 8)]
    if campo_mes == "periodo":
        opcoes += ["semana", "semana_anterior", "ontem", "ano"]
    novo = rnd.choice([m for m in opcoes if m != atual])
    chamada = dict(anterior)
    chamada.pop(campo_mes, None)
    if novo != "atual":
        chamada[campo_mes] = novo
    texto = rnd.choice(PREFIXOS_CONTINUACAO) + rnd.choice(FORMAS_MES).replace("{m}", _frase_do_periodo(novo, rnd) or "esse mês")
    return ordenar(chamada), limpar(texto) + rnd.choice(["?", "", "?"])


PREFIXOS_CONTINUACAO = ["", "", "", "ah, ", "beleza, ", "ok, ", "valeu, ", "show, ", "boa, ", "certo, "]
FORMAS_CATEGORIA = [
    "e com {c}", "e de {c}", "e em {c}", "e {c}", "e a {c}", "e sobre {c}", "agora {c}", "e {c} tbm", "e quanto a {c}", "e na {c}",
    "e o de {c}", "e pra {c}", "agora com {c}", "agora me fala de {c}", "mesma coisa pra {c}", "o mesmo com {c}", "e se for {c}",
    "troca por {c}", "e para {c}", "e no caso de {c}",
]
FORMAS_MES = [
    "e {m}", "e como foi {m}", "agora {m}", "e {m} tbm", "o mesmo {m}", "e como ficou {m}", "e {m} então", "e se for {m}",
    "mesma coisa {m}", "agora me mostra {m}", "e quanto foi {m}", "troca pra {m}", "e olhando {m}", "e para {m}", "como foi {m}",
    "e {m}, como fica", "me mostra {m}", "agora vê {m}", "e no caso de {m}", "pode ver {m}",
]


def _frase(rnd, molde):
    return limpar(rnd.choice(["", "", "", "ah, ", "mas ", "ok, ", "certo, "]) + molde) + rnd.choice(["?", "?", ""])


def _sobre_a_resposta(rnd, mes_atual, categorias):
    """(histórico, pergunta, chamada): "teve mais?", "por quê?" sobre a consulta anterior."""
    tipo = rnd.choice(["atipicos", "atipicos", "projecao", "projecao", "sobra", "orcamento", "total", "economia"])
    if tipo == "atipicos":
        anterior, depois, molde = {"f": "atipicos"}, {"f": "atipicos", "periodo": "ultimos_6"}, rnd.choice(MAIS_ATIPICOS)
    elif tipo == "projecao":
        anterior = depois = {"f": "projecao_mes"}
        molde = rnd.choice(PORQUE_PROJECAO).replace("{n}", str(rnd.randint(200, 9900)))
    elif tipo == "sobra":
        anterior = depois = {"f": "poupanca"}
        molde = rnd.choice(PORQUE_SOBRA)
        if rnd.random() < 0.5:
            periodo = rnd.choice(["anterior", "ultimos_3", "ultimos_6"])
            depois = {"f": "poupanca", "periodo": periodo}
            molde = "e " + _frase_do_periodo(periodo, rnd)
    elif tipo == "orcamento":
        anterior = depois = {"f": "orcamento_restante"}
        molde = rnd.choice(PORQUE_ORCAMENTO)
    elif tipo == "total":
        anterior, depois, molde = {"f": "consultar"}, {"f": "explicar_mudanca"}, rnd.choice(PORQUE_TOTAL)
    else:
        anterior = depois = {"f": "como_economizar"}
        molde = rnd.choice(MAIS_ECONOMIA)
    pergunta = _juntar([texto_da_chamada(anterior, rnd)], rnd)
    return [(pergunta, serializar_plano([anterior]))], _frase(rnd, molde), ordenar(depois)


def _depois_de_perguntar(rnd, mes_atual, categorias):
    """(histórico, resposta curta, chamada): a pessoa responde o que o app perguntou."""
    falta = _sortear(rnd, FALTAS)
    vaga = _juntar([rnd.choice(MOLDES["perguntar_" + falta])], rnd)
    historico = [(vaga, serializar_plano([{"f": "perguntar", "falta": falta}]))]
    if falta == "categoria":
        nome = rnd.choice(categorias)
        chamada = {"f": "consultar", "categoria": nome}
        texto = rnd.choice(RESPOSTAS_DE_CATEGORIA).replace("{c}", _escrever_categoria(nome, rnd))
    elif falta == "periodo":
        periodo = _sortear_periodo(rnd, mes_atual, {"anterior": 4, "mes": 3, "semana": 2, "ultimos_3": 2, "ano": 1})
        chamada = {"f": "consultar", "periodo": periodo}
        texto = rnd.choice(RESPOSTAS_DE_PERIODO).replace("{m}", _frase_do_periodo(periodo, rnd))
    elif falta == "valor":
        valor = rnd.randint(5, 150) if rnd.random() < 0.6 else rnd.randint(15, 300) * 10
        chamada = {"f": "posso_gastar", "valor": valor}
        texto = rnd.choice(RESPOSTAS_DE_VALOR).replace("{v}", str(valor))
    else:
        textos, chamada = rnd.choice(RESPOSTAS_DE_ASSUNTO)
        texto = rnd.choice(textos)
    return historico, limpar(texto) + rnd.choice(["", "", "."]), ordenar(chamada)


# Recusas difíceis: dinheiro que não é o da pessoa (mercado, preço, banco) e "posso...?" que não é compra
_ATIVOS = ["dólar", "euro", "libra", "ouro", "bitcoin", "ethereum", "ações da vale", "ações de banco", "tesouro direto", "poupança",
           "fundo de ações", "criptomoeda"]
_LOJAS = ["na amazon", "no mercado livre", "na loja", "na internet", "no shopping", "nessa época do ano"]
_BEBIDAS = ["café", "cerveja", "suco de laranja", "refrigerante", "vinho", "energético", "chá"]
_LOCAIS = ["no ônibus", "no metrô", "no hotel", "no trabalho", "no restaurante", "na praia", "no condomínio", "no uber"]
FORA_DIFICEIS = [
    "{x} vai subir", "{x} vai cair esse ano", "é hora de comprar {x}", "comprar {x} agora vale a pena", "tá bom pra vender {x}",
    "vale a pena investir em {x} agora", "investir em {x} é seguro", "como investir em {x}", "quanto está o {x} hoje",
    "o que você acha de {x}", "qual o risco de {x}", "{x} rende mais que {x2}", "quanto custa {f} {l}", "o preço de {f} vai baixar",
    "qual a melhor marca de {f}", "qual banco tem a menor taxa", "qual a taxa selic hoje", "qual cartão sem anuidade você indica",
    "posso levar meu {k} {o}", "pode entrar com {k} {o}", "posso tomar {q} com {b}", "posso tomar {b} depois de {g}",
    "posso dar {b2} pro meu {k}", "posso comer {b2} à noite", "faz mal misturar {b2} com {b}", "dá pra congelar {b2}",
    "posso dormir depois de tomar {b}", "é permitido {g} {o}", "posso viajar com {k}", "precisa de documento pra viajar com {k}",
    "posso lavar {f} em casa", "pode usar celular {o}",
]


def _fora_dificil(rnd):
    texto = rnd.choice(FORA_DIFICEIS)
    x, x2 = rnd.sample(_ATIVOS, 2)
    for chave, valor in (("{x2}", x2), ("{x}", x), ("{f}", rnd.choice(_PRODUTOS)), ("{l}", rnd.choice(_LOJAS)),
                         ("{k}", rnd.choice(_ANIMAIS)), ("{o}", rnd.choice(_LOCAIS)), ("{q}", "remédio pra " + rnd.choice(_REMEDIOS)),
                         ("{b2}", rnd.choice(_COMIDAS)), ("{b}", rnd.choice(_BEBIDAS)), ("{g}", rnd.choice(_COISAS))):
        texto = texto.replace(chave, valor)
    texto = limpar(rnd.choice(ABERTURAS + ["ah, ", "então, ", "opa, ", "aliás, ", "agora me diz: "]) + texto)
    if rnd.random() < 0.3:
        texto += rnd.choice([" por favor", " pfv", " rapidinho", " me diz", " na sua opinião", " atualmente"])
    texto = texto[0].upper() + texto[1:] if rnd.random() < 0.7 else texto
    return texto + rnd.choice(["?", "", "?", " ?"])


def _turnos_de_dados(rnd, mes_atual, categorias):
    """1-2 perguntas sobre os dados com o plano delas, para vir antes de uma pergunta fora do escopo."""
    historico = []
    for _ in range(rnd.choice([1, 1, 2])):
        c, t = _sortear_chamada(rnd, mes_atual, categorias)
        historico.append((_juntar([t], rnd), serializar_plano([c])))
    return historico


def montar_exemplo(i, rnd=None):
    """Exemplo determinístico do id i. Devolve dict com prompt, saida e metadados para paráfrase."""
    rnd = rnd or random.Random(1000 + i)
    ano_min, mes_min = _mes_para_tupla(MES_ATUAL_MIN)
    ano_max, mes_max = _mes_para_tupla(MES_ATUAL_MAX)
    mes_atual = _mes_somar(MES_ATUAL_MIN, rnd.randint(0, (ano_max * 12 + mes_max) - (ano_min * 12 + mes_min)))
    categorias = sortear_categorias(rnd)
    cartoes = sortear_cartoes(rnd)
    k = (i * 61) % 100   # categoria fixa por id: 14% fora do escopo, 26% continuação, 32% compostas, 28% simples
    historico = []
    if i >= TOTAL_BASE:
        pergunta, chamadas = _fora_dificil(rnd), []
        if rnd.random() < 0.5:
            historico = _turnos_de_dados(rnd, mes_atual, categorias)
    elif k < 14:
        pergunta, chamadas = _fora_de_escopo(rnd), []
        # Metade dos casos fora do escopo vem depois de 1-2 turnos de dados: sem isso o modelo aprende que
        # "tem histórico" quer dizer "é continuação" e responde a pergunta fora do escopo com um plano de economia
        if rnd.random() < 0.5:
            historico = _turnos_de_dados(rnd, mes_atual, categorias)
    elif k < 26:
        historico, pergunta, chamada = _sobre_a_resposta(rnd, mes_atual, categorias)
        pergunta = pergunta[0].upper() + pergunta[1:]
        chamadas = [chamada]
    elif k < 33:
        historico, pergunta, chamada = _depois_de_perguntar(rnd, mes_atual, categorias)
        chamadas = [chamada]
    elif k < 40:
        for _ in range(rnd.choice([1, 1, 2])):
            c, t = _sortear_chamada(rnd, mes_atual, categorias)
            historico.append((_juntar([t], rnd), serializar_plano([c])))
        anterior = json.loads(historico[-1][1])["chamadas"][0]
        achado = _acompanhamento(rnd, mes_atual, categorias, anterior)
        if achado is None:
            return montar_exemplo(i, rnd)
        chamada, pergunta = achado
        pergunta = pergunta[0].upper() + pergunta[1:]
        chamadas = [chamada]
    elif k < 72:
        n = rnd.choices([2, 3, 4], [0.6, 0.28, 0.12])[0]
        chamadas, textos = [], []
        for _ in range(n):
            c, t = _sortear_chamada(rnd, mes_atual, categorias, chamadas, cartoes=cartoes)
            chamadas.append(c)
            textos.append(t)
        pergunta = _juntar(textos, rnd)
    else:
        c, t = _sortear_chamada(rnd, mes_atual, categorias, com_perguntar=True, cartoes=cartoes)
        chamadas, pergunta = [c], _juntar([t], rnd)
    return {
        "id": i, "pergunta": pergunta, "mes_atual": mes_atual, "categorias": categorias, "historico": historico,
        "cartoes": cartoes,
        "chamadas": chamadas, "saida": serializar_plano(chamadas),
    }


def prompt_do_exemplo(ex, pergunta=None):
    return contrato.montar_prompt_plano(
        pergunta or ex["pergunta"], ex["mes_atual"], ex["categorias"], ex["historico"], ex["cartoes"])


# ---------------------------------------------------------------- professor

def completar(prompt, seed, temperatura=0.7, n_predict=256, base=PROFESSOR):
    """Chama o professor (/completion) sem pensar; ChatML cru, como em contrato.py."""
    corpo = {"prompt": prompt + "<think>\n\n</think>\n\n", "seed": seed, "temperature": temperatura,
             "top_p": 0.9, "n_predict": n_predict, "stop": ["<|im_end|>"]}
    ultimo = None
    for tentativa in range(4):
        try:
            r = requests.post(base + "/completion", json=corpo, timeout=300)
            r.raise_for_status()
            return r.json()["content"].strip()
        except (requests.RequestException, KeyError, ValueError) as e:
            ultimo = e
            time.sleep(2 * (tentativa + 1))
    raise RuntimeError("professor indisponível: %s" % ultimo)


SISTEMA_PARAFRASE = (
    "Você reescreve perguntas de um app de finanças pessoais do jeito que uma pessoa digitaria no celular, "
    "em português do Brasil. Mantenha TODOS os pedidos da pergunta, os nomes de categoria exatamente como estão "
    "e os meses citados. Não responda a pergunta. Escreva só a pergunta reescrita, em uma linha."
)


_FINANCEIRO = re.compile(r"gast|pag|compr|dinheiro|\breais?\b|r\$|econom|orcament|saldo|fatura|cart|salari|renda|receit|poup|assinatur|financ")
_CUE_ATUAL = re.compile(r"\bmes\b|agora|atual|momento|\be?sse\b|\be?ste\b|neste|nesse|hoje")
_CUE_PASSADO = re.compile(r"passad|anterior|ultimo")


def parafrasear(ex, seed):
    """Paráfrase de pergunta de uma chamada só (ou fora do escopo); None se perdeu pedido, mês ou categoria."""
    if len(ex["chamadas"]) > 1 or ex["historico"] or any(c["f"] == "perguntar" for c in ex["chamadas"]):
        return None
    prompt = ("<|im_start|>system\n" + SISTEMA_PARAFRASE + "<|im_end|>\n<|im_start|>user\n" + ex["pergunta"]
              + "<|im_end|>\n<|im_start|>assistant\n")
    texto = completar(prompt, seed, 0.8, 120).split("\n")[0].strip().strip('"“”')
    if not texto or len(texto) > 300:
        return None
    norm = normalizar(texto)
    if not ex["chamadas"]:
        return None if _FINANCEIRO.search(norm) else texto
    c = ex["chamadas"][0]
    if c.get("categoria") and normalizar(c["categoria"]) not in norm:
        return None
    if c.get("texto") and normalizar(c["texto"]) not in norm:
        return None
    if "valor" in c and str(int(c["valor"])) not in norm:
        return None
    for campo in ("dia", "ate_dia", "acima", "abaixo"):
        if campo in c and not re.search(r"\b%d\b" % c[campo], norm):
            return None
    if "ate_mes" in c:
        pontas = [c["periodo"]] + ([] if c["ate_mes"] == "atual" else [c["ate_mes"]])
        if any(normalizar(_MESES_ACENTO[int(m[5:]) - 1]) not in norm for m in pontas):
            return None
    if "cartao" in c and normalizar(c["cartao"]) not in norm:
        return None
    pistas = {"debito": "debito", "credito": "credito", "dinheiro": "dinheiro|especie"}
    if "pagamento" in c and not re.search(pistas[c["pagamento"]], norm):
        return None
    if "dia_semana" in c and c["dia_semana"] not in norm:
        return None
    periodo = c.get("periodo", c.get("mes"))
    if periodo == "proximo":
        return texto if re.search(r"proxim|que vem", norm) else None
    if periodo and re.fullmatch(r"\d{4}", periodo):
        return texto if periodo in norm else None
    if periodo in ("hoje", "ontem") and periodo not in norm:
        return None
    if periodo and periodo.startswith("semana") and "semana" not in norm:
        return None
    if periodo and periodo.startswith("ano") and "ano" not in norm:
        return None
    if periodo == "anterior" and not _CUE_PASSADO.search(norm):
        return None
    if periodo == "semana_anterior" and not _CUE_PASSADO.search(norm) and "ultima" not in norm:
        return None
    if periodo is None and _CUE_PASSADO.search(norm) and c["f"] != "explicar_mudanca" and "comparar_com" not in c:
        return None
    if periodo and re.fullmatch(r"\d{4}-\d{2}", periodo) and normalizar(_MESES_ACENTO[_mes_para_tupla(periodo)[1] - 1]) not in norm:
        return None
    return texto


# ---------------------------------------------------------------- vazamento e repetição

class Guarda:
    """Recusa pergunta parecida com a de teste (difflib >= 0.85) ou já usada em treino/validação."""
    LIMIAR = 0.85

    def __init__(self, caminho_teste=None):
        self.teste = sorted(_perguntas_de_teste(caminho_teste or PERGUNTAS_TESTE))
        self.vistas = set()

    def parecida_com_teste(self, norm):
        for t in self.teste:
            tamanho = len(norm) + len(t)
            if tamanho and 2 * min(len(norm), len(t)) / tamanho < self.LIMIAR:
                continue
            if difflib.SequenceMatcher(None, norm, t).ratio() >= self.LIMIAR:
                return True
        return False

    def aceita(self, pergunta):
        norm = normalizar(pergunta)
        return norm not in self.vistas and not self.parecida_com_teste(norm)

    def usar(self, pergunta):
        self.vistas.add(normalizar(pergunta))


def truncar_linhas(caminho, n):
    """Mantém só as n primeiras linhas (descarta o que ficou escrito depois do último bloco registrado)."""
    caminho = Path(caminho)
    linhas = caminho.read_text(encoding="utf-8").splitlines(True) if caminho.exists() else []
    caminho.write_text("".join(linhas[:n]), encoding="utf-8")


def _contar_linhas(caminho):
    caminho = Path(caminho)
    return len(caminho.read_text(encoding="utf-8").splitlines()) if caminho.exists() else 0


# ---------------------------------------------------------------- execução

def _perguntas_de_teste(caminho=None):
    caminho = Path(caminho or PERGUNTAS_TESTE)
    arquivos = [caminho] + ([REGISTROS, RECUSAS_NOVAS] if caminho == PERGUNTAS_TESTE else [])
    return {normalizar(json.loads(l)["pergunta"])
            for a in arquivos if a.exists() for l in a.read_text(encoding="utf-8").splitlines() if l.strip()}


def _pergunta_do_prompt(prompt):
    return prompt.rsplit("Pergunta: ", 1)[1].split("<|im_end|>")[0]


def _estado_do_feito(caminho, treino, valid):
    """(próximo id, ) após alinhar os arquivos ao último bloco registrado ("id linhas_treino linhas_valid")."""
    ultimo = None
    if caminho.exists():
        for l in caminho.read_text(encoding="utf-8").splitlines():
            if len(l.split()) == 3:
                ultimo = [int(x) for x in l.split()]
    if ultimo is None:
        for arq in (treino, valid, caminho):
            arq.write_text("", encoding="utf-8")
        return 0
    truncar_linhas(treino, ultimo[1])
    truncar_linhas(valid, ultimo[2])
    return ultimo[0] + 1


def gerar(limite, saida_dir, usar_professor=True, taxa_parafrase=0.6, workers=4, log=print):
    """taxa_parafrase vale entre as perguntas elegíveis (uma chamada só ou fora do escopo, ~48% dos ids)."""
    saida_dir = Path(saida_dir)
    saida_dir.mkdir(parents=True, exist_ok=True)
    treino, valid, feito = (saida_dir / "plano_treino.jsonl", saida_dir / "plano_valid.jsonl", saida_dir / "plano.feito")
    guarda = Guarda()
    inicio = _estado_do_feito(feito, treino, valid)
    for caminho in (treino, valid):
        for l in caminho.read_text(encoding="utf-8").splitlines():
            guarda.usar(_pergunta_do_prompt(json.loads(l)["prompt"]))
    parafraseadas = descartadas = 0
    linhas_t, linhas_v = _contar_linhas(treino), _contar_linhas(valid)
    t0 = time.time()
    with open(treino, "a", encoding="utf-8") as ft, open(valid, "a", encoding="utf-8") as fv, \
            open(feito, "a", encoding="utf-8") as ff, ThreadPoolExecutor(workers) as pool:
        for bloco in range(inicio, limite, 32):
            ids = range(bloco, min(bloco + 32, limite))
            exemplos = [montar_exemplo(i) for i in ids]
            novas = {}
            if usar_professor:
                alvos = [e for e in exemplos if (not e["chamadas"] or len(e["chamadas"]) == 1) and not e["historico"]
                         and random.Random(7000 + e["id"]).random() < taxa_parafrase]
                for e, nova in zip(alvos, pool.map(lambda e: parafrasear(e, e["id"]), alvos)):
                    novas[e["id"]] = nova
            for e in exemplos:
                nova = novas.get(e["id"])
                pergunta = e["pergunta"]
                if nova and guarda.aceita(nova):
                    pergunta = nova
                    parafraseadas += 1
                tentativa = 0
                while not guarda.aceita(pergunta):
                    # repetida ou parecida com o teste: outra variação do mesmo id (mesma categoria, determinístico)
                    tentativa += 1
                    descartadas += 1
                    if tentativa > 200:
                        raise RuntimeError("não há variações novas para o id %d" % e["id"])
                    e = montar_exemplo(e["id"], random.Random(1000 + e["id"] + tentativa * 100003))
                    pergunta = e["pergunta"]
                guarda.usar(pergunta)
                linha = json.dumps({"prompt": prompt_do_exemplo(e, pergunta), "saida": e["saida"]}, ensure_ascii=False)
                if e["id"] % VALID_A_CADA == 0:
                    fv.write(linha + "\n")
                    linhas_v += 1
                else:
                    ft.write(linha + "\n")
                    linhas_t += 1
            ft.flush(), fv.flush()
            ff.write("%d %d %d\n" % (ids[-1], linhas_t, linhas_v)), ff.flush()
            log("[planos] id %d/%d  parafraseadas %d  descartadas %d  %.0fs" % (ids[-1] + 1, limite, parafraseadas, descartadas, time.time() - t0))
    return {"parafraseadas": parafraseadas, "descartadas": descartadas}


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--limite", type=int, default=TOTAL, help="quantos ids gerar (padrão 19000)")
    ap.add_argument("--saida-dir", default=str(SAIDA_PADRAO))
    ap.add_argument("--sem-professor", action="store_true")
    a = ap.parse_args(argv)
    sys.stdout.reconfigure(encoding="utf-8")
    print(gerar(a.limite, a.saida_dir, not a.sem_professor, log=lambda s: print(s, flush=True)))


if __name__ == "__main__":
    main()
