package com.sahab.assistant

/**
 * Classroom equation balancer with a deliberately small reviewed reaction
 * allowlist. It parses elemental formulas, conserves each element, and searches
 * for the smallest positive whole-number coefficients (maximum 12).
 * It refuses reactions outside the allowlist rather than guessing chemistry.
 */
object ChemicalEquationBalancer {
    private data class Reaction(val reactants: Set<String>, val products: Set<String>)

    private val allowedReactions = listOf(
        Reaction(setOf("H2", "O2"), setOf("H2O")),
        Reaction(setOf("CH4", "O2"), setOf("CO2", "H2O")),
        Reaction(setOf("C3H8", "O2"), setOf("CO2", "H2O")),
        Reaction(setOf("N2", "H2"), setOf("NH3")),
        Reaction(setOf("CaCO3"), setOf("CaO", "CO2")),
        Reaction(setOf("HCl", "NaOH"), setOf("NaCl", "H2O")),
        Reaction(setOf("Fe", "O2"), setOf("Fe2O3")),
        Reaction(setOf("C", "O2"), setOf("CO2")),
        Reaction(setOf("CO", "O2"), setOf("CO2")),
        Reaction(setOf("H2O"), setOf("H2", "O2")),
        Reaction(setOf("Mg", "O2"), setOf("MgO")),
        Reaction(setOf("Al", "O2"), setOf("Al2O3")),
        Reaction(setOf("Na", "Cl2"), setOf("NaCl")),
        Reaction(setOf("KClO3"), setOf("KCl", "O2")),
        Reaction(setOf("H2SO4", "NaOH"), setOf("Na2SO4", "H2O")),
        Reaction(setOf("Mg", "HCl"), setOf("MgCl2", "H2")),
        Reaction(setOf("Zn", "HCl"), setOf("ZnCl2", "H2")),
        Reaction(setOf("Na2CO3", "HCl"), setOf("NaCl", "H2O", "CO2")),
        Reaction(setOf("C2H6", "O2"), setOf("CO2", "H2O")),
        Reaction(setOf("C2H5OH", "O2"), setOf("CO2", "H2O"))
    )

    private val allowedFormulae = allowedReactions.flatMap { it.reactants + it.products }.toSet()

    fun answer(question: String): String? {
        val normalized = normalizeSubscripts(question)
        if (!listOf("وازن", "موازنة المعادلة").any(normalized::contains)) return null
        val body = Regex("""^(?:وازن(?:\s+(?:لي\s+)?(?:المعادلة|معادلة))?|موازنة(?:\s+(?:المعادلة|معادلة))?)\s*""")
            .replaceFirst(normalized, "")
        val equationBody = body.replaceFirst(Regex("""^[\s:؛,،]+"""), "")
        val arrowParts = equationBody.replace("⟶", "->").replace("→", "->").replace("⇒", "->").replace("=", "->").split("->")
        if (arrowParts.size != 2) {
            return "اكتب المعادلة بصيغة مواد متفاعلة -> مواد ناتجة، مثل: H2 + O2 -> H2O."
        }
        val reactants = parseSide(arrowParts[0]) ?: return "لم أتعرف على صيغ المواد في الطرف الأيسر."
        val products = parseSide(arrowParts[1]) ?: return "لم أتعرف على صيغ المواد في الطرف الأيمن."
        if (reactants.size !in 1..3 || products.size !in 1..3) {
            return "أدعم حالياً معادلات صفية قصيرة فقط."
        }
        val signature = Reaction(reactants.toSet(), products.toSet())
        if (signature !in allowedReactions) {
            return "هذه المعادلة ليست ضمن قائمة التفاعلات الصفية الآمنة التي راجعتها؛ لن أخمّن معاملات أو تفاعلات غير معتمدة."
        }

        val formulas = reactants + products
        val compositions = formulas.map { parseFormula(it) ?: return null }
        val atoms = compositions.flatMap { it.keys }.toSortedSet()
        val coefficients = solve(compositions, atoms, reactants.size) ?: return null
        val left = renderSide(reactants, coefficients.take(reactants.size))
        val right = renderSide(products, coefficients.drop(reactants.size))
        return "المعادلة الموزونة: " + left + " → " + right +
            ". تحققت من تساوي عدد ذرات كل عنصر في الطرفين."
    }

    private fun parseSide(raw: String): List<String>? {
        val terms = raw.trim().split("+").map { it.trim() }
        if (terms.isEmpty() || terms.any { it.isBlank() }) return null
        return terms.map { term ->
            val match = Regex("""^(?:\d+\s*)?([A-Z][A-Za-z0-9]*)$""").matchEntire(term)
                ?: return null
            match.groupValues[1]
        }.also { if (it.distinct().size != it.size) return null }
    }

    private fun parseFormula(formula: String): Map<String, Int>? {
        if (formula !in allowedFormulae) return null
        val token = Regex("([A-Z][a-z]?)(\\d*)")
        val result = linkedMapOf<String, Int>()
        var cursor = 0
        for (match in token.findAll(formula)) {
            if (match.range.first != cursor) return null
            val count = match.groupValues[2].ifBlank { "1" }.toIntOrNull() ?: return null
            if (count !in 1..30) return null
            result[match.groupValues[1]] = (result[match.groupValues[1]] ?: 0) + count
            cursor = match.range.last + 1
        }
        return result.takeIf { cursor == formula.length && it.isNotEmpty() }
    }

    private fun solve(
        compositions: List<Map<String, Int>>,
        atoms: Set<String>,
        reactantCount: Int
    ): List<Int>? {
        val signs = compositions.indices.map { if (it < reactantCount) 1 else -1 }
        val current = IntArray(compositions.size)
        var best: IntArray? = null
        var bestSum = Int.MAX_VALUE

        fun balanced(): Boolean = atoms.all { atom ->
            compositions.indices.sumOf { index ->
                (compositions[index][atom] ?: 0) * current[index] * signs[index]
            } == 0
        }

        fun search(index: Int, sum: Int) {
            if (sum >= bestSum) return
            if (index == current.size) {
                if (!balanced()) return
                if (current.reduce(::gcd) != 1) return
                best = current.copyOf()
                bestSum = sum
                return
            }
            for (coefficient in 1..12) {
                current[index] = coefficient
                search(index + 1, sum + coefficient)
            }
        }
        search(0, 0)
        return best?.toList()
    }

    private fun renderSide(formulas: List<String>, coefficients: List<Int>): String =
        formulas.zip(coefficients).joinToString(" + ") { (formula, coefficient) ->
            (if (coefficient == 1) "" else coefficient.toString() + " ") + formulaToSubscript(formula)
        }

    private fun formulaToSubscript(formula: String): String = formula.map { ch ->
        when (ch) {
            '0' -> '₀'; '1' -> '₁'; '2' -> '₂'; '3' -> '₃'; '4' -> '₄'
            '5' -> '₅'; '6' -> '₆'; '7' -> '₇'; '8' -> '₈'; '9' -> '₉'
            else -> ch
        }
    }.joinToString("")

    private fun normalizeSubscripts(raw: String): String = raw
        .replace('₀', '0').replace('₁', '1').replace('₂', '2').replace('₃', '3')
        .replace('₄', '4').replace('₅', '5').replace('₆', '6').replace('₇', '7')
        .replace('₈', '8').replace('₉', '9')
        .replace("−", "-").trim()

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val next = x % y
            x = y
            y = next
        }
        return x
    }
}
