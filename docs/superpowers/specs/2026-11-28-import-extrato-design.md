# Design — Importar extrato bancário (CSV Nubank) com sugestão de categoria

Date: 2026-11-28 · Branch: `feat/import-extrato` · Status: draft for approval

## 1. Intent

Let the user import a whole bank statement at once instead of typing entries one by one. After choosing a
Nubank account CSV, the app shows every row with a suggested, editable category and a
"Salvar N lançamentos" button. Saved rows become ordinary `Transacao` records, so the app's other AI
features (atípicos, recomendações, perguntas, the personal category classifier) use them like any other entry.

The suggestion engine is the classifier from the sibling project
`C:\Users\gudel\facul\ia\projeto\transactionalclassifier_generator` (package `csv_classifier`), ported to Kotlin
and verified against Python with golden files — the same pattern MotApp already uses for its AI
(`ia/gerar_golden*.py` → `app/src/test/resources/ia/golden_*.json`).

## 2. Goals / non-goals / anti-goals

Goals
- G1. Settings row "Importar lançamentos" (already added in `ConfiguracoesScreen.kt`, currently wired to the
  export sheet as a placeholder) opens the system file picker for a CSV.
- G2. Review screen: one line per row with date, description, signed value, type, suggested category (editable),
  a checkbox, and a marker on low-confidence suggestions. Button "Salvar N lançamentos" saves the checked rows.
- G3. Fully offline, on-device Kotlin port of: statement import/parse, description normalization, merchant
  extraction, nature rules, person-transfer rule, TF-IDF (word 1–2 + char_wb 3–5) + logistic regression.
- G4. Kotlin probabilities match Python within 1e-6 on a golden set (synthetic data only).
- G5. Importing the same statement twice does not duplicate entries.
- G6. Choices made in the review feed the app's existing merchant memory (`estabelecimento_categoria`), so the next
  import of the same merchants is right automatically.

Non-goals
- Other banks / credit-card invoice CSVs / OFX. Only the Nubank account export (`Data,Valor,Identificador,Descrição`).
- Shipping the Python project's `merchant_aliases.csv` (it holds the developer's real local merchants — privacy, and
  useless to other users). The app's own merchant memory replaces it.
- Creating investments (`InvestimentoEntity`) or linking invoice payments to cards from the import.
- Retraining the model on the phone, or merging it with `ClassificadorDeCategoria`.
- Auto-creating categories.

Anti-goals
- Saving anything without the user pressing "Salvar".
- Silently double-counting: invoice payments and investment moves must not be saved as spending by default.
- Real personal data in tracked files (golden/test data must be synthetic).

## 3. Approaches considered

A. **Port the pipeline to Kotlin (chosen).** Weights exported to a JSON asset (~2–3 MB), golden-tested. Offline,
   good suggestions on the first import, matches the app's architecture.
B. Rules in Kotlin + the app's `ClassificadorDeCategoria` for categories. Less code, but weak on a new user's first
   import (needs prior labels), needs the arm64-only MiniLM embeddings, leaves the trained model unused.
C. Python on device (Chaquopy). Exact behaviour, but +40–60 MB APK, Python toolchain in Gradle/CI, unlike anything
   else in the app.

User chose A.

## 4. Design

### 4.1 Python side (sibling repo `transactionalclassifier_generator`)
New script `export_android.py` (repo root) that, from `artifacts/classifier/financial_transaction_classifier.joblib`
and `csv_classifier.constants`, writes:
- `modelo_extrato.json`: format version; classes (the 9 categories, model order); for each vectorizer (`word`,
  `char`): analyzer, ngram_range, vocabulary (term → column), idf array, sublinear_tf, norm; logistic-regression
  `coef_` (9 × 17,200) and `intercept_`; thresholds `LIMIAR_CONFIANCA_PADRAO` (0.30) and `LIMIAR_MARGEM_PADRAO` (0.10);
  the person-transfer category name. Floats rounded to 7 significant digits; vocabulary sorted for stable diffs.
- `golden_extrato.json`: ~300 descriptions sampled from the synthetic training CSV plus hand-written synthetic edge
  cases (person Pix with CPF / suffix, CNPJ business Pix, "Sá" surname, RDB, fatura, estorno, cashback, recebido,
  Débito em conta, empty, accents, `MP *` prefixes, inner " - "). For each: original text, `normalize_description`
  output, `extract_merchant_name` output, nature + tratamento (with a negative/positive value as appropriate),
  `is_person_transfer`, and the 9 probabilities.
