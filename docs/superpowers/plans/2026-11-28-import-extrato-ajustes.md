# Importar extrato — ajustes de usabilidade (após teste do usuário)

**Branch:** `feat/import-extrato`. **Spec base:** `docs/superpowers/specs/2026-11-28-import-extrato-design.md`.

## Problemas relatados
1. Não era possível trocar a categoria de algumas linhas. Causa (verificada): o seletor da tela de importação
   (`ui/ImportarExtratoScreen.kt` ~L192) mostra só categorias do mesmo tipo da linha; um Pix **recebido** é RECEITA e o
   usuário só tem "Salário" como receita, e o seletor não oferece "Criar categoria".
2. O botão "É minha conta" não deixa claro o que faz.
3. Faltam categorias padrão "Despesas médicas", "Assinaturas", "Vestuário" (o modelo já prevê essas classes, que hoje
   caem em "Outros").

## Decisões (usuário + Claude)
- (usuário) Resolver 1 permitindo **criar categoria** no seletor da importação; a lista continua filtrada pelo tipo da linha.
- (Claude) A criação reutiliza o fluxo que a Nova Transação já usa para `aoCriar` em `FolhaTodasCategorias`
  (ler `NovaTransacaoScreen.kt` ~L500–560: qual sheet abre, como salva). A categoria nova recebe o tipo da linha, é
  salva via `FinancaRepository.salvarCategoria` (já chama `IaFinanceira.invalidar()`), entra em `Revisao.categorias`
  e fica selecionada na linha (`categoriaAlterada = true`). Sem `aoEditar` na importação.
- (Claude) Textos: botão "Transferência entre minhas contas"; desfazer "Não é transferência entre minhas contas".
  A nota da linha continua "transferência entre suas contas".
- (Claude) Categorias padrão: adicionar as 3 (tipo DESPESA) à semente de `AppDatabase` (instalações novas) e criar
  `MIGRATION_18_19` (só dados, schema igual) que insere cada uma **se não existir categoria com o mesmo nome
  ignorando maiúsculas** (`LOWER(nome) = LOWER(?)`). `VERSAO = 19`, exportar `19.json`, adicionar a migração em
  `addMigrations` e em `MigracaoBancoTest.todas`.

## Tarefa única (TDD)
Arquivos: `ui/ImportarExtratoScreen.kt`, `ui/ImportarExtratoViewModel.kt`, (se preciso) `ui/NovaTransacaoScreen.kt`
para compartilhar o fluxo de criação sem mudar o comportamento da Nova Transação, `data/AppDatabase.kt`,
`data/Migrations.kt`, `app/schemas/.../19.json`; testes em `ImportarExtratoViewModelTest`, `MigracaoBancoTest`.

Interfaces:
- `ImportarExtratoViewModel.criarCategoria(indice: Int, nome: String)` (ou equivalente que receba a categoria criada
  pelo fluxo compartilhado): no-op se `salvando || recalculando` ou nome vazio; cria com o tipo da linha; atualiza
  `categorias` e seleciona na linha.

Testes:
- `criarCategoriaSelecionaNaLinhaEFicaDisponivel` (linha RECEITA → cria "Reembolso" → `categoriaId` da linha = nova,
  `categoriaAlterada = true`, `categorias` contém "Reembolso" com tipo RECEITA; outra linha RECEITA pode escolhê-la).
- `criarCategoriaIgnoradaDuranteRecalculo`.
- `migra18Para19CriaCategoriasPadraoQueFaltam` (v18 com "Alimentação", "outros" e "vestuário" → após migrar existem
  "Despesas médicas" e "Assinaturas" novas, e nenhuma "Vestuário" duplicada; transações intactas).
- `bancoNovoTemCategoriasPadraoNovas` (semente contém as 3).
- Atualizar testes que dependam do texto "É minha conta".

Verificação: `./gradlew :app:testDebugUnitTest --rerun-tasks` e `:app:assembleDebug`. Stage só os caminhos da
tarefa (nunca `.idea/`). Commit com `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.
