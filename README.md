# MotApp

App Android de finanças pessoais, feito em Kotlin com Jetpack Compose. Os dados ficam no aparelho (Room) e a IA roda no próprio celular; o backup, opcional, vai para a pasta privada do app no Google Drive.

Projeto acadêmico: a IA começou como trabalho de SIN 323 (Inteligência Artificial) da Universidade Federal de Viçosa.

## Capturas de tela

Todas as telas abaixo usam dados fictícios.

| Início | Análise | Extrato |
| :---: | :---: | :---: |
| <img src="docs/screenshots/inicio.png" width="240"> | <img src="docs/screenshots/analise.png" width="240"> | <img src="docs/screenshots/extrato.png" width="240"> |
| Saldo do mês, ganhos, gastos e categorias | Distribuição dos gastos por categoria | Lançamentos do mês, com busca e filtros |

| Fatura | Recorrentes | Parcelamentos |
| :---: | :---: | :---: |
| <img src="docs/screenshots/fatura.png" width="240"> | <img src="docs/screenshots/recorrentes.png" width="240"> | <img src="docs/screenshots/parcelamentos.png" width="240"> |
| Fatura de cada cartão | Assinaturas e despesas fixas | Quanto falta pagar de cada compra |

| Investimentos | Agenda | Assistente |
| :---: | :---: | :---: |
| <img src="docs/screenshots/investimentos.png" width="240"> | <img src="docs/screenshots/agenda.png" width="240"> | <img src="docs/screenshots/assistente.png" width="240"> |
| Patrimônio e ativos | Calendário com lançamentos e compromissos | Recomendações e gastos fora do padrão |

A IA avançada responde perguntas sobre os seus dados, tudo no próprio celular:

<img src="docs/screenshots/conversa.png" width="240">

## Funcionalidades

- Lançamentos de despesas e receitas, com compras parceladas e despesas recorrentes (assinaturas).
- Cartões e faturas, com lembrete de fatura em segundo plano. Pagar a fatura não conta como gasto novo.
- Orçamentos por categoria, metas, investimentos e categorias personalizadas.
- Início e Análise por mês ou por período; Extrato com exportação em CSV.
- Calendário e agenda, com integração ao Google Calendar.
- Detecção de transações pelas notificações dos bancos: um popup pré-preenche o lançamento. O texto da notificação não é gravado.
- Importação do extrato em CSV da conta do Nubank ou do Banco Inter (Configurações → Importar lançamentos), com categorias sugeridas, revisão antes de salvar e avisos de duplicatas.
- Backup no Google Drive, manual e automático, com restauração.
- Bloqueio por biometria.
- Atualização pelo próprio app, a partir dos APKs do GitHub Releases.
- Tema claro, escuro ou do sistema, com o mesmo layout nos três.

## IA no aparelho

Nenhum lançamento sai do celular para a IA funcionar.

- **Categoria sugerida** ao digitar a descrição, ao receber uma transação do banco e ao anotar um gasto no chat. Vale, nesta ordem: a categoria que você deu antes à mesma descrição; a que você mais usa com uma das palavras; o classificador de texto (o mesmo da importação de extrato), quando ele tem certeza e existe uma categoria sua com o nome da classe.
- **Recomendações** por regras: quanto da renda você guarda, categorias acima da referência ou em alta, assinaturas, orçamento estourado e gastos fora do padrão.
- **Gastos fora do padrão:** cobrança repetida (mesmo lugar e valor em até 3 dias) e valor de pelo menos 3 vezes o que você costuma gastar naquele lugar. Você pode marcar "Está certo".
- **Chat do Assistente:** anota gastos e responde por regras algumas perguntas prontas, como "Onde estou gastando mais?" e "Quanto gastei este mês?".
- **IA avançada (opcional):** um modelo de linguagem baixado dentro do app, nas opções Padrão e Completa (esta para celulares de 8 GB ou mais). Responde perguntas escritas do seu jeito sobre gastos, ganhos, orçamento, fatura, parcelas, metas, investimentos e agenda. O app calcula os números; o modelo escolhe o que consultar e redige, e cada frase é conferida contra os cálculos antes de aparecer.

A IA avançada exige processador `arm64-v8a` com `dotprod` e `fp16` e memória suficiente para o modelo escolhido. Sem ela, o resto funciona.

## Stack

| Item | Versão |
|---|---|
| Kotlin / KSP | 2.2.10 / 2.2.10-2.0.2 |
| Android Gradle Plugin / Gradle | 9.3.2 / 9.5.0 |
| Jetpack Compose (BOM) + Material 3 | 2026.02.01 |
| Room | 2.8.5, schema versão 20 (`dados/schemas/`) |
| Navigation Compose / WorkManager | 2.9.8 / 2.9.0 |
| llama.cpp (código nativo da IA avançada) | tag em `ia/src/main/cpp/VERSAO_LLAMA_CPP` |
| NDK / CMake | 27.1.12297006 / 3.22.1 |
| minSdk / targetSdk / compileSdk | 26 / 36 / 37 |
| Java alvo | 11 |
| Testes | JUnit, Robolectric 4.16, Room testing, Compose UI test |

