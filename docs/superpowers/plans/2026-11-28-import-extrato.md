# Importar extrato (CSV Nubank) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Settings button imports a Nubank account CSV, shows every row with an editable suggested category, and saves the checked rows as ordinary `Transacao` entries.

**Architecture:** The Python classifier (sibling repo) exports its TF-IDF + logistic-regression weights and golden cases to JSON. A new Kotlin package `com.example.financacelular.importacao` ports the reader, normalizer, nature/person rules and model, verified against the golden files, and an orchestrator turns rows into suggestions using the app's merchant memory, the user's categories, own-account marks and duplicate checks. A full-screen review (`ImportarExtratoScreen`) saves through a new repository method.

**Tech Stack:** Kotlin 2.2, Jetpack Compose (Material 3), Room 2.8.5, org.json, JUnit + Robolectric 4.16; Python 3.14 + scikit-learn 1.9 + unittest (export side).

**Spec:** `docs/superpowers/specs/2026-11-28-import-extrato-design.md` (read it first; it is the authority).

## Global Constraints

- MotApp work on branch `feat/import-extrato` (already checked out). Python work in `C:\Users\gudel\facul\ia\projeto\transactionalclassifier_generator` on a new branch `feat/export-android`.
- MotApp tests: `./gradlew :app:testDebugUnitTest` (focused: `--tests "com.example.financacelular.importacao.*"`). Python tests: `python -m unittest discover -s tests -p "test_*.py"`.
- No new Gradle dependencies; JSON via `org.json` (as `ConfigIa.deJson`). minSdk 26, Java 11.
- Room: `AppDatabase.VERSAO` 17 → 18, `MIGRATION_17_18`, schema JSON exported to `app/schemas/`.
- Golden tolerance: max absolute difference ≤ 1e-6 on every probability; exact string equality for normalized text, merchant, nature.
- Thresholds from the asset: confiança 0.30, margem 0.10. New category label (model side): `Transferências para pessoas`.
- **Privacy:** golden data and test CSVs are synthetic only. Never read, copy or quote `tests/extrato_*.csv`, `datasets/real_holdout/` (Python repo) into MotApp or into commits. Do not ship `merchant_aliases.csv`.
- Do not touch the user's uncommitted `.idea/` changes. `ConfiguracoesScreen.kt` already contains the user's "Importar lançamentos" row (currently `onClick = { mostrarExportar = true }`): keep the row and its copy, only rewire `onClick` (and the icon to `Icons.Outlined.FileUpload`).
- Portuguese UI copy, sentence case, existing tone.
- Commit messages end with a blank line and `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.

## Review Focus

1. CSV saved as Windows-1252 / with BOM / `;` + `,`-decimal (Excel re-save) must parse with accents intact. → Task 2 `windows1252ComPontoEVirgula`.
2. A file that is not a Nubank statement (e.g. MotApp's own export, missing columns, empty) must give a friendly message, never a crash. → Task 2 `colunasFaltandoLancaFormatoInvalido`, Task 7 `arquivoInvalidoMostraMensagem`.
3. User whose categories were renamed/deleted (no "Outros", no RECEITA category) still gets a usable list: fallback to first DESPESA category; a checked row without category blocks Save with a hint. → Task 6 `semOutrosUsaPrimeiraDespesa`, `receitaSemCategoriaFicaSemSugestao`, Task 7 `botaoDesabilitadoSeLinhaSemCategoria`.
4. Double-tap on "Salvar" or rotation mid-save must not insert twice. → Task 7 `salvarDuasVezesInsereUmaVez`.
5. Re-importing the same CSV after saving marks everything "já importado" and unchecked. → Task 6 `reimportacaoMarcaJaImportado`.

---

### Task 1: Export model and golden data from Python (sibling repo)

**Files (Python repo):** Create `export_android.py`, `tests/test_export_android.py`. **Outputs copied into MotApp:** `app/src/main/assets/ia/extrato/modelo_extrato.json`; `app/src/test/resources/ia/extrato/golden_extrato.json`, `extrato_virgula.csv`, `extrato_ponto_e_virgula_cp1252.csv`, `extrato_esperado.json`. MotApp `ia/README.md`: new section "Importação de extrato".

**Interfaces — Produces** (JSON schemas later tasks rely on):
- `modelo_extrato.json`: `{"versao":1, "classes":[9 str], "limiar_confianca":0.30, "limiar_margem":0.10, "categoria_pessoas":"Transferências para pessoas", "vetorizadores":[{"nome":"word","analyzer":"word","ngram":[1,2],"vocabulario":{term:col},"idf":[float],"sublinear_tf":true}, {"nome":"char", "analyzer":"char_wb","ngram":[3,5],...}], "coef":[[float]*17200]*9, "intercept":[float]*9}`. Columns of `coef` = word columns then char columns (FeatureUnion order). Floats to 7 significant digits.
- `golden_extrato.json`: `{"casos":[{"descricao", "valor_centavos", "normalizada", "estabelecimento" (str|null), "natureza", "tratamento", "sinal_inconsistente" (bool), "pessoa" (bool), "probabilidades":[9]}]}`.
- `extrato_esperado.json`: per CSV file name → list of `{"data":"AAAA-MM-DD","valor_centavos":int(signed),"identificador","descricao"}`.

- [ ] Step 1: `git checkout -b feat/export-android` in the Python repo.
- [ ] Step 2: Write `tests/test_export_android.py`: `test_model_json_shape` (9 classes, coef 9×(len word vocab + len char vocab), idf lengths match vocab), `test_model_json_reproduces_sklearn` (re-implement inference in NumPy from the JSON for 50 training descriptions → max abs diff to `predict_proba` ≤ 1e-6), `test_golden_uses_only_synthetic_sources` (training CSV `origem` ⊆ {simulacao, amostragem}; no golden description contains any `REAL_MERCHANT_BLOCKLIST` entry via `is_blocked`), `test_golden_covers_edge_cases` (at least one case each: person CPF, person suffix, CNPJ business Pix, "Maria de Sa", RDB aplicação/resgate, fatura, estorno, cashback, recebido, "Débito em conta", empty string, `MP *` prefix, inner " - ", positive value on an expense description).
- [ ] Step 3: Run → fail. Step 4: implement `export_android.py` (`--out-model`, `--out-test-dir` args; ≥300 golden cases: 280 sampled with `random_state=42` from the training CSV + the hand-written synthetic edge cases; the two CSVs and expected JSON are hand-written synthetic, 8 rows each, covering all nature types). Step 5: tests pass.
- [ ] Step 6: Run the script into the MotApp paths above. Commit in Python repo `feat: export model and golden data for Android`. In MotApp commit the assets + README section `feat(importacao): modelo e golden do classificador de extrato`.

### Task 2: `LeitorDeExtrato` (CSV → rows)

**Files:** Create `app/src/main/java/com/example/financacelular/importacao/LeitorDeExtrato.kt`; Test `app/src/test/java/com/example/financacelular/importacao/LeitorDeExtratoTest.kt`.

**Interfaces — Produces:**
- `data class LinhaDoExtrato(val numero: Int, val data: LocalDate, val valorCentavos: Long, val identificador: String, val descricao: String)` — `valorCentavos` signed (negative = saída).
- `data class LeituraDoExtrato(val linhas: List<LinhaDoExtrato>, val linhasInvalidas: List<Int>)`
- `class FormatoInvalido(mensagem: String) : Exception(mensagem)`
- `object LeitorDeExtrato { fun ler(bytes: ByteArray): LeituraDoExtrato }` — throws `FormatoInvalido` when the header lacks `Data`, `Valor`, `Identificador`, `Descrição` (accent/case-insensitive) or there are zero valid rows.

- [ ] Step 1: Tests: `virgulaComPontoDecimal` and `windows1252ComPontoEVirgula` (read the two resource CSVs, compare to `extrato_esperado.json`), `colunasFaltandoLancaFormatoInvalido`, `vazioLancaFormatoInvalido`, `linhaComDataRuimViraInvalida` (row number reported, others kept), `aspasComVirgulaNaDescricao` (quoted field containing the delimiter).
- [ ] Step 2: fail → implement (decode UTF-8; if it contains U+FFFD, decode ISO-8859-1/Windows-1252; strip BOM; delimiter = whichever of `;`/`,` appears more in the header; RFC-4180 quotes; value parse: if both `.` and `,` → `.` thousands; only `,` → decimal; amounts to centavos with `BigDecimal`) → pass. Step 3: commit `feat(importacao): leitor de extrato CSV`.

### Task 3: Normalizer, nature rules, person rule (golden)

**Files:** Create `importacao/NormalizadorDeDescricao.kt`, `importacao/RegrasDeNatureza.kt`, `importacao/RegraDePessoa.kt`; Test `importacao/RegrasGoldenTest.kt`, `importacao/GoldenExtrato.kt` (test helper loading `ia/extrato/golden_extrato.json` from test resources).

**Interfaces — Produces:**
- `object NormalizadorDeDescricao { fun normalizar(texto: String?): String; fun estabelecimento(descricao: String?): String?; fun descricaoParaSalvar(descricao: String): String }` — mirrors `normalize_description` / `extract_merchant_name`. `descricaoParaSalvar` = `"<prefixo> - <estabelecimento>"` when a merchant/counterparty exists (prefix = text before the first " - "), else the original.
- `enum class NaturezaContabil { INVESTIMENTO_APLICACAO, INVESTIMENTO_RESGATE, PAGAMENTO_FATURA, ESTORNO, BENEFICIO, TRANSFERENCIA_ENTRADA, TRANSFERENCIA_SAIDA, RENDA, PAGAMENTO_BOLETO, DESPESA, NAO_IDENTIFICADA }` and `enum class Tratamento { DESPESA, ENTRADA, INVESTIMENTO, FATURA, REVISAO }` — names identical to Python constants.
- `data class NaturezaDaLinha(val natureza: NaturezaContabil, val tratamento: Tratamento, val sinalInconsistente: Boolean)`
- `object RegrasDeNatureza { fun identificar(descricao: String, valorCentavos: Long): NaturezaDaLinha }` — same regexes and priority order as `csv_classifier/nature_rules.py`; sign mismatch → `sinalInconsistente = true` (golden field).
- `object RegraDePessoa { fun ehPessoa(descricao: String?): Boolean }` — mirrors `is_person_transfer`.

- [ ] Step 1: Tests (parameterized over every golden case): `normalizadaIgualAoPython`, `estabelecimentoIgualAoPython`, `naturezaIgualAoPython`, `pessoaIgualAoPython`; plus `descricaoParaSalvarTiraDocumentos` (synthetic Pix with CPF/agência/conta → `"Transferência enviada pelo Pix - FULANO DE TAL"`).
- [ ] Step 2: fail → implement (read the Python sources; use `Normalizer.Form.NFKD` + remove `\p{M}`; Kotlin regexes with `RegexOption.IGNORE_CASE` and `(?U)` where Python relies on Unicode `\w`/`\b`) → pass. Step 3: commit `feat(importacao): regras de natureza e de pessoa portadas do Python`.

### Task 4: `ModeloDeExtrato` (TF-IDF + LR inference, golden)

**Files:** Create `importacao/ModeloDeExtrato.kt`; Test `importacao/ModeloDeExtratoTest.kt`.

**Interfaces:**
- Consumes: `NormalizadorDeDescricao.normalizar` (Task 3), asset JSON (Task 1).
- Produces: `class ModeloDeExtrato(json: String) { val classes: List<String>; val limiarConfianca: Double; val limiarMargem: Double; val categoriaPessoas: String; fun probabilidades(descricao: String): DoubleArray; companion object { fun doAsset(context: Context): ModeloDeExtrato } }` — `probabilidades` normalizes internally (the Python pipeline's first step), so callers pass the raw description. `doAsset` caches one instance (lazy, thread-safe).

- [ ] Step 1: Tests: `probabilidadesIguaisAoPython` (all golden cases, max abs diff ≤ 1e-6; read the main asset via Robolectric `ApplicationProvider` or the file path), `somaUm`, `textoVazioNaoQuebra`, `classesNaOrdemDoJson`.
- [ ] Step 2: fail → implement. Word analyzer: lowercase, tokens by `Regex("(?U)\\b\\w\\w+\\b")`, n-grams 1–2 joined by a single space. Char analyzer (`char_wb`, must match sklearn exactly):
  ```
  text = lowercase(text); collapse whitespace runs to " "
  for each w in text.split(" ") (non-empty):
      w = " " + w + " "
      for n in minN..maxN:
          offset = 0; emit(w[offset, offset+n))   // even if shorter than n: emit whole w
          while offset + n < w.length: offset++; emit(w[offset, offset+n))
          if offset == 0: break                     // word shorter than n: stop growing n
  ```
  Per vectorizer: count only in-vocabulary terms; `tf = 1 + ln(count)`; `× idf[col]`; L2-normalize that vectorizer's slice. Scores `= coef·x + intercept`; softmax. Use `Double` throughout; sparse dot product over non-zero columns. → pass. Step 3: commit `feat(importacao): modelo TF-IDF + regressão logística no aparelho`.

### Task 5: Room 17 → 18 (external id, own accounts, memory listing)

**Files:** Modify `data/Transacao.kt` (add `val identificadorExterno: String? = null`, index), `data/AppDatabase.kt` (`VERSAO = 18`, add entity, DAO accessor, add `MIGRATION_17_18` to `addMigrations`), `data/Migrations.kt`, `data/TransacaoDao.kt`, `data/EstabelecimentoCategoria.kt`; Create `data/ContaPropria.kt`; Test `test/.../data/MigracaoBancoTest.kt` (add to `todas` + new test), schema `app/schemas/.../18.json` (generated by build).

**Interfaces — Produces:**
- `@Entity(tableName = "contas_proprias") data class ContaPropria(@PrimaryKey val chave: String)`; `@Dao interface ContaPropriaDao { @Insert(onConflict = REPLACE) suspend fun definir(c: ContaPropria); @Query("DELETE FROM contas_proprias WHERE chave = :chave") suspend fun remover(chave: String); @Query("SELECT chave FROM contas_proprias") suspend fun listar(): List<String> }`; `AppDatabase.contaPropriaDao()`.
- `TransacaoDao`: `@Query("SELECT identificadorExterno FROM transacoes WHERE identificadorExterno IS NOT NULL") suspend fun identificadoresExternos(): List<String>`.
- `EstabelecimentoCategoriaDao`: `@Query("SELECT * FROM estabelecimento_categoria") suspend fun listarTodas(): List<EstabelecimentoCategoria>`.

- [ ] Step 1: Test `migra17Para18ComIdentificadorVazioETabelaDeContas` (seed a v17 DB with 2 transacoes; after migration both exist with `identificadorExterno` NULL, index present, `contas_proprias` empty and writable); extend `migraDoSchema8AoAtualSemPerderDados` via `todas`.
- [ ] Step 2: fail → implement (`ALTER TABLE transacoes ADD COLUMN identificadorExterno TEXT`; `CREATE INDEX index_transacoes_identificadorExterno`; `CREATE TABLE contas_proprias (chave TEXT NOT NULL PRIMARY KEY)`) → build exports `18.json` → full unit suite passes. Step 3: commit `feat(dados): banco 18 com identificador do extrato e contas próprias`.

### Task 6: `ImportadorDeExtrato` + `FinancaRepository.importarLancamentos`

**Files:** Create `importacao/ImportadorDeExtrato.kt`, `importacao/MapeamentoDeCategorias.kt`; Modify `data/FinancaRepository.kt`; Test `importacao/ImportadorDeExtratoTest.kt`, `importacao/MapeamentoDeCategoriasTest.kt`, `data/ImportarLancamentosTest.kt` (Robolectric + in-memory Room).

**Interfaces:**
- Consumes: Tasks 2–5.
- Produces:
  - `fun mapearCategoria(classe: String, categorias: List<Categoria>): Long?` — among DESPESA categories, match `chaveDoEstabelecimento(nome)`; synonym `"Contas e serviços" → "Contas"`; else "Outros"; else first DESPESA; null if none.
  - `enum class OrigemDaSugestao { MEMORIA, PESSOA, MODELO, RECEITA_MAIS_USADA, PADRAO }`
  - `enum class Aviso { INVESTIMENTO, FATURA, MINHA_CONTA, JA_IMPORTADO, POSSIVEL_DUPLICATA, SINAL_INCONSISTENTE, PESSOA }`
  - `data class SugestaoDeImportacao(val linha: LinhaDoExtrato, val natureza: NaturezaDaLinha, val tipo: TipoTransacao, val categoriaId: Long?, val origem: OrigemDaSugestao, val incerta: Boolean, val marcada: Boolean, val bloqueada: Boolean, val aviso: Aviso?, val estabelecimento: String?, val descricaoParaSalvar: String)`
  - `data class ContextoDeImportacao(val categorias: List<Categoria>, val memoria: Map<Pair<String, TipoTransacao>, Long>, val contasProprias: Set<String>, val identificadoresJaImportados: Set<String>, val existentes: List<Transacao>, val usoPorCategoria: Map<Long, Int>)`
  - `class ImportadorDeExtrato(private val modelo: ModeloDeExtrato) { fun sugerir(linhas: List<LinhaDoExtrato>, ctx: ContextoDeImportacao): List<SugestaoDeImportacao> }` — rules exactly as spec §4.3, §4.3b, §4.5. `tipo` = DESPESA if `valorCentavos < 0` else RECEITA.
  - `data class EscolhaDeImportacao(val sugestao: SugestaoDeImportacao, val categoriaId: Long, val categoriaAlterada: Boolean)`
  - `suspend fun FinancaRepository.importarLancamentos(escolhas: List<EscolhaDeImportacao>): Int` — one `withTransaction`: insert `Transacao(valorCentavos = |v|, data, categoriaId, tipo, descricao = descricaoParaSalvar, formaPagamento = DEBITO, identificadorExterno = identificador)`; skip any whose identificador already exists (re-check inside the transaction); memory rule of spec §4.6; then `IaFinanceira.invalidar()`; returns inserted count.
  - `suspend fun FinancaRepository.contextoDeImportacao(): ContextoDeImportacao`, `suspend fun FinancaRepository.marcarContaPropria(chave: String, propria: Boolean)`.

- [ ] Step 1: Tests (`ImportadorDeExtratoTest`, with a tiny fake model JSON built in the test): `memoriaTemPrioridade`, `pessoaViraTransferenciasParaPessoasMapeada`, `modeloIncertoMarcaIncerta`, `investimentoEFaturaBloqueados`, `minhaContaDesmarcadaENaoViraPessoa`, `reimportacaoMarcaJaImportado`, `possivelDuplicataUmDia` (±1 day hits, 2 days does not), `sinalInconsistenteDesmarcado`, `debitoEmContaMarcadoComOutrosIncerta`, `receitaUsaMaisUsada`, `receitaSemCategoriaFicaSemSugestao`, `semOutrosUsaPrimeiraDespesa`. `MapeamentoDeCategoriasTest`: each of the 9 classes against the default seed categories + synonym + accent/case. `ImportarLancamentosTest`: `insereEMarcaIdentificador`, `naoDuplicaIdentificador`, `memoriaSoQuandoAlteradaOuConfiante` (fallback Outros and PESSOA rows write nothing; existing memory overwritten only if `categoriaAlterada`), `invalidaIa` (observable via a test hook or `IaFinanceira` state already used in tests).
- [ ] Step 2: fail → implement → pass. Step 3: commit `feat(importacao): sugestões de importação e gravação dos lançamentos`.

### Task 7: UI — picker, review screen, navigation

**Files:** Create `ui/ImportarExtratoScreen.kt`, `ui/ImportarExtratoViewModel.kt`; Modify `ui/ConfiguracoesScreen.kt` (row wiring only), `ui/AppNavigation.kt` (route `importar_extrato?uri={uri}`, callback); Test `test/.../ui/ImportarExtratoViewModelTest.kt`.

**Interfaces:**
- `ConfiguracoesScreen(..., aoImportarExtrato: (Uri) -> Unit = {})`: the "Importar lançamentos" row launches `ActivityResultContracts.OpenDocument()` with `arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "application/octet-stream")`; a non-null Uri calls `aoImportarExtrato`.
- `AppNavigation`: `private const val ROTA_IMPORTAR_EXTRATO = "importar_extrato"`; navigate with `Uri.encode(uri.toString())`; treat the route like `ROTA_CONFIGURACOES` for bottom-bar visibility.
- `class ImportarExtratoViewModel(app: Application, estado: SavedStateHandle) : AndroidViewModel(app)` with `val estado: StateFlow<EstadoImportacao>`; `sealed interface EstadoImportacao { Carregando; Erro(val mensagem: String); Revisao(val itens: List<ItemDeRevisao>, val categorias: List<Categoria>, val salvando: Boolean); Concluido(val quantidade: Int) }`; `data class ItemDeRevisao(val sugestao: SugestaoDeImportacao, val marcado: Boolean, val categoriaId: Long?, val categoriaAlterada: Boolean)`; actions `alternar(indice)`, `escolherCategoria(indice, categoriaId)`, `marcarMinhaConta(indice, propria)` (persists, then re-runs `sugerir` keeping user edits), `salvar()`. Reads the Uri via `contentResolver` on `Dispatchers.IO`, classifies on `Dispatchers.Default`. Error copy: `FormatoInvalido` → "Este arquivo não parece um extrato do Nubank (CSV)"; other → "Não foi possível ler o arquivo".
- Screen: list per spec §4.6 sketch (`LazyColumn`, reuse `CabecalhoDePagina`, `BotaoPrincipal`, `RoxoHero`, the category chooser used by `NovaTransacaoScreen` filtered by tipo, `LocalMensagem`); counter "N linhas · M selecionadas"; locked rows greyed with their note; incerta rows show "⚠ confira a categoria"; transfer rows offer "É minha conta"/"Não é minha conta". "Salvar M lançamentos" disabled when M = 0, while `salvando`, or when a checked row has `categoriaId == null` (then show "Escolha a categoria das linhas marcadas"). On `Concluido`: `mensagem("$quantidade lançamentos importados")` and `navigateUp()`.

- [ ] Step 1: `ImportarExtratoViewModelTest` (Robolectric, in-memory DB, synthetic CSV written to a temp file Uri): `carregaEMostraRevisao`, `arquivoInvalidoMostraMensagem`, `alterarCategoriaMarcaAlterada`, `botaoDesabilitadoSeLinhaSemCategoria` (state-level flag `podeSalvar`), `salvarDuasVezesInsereUmaVez`, `minhaContaRecalculaSugestoes`.
- [ ] Step 2: fail → implement → pass; `./gradlew :app:assembleDebug` succeeds. Step 3: manual check on an emulator/device with a synthetic CSV (open from Settings, edit a category, mark "É minha conta", save, re-import shows "já importado"). Step 4: commit `feat(ui): importar extrato com revisão das categorias`.

### Task 8: Docs and final verification

**Files:** Modify `README.md` (Funcionalidades: import line), `ia/README.md` (already has Task 1 section — check it states how to regenerate and that data is synthetic).
- [ ] Step 1: Update docs. Step 2: full `./gradlew :app:testDebugUnitTest` and `:app:assembleDebug` pass; `git grep` the MotApp diff for any CPF pattern `\d{3}\.\d{3}\.\d{3}`, real account numbers or names (expect only synthetic ones). Step 3: commit `docs: importação de extrato`.
