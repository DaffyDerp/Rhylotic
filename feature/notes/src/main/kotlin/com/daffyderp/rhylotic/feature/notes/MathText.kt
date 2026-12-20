package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/**
 * A small LaTeX typesetter for Read, offline and in the reading face: letters in italic, figures
 * and operators upright, superscripts and subscripts raised and lowered, Greek letters, the common
 * operators, relations and arrows, `\frac`, `\sqrt`, `\text`, `\mathbf`/`\mathrm`, `\left`/`\right`
 * and spacing commands. It sets one line, as a book's displayed equation; it is not TeX (no
 * matrices, no stacked fractions or big operators with limits above and below). Anything it doesn't
 * know makes [typeset] return null, and Read shows the source in a code well instead, labelled LaTeX.
 */
object MathText {
    private val symbols = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ",
        "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ", "lambda" to "λ", "mu" to "μ", "nu" to "ν",
        "xi" to "ξ", "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "upsilon" to "υ", "phi" to "φ",
        "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ",
        "Upsilon" to "Υ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        "times" to "×", "cdot" to "·", "div" to "÷", "pm" to "±", "mp" to "∓", "ast" to "∗", "circ" to "∘",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡",
        "sim" to "∼", "simeq" to "≃", "propto" to "∝", "ll" to "≪", "gg" to "≫",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "sum" to "∑", "prod" to "∏", "int" to "∫", "oint" to "∮",
        "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "Rightarrow" to "⇒", "Leftarrow" to "⇐",
        "leftrightarrow" to "↔", "Leftrightarrow" to "⇔", "mapsto" to "↦", "implies" to "⇒", "iff" to "⇔",
        "in" to "∈", "notin" to "∉", "ni" to "∋", "subset" to "⊂", "subseteq" to "⊆", "supset" to "⊃", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "emptyset" to "∅", "varnothing" to "∅", "forall" to "∀", "exists" to "∃", "neg" to "¬",
        "land" to "∧", "lor" to "∨", "wedge" to "∧", "vee" to "∨", "angle" to "∠", "perp" to "⊥", "parallel" to "∥",
        "degree" to "°", "prime" to "′", "ldots" to "…", "cdots" to "⋯", "dots" to "…", "hbar" to "ħ", "ell" to "ℓ",
        "Re" to "ℜ", "Im" to "ℑ", "aleph" to "ℵ", "{" to "{", "}" to "}", "%" to "%", "$" to "$", "#" to "#", "&" to "&", "_" to "_",
        "langle" to "⟨", "rangle" to "⟩", "lfloor" to "⌊", "rfloor" to "⌋", "lceil" to "⌈", "rceil" to "⌉", "|" to "‖",
    )
    private val functions = setOf("sin", "cos", "tan", "cot", "sec", "csc", "log", "ln", "exp", "lim", "max", "min", "det", "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh", "gcd", "deg")
    private val spaces = mapOf("," to "\u2009", ";" to "\u2005", ":" to "\u2005", "!" to "", "quad" to "\u2003", "qquad" to "\u2003\u2003", " " to " ")

    private class Unknown : Exception()

    /** [source] set as one line, or null if it uses something this typesetter doesn't know. */
    fun typeset(source: String): AnnotatedString? = try {
        val p = Parser(source.trim())
        buildAnnotatedString { p.render(this, until = null) }
    } catch (e: Unknown) { null } catch (e: IndexOutOfBoundsException) { null }

    private class Parser(val s: String) {
        var i = 0

        fun render(b: AnnotatedString.Builder, until: Char?) {
            while (i < s.length) {
                val c = s[i]
                if (until != null && c == until) { i++; return }
                when {
                    c == '\\' -> command(b)
                    c == '{' -> { i++; render(b, '}') }
                    c == '^' -> { i++; script(b, up = true) }
                    c == '_' -> { i++; script(b, up = false) }
                    c.isLetter() -> { b.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(c) }; i++ }
                    c == '-' -> { b.append(" − "); i++ }
                    c == '+' || c == '=' || c == '<' || c == '>' -> { b.append(" $c "); i++ }
                    c == '*' -> { b.append(" ∗ "); i++ }
                    c == '\'' -> { b.append("′"); i++ }
                    c == '}' -> throw Unknown()
                    c == '&' || c == '$' -> throw Unknown()
                    c.isWhitespace() -> i++
                    else -> { b.append(c); i++ }
                }
            }
            if (until != null) throw Unknown()
        }

        /** One argument: a `{group}`, a command, or a single character. */
        fun argument(b: AnnotatedString.Builder) {
            while (i < s.length && s[i].isWhitespace()) i++
            when {
                i >= s.length -> throw Unknown()
                s[i] == '{' -> { i++; render(b, '}') }
                s[i] == '\\' -> command(b)
                s[i].isLetter() -> { b.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(s[i]) }; i++ }
                else -> { b.append(s[i]); i++ }
            }
        }

        /** The raw text of a `{group}` (for \text). */
        fun rawGroup(): String {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length || s[i] != '{') throw Unknown()
            var depth = 0; val start = i + 1
            while (i < s.length) {
                when (s[i]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) { i++; return s.substring(start, i - 1) } } }
                i++
            }
            throw Unknown()
        }

        fun script(b: AnnotatedString.Builder, up: Boolean) {
            b.withStyle(SpanStyle(fontSize = 0.7.em, baselineShift = if (up) BaselineShift(0.45f) else BaselineShift(-0.18f))) { argument(this) }
        }

        fun command(b: AnnotatedString.Builder) {
            i++ // the backslash
            if (i >= s.length) throw Unknown()
            val name = if (s[i].isLetter()) { val st = i; while (i < s.length && s[i].isLetter()) i++; s.substring(st, i) } else { i++; s[i - 1].toString() }
            when {
                name == "frac" || name == "dfrac" || name == "tfrac" -> {
                    // A shilling fraction, as a line of a book sets one: (a)/(b), the brackets only round more than one thing.
                    val num = buildAnnotatedString { argument(this) }
                    val den = buildAnnotatedString { argument(this) }
                    fun wrap(x: AnnotatedString) = if (x.text.trim().length <= 1) x else buildAnnotatedString { append('('); append(x); append(')') }
                    b.append(wrap(num)); b.append("\u2044"); b.append(wrap(den))
                }
                name == "sqrt" -> {
                    val inner = buildAnnotatedString { argument(this) }
                    b.append("√")
                    if (inner.text.trim().length <= 1) b.append(inner) else { b.append('('); b.append(inner); b.append(')') }
                }
                name == "text" || name == "mathrm" || name == "operatorname" -> b.append(rawGroup())
                name == "mathbf" || name == "boldsymbol" -> b.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { argument(this) }
                name == "mathit" -> b.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { argument(this) }
                name == "left" || name == "right" -> {
                    // The delimiter after it stands as it is (a dot is no delimiter).
                    if (i < s.length && s[i] == '.') i++
                }
                name in functions -> {
                    // An operator name stands apart from what comes before it ("A cos", not "Acos").
                    if (b.length > 0 && b.toAnnotatedString().text.last().isLetterOrDigit()) b.append("\u2009")
                    b.append(name); b.append("\u2009")
                }
                name in spaces -> b.append(spaces.getValue(name))
                name in symbols -> {
                    val sym = symbols.getValue(name)
                    val relation = sym in setOf("≤", "≥", "≠", "≈", "≡", "→", "←", "⇒", "⇐", "↔", "⇔", "∈", "∉", "⊂", "⊆", "⊃", "⊇", "×", "·", "±", "∓", "÷", "∼", "≃", "∝", "↦", "∪", "∩", "∧", "∨")
                    b.append(if (relation) " $sym " else sym)
                }
                else -> throw Unknown()
            }
        }
    }
}
