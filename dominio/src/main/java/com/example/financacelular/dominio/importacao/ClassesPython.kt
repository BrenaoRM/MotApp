package com.example.financacelular.dominio.importacao

/**
 * Classes de caracteres equivalentes às de `re` do Python 3 (str), sem flags embutidas
 * (`(?U)`/`(?u)`), para funcionar igual no java.util.regex da JVM e no do Android (ICU).
 */
internal object ClassesPython {
    /** `\w`: letras, números (Nd, Nl, No) e sublinhado. */
    const val W = "[\\p{L}\\p{N}_]"

    /** `\d`: dígitos decimais Unicode. */
    const val D = "\\p{Nd}"

    /** `\s`: caracteres para os quais `str.isspace()` é verdadeiro. */
    const val S = "[\\t\\n\\x0B\\f\\r\\x1C-\\x1F \\x85\\xA0\\x{1680}\\x{2000}-\\x{200A}\\x{2028}\\x{2029}\\x{202F}\\x{205F}\\x{3000}]"

    /** Equivalente a `\b` sobre [W]. */
    const val B = "(?:(?<=$W)(?!$W)|(?<!$W)(?=$W))"

    /** Caracteres com `unicodedata.combining(c) != 0` (Unicode 16.0); `\p{M}` removeria mais. */
    const val COMBINANTES = "[\\x{300}-\\x{34E}\\x{350}-\\x{36F}\\x{483}-\\x{487}\\x{591}-\\x{5BD}\\x{5BF}\\x{5C1}-\\x{5C2}\\x{5C4}-\\x{5C5}\\x{5C7}\\x{610}-\\x{61A}\\x{64B}-\\x{65F}\\x{670}\\x{6D6}-\\x{6DC}\\x{6DF}-\\x{6E4}\\x{6E7}-\\x{6E8}\\x{6EA}-\\x{6ED}\\x{711}\\x{730}-\\x{74A}\\x{7EB}-\\x{7F3}\\x{7FD}\\x{816}-\\x{819}\\x{81B}-\\x{823}\\x{825}-\\x{827}\\x{829}-\\x{82D}\\x{859}-\\x{85B}\\x{897}-\\x{89F}\\x{8CA}-\\x{8E1}\\x{8E3}-\\x{8FF}\\x{93C}\\x{94D}\\x{951}-\\x{954}\\x{9BC}\\x{9CD}\\x{9FE}\\x{A3C}\\x{A4D}\\x{ABC}\\x{ACD}\\x{B3C}\\x{B4D}\\x{BCD}\\x{C3C}\\x{C4D}\\x{C55}-\\x{C56}\\x{CBC}\\x{CCD}\\x{D3B}-\\x{D3C}\\x{D4D}\\x{DCA}\\x{E38}-\\x{E3A}\\x{E48}-\\x{E4B}\\x{EB8}-\\x{EBA}\\x{EC8}-\\x{ECB}\\x{F18}-\\x{F19}\\x{F35}\\x{F37}\\x{F39}\\x{F71}-\\x{F72}\\x{F74}\\x{F7A}-\\x{F7D}\\x{F80}\\x{F82}-\\x{F84}\\x{F86}-\\x{F87}\\x{FC6}\\x{1037}\\x{1039}-\\x{103A}\\x{108D}\\x{135D}-\\x{135F}\\x{1714}-\\x{1715}\\x{1734}\\x{17D2}\\x{17DD}\\x{18A9}\\x{1939}-\\x{193B}\\x{1A17}-\\x{1A18}\\x{1A60}\\x{1A75}-\\x{1A7C}\\x{1A7F}\\x{1AB0}-\\x{1ABD}\\x{1ABF}-\\x{1ACE}\\x{1B34}\\x{1B44}\\x{1B6B}-\\x{1B73}\\x{1BAA}-\\x{1BAB}\\x{1BE6}\\x{1BF2}-\\x{1BF3}\\x{1C37}\\x{1CD0}-\\x{1CD2}\\x{1CD4}-\\x{1CE0}\\x{1CE2}-\\x{1CE8}\\x{1CED}\\x{1CF4}\\x{1CF8}-\\x{1CF9}\\x{1DC0}-\\x{1DFF}\\x{20D0}-\\x{20DC}\\x{20E1}\\x{20E5}-\\x{20F0}\\x{2CEF}-\\x{2CF1}\\x{2D7F}\\x{2DE0}-\\x{2DFF}\\x{302A}-\\x{302F}\\x{3099}-\\x{309A}\\x{A66F}\\x{A674}-\\x{A67D}\\x{A69E}-\\x{A69F}\\x{A6F0}-\\x{A6F1}\\x{A806}\\x{A82C}\\x{A8C4}\\x{A8E0}-\\x{A8F1}\\x{A92B}-\\x{A92D}\\x{A953}\\x{A9B3}\\x{A9C0}\\x{AAB0}\\x{AAB2}-\\x{AAB4}\\x{AAB7}-\\x{AAB8}\\x{AABE}-\\x{AABF}\\x{AAC1}\\x{AAF6}\\x{ABED}\\x{FB1E}\\x{FE20}-\\x{FE2F}\\x{101FD}\\x{102E0}\\x{10376}-\\x{1037A}\\x{10A0D}\\x{10A0F}\\x{10A38}-\\x{10A3A}\\x{10A3F}\\x{10AE5}-\\x{10AE6}\\x{10D24}-\\x{10D27}\\x{10D69}-\\x{10D6D}\\x{10EAB}-\\x{10EAC}\\x{10EFD}-\\x{10EFF}\\x{10F46}-\\x{10F50}\\x{10F82}-\\x{10F85}\\x{11046}\\x{11070}\\x{1107F}\\x{110B9}-\\x{110BA}\\x{11100}-\\x{11102}\\x{11133}-\\x{11134}\\x{11173}\\x{111C0}\\x{111CA}\\x{11235}-\\x{11236}\\x{112E9}-\\x{112EA}\\x{1133B}-\\x{1133C}\\x{1134D}\\x{11366}-\\x{1136C}\\x{11370}-\\x{11374}\\x{113CE}-\\x{113D0}\\x{11442}\\x{11446}\\x{1145E}\\x{114C2}-\\x{114C3}\\x{115BF}-\\x{115C0}\\x{1163F}\\x{116B6}-\\x{116B7}\\x{1172B}\\x{11839}-\\x{1183A}\\x{1193D}-\\x{1193E}\\x{11943}\\x{119E0}\\x{11A34}\\x{11A47}\\x{11A99}\\x{11C3F}\\x{11D42}\\x{11D44}-\\x{11D45}\\x{11D97}\\x{11F41}-\\x{11F42}\\x{1612F}\\x{16AF0}-\\x{16AF4}\\x{16B30}-\\x{16B36}\\x{16FF0}-\\x{16FF1}\\x{1BC9E}\\x{1D165}-\\x{1D169}\\x{1D16D}-\\x{1D172}\\x{1D17B}-\\x{1D182}\\x{1D185}-\\x{1D18B}\\x{1D1AA}-\\x{1D1AD}\\x{1D242}-\\x{1D244}\\x{1E000}-\\x{1E006}\\x{1E008}-\\x{1E018}\\x{1E01B}-\\x{1E021}\\x{1E023}-\\x{1E024}\\x{1E026}-\\x{1E02A}\\x{1E08F}\\x{1E130}-\\x{1E136}\\x{1E2AE}\\x{1E2EC}-\\x{1E2EF}\\x{1E4EC}-\\x{1E4EF}\\x{1E5EE}-\\x{1E5EF}\\x{1E8D0}-\\x{1E8D6}\\x{1E944}-\\x{1E94A}]"

    /** Traduz `\w`, `\d`, `\s` e `\b` de um padrão para as classes acima (semântica de str do Python 3). */
    fun py(padrao: String): String =
        padrao.replace("\\w", W).replace("\\d", D).replace("\\s", S).replace("\\b", B)

    /** Compila com semântica Python; IGNORE_CASE do Kotlin já inclui UNICODE_CASE. */
    fun regex(padrao: String, ignorarCaixa: Boolean = false): Regex =
        if (ignorarCaixa) Regex(py(padrao), RegexOption.IGNORE_CASE) else Regex(py(padrao))

    private val REGEX_COMBINANTES = Regex(COMBINANTES)

    /** Remove acentos como `"".join(c for c in s if not unicodedata.combining(c))`. */
    fun removerCombinantes(texto: String): String = REGEX_COMBINANTES.replace(texto, "")
}