- Also 2 synthetic statement CSVs (one comma/`.`-decimal, one semicolon/`,`-decimal, with BOM) + expected parsed rows,
  for the importer test.
No real data may be used to build these files.
*Verified 2026-11-28:* the trained model's vocabulary was checked against every counterparty in the developer's real
statements and `merchant_aliases.csv`: every matching token (e.g. "padaria", "silva", "telecom") also exists in the
generator's synthetic word lists, i.e. the model was trained only on synthetic text, so shipping its vocabulary in the
APK leaks nothing personal. `export_android.py` must keep a test asserting the training CSV is the synthetic one
(`origem ∈ {simulacao, amostragem}`).

Outputs are copied into MotApp:
`app/src/main/assets/ia/extrato/modelo_extrato.json`, `app/src/test/resources/ia/extrato/…` (golden + CSVs).
MotApp `ia/README.md` gets a short section explaining where these come from and how to regenerate.

### 4.2 Kotlin side — new package `com.example.financacelular.importacao`
Each file mirrors one Python module and is unit-tested (JVM/Robolectric) against the golden data:
- `LeitorDeExtrato` ← `statement_importer` + `transaction_parser`: detect delimiter (`,`/`;`) and BOM/encoding
  (UTF-8, fallback ISO-8859-1), required columns, parse `DD/MM/AAAA` and both decimal styles into
  `LinhaDoExtrato(data, valorCentavos (signed), identificador, descricao)`; invalid rows are reported, not dropped silently.
- `NormalizadorDeDescricao` ← `normalize_description`, `extract_merchant_name`.
- `RegrasDeNatureza` ← `nature_rules.identify_nature` (same priority order and sign check).
- `RegraDePessoa` ← `person_transfer.is_person_transfer`.
- `ModeloDeExtrato` ← TF-IDF + LR inference from `modelo_extrato.json` (sklearn semantics: lowercase,
  `token_pattern (?u)\b\w\w+\b`, char_wb padding, sublinear tf `1+ln(tf)`, idf, per-vectorizer L2 norm, concatenation,
  softmax(coef·x + b)). Loaded lazily once from assets.
- `ImportadorDeExtrato` (orchestrator): rows → `SugestaoDeImportacao` (see 4.3).

### 4.3 Turning a row into a suggestion
For each parsed row:
1. Nature rules → one of: DESPESA, RECEITA (transferência recebida / renda / estorno / benefício),
   INVESTIMENTO (aplicação/resgate), FATURA, NAO_IDENTIFICADA (e.g. "Débito em conta"), REVISAO (sign mismatch).
2. Category, for rows that will become a `Transacao`:
   - merchant memory first: `estabelecimento_categoria` with `chaveDoEstabelecimento(merchant)` and the row's tipo;
   - else, for outgoing person transfers, the person rule → target "Transferências para pessoas";
   - else (expenses) the model's top class, with `incerta = top1 < 0.30 || top1 − top2 < 0.10`;
   - mapping model class → user's category (§4.4).
   - Incoming rows (RECEITA): memory, else the user's most-used RECEITA category, else the first RECEITA category.
3. Default checkbox: checked for DESPESA, RECEITA, NAO_IDENTIFICADA (category "Outros", marked incerta);
   unchecked for REVISAO, own-account transfers (§4.3b) and duplicates (§4.5) — the user may check these; they
   become DESPESA/RECEITA by the sign of the value.
   **INVESTIMENTO and FATURA rows are shown but locked (cannot be checked)**, with the note "investimento — não é
   gasto" / "pagamento de fatura — já contado no cartão": saving them as ordinary entries would double-count, and
   this import does not create investments or link invoices (non-goal). *(Claude's call.)*
   A positive NAO_IDENTIFICADA row is a RECEITA and uses the RECEITA category rule.
4. `FormaPagamento.DEBITO` for all imported rows (account statement); `cartaoId = null`; `valorCentavos` = |valor|;
   `descricao` = the original description with CPF/CNPJ/agency/account removed (merchant or counterparty name kept).

### 4.3b Transfers between the user's own accounts (user decision)
Pix/TED to or from the user's own accounts are neither income nor spending. In the review list the user can tap a
transfer row's counterparty and choose **"É minha conta"**. The app remembers it in a new table
`contas_proprias(chave TEXT PRIMARY KEY)` (key = `chaveDoEstabelecimento(counterparty name)`, masked name as printed,
e.g. `gustavo del`), created in the same 17 → 18 migration. On this and every later import, transfer rows (sent or
received) whose counterparty key is in the table come **unchecked** with the note "transferência entre suas contas";
the person rule does not apply to them. The user can undo it from the same row ("Não é minha conta"). Rows are still
checkable manually. This rule is Kotlin-only (Python has no equivalent); golden tests cover only the ported parts.

### 4.4 Mapping the 9 model categories onto the user's categories
Match by `chaveDoEstabelecimento`-style normalized name among the user's DESPESA categories, with synonyms:
`Contas e serviços → Contas`. Any class without a match (e.g. Habitação, Vestuário, Despesas médicas, Assinaturas,
Transferências para pessoas when the user has no such category) → the user's "Outros" (or, if none, the first DESPESA
category). The user edits in the review screen. The mapping is a pure function with its own unit test.