Integrações Google: Sign-In e Credential Manager, Drive API (AppData) e Calendar.

O classificador de texto é um TF-IDF com regressão logística, treinado com dados sintéticos e executado em Kotlin a partir de `dados/src/main/assets/ia/extrato/modelo_extrato.json`. Os modelos da IA avançada são publicados nos Releases e listados num catálogo assinado, que o app confere antes de baixar.

O treino e a avaliação dos modelos ficam fora deste repositório.

## Arquitetura

MVVM com Room e Compose, em cinco módulos Gradle. Pacote base: `com.example.financacelular`.

```
app ──► dados ──► dominio
    ├─► ia ─────► dominio
    └─► design ─► dominio
```

| Módulo | O que tem |
|---|---|
| `:dominio` | Kotlin puro, sem Android: modelos, regras de dinheiro e de datas, leitura das notificações e do extrato |
| `:dados` | Room (tabelas, DAOs e migrações), repositórios, preferências, backup no Drive, agenda, CSV e atualização do app |
| `:ia` | Cálculos do Assistente e IA avançada: download, motor, conversa e a ponte em C++ com o llama.cpp |
| `:design` | Tema, cores e componentes comuns |
| `:app` | Telas, navegação, notificações dos bancos, popup e tarefas em segundo plano |

`:dados`, `:ia` e `:design` não se conhecem; quem junta as peças é o `:app`:

```
app/src/main/java/com/example/financacelular/
├── MainActivity.kt
├── conteiner/    o que as telas recebem pronto (repositórios, mês selecionado, preferências)
├── navegacao/    rotas, barra inferior e cabeçalho fixo
├── telas/        um pacote por área: a tela, o ViewModel e as regras só dela
├── deteccao/     serviço de notificações e popup
├── bloqueio/     bloqueio por biometria
├── permissoes/
└── worker/       backup automático e lembrete de fatura
```

A tela (Compose) observa o estado do ViewModel; o ViewModel recebe tudo pelo construtor e lê e grava pelos repositórios de `:dados`, que usam os DAOs do Room. Valores em dinheiro são guardados como `Long` em centavos. A regra de quando um lançamento conta (por exemplo, compra no cartão só com a fatura paga) fica num lugar só, `RegraDeRealizacao.kt`, em `:dominio`. Qualquer falha da sugestão de categoria vira "sem sugestão".

## Como compilar e rodar

Requisitos: Android Studio recente com Android SDK 36 e 37, NDK e CMake nas versões da tabela, JDK 21 (o mesmo do CI) e rede na primeira compilação, para o CMake baixar o llama.cpp.

```
git clone https://github.com/BrenaoRM/MotApp.git
cd MotApp
./gradlew assembleDebug            # APK em app/build/outputs/apk/debug/
./gradlew :dominio:test testDebugUnitTest   # testes de unidade de todos os módulos
./gradlew :dominio:lint lintDebug           # lint (o CI roda os dois)
```

No Windows use `gradlew.bat`. Dá para rodar em um aparelho ou emulador arm64 (o código nativo só é empacotado para `arm64-v8a`). O login com Google exige cadastrar o SHA-1 da chave de debug no projeto do Google Cloud.

Ao subir a versão do banco, o build gera o novo `dados/schemas/.../<versão>.json`; versione o arquivo e adicione a migração em `MigracaoBancoTest`.

## Releases e CI

O workflow `.github/workflows/build_apk.yml` roda no GitHub Actions:

- **Pull request para `master`/`main`:** só testes de unidade e lint.
- **Push em `master`/`main`:** lê a versão do título do commit mais recente do push (`^[0-9]+(\.[0-9]+)+`, por exemplo `1.21 - descrição`), falha se não houver número ou se a tag `v<versão>` já existir, roda testes e lint, compila o `assembleRelease` assinado e publica um GitHub Release `v<versão>` com o `MotApp.apk`. As notas do release são os títulos dos commits desde a tag anterior.

A chave de assinatura e suas senhas são secrets do repositório no GitHub Actions. Todas as releases precisam da mesma chave, senão a atualização pelo próprio app falha. O `versionCode` deriva do `versionName` (`maior*10000 + menor*100 + correção`) e nunca pode diminuir.

## Versionamento e commits

O título do commit começa com a versão: `<versão> - descrição`.

- Commit sem push usa `1.0.N` (`1.0.169`, `1.0.170`...).
- O commit mais recente de um push leva o número de release `1.N` (`1.20`, `1.21`...), porque o CI publica a tag a partir dele.