### 4.5 Duplicates
- Room migration 17 → 18: add nullable `identificadorExterno TEXT` to `transacoes` + index. Imported rows store the
  CSV `Identificador`. Rows whose identifier already exists are shown as "já importado" and unchecked.
- Rows without a match by identifier but with an existing entry of the same tipo and value and a date within
  ±1 day (entries typed by hand or from the notification popup, which may carry a slightly different date) are shown
  as "possível duplicata" and unchecked; the user can check them. *(Claude's call.)*
- Migration test added to the existing `MigracaoBancoTest`; schema JSON exported to `app/schemas/`.
- Backup/restore (`RestauroBanco`, Drive backup) must keep working with the new column.

### 4.6 UI
- Settings row "Importar lançamentos" → `ActivityResultContracts.OpenDocument(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel"))`.
- After a file is chosen: navigate to a full-screen `ImportarExtratoScreen` (a list of 30–100 rows is too long for a
  bottom sheet), with `ImportarExtratoViewModel`. Parsing/classification runs on `Dispatchers.Default`, with a loading
  state; errors (wrong format, no rows) show via `LocalMensagem` like the export sheet.
- Sketch:
  ```
  ← Importar extrato                    32 linhas · 24 selecionadas
  ┌──────────────────────────────────────────────────────────┐
  │ ☑ 06/11  Compra no débito - PADARIA X       −R$ 4,00     │
  │          [Alimentação ▾]                                 │
  │ ☑ 07/11  Pix enviado - Fulano de Tal        −R$ 40,00    │
  │          [Outros ▾]  · transferência para pessoa         │
  │ ☐ 08/11  Aplicação RDB                     −R$ 800,00    │
  │          investimento — não é gasto                       │
  │ ☑ 09/11  Compra no débito - LOJA Y          −R$ 59,90    │
  │          [Outros ▾]  ⚠ confira a categoria               │
  └──────────────────────────────────────────────────────────┘
  [  Salvar 24 lançamentos  ]
  ```
  Category chip opens the existing category picker (`CategoriaSheet`) filtered to the row's tipo. Reuse page components
  (`CabecalhoDePagina`, `ListasDePagina`, `BotaoPrincipal`, `RoxoHero`).
- Save: one `transacaoDao().inserirTransacoes(...)` in a transaction; then pop back and show "N lançamentos importados".
- Merchant memory (`estabelecimento_categoria`) is written on save **only** for saved rows with a merchant where
  either the user changed the category, or the model's suggestion was confident (not `incerta`) and not a fallback
  to "Outros". Never for person transfers (names are not merchants) or own-account rows. An existing memory entry is
  overwritten only when the user changed that row's category. *(Claude's call — avoids freezing unconfirmed guesses,
  since memory has priority over the model.)*
  Saving must trigger whatever refresh the app's AI does on new entries (same path as a manual `NovaTransacao` save).

## 5. Constraints
- Kotlin 2.2, Compose BOM 2026.02, Room 2.8.5, minSdk 26 (no API ≥ 27 APIs without guards), Java 11.
- No new dependencies (JSON via what `ConfigIa.deJson` already uses).
- Existing CI (`.github/`) must stay green; `./gradlew testDebugUnitTest` and the migration test must pass.
- The 1.6 MB joblib and Python code never ship in the APK; only the JSON asset.
- Portuguese UI copy, matching existing tone ("lançamentos", "Salvar", sentence case).

## 6. Left to the builder
- Exact Kotlin class/file split inside `importacao` and the ViewModel API.
- Golden sample size and tolerance details (≥ 300 cases, max abs diff ≤ 1e-6 on probabilities).
- Visual details of the review rows within the app's existing design system.
